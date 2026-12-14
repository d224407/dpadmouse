package app.dpadmouse

import app.dpadmouse.hid.HidMouse
import org.junit.Assert.assertEquals
import org.junit.Test

class HidMouseTest {
    @Test
    fun reportLineCarriesAllFields() {
        assertEquals("M 1 -1 2 0 0", HidMouse.reportLine(1, -1, 2, 0))
        assertEquals("M 0 0 0 1 -1", HidMouse.reportLine(0, 0, 0, 1, -1))
    }

    @Test
    fun valuesAreClamped() {
        assertEquals("M 7 127 -127 0 0", HidMouse.reportLine(15, 300, -300, 0))
    }
}
