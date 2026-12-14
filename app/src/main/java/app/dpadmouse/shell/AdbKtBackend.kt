package app.dpadmouse.shell

import android.content.Context
import app.dpadmouse.DLog
import app.dpadmouse.Prefs
import app.dpadmouse.Strings
import io.github.rhythmcache.adb.AdbClient
import io.github.rhythmcache.adb.AdbException
import io.github.rhythmcache.adb.AdbInteractiveSession
import io.github.rhythmcache.adb.AdbKeyProvider
import java.io.ByteArrayInputStream
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

/** Shell access through the device's own adbd, using adb-kt (plain TCP or wireless-debugging TLS). */
class AdbKtBackend(private val context: Context, private val prefs: Prefs) : ShellBackend {

    private var labelText = "ADB"
    override val label: String get() = labelText
    override var onHidOutput: ((String) -> Unit)? = null
    override var onDisconnected: (() -> Unit)? = null
    override var onPhase: ((ShellPhase) -> Unit)? = null

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var client: AdbClient? = null
    @Volatile private var hid: AdbInteractiveSession? = null
    @Volatile private var hidAlive = false
    @Volatile private var hidStarted = false
    @Volatile private var hidReady = false
    private val hidTail = StringBuffer()
    @Volatile private var grab: AdbInteractiveSession? = null
    @Volatile private var grabAlive = false
    @Volatile private var closing = false

    override val isConnected: Boolean
        get() = client?.isClosed == false && (hid == null || hidAlive)

    override fun connect() {
        runBlocking { connectAsync() }
    }

    private suspend fun connectAsync() {
        val keys = AdbLink.keys(context)
        var pairing: NeedsPairing? = null
        var failure: Throwable? = null
        val tried = HashSet<AdbTarget>()

        suspend fun attempt(t: AdbTarget): Boolean {
            if (!tried.add(t)) return false
            onPhase?.invoke(ShellPhase.CONNECTING)
            try {
                client = open(t, keys)
                labelText = "ADB $t"
                prefs.lastEndpoint = t.key
                return true
            } catch (e: NeedsPairing) {
                pairing = pairing ?: e
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                DLog.w("ADB $t: ${e.message}")
                failure = e
            }
            return false
        }

        if (!prefs.adbAuto) {
            val host = prefs.host.ifBlank { AdbDiscovery.LOOPBACK }
            if (attempt(AdbTarget(host, prefs.port, prefs.adbTls))) return
        } else {
            onPhase?.invoke(ShellPhase.DETECTING)
            for (t in AdbDiscovery.quickTargets(prefs)) if (attempt(t)) return
            if (pairing == null) {
                onPhase?.invoke(ShellPhase.DETECTING)
                val port = AdbDiscovery.connectPort(context)
                if (port != null && attempt(AdbTarget(AdbDiscovery.LOOPBACK, port, true))) return
            }
        }
        throw pairing ?: failure ?: IOException(Strings.adbNotFound)
    }

    private suspend fun open(t: AdbTarget, keys: AdbKeyProvider): AdbClient {
        if (!t.tls) {
            // A first connection waits for "Allow USB debugging?" on the device.
            val hint = scope.launch {
                delay(ALLOW_HINT_MS)
                onPhase?.invoke(ShellPhase.ALLOW)
            }
            try {
                return AdbClient.connectTcp(t.host, t.port, keys, PLAIN_HANDSHAKE_MS)
            } finally {
                hint.cancel()
            }
        }
        try {
            return AdbClient.connectTls(t.host, t.port, keys, handshakeTimeoutMs = TLS_HANDSHAKE_MS)
        } catch (e: AdbException.NotPaired) {
            throw NeedsPairing(t.port)
        }
    }

    override fun exec(command: String, timeoutMs: Long): String {
        val c = requireClient()
        val r = try {
            runBlocking { withTimeout(timeoutMs) { c.shell(command) } }
        } catch (e: TimeoutCancellationException) {
            throw IOException("Command timed out: $command", e)
        } catch (e: IOException) {
            throw e
        } catch (e: Exception) {
            throw IOException(e.message ?: e.javaClass.simpleName, e)
        }
        return (r.stdoutText + r.stderrText).trimEnd()
    }

    override fun startHid(command: String) {
        val c = requireClient()
        hidTail.setLength(0)
        val session = try {
            runBlocking { AdbInteractiveSession(c.open("shell,v2,raw:$command")) }
        } catch (e: Exception) {
            throw IOException(e.message ?: e.javaClass.simpleName, e)
        }
        hid = session
        hidAlive = true
        hidStarted = false
        hidReady = false
        scope.launch {
            try {
                session.outputFlow.collect { bytes ->
                    String(bytes, Charsets.UTF_8).lineSequence().filter { it.isNotBlank() }.forEach { line ->
                        if (line == "READY") {
                            hidReady = true
                        } else {
                            DLog.w("uhid: $line")
                            if (hidTail.length < 400) hidTail.append(line).append(' ')
                            onHidOutput?.invoke(line)
                        }
                    }
                }
            } catch (_: Throwable) {
                // stream error: same outcome as a clean end
            } finally {
                hidAlive = false
                if (hidStarted && !closing) onDisconnected?.invoke()
            }
        }
        val deadline = System.currentTimeMillis() + HID_START_MS
        while (!hidReady && hidAlive && System.currentTimeMillis() < deadline) Thread.sleep(20)
        if (!hidReady) throw IOException("uhid helper failed: ${hidTail.toString().trim()}".trim())
        hidStarted = true
    }

    override fun writeHid(data: String) {
        val s = hid
        if (s == null || !hidAlive) throw IOException("uhid helper is not running")
        writeLine(s, data)
    }

    override fun stopHid() {
        hidStarted = false
        hidAlive = false
        hid?.let { runCatching { it.close() } }
        hid = null
    }

    override fun push(path: String, bytes: ByteArray) {
        val c = requireClient()
        try {
            runBlocking {
                withTimeout(PUSH_TIMEOUT_MS) { c.sync.push(ByteArrayInputStream(bytes), path, mode = FILE_MODE_EXEC) }
            }
        } catch (e: IOException) {
            throw e
        } catch (e: Exception) {
            throw IOException("Push failed: ${e.message ?: e.javaClass.simpleName}", e)
        }
    }

    override fun startEvGrab(command: String, onLine: (String) -> Unit) {
        val c = requireClient()
        val session = try {
            runBlocking { AdbInteractiveSession(c.open("shell,v2,raw:$command")) }
        } catch (e: Exception) {
            throw IOException(e.message ?: e.javaClass.simpleName, e)
        }
        grab = session
        grabAlive = true
        scope.launch {
            val pending = StringBuilder()
            try {
                session.outputFlow.collect { bytes ->
                    pending.append(String(bytes, Charsets.UTF_8))
                    var i = pending.indexOf("\n")
                    while (i >= 0) {
                        val line = pending.substring(0, i).trim()
                        pending.delete(0, i + 1)
                        if (line.isNotEmpty()) onLine(line)
                        i = pending.indexOf("\n")
                    }
                }
            } catch (_: Throwable) {
                // stream error: same outcome as a clean end
            } finally {
                grabAlive = false
            }
        }
    }

    override fun writeEvGrab(line: String) {
        val s = grab
        if (s == null || !grabAlive) throw IOException("evgrab is not running")
        writeLine(s, line)
    }

    override fun stopEvGrab() {
        grabAlive = false
        grab?.let { runCatching { it.close() } }
        grab = null
    }

    override fun close() {
        closing = true
        stopEvGrab()
        stopHid()
        runCatching { client?.close() }
        client = null
        scope.cancel()
    }

    private fun writeLine(s: AdbInteractiveSession, line: String) {
        try {
            runBlocking { withTimeout(WRITE_TIMEOUT_MS) { s.writeUtf8(line + "\n") } }
        } catch (e: IOException) {
            throw e
        } catch (e: Exception) {
            throw IOException(e.message ?: e.javaClass.simpleName, e)
        }
    }

    private fun requireClient(): AdbClient = client ?: throw IOException("ADB not connected")

    private companion object {
        const val ALLOW_HINT_MS = 1_500L
        const val PLAIN_HANDSHAKE_MS = 45_000L
        const val TLS_HANDSHAKE_MS = 15_000L
        const val HID_START_MS = 4_000L
        const val WRITE_TIMEOUT_MS = 5_000L
        const val PUSH_TIMEOUT_MS = 15_000L
        const val FILE_MODE_EXEC = 33261 // regular file, 0755
    }
}
