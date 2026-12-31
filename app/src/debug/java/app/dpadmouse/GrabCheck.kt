package app.dpadmouse

/** DEBUG BUILD ONLY: pass/fail rules of [GrabTest], free of Android types so they can be unit tested. */
object GrabCheck {
    data class Event(val device: String, val type: Int, val code: Int, val value: Int)

    enum class Step(val mouseOn: Boolean) { UP(true), OK(true), BACK(true), UP_WHILE_OFF(false) }

    private const val EV_KEY = 1
    private const val EV_REL = 2
    private const val REL_Y = 1
    private const val KEY_ENTER = 28
    private const val KEY_UP = 103
    private const val KEY_BACK = 158
    private const val KEY_SELECT = 353
    private const val BTN_LEFT = 272

    fun passes(step: Step, events: List<Event>): Boolean {
        val mouse = events.filter { it.device.startsWith("DpadMouse Virtual") }
        val clone = events.filter { it.device.startsWith("dpadmouse-") }
        fun List<Event>.key(vararg codes: Int) = any { it.type == EV_KEY && it.code in codes }
        fun List<Event>.movedY() = any { it.type == EV_REL && it.code == REL_Y }
        return when (step) {
            Step.UP -> mouse.movedY() && !events.key(KEY_UP)
            Step.OK -> mouse.key(BTN_LEFT) && !events.key(KEY_ENTER, KEY_SELECT)
            Step.BACK -> clone.key(KEY_BACK)
            Step.UP_WHILE_OFF -> clone.key(KEY_UP) && !mouse.movedY()
        }
    }

    /** Parses `getevent -p` lines into event node -> device name. */
    fun deviceNames(listing: String): Map<String, String> {
        val names = HashMap<String, String>()
        var node = ""
        listing.lines().forEach { line ->
            if (line.startsWith("add device")) node = line.substringAfterLast('/').trim()
            else if ("name:" in line) names[node] = line.substringAfter('"').substringBeforeLast('"')
        }
        return names
    }
}
