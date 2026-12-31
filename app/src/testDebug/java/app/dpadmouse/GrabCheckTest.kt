package app.dpadmouse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GrabCheckTest {
    private val move = GrabCheck.Event("DpadMouse Virtual Mouse Mouse", 2, 1, -1)

    @Test
    fun upPassesOnlyWhenTheKeyDoesNotLeak() {
        assertTrue(GrabCheck.passes(GrabCheck.Step.UP, listOf(move)))
        val leak = GrabCheck.Event("dpadmouse-SmartRC", 1, 103, 1)
        assertFalse(GrabCheck.passes(GrabCheck.Step.UP, listOf(move, leak)))
    }

    @Test
    fun readsDeviceNames() {
        val listing = "add device 1: /dev/input/event3\n  name:     \"SmartRC Consumer Control\""
        assertEquals(mapOf("event3" to "SmartRC Consumer Control"), GrabCheck.deviceNames(listing))
    }
}
