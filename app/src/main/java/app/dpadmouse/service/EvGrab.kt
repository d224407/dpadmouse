package app.dpadmouse.service

import android.content.Context
import android.hardware.input.InputManager
import android.os.Handler
import android.os.Looper
import app.dpadmouse.DLog
import app.dpadmouse.MouseHub
import app.dpadmouse.shell.HelperInstaller
import app.dpadmouse.shell.ShellBackend
import java.io.IOException
import java.util.concurrent.Executor
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * Blocks keys with EVIOCGRAB through the native helper (native/evgrab.c) running as shell.
 * The helper keeps the grab for the whole session and re-injects every key it does not consume,
 * so only the mouse keys are blocked and the accessibility service is not needed.
 */
class EvGrab(
    private val context: Context,
    private val shell: ShellBackend,
    private val io: Executor,
    private val onLost: () -> Unit
) {
    class NoRemote : IOException("no remote selected")

    private val main = Handler(Looper.getMainLooper())
    private val replies = LinkedBlockingQueue<String>()
    private val extra = StringBuffer()
    @Volatile private var scanToKey: Map<Int, Int> = emptyMap()
    private var sentKeys: List<Int>? = null
    private var sentProtect: List<Int>? = null
    private var sentDevices: List<String>? = null

    /** Own thread: a long command on [io] must not starve the helper's watchdog. */
    private val pulse = ThreadPoolExecutor(0, 1, 10L, TimeUnit.SECONDS, LinkedBlockingQueue<Runnable>())

    @Synchronized
    private fun ping() = shell.writeEvGrab("P")

    /** Keeps the helper's fail-open watchdog fed; a dead helper is noticed here. */
    private val beat = object : Runnable {
        override fun run() {
            pulse.execute {
                runCatching { ping() }.onFailure {
                    main.post { onLost() }
                }
            }
            main.postDelayed(this, HEARTBEAT_MS)
        }
    }

    /** A Bluetooth remote leaves /dev/input while asleep: pick it up again when it reconnects. */
    private val deviceListener = object : InputManager.InputDeviceListener {
        override fun onInputDeviceAdded(deviceId: Int) = refresh()
        override fun onInputDeviceRemoved(deviceId: Int) = Unit
        override fun onInputDeviceChanged(deviceId: Int) = Unit
    }

    private val inputManager get() = context.getSystemService(InputManager::class.java)

    /** Blocking; call from the io thread. */
    fun start() {
        // Only the remote the user mapped keys on is ever grabbed.
        val devices = grabList()
        if (devices.isEmpty()) throw NoRemote()
        DLog.i("evgrab devices: ${devices.joinToString()}")
        val remote = HelperInstaller.install(context, shell, "evgrab")
        shell.startEvGrab("exec $remote") { onLine(it) }
        expect("READY")
        pushConfig()
        shell.writeEvGrab("G 1")
        expect("OK", 6)
        main.postDelayed(beat, HEARTBEAT_MS)
        inputManager?.registerInputDeviceListener(deviceListener, main)
        DLog.i("EVIOCGRAB active")
    }

    fun stop() {
        main.removeCallbacks(beat)
        inputManager?.unregisterInputDeviceListener(deviceListener)
        runCatching { shell.stopEvGrab() }
    }

    /** Re-sends the consumed key list after the mode or the key mapping changed. */
    fun refresh() {
        io.execute { runCatching { pushConfig() }.onFailure { DLog.w("evgrab refresh: ${it.message}") } }
    }

    private fun grabList() = MouseHub.prefs.let { RemoteDevices.resolve(it.grabDevices(), it.toggleKey) }

    @Synchronized
    private fun pushConfig() {
        val prefs = MouseHub.prefs
        val plan = ScanMap.build(prefs, MouseHub.mouseModeOn, MouseHub.learningKeys)
        scanToKey = plan.map
        val devices = grabList()
        if (devices != sentDevices) {
            shell.writeEvGrab("DC")
            devices.forEach { shell.writeEvGrab("D $it") }
            sentDevices = devices
        }
        if (plan.protect != sentProtect) {
            shell.writeEvGrab("W " + plan.protect.joinToString(" "))
            sentProtect = plan.protect
        }
        if (plan.consume != sentKeys) {
            shell.writeEvGrab("K " + plan.consume.joinToString(" "))
            sentKeys = plan.consume
        }
    }

    private fun onLine(line: String) {
        when {
            line.startsWith("E ") -> {
                if (!MouseHub.prefs.grabOnly) return // mode switched: the accessibility service owns the keys now
                val p = line.split(' ')
                val scan = p.getOrNull(1)?.toIntOrNull() ?: return
                val value = p.getOrNull(2)?.toIntOrNull() ?: return
                val key = scanToKey[scan] ?: return
                val down = value == 1
                // Same thread the accessibility service used; also keeps writes off the reader thread.
                main.post { KeyRouter.handle(MouseHub.prefs, key, down, down) }
            }
            line.startsWith("READY") || line == "OK" || line.startsWith("ERR") -> replies.offer(line)
            line == "REGRAB" -> DLog.i("evgrab: grab re-armed")
            else -> {
                DLog.w("evgrab: $line")
                if (extra.length < 400) extra.append(line).append(' ')
            }
        }
    }

    private fun expect(prefix: String, seconds: Long = 4) {
        val line = replies.poll(seconds, TimeUnit.SECONDS)
            ?: throw IOException("evgrab did not respond ${extra.toString().trim()}".trim())
        if (line.startsWith("ERR")) throw IOException(line.removePrefix("ERR").trim())
        if (!line.startsWith(prefix)) throw IOException("evgrab: unexpected '$line'")
    }

    private companion object {
        const val HEARTBEAT_MS = 3_000L
    }
}
