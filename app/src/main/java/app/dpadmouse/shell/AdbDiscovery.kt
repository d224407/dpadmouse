package app.dpadmouse.shell

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import java.net.InetAddress
import java.net.NetworkInterface
import java.util.concurrent.Executor
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Finds this device's own wireless debugging services through mDNS (the port changes on every start).
 * Services of other devices on the network are ignored.
 */
class AdbDiscovery(context: Context, private val type: String, private val onPort: (Int?) -> Unit) {
    private val nsd = context.applicationContext.getSystemService(NsdManager::class.java)
    private val direct = Executor { it.run() }
    private val callbacks = HashMap<String, NsdManager.ServiceInfoCallback>()
    private var listener: NsdManager.DiscoveryListener? = null

    fun start() {
        if (listener != null) return
        val l = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String) = Unit
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
            override fun onDiscoveryStopped(serviceType: String) = Unit
            override fun onServiceFound(info: NsdServiceInfo) = resolve(info)
            override fun onServiceLost(info: NsdServiceInfo) {
                synchronized(callbacks) { callbacks.remove(info.serviceName) }?.let {
                    if (Build.VERSION.SDK_INT >= 34) runCatching { nsd.unregisterServiceInfoCallback(it) }
                }
                onPort(null)
            }
        }
        listener = l
        nsd.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, l)
    }

    fun stop() {
        listener?.let { runCatching { nsd.stopServiceDiscovery(it) } }
        listener = null
        if (Build.VERSION.SDK_INT >= 34) {
            synchronized(callbacks) { callbacks.values.toList().also { callbacks.clear() } }
                .forEach { runCatching { nsd.unregisterServiceInfoCallback(it) } }
        }
    }

    private fun resolve(info: NsdServiceInfo) {
        if (Build.VERSION.SDK_INT >= 34) {
            val cb = object : NsdManager.ServiceInfoCallback {
                override fun onServiceInfoCallbackRegistrationFailed(errorCode: Int) = Unit
                override fun onServiceUpdated(updated: NsdServiceInfo) {
                    if (isLocal(updated.hostAddresses)) onPort(updated.port)
                }
                override fun onServiceLost() = Unit
                override fun onServiceInfoCallbackUnregistered() = Unit
            }
            synchronized(callbacks) { callbacks[info.serviceName] = cb }
            nsd.registerServiceInfoCallback(info, direct, cb)
        } else {
            @Suppress("DEPRECATION")
            nsd.resolveService(info, object : NsdManager.ResolveListener {
                override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit
                override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                    @Suppress("DEPRECATION")
                    val host = serviceInfo.host
                    if (host != null && isLocal(listOf(host))) onPort(serviceInfo.port)
                }
            })
        }
    }

    private fun isLocal(addresses: List<InetAddress>): Boolean {
        val mine = runCatching { NetworkInterface.getNetworkInterfaces().toList().flatMap { it.inetAddresses.toList() } }
            .getOrDefault(emptyList())
        return addresses.any { it.isLoopbackAddress || it in mine }
    }

    companion object {
        const val CONNECT = "_adb-tls-connect._tcp"
        const val PAIRING = "_adb-tls-pairing._tcp"

        /** Blocking: the first local service port of [type], or null after [timeoutMs]. */
        fun findPort(context: Context, type: String, timeoutMs: Long): Int? {
            val latch = CountDownLatch(1)
            val found = AtomicInteger(0)
            val d = AdbDiscovery(context, type) { p -> if (p != null) { found.set(p); latch.countDown() } }
            return try {
                d.start()
                latch.await(timeoutMs, TimeUnit.MILLISECONDS)
                found.get().takeIf { it > 0 }
            } finally {
                d.stop()
            }
        }
    }
}
