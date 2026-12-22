package dev.agentrelay.app

import dev.agentrelay.app.data.PairingLink
import dev.agentrelay.app.data.isUnprotected
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PairingTest {
    @Test fun parsesTheDashboardsQrPayload() {
        val link = PairingLink.parse("relay://pair?hub=https%3A%2F%2Frelay.tail1234.ts.net&code=abcDEF123_-x")
        assertEquals(PairingLink("https://relay.tail1234.ts.net", "abcDEF123_-x"), link)
    }

    @Test fun refusesOtherLinks() {
        assertNull(PairingLink.parse("https://example.com/pair?hub=x&code=12345678"))
        assertNull(PairingLink.parse("relay://pair?hub=ftp%3A%2F%2Fx&code=12345678"))
        assertNull(PairingLink.parse("relay://pair?hub=https%3A%2F%2Fx&code=short"))
        assertNull(PairingLink.parse("not a link"))
    }

    @Test fun tailnetAndHttpsCountAsProtected() {
        assertFalse(isUnprotected("https://relay.example.com"))
        assertFalse(isUnprotected("http://relay.tail1234.ts.net:8765"))
        assertFalse(isUnprotected("http://100.101.102.103:8765"))
        assertTrue(isUnprotected("http://192.168.1.20:8765"))
    }
}
