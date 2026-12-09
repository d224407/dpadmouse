package app.dpadmouse.shell

import android.content.Context
import app.dpadmouse.DLog
import io.github.rhythmcache.adb.AdbClient
import io.github.rhythmcache.adb.AdbException
import io.github.rhythmcache.adb.AdbInteractiveSession
import io.github.rhythmcache.adb.FileKeyProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withTimeout
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException

/**
 * Runs commands through this device's own adbd with adb-kt. Like Dioxamine: first a plain-TCP adbd on
 * loopback (adb tcpip / network debugging), then Android 11+ wireless debugging found over mDNS.
 * Each endpoint is tried with TLS first, then plain TCP.
 */
class AdbBackend(private val context: Context) : ShellBackend {

    override var onHidOutput: ((String) -> Unit)? = null
    override var onDisconnected: (() -> Unit)? = null

    @Volatile private var endpoint = "127.0.0.1"
    override val label get() = "ADB $endpoint"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var client: AdbClient? = null
    private var hid: AdbInteractiveSession? = null
    private var grab: AdbInteractiveSession? = null
    @Volatile private var closing = false

    override val isConnected: Boolean
        get() = client?.isClosed == false && hid?.isClosed != true

    override fun connect() {
        client = call { open() }
    }

    private suspend fun open(): AdbClient {
        val keys = keyProvider(context)
        var failure: Throwable? = null

        blocking { LocalAdbDetector.detect() }?.let { target ->
            try {
                return dial(target.port, keys)
            } catch (e: Exception) {
                DLog.w("Local adbd on ${target.port} failed: ${e.message}")
                failure = e
            }
        }

        val tlsPort = blocking { AdbDiscovery.findPort(context, AdbDiscovery.CONNECT, DISCOVERY_MS) }
        if (tlsPort != null) {
            try {
                return dial(tlsPort, keys)
            } catch (e: Exception) {
                throw AdbSetupException("Wireless debugging found but not paired", needsPairing = true, cause = e)
            }
        }
        throw AdbSetupException(failure?.message ?: "ADB debugging is not enabled", cause = failure)
    }

    /** TLS first (wireless debugging), plain TCP as fallback. */
    private suspend fun dial(port: Int, keys: FileKeyProvider): AdbClient {
        val tlsError = try {
            return AdbClient.connectTls("127.0.0.1", port, keys, handshakeTimeoutMs = HANDSHAKE_MS)
                .also { endpoint = "127.0.0.1:$port (TLS)" }
        } catch (e: AdbException.NotPaired) {
            throw e
        } catch (e: Exception) {
            e
        }
        DLog.w("TLS on $port failed (${tlsError.message}); trying plain TCP")
        return AdbClient.connectTcp("127.0.0.1", port, keys, HANDSHAKE_MS)
            .also { endpoint = "127.0.0.1:$port" }
    }

    override fun exec(command: String, timeoutMs: Long): String {
        val c = requireClient()
        return call {
            try {
                withTimeout(timeoutMs) { c.shell(command) }.let { (it.stdoutText + it.stderrText).trimEnd() }
            } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                throw IOException("Command timed out: $command")
            }
        }
    }

    override fun startHid() {
        val s = call { AdbInteractiveSession(requireClient().open("shell,v2,raw:hid -")) }
        hid = s
        val tail = StringBuffer()
        watch(s, onEnd = { notifyLost() }) { line ->
            DLog.w("hid: $line")
            if (tail.length < 512) tail.append(line).append(' ')
            onHidOutput?.invoke(line)
        }
        Thread.sleep(300) // if `hid` fails (missing binary, bad JSON...) it exits almost immediately
        if (s.exitCode.isCompleted) throw IOException("`hid` exited immediately: ${tail.toString().trim()}")
    }

    override fun writeHid(data: String) {
        val s = hid ?: throw IOException("hid is not running")
        call { s.writeLine(data) }
    }

    override fun stopHid() {
        hid?.let { runCatching { it.close() } }
        hid = null
    }

    override fun push(path: String, bytes: ByteArray) {
        val c = requireClient()
        call { c.sync.push(ByteArrayInputStream(bytes), path, mode = EXECUTABLE_FILE) }
    }

    override fun startEvGrab(command: String, onLine: (String) -> Unit) {
        val s = call { AdbInteractiveSession(requireClient().open("shell,v2,raw:$command")) }
        grab = s
        watch(s, onEnd = {}) { onLine(it) }
    }

    override fun writeEvGrab(line: String) {
        val s = grab ?: throw IOException("evgrab is not running")
        call { s.writeLine(line) }
    }

    override fun stopEvGrab() {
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

    /** Collects the session's output line by line on a worker coroutine; [onEnd] runs when the stream ends on its own. */
    private fun watch(s: AdbInteractiveSession, onEnd: () -> Unit, onLine: (String) -> Unit) {
        val lines = LineSplitter(onLine)
        scope.launch {
            try {
                s.textFlow.collect { lines.feed(it) }
            } catch (_: Exception) {
            }
            if (!closing) onEnd()
        }
    }

    private fun notifyLost() {
        if (!closing) onDisconnected?.invoke()
    }

    private fun requireClient(): AdbClient = client ?: throw IOException("ADB not connected")

    /** Bridges adb-kt's suspend API to this blocking interface; library errors become plain IOExceptions. */
    private fun <T> call(block: suspend () -> T): T = try {
        runBlocking { block() }
    } catch (e: AdbSetupException) {
        throw e
    } catch (e: AdbException) {
        throw IOException(e.message ?: e.javaClass.simpleName, e)
    }

    private suspend fun <T> blocking(block: () -> T): T = runInterruptible(Dispatchers.IO, block = block)

    companion object {
        private const val HANDSHAKE_MS = 30_000L // waits for the user to tap "Allow USB debugging?"
        private const val DISCOVERY_MS = 4_000L
        private const val EXECUTABLE_FILE = 33261 // 0100755

        fun keyProvider(context: Context) = FileKeyProvider(File(context.filesDir, "adb/adbkey"))

        /** Pairs with wireless debugging using the 6-digit code shown on the device. Blocking. */
        fun pair(context: Context, host: String, port: Int, code: String): Result<Unit> = runBlocking {
            runCatching {
                AdbClient.pairTls(host, port, code.trim(), keyProvider(context)).getOrThrow()
                Unit
            }
        }
    }
}
