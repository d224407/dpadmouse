package app.dpadmouse.profileonly

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.KeyEvent
import android.widget.TextView
import app.dpadmouse.MouseHub
import app.dpadmouse.service.CursorEngine
import app.dpadmouse.service.EvGrab
import app.dpadmouse.service.MouseAccessibilityService
import app.dpadmouse.service.ScanMap
import app.dpadmouse.shell.ShellBackend
import app.dpadmouse.shell.ShellPhase
import java.util.concurrent.Executor

private const val CLOSED_PORT = 1

/**
 * Runs inside the measured process. No adb pairing, accessibility permission, physical key grab,
 * kernel input device or network socket. The only replacement in the output path is ShellBackend.
 */
class ReplayActivity : Activity() {
    private val main = Handler(Looper.getMainLooper())
    private lateinit var status: TextView
    private lateinit var token: String
    private var replay: Replay? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        check(packageName == "app.dpadmouse.profile")
        token = requireNotNull(intent.getStringExtra("token"))
        status = TextView(this).apply { text = "Profiling" }
        setContentView(status)
        guarded {
            when (intent.getStringExtra("mode")) {
                "prepare" -> {
                    // Commit before the test force-stops this process, outside the startup profile.
                    MouseHub.prefs.setupDone = true
                    // MainActivity connects on start. A closed port keeps a real adbd, and its
                    // "Allow USB debugging" dialog, out of the UI scenarios.
                    MouseHub.prefs.adbAuto = false
                    MouseHub.prefs.port = CLOSED_PORT
                    check(getSharedPreferences("dpadmouse", MODE_PRIVATE).edit().commit())
                    finishRun(null)
                }
                "mouse" -> {
                    val run = Replay(this)
                    replay = run
                    run.install()
                    val steps = run.sequence().iterator()
                    fun advance() {
                        guarded {
                            if (steps.hasNext()) {
                                val delay = steps.next().invoke()
                                main.postDelayed({ advance() }, delay)
                            } else {
                                run.verify()
                                finishRun(null)
                            }
                        }
                    }
                    advance()
                }
                else -> error("Unknown profile operation")
            }
        }
    }

    private inline fun guarded(block: () -> Unit) {
        try { block() } catch (e: Exception) { finishRun(e) }
    }

    private fun finishRun(error: Exception?) {
        main.removeCallbacksAndMessages(null)
        replay?.close()
        replay = null
        if (error != null) Log.e("DpadProfile", "Replay failed", error)
        val result = if (error == null) "OK" else "FAIL ${error.javaClass.simpleName} ${error.message.orEmpty().take(100)}"
        status.text = "BP-$token-$result"
    }

    override fun onDestroy() {
        main.removeCallbacksAndMessages(null)
        replay?.close()
        super.onDestroy()
    }
}

// All access to non-public members is confined to this unminified, disposable variant.
// Resolve before installing anything. A renamed field or callback fails the run, never silently skips it.
private class Replay(activity: Activity) {
    private val prefs = MouseHub.prefs
    private val engineField = MouseHub::class.java.getDeclaredField("engine").apply { isAccessible = true }
    private val enabledField = MouseHub::class.java.getDeclaredField("mouseModeOn").apply { isAccessible = true }
    private val service = MouseAccessibilityService()
    private val onKey = service.javaClass.getDeclaredMethod("onKeyEvent", KeyEvent::class.java)
        .apply { isAccessible = true }
    private val sink = Reports()
    private val grab = EvGrab(activity, sink, Executor { it.run() }) { error("Unexpected grab disconnect") }
    private val onLine = grab.javaClass.getDeclaredMethod("onLine", String::class.java).apply { isAccessible = true }
    private var engine: CursorEngine? = null

    fun install() {
        check(!MouseHub.mouseModeOn && MouseHub.engine == null && MouseHub.state == MouseHub.State.DISCONNECTED)
        prefs.resetKeys()
        prefs.grabOnly = false
        prefs.rightClickKey = KeyEvent.KEYCODE_R
        prefs.middleClickKey = KeyEvent.KEYCODE_M
        prefs.scrollLeftKey = KeyEvent.KEYCODE_L
        prefs.scrollRightKey = KeyEvent.KEYCODE_H
        prefs.dragLockKey = KeyEvent.KEYCODE_D
        prefs.precisionKey = KeyEvent.KEYCODE_P
        val plan = ScanMap.build(prefs, mouseOn = true, learning = false)
        check(listOf(105, 106, 232).all { it in plan.consume })
        grab.javaClass.getDeclaredField("scanToKey").apply { isAccessible = true }.set(grab, plan.map)
        engine = CursorEngine(sink, prefs) { sink.failure = it }
        engineField.set(null, engine)
        enabledField.setBoolean(null, true)
    }

    private fun key(code: Int, down: Boolean) {
        val event = KeyEvent(if (down) KeyEvent.ACTION_DOWN else KeyEvent.ACTION_UP, code)
        check(onKey.invoke(service, event) == true) { "Unconsumed key $code" }
    }

    private fun tap(code: Int) {
        key(code, true)
        key(code, false)
    }

    // Delays run on the main looper. The real engine ticks independently on dpadmouse-hid.
    fun sequence(): List<() -> Long> = listOf(
        { key(KeyEvent.KEYCODE_DPAD_RIGHT, true); 260L },
        { key(KeyEvent.KEYCODE_DPAD_DOWN, true); 210L },
        {
            key(KeyEvent.KEYCODE_DPAD_RIGHT, false)
            key(KeyEvent.KEYCODE_DPAD_DOWN, false)
            repeat(8) { tap(prefs.clickKey); tap(prefs.rightClickKey); tap(prefs.middleClickKey) }
            tap(prefs.precisionKey)
            tap(prefs.dragLockKey)
            key(KeyEvent.KEYCODE_DPAD_LEFT, true)
            360L
        },
        {
            key(KeyEvent.KEYCODE_DPAD_LEFT, false)
            tap(prefs.dragLockKey)
            tap(prefs.precisionKey)
            key(prefs.scrollUpKey, true)
            key(prefs.scrollRightKey, true)
            500L
        },
        {
            key(prefs.scrollUpKey, false)
            key(prefs.scrollRightKey, false)
            key(prefs.scrollDownKey, true)
            key(prefs.scrollLeftKey, true)
            550L
        },
        { key(prefs.scrollDownKey, false); key(prefs.scrollLeftKey, false); 460L },
        {
            sink.verifyMotion()
            prefs.grabOnly = true
            sink.beginGrab()
            onLine.invoke(grab, "E 106 1")
            290L
        },
        {
            onLine.invoke(grab, "E 106 0")
            onLine.invoke(grab, "E 105 1")
            repeat(8) {
                onLine.invoke(grab, "E 232 1")
                onLine.invoke(grab, "E 232 0")
            }
            340L
        },
        { onLine.invoke(grab, "E 105 0"); 500L }
    )

    fun verify() = sink.verifyGrab()

    fun close() {
        val active = engine ?: return
        enabledField.setBoolean(null, false)
        engineField.set(null, null)
        active.releaseAll()
        active.shutdown()
        engine = null
        prefs.grabOnly = false
        prefs.resetKeys()
    }
}

private class Reports : ShellBackend {
    override val label = "profile-memory"
    override var onDisconnected: (() -> Unit)? = null
    override var onPhase: ((ShellPhase) -> Unit)? = null
    @Volatile var failure: Throwable? = null
    private var buttons = 0
    private var last = 0
    private var diagonal = false
    private var drag = false
    private var wheel = 0
    private var pan = 0
    private var horizontal = 0

    private fun signBit(value: Int) = when {
        value > 0 -> 1
        value < 0 -> 2
        else -> 0
    }

    @Synchronized override fun writeHid(data: String) {
        val columns = data.split(' ')
        check(columns.size == 6 && columns[0] == "M") { "Bad report $data" }
        last = columns[1].toInt()
        buttons = buttons or last
        val dx = columns[2].toInt()
        val dy = columns[3].toInt()
        horizontal = horizontal or signBit(dx)
        diagonal = diagonal || (dx != 0 && dy != 0)
        drag = drag || (last and 1 != 0 && dx != 0)
        wheel = wheel or signBit(columns[4].toInt())
        pan = pan or signBit(columns[5].toInt())
    }

    @Synchronized fun verifyMotion() {
        check(failure == null && diagonal && drag && buttons == 7 && last == 0 && wheel == 3 && pan == 3) {
            "HID diag=$diagonal drag=$drag buttons=$buttons last=$last wheel=$wheel pan=$pan err=$failure"
        }
    }

    @Synchronized fun beginGrab() {
        horizontal = 0
        buttons = 0
    }

    @Synchronized fun verifyGrab() {
        check(failure == null && horizontal == 3 && buttons == 1 && last == 0) {
            "EvGrab motion=$horizontal buttons=$buttons last=$last err=$failure"
        }
    }

    override fun connect(): Unit = error("No shell during replay")
    override fun exec(command: String, timeoutMs: Long): String = error("No shell during replay")
    override fun startHid(command: String): Unit = error("No kernel HID during replay")
    override fun push(path: String, bytes: ByteArray): Unit = error("No device uploads")
    override fun startEvGrab(command: String, onLine: (String) -> Unit): Unit = error("No device grabs")
    override fun writeEvGrab(line: String): Unit = error("No device grabs")
    override fun stopEvGrab() = Unit
    override fun stopHid() = Unit
    override fun close() = Unit
}
