package app.dpadmouse.shell

import android.content.Context
import app.dpadmouse.Strings
import java.io.IOException
import kotlin.concurrent.thread

/** Shell access through the Shizuku service (permission only, no ADB setup). */
class ShizukuBackend(private val context: Context) : ShellBackend {

    override val label = "Shizuku"
    override var onHidOutput: ((String) -> Unit)? = null
    override var onDisconnected: (() -> Unit)? = null
    override var onPhase: ((ShellPhase) -> Unit)? = null

    @Volatile private var hid: Process? = null
    @Volatile private var hidAlive = false
    @Volatile private var hidStarted = false
    @Volatile private var hidReady = false
    private val hidTail = StringBuffer()
    @Volatile private var grab: Process? = null
    @Volatile private var grabAlive = false
    @Volatile private var closing = false

    override val isConnected: Boolean get() = hid == null || hidAlive

    override fun connect() {
        onPhase?.invoke(ShellPhase.CONNECTING)
        if (ShizukuLink.state(context) != ShizukuLink.State.READY) throw IOException(Strings.shizukuNotReady)
    }

    override fun exec(command: String, timeoutMs: Long): String {
        val p = ShizukuLink.newProcess(command)
        try {
            runCatching { p.outputStream.close() }
            return readAll(p, timeoutMs, command)
        } finally {
            runCatching { p.destroy() }
        }
    }

    override fun startHid(command: String) {
        val p = ShizukuLink.newProcess(command)
        hid = p
        hidAlive = true
        hidStarted = false
        hidReady = false
        hidTail.setLength(0)
        thread(name = "dpadmouse-shizuku-hid", isDaemon = true) {
            try {
                p.inputStream.bufferedReader().forEachLine { line ->
                    if (line == "READY") {
                        hidReady = true
                    } else if (line.isNotBlank()) {
                        if (hidTail.length < 400) hidTail.append(line).append(' ')
                        onHidOutput?.invoke(line)
                    }
                }
            } catch (_: Exception) {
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
        val p = hid
        if (p == null || !hidAlive) throw IOException("uhid helper is not running")
        writeLine(p, data)
    }

    override fun stopHid() {
        hidStarted = false
        hidAlive = false
        hid?.let { kill(it) }
        hid = null
    }

    override fun push(path: String, bytes: ByteArray) {
        val p = ShizukuLink.newProcess("cat > '$path'")
        try {
            p.outputStream.use { it.write(bytes) }
            val msg = readAll(p, PUSH_TIMEOUT_MS, "push").trim()
            if (msg.isNotEmpty()) throw IOException("Push failed: $msg")
        } finally {
            runCatching { p.destroy() }
        }
    }

    override fun startEvGrab(command: String, onLine: (String) -> Unit) {
        val p = ShizukuLink.newProcess(command)
        grab = p
        grabAlive = true
        thread(name = "dpadmouse-shizuku-grab", isDaemon = true) {
            try {
                p.inputStream.bufferedReader().forEachLine { l ->
                    val line = l.trim()
                    if (line.isNotEmpty()) onLine(line)
                }
            } catch (_: Exception) {
                // stream error: same outcome as a clean end
            } finally {
                grabAlive = false
            }
        }
    }

    override fun writeEvGrab(line: String) {
        val p = grab
        if (p == null || !grabAlive) throw IOException("evgrab is not running")
        writeLine(p, line)
    }

    override fun stopEvGrab() {
        grabAlive = false
        grab?.let { kill(it) }
        grab = null
    }

    override fun close() {
        closing = true
        stopEvGrab()
        stopHid()
    }

    private fun writeLine(p: Process, line: String) {
        try {
            val out = p.outputStream
            out.write((line + "\n").toByteArray())
            out.flush()
        } catch (e: IOException) {
            throw e
        } catch (e: RuntimeException) {
            throw IOException(e.message ?: e.javaClass.simpleName, e)
        }
    }

    private fun kill(p: Process) {
        runCatching { p.outputStream.close() }
        runCatching { p.destroy() }
    }

    /** Reads stdout until EOF or the timeout. */
    private fun readAll(p: Process, timeoutMs: Long, what: String): String {
        var out = ByteArray(0)
        val reader = thread(name = "dpadmouse-shizuku-exec", isDaemon = true) {
            out = try {
                p.inputStream.readBytes()
            } catch (_: Exception) {
                ByteArray(0)
            }
        }
        reader.join(timeoutMs)
        if (reader.isAlive) throw IOException("Command timed out: $what")
        return String(out, Charsets.UTF_8).trimEnd()
    }

    private companion object {
        const val PUSH_TIMEOUT_MS = 15_000L
        const val HID_START_MS = 4_000L
    }
}
