package app.dpadmouse.shell

import android.content.Context
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.system.exitProcess

/** Runs inside the Shizuku user service process (shell uid). Started by [ShizukuBackend]. */
class ShellService() : IShellService.Stub() {
    @Suppress("unused")
    constructor(context: Context) : this()

    private val procs = ConcurrentHashMap<Int, Process>()
    private val ids = AtomicInteger(1)

    override fun destroy() {
        procs.values.forEach { it.destroyForcibly() }
        exitProcess(0)
    }

    override fun exec(command: String, timeoutMs: Long): String {
        val p = ProcessBuilder("sh", "-c", command).redirectErrorStream(true).start()
        val out = StringBuffer()
        val reader = Thread { runCatching { out.append(p.inputStream.bufferedReader().readText()) } }.apply { start() }
        if (!p.waitFor(timeoutMs, TimeUnit.MILLISECONDS)) {
            p.destroyForcibly()
            throw IOException("Command timed out: $command")
        }
        reader.join(1_000)
        return out.toString().trimEnd()
    }

    override fun spawn(command: String, callback: IShellCallback): Int {
        val p = ProcessBuilder("sh", "-c", command).redirectErrorStream(true).start()
        val id = ids.getAndIncrement()
        procs[id] = p
        Thread {
            try {
                val buf = ByteArray(4096)
                val input = p.inputStream
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    callback.onOutput(String(buf, 0, n, Charsets.UTF_8))
                }
            } catch (_: IOException) {
            } finally {
                val code = runCatching { p.waitFor() }.getOrDefault(-1)
                procs.remove(id)
                runCatching { callback.onExit(code) }
            }
        }.start()
        return id
    }

    override fun write(id: Int, data: ByteArray) {
        val p = procs[id] ?: throw IOException("process $id is not running")
        p.outputStream.write(data)
        p.outputStream.flush()
    }

    override fun kill(id: Int) {
        procs.remove(id)?.destroyForcibly()
    }

    override fun push(path: String, data: ByteArray) {
        val f = File(path)
        f.writeBytes(data)
        f.setExecutable(true, false)
    }
}
