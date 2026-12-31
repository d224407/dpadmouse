package app.dpadmouse

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.util.Base64
import android.widget.Toast
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** DEBUG BUILD ONLY: checks the EVIOCGRAB mode from the kernel's input events. */
object GrabTest {
    @Volatile private var running = false
    private val main = Handler(Looper.getMainLooper())

    fun start(context: Context) {
        if (running) return
        if (!MouseHub.prefs.grabOnly || MouseHub.state != MouseHub.State.CONNECTED) {
            show(context, context.getString(R.string.grab_test_needs))
            return
        }
        running = true
        Thread({
            val wasOn = MouseHub.mouseModeOn
            try {
                runSteps(context)
            } catch (e: Exception) {
                DLog.e("Grab test: ${e.message}")
                show(context, "Grab test: ${e.message}")
            } finally {
                setMouse(wasOn)
                running = false
            }
        }, "dpad-grab-test").start()
    }

    private fun runSteps(context: Context) {
        var failed = 0
        GrabCheck.Step.entries.forEach { step ->
            setMouse(step.mouseOn)
            val names = GrabCheck.deviceNames(MouseHub.execSync("getevent -p | grep -E 'add device|name:'"))
            show(context, context.getString(prompt(step))) // last, so the capture starts right away
            val size = if (Process.is64Bit()) 24 else 16
            val events = decode(MouseHub.execSync(CAPTURE), names, size)
            val ok = GrabCheck.passes(step, events)
            if (!ok) failed++
            DLog.i("Grab test ${step.name}: ${if (ok) "PASS" else "FAIL"}")
            if (!ok) events.filter { it.type != 0 && it.type != 4 }.take(12).forEach { DLog.i("  $it") }
        }
        show(context, context.getString(R.string.grab_test_done, failed))
    }

    private fun prompt(step: GrabCheck.Step) = when (step) {
        GrabCheck.Step.UP -> R.string.grab_test_up
        GrabCheck.Step.OK -> R.string.grab_test_ok
        GrabCheck.Step.BACK -> R.string.grab_test_back
        GrabCheck.Step.UP_WHILE_OFF -> R.string.grab_test_up_off
    }

    private fun decode(output: String, names: Map<String, String>, size: Int): List<GrabCheck.Event> =
        output.split('@').filter { it.isNotBlank() }.flatMap { block ->
            val node = block.substringBefore('\n').trim()
            val bytes = Base64.decode(block.substringAfter('\n'), Base64.DEFAULT)
            val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            // struct input_event: a timeval, then type, code and value.
            (0 until bytes.size / size).map { i ->
                val at = i * size + size - 8
                GrabCheck.Event(
                    names[node].orEmpty(), buffer.getShort(at).toInt(), buffer.getShort(at + 2).toInt(),
                    buffer.getInt(at + 4)
                )
            }
        }

    private fun setMouse(on: Boolean) {
        main.post { MouseHub.setMouseMode(on) }
        Thread.sleep(SETTLE_MS)
    }

    private fun show(context: Context, text: String) {
        main.post { Toast.makeText(context, text, Toast.LENGTH_LONG).show() }
    }

    // cat writes unbuffered, unlike getevent, so nothing is lost when timeout stops it.
    private const val CAPTURE = "d=/data/local/tmp/dpadtest; rm -rf $" + "d; mkdir -p $" + "d; " +
        "for f in /dev/input/event*; do timeout 6 cat $" + "f > $" + "d/$" + "{f##*/} & done; wait; " +
        "for f in $" + "d/*; do [ -s $" + "f ] && echo @$" + "{f##*/} && base64 $" + "f; done; rm -rf $" + "d"
    private const val SETTLE_MS = 1_500L
}
