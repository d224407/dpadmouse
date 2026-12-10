package app.dpadmouse.shell

import android.content.Context
import android.net.ConnectivityManager
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import app.dpadmouse.Prefs
import java.io.Closeable
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.util.ArrayDeque
import java.util.Collections
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

/** Where this device's adbd listens: plain TCP, or wireless-debugging TLS. */
data class AdbTarget(val host: String, val port: Int, val tls: Boolean) {
    val key: String get() = (if (tls) "tls:" else "tcp:") + port

    override fun toString() = "$host:$port" + if (tls) " (TLS)" else ""

    companion object {
        fun parse(key: String): AdbTarget? {
            val tls = key.startsWith("tls:")
            if (!tls && !key.startsWith("tcp:")) return null
            val port = key.substring(4).toIntOrNull()?.takeIf { it in 1..65535 } ?: return null
            return AdbTarget(AdbDiscovery.LOOPBACK, port, tls)
        }
    }
}

/** Finds the local adbd without any typing: system properties, a probe of 5555, then mDNS. */
object AdbDiscovery {
    const val LOOPBACK = "127.0.0.1"
    private const val DEFAULT_TCP_PORT = 5555
    private const val PAIR_TYPE = "_adb-tls-pairing._tcp"
    private const val CONNECT_TYPE = "_adb-tls-connect._tcp"

    private fun prop(name: String): String = try {
        val p = ProcessBuilder("getprop", name).redirectErrorStream(true).start()
        try {
            p.inputStream.bufferedReader().use { it.readText() }.trim()
        } finally {
            p.destroy()
        }
    } catch (_: Exception) {
        ""
    }

    private fun portProp(name: String): Int = prop(name).toIntOrNull()?.takeIf { it in 1..65535 } ?: 0

    private fun isOpen(port: Int): Boolean = try {
        Socket().use {
            it.connect(InetSocketAddress(LOOPBACK, port), 300)
            true
        }
    } catch (_: Exception) {
        false
    }

    /** Targets found without mDNS, best first (blocking, a few hundred ms at most). */
    fun quickTargets(prefs: Prefs): List<AdbTarget> {
        val out = LinkedHashSet<AdbTarget>()
        AdbTarget.parse(prefs.lastEndpoint)?.let { out += it }
        for (name in listOf("service.adb.tcp.port", "persist.adb.tcp.port")) {
            portProp(name).takeIf { it > 0 }?.let { out += AdbTarget(LOOPBACK, it, false) }
        }
        if (isOpen(DEFAULT_TCP_PORT)) out += AdbTarget(LOOPBACK, DEFAULT_TCP_PORT, false)
        portProp("service.adb.tls.port").takeIf { it > 0 }?.let { out += AdbTarget(LOOPBACK, it, true) }
        return out.toList()
    }

    /** One-shot mDNS lookup of this device's wireless-debugging connect port. */
    suspend fun connectPort(context: Context, windowMs: Long = 3_000): Int? {
        val found = CompletableDeferred<Int>()
        val svc = LocalService(context, CONNECT_TYPE) { if (it > 0) found.complete(it) }
        svc.start()
        return try {
            withTimeoutOrNull(windowMs) { found.await() }
        } finally {
            svc.close()
        }
    }

    /** Keeps looking for the pairing port (it only exists while the pairing dialog is open); 0 = gone. */
    fun watchPairing(context: Context, onPort: (Int) -> Unit): Closeable =
        LocalService(context, PAIR_TYPE, onPort).also { it.start() }

    private fun localAddresses(context: Context): Set<String> {
        val out = HashSet<String>()
        try {
            val ifaces = NetworkInterface.getNetworkInterfaces()
            if (ifaces != null) {
                for (ni in Collections.list(ifaces)) {
                    for (a in Collections.list(ni.inetAddresses)) out += a.hostAddress.orEmpty().substringBefore('%')
                }
            }
        } catch (_: Exception) {
        }
        try {
            val cm = context.getSystemService(ConnectivityManager::class.java)
            cm?.getLinkProperties(cm.activeNetwork)?.linkAddresses?.forEach {
                out += it.address.hostAddress.orEmpty().substringBefore('%')
            }
        } catch (_: Exception) {
        }
        return out
    }

    /** mDNS discovery of [type], keeping only services that resolve to this very device. */
    @Suppress("DEPRECATION")
    private class LocalService(
        context: Context,
        private val type: String,
        private val onPort: (Int) -> Unit
    ) : Closeable {
        private val nsd = context.getSystemService(NsdManager::class.java)
        private val local = localAddresses(context)
        private val lock = Any()
        private val queue = ArrayDeque<NsdServiceInfo>()
        private val ports = HashMap<String, Int>()
        private var resolving = false
        private var closed = false

        private val discovery = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String) = Unit
            override fun onDiscoveryStopped(serviceType: String) = Unit
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit

            override fun onServiceFound(info: NsdServiceInfo) {
                if (info.serviceType.orEmpty().trimEnd('.') != type) return
                synchronized(lock) {
                    if (closed) return
                    queue.add(info)
                }
                resolveNext()
            }

            override fun onServiceLost(info: NsdServiceInfo) {
                val port = synchronized(lock) {
                    ports.remove(info.serviceName)
                    ports.values.firstOrNull() ?: 0
                }
                onPort(port)
            }
        }

        fun start() {
            try {
                nsd?.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, discovery)
            } catch (_: Exception) {
            }
        }

        override fun close() {
            synchronized(lock) {
                closed = true
                queue.clear()
            }
            try {
                nsd?.stopServiceDiscovery(discovery)
            } catch (_: Exception) {
            }
        }

        /** NsdManager resolves one service at a time. */
        private fun resolveNext() {
            val info = synchronized(lock) {
                if (closed || resolving) return
                val next = queue.poll() ?: return
                resolving = true
                next
            }
            val done = {
                synchronized(lock) { resolving = false }
                resolveNext()
            }
            try {
                nsd?.resolveService(info, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(service: NsdServiceInfo, errorCode: Int) = done()

                    override fun onServiceResolved(resolved: NsdServiceInfo) {
                        val addr = resolved.host
                        val host = addr?.hostAddress.orEmpty().substringBefore('%')
                        if (addr != null && resolved.port > 0 && (addr.isLoopbackAddress || host in local)) {
                            synchronized(lock) { ports[resolved.serviceName] = resolved.port }
                            onPort(resolved.port)
                        }
                        done()
                    }
                })
            } catch (_: Exception) {
                done()
            }
        }
    }
}
