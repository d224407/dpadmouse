package app.dpadmouse.hid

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
}
