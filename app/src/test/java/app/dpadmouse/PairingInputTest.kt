package app.dpadmouse

import app.dpadmouse.shell.PairingInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PairingInputTest {
    @Test fun codeKeepsSixDigits() {
        assertEquals("123456", PairingInput.cleanCode("12 34-56789"))
    }

    @Test fun portRange() {
        assertEquals(41234, PairingInput.portOrNull("41234"))
        assertNull(PairingInput.portOrNull("0"))
        assertNull(PairingInput.portOrNull("70000"))
        assertNull(PairingInput.portOrNull(""))
    }

    @Test fun readyNeedsBoth() {
        assertTrue(PairingInput.isReady("37000", "123456"))
        assertFalse(PairingInput.isReady("37000", "12345"))
        assertFalse(PairingInput.isReady("", "123456"))
    }
}
