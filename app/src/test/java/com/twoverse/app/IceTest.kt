package com.twoverse.app

import com.twoverse.app.domain.Candidates
import com.twoverse.app.domain.Ice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IceTest {
    @Test
    fun countsRoutesFromAnOffer() {
        val sdp = "v=0\r\n" +
            "a=candidate:1 1 udp 2122260223 192.168.1.4 50000 typ host generation 0\r\n" +
            "a=candidate:2 1 udp 1686052607 203.0.113.9 50000 typ srflx raddr 0.0.0.0\r\n" +
            "a=candidate:3 1 udp 41885439 198.51.100.7 60000 typ relay raddr 0.0.0.0\r\n" +
            "a=ice-options:trickle typ relay\r\n"
        assertEquals(Candidates(direct = 1, stun = 1, relay = 1), Ice.count(sdp))
    }

    @Test
    fun readsSeveralRelayAddressesAndIgnoresOtherText() {
        assertEquals(
            listOf("turn:a.example:80", "turns:a.example:443?transport=tcp"),
            Ice.relayUrls(" turn:a.example:80,\nturns:a.example:443?transport=tcp ; stun:x https://y turn:a.example:80"),
        )
        assertEquals(emptyList<String>(), Ice.relayUrls(""))
    }

    @Test
    fun explainsWhatTheNetworkAllows() {
        assertTrue(Ice.verdict(Candidates(1, 1, 1), true).startsWith("✅"))
        assertTrue(Ice.verdict(Candidates(1, 1, 0), true).contains("did not answer"))
        assertTrue(Ice.verdict(Candidates(1, 1, 0), false).startsWith("⚠️"))
        assertTrue(Ice.verdict(Candidates(1, 0, 0), false).contains("blocks"))
        assertTrue(Ice.failure(Candidates(1, 1, 0), Candidates(1, 1, 0)).contains("relay is needed"))
    }
}
