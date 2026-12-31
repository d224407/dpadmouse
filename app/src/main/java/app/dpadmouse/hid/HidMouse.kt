package app.dpadmouse.hid

import android.view.KeyEvent

/**
 * Virtual HID mouse on /dev/uhid, driven by the native helper (native/uhid.c, which owns the descriptor).
 * One text line per 5-byte input report: [buttons, dx, dy, wheel, pan] (pan = horizontal scroll).
 */
object HidMouse {
    const val BTN_LEFT = 1
    const val BTN_RIGHT = 2
    const val BTN_MIDDLE = 4

    /** dx, dy, wheel, pan in -127..127. wheel: +1 = scroll up. pan: +1 = scroll right. */
    fun reportLine(buttons: Int, dx: Int, dy: Int, wheel: Int, pan: Int = 0): String =
        "M ${buttons and 7} ${dx.coerceIn(-127, 127)} ${dy.coerceIn(-127, 127)} ${wheel.coerceIn(-127, 127)} ${pan.coerceIn(-127, 127)}"

    fun consumerLine(usage: Int) = "C $usage"

    /** HID consumer usage for an Android key code, null if it has to go through the shell. */
    fun consumerUsage(keyCode: Int): Int? = when (keyCode) {
        KeyEvent.KEYCODE_HOME -> 0x223
        KeyEvent.KEYCODE_BACK -> 0x224
        KeyEvent.KEYCODE_VOLUME_UP -> 0xE9
        KeyEvent.KEYCODE_VOLUME_DOWN -> 0xEA
        else -> null
    }
}
