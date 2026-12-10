package app.dpadmouse.shell

import android.content.Context
import io.github.rhythmcache.adb.AdbClient
import io.github.rhythmcache.adb.AdbException
import io.github.rhythmcache.adb.AdbKeyProvider
import io.github.rhythmcache.adb.FileKeyProvider
import java.io.File
import kotlinx.coroutines.withTimeout

/** The ADB identity of this app (RSA key) and wireless-debugging pairing. */
object AdbLink {
    private const val IDENTITY = "dpadmouse@android"
    private const val PAIR_TIMEOUT_MS = 20_000L

    @Volatile private var cached: AdbKeyProvider? = null

    /** Same key file as earlier builds, so a device that already trusts this app keeps trusting it. */
    suspend fun keys(context: Context): AdbKeyProvider {
        cached?.let { return it }
        val file = File(File(context.applicationContext.filesDir, "adb"), "adbkey.pk8")
        var provider = FileKeyProvider(file, identityComment = IDENTITY)
        try {
            provider.getKeyPair()
        } catch (_: AdbException.Authentication) {
            // Unreadable key: start over with a new one.
            file.delete()
            provider = FileKeyProvider(file, identityComment = IDENTITY)
        }
        cached = provider
        return provider
    }

    /** Pairs with the device's "Pair device with pairing code" dialog; throws on failure. */
    suspend fun pair(context: Context, port: Int, code: String) {
        val keys = keys(context)
        val result = withTimeout(PAIR_TIMEOUT_MS) {
            AdbClient.pairTls(AdbDiscovery.LOOPBACK, port, code.trim(), keys, connectTimeoutMs = 8_000)
        }
        result.getOrElse { throw it }
    }
}
