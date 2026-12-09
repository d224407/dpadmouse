package app.dpadmouse.shell

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import java.net.InetAddress
import java.net.NetworkInterface
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Finds this device's own wireless debugging services through mDNS (the port changes on every start).
 * Services of other devices on the network are ignored. Resolves go through [NsdResolver].
 */
class AdbDiscovery(context: Context, private val type: String, private val onPort: (Int?) -> Unit) {
    private val nsd = context.applicationContext.getSystemService(Context.NSD_SERVICE) as NsdManager
    private var listener: NsdManager.DiscoveryListener? = null

    fun start() {
        if (listener != null) return
        val l = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String) = Unit
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
            override fun onDiscoveryStopped(serviceType: String) = Unit
            override fun onServiceFound(info: NsdServiceInfo) {
                NsdResolver.resolve(nsd, info, onResolved = { r ->
                    if (isLocal(addresses(r))) onPort(r.port)
                }, onFailed = {})
            }
            override fun onServiceLost(info: NsdServiceInfo) = onPort(null)
        }
        listener = l
        runCatching { nsd.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, l) }
    }

    fun stop() {
        listener?.let { runCatching { nsd.stopServiceDiscovery(it) } }
        listener = null
    }

    @Suppress("DEPRECATION")
    private fun addresses(info: NsdServiceInfo): List<InetAddress> =
        if (Build.VERSION.SDK_INT >= 34) info.hostAddresses else listOfNotNull(info.host)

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
