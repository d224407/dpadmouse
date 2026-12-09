package app.dpadmouse

import app.dpadmouse.hid.HidMouse
import app.dpadmouse.shell.LineSplitter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HidMouseTest {
    @Test
    fun negativeDeltasBecomeUnsignedBytes() {
        assertEquals(
            "{\"id\":1,\"command\":\"report\",\"report\":[1,255,2,0,0]}",
            HidMouse.reportJson(1, -1, 2, 0)
        )
    }

    @Test
    fun reportCarriesWheelAndPan() {
        assertEquals(
            "{\"id\":1,\"command\":\"report\",\"report\":[0,0,0,1,255]}",
            HidMouse.reportJson(0, 0, 0, 1, -1)
        )
    }

    @Test
    fun registerCarriesDescriptor() {
        val j = HidMouse.registerJson()
        assertTrue(j.contains("\"command\":\"register\""))
        assertTrue(j.contains("\"bus\":\"usb\""))
        assertTrue(j.contains("\"descriptor\":[5,1,9,2,161,1"))
    }

    @Test
    fun lineSplitterJoinsChunks() {
        val got = mutableListOf<String>()
        val l = LineSplitter { got += it }
        l.feed("ab")
        l.feed("c\n\nde")
        l.feed("f\n")
        assertEquals(listOf("abc", "def"), got)
    }
}
