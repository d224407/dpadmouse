package app.dpadmouse

import app.dpadmouse.service.PairingInfo
import app.dpadmouse.service.parsePairing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PairingParserTest {

    @Test
    fun readsCodeAndPortFromDialog() {
        val texts = listOf("Pair with device", "Wi-Fi pairing code", "012345", "IP address & Port", "192.168.1.5:37123")
        assertEquals(PairingInfo("012345", 37123), parsePairing(texts))
    }

    @Test
    fun readsLabelledValues() {
        val texts = listOf("Wi-Fi pairing code: 482913", "IP address & Port: 10.0.0.2:41000")
        assertEquals(PairingInfo("482913", 41000), parsePairing(texts))
    }

    @Test
    fun ignoresScreenWithoutCode() {
        assertNull(parsePairing(listOf("Wireless debugging", "192.168.1.5:40001")))
    }

    @Test
    fun ignoresCodeWithoutAddress() {
        assertNull(parsePairing(listOf("Build number", "123456")))
    }

    @Test
    fun ignoresAmbiguousCodes() {
        assertNull(parsePairing(listOf("123456", "654321", "192.168.1.5:40001")))
    }
}
