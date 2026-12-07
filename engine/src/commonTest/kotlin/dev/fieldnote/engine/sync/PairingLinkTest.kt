package dev.fieldnote.engine.sync

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PairingLinkTest {
    @Test
    fun roundTrips() {
        val link = PairingLink("http://192.168.1.20:8080", "abc123")
        assertEquals("http://192.168.1.20:8080/pair?token=abc123", link.toString())
        assertEquals(link, PairingLink.parse(link.toString()))
    }

    @Test
    fun toleratesTypedInput() {
        assertEquals(PairingLink("http://10.0.0.5:8081", "tok"), PairingLink.parse("  10.0.0.5:8081/pair?token=tok "))
        assertEquals(PairingLink("http://h:1", "t"), PairingLink.parse("http://h:1/pair?x=1&token=t&y=2"))
    }

    @Test
    fun rejectsOtherLinks() {
        assertNull(PairingLink.parse("http://192.168.1.20:8080/"))
        assertNull(PairingLink.parse("http://192.168.1.20:8080/pair?token="))
        assertNull(PairingLink.parse("hello world"))
    }
}
