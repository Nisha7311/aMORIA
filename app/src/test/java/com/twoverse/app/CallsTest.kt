package com.twoverse.app

import com.twoverse.app.data.sync.Item
import com.twoverse.app.data.sync.Op
import com.twoverse.app.data.sync.waitingForUpdate
import com.twoverse.app.domain.Calls
import com.twoverse.app.domain.patchOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CallsTest {
    private fun call(from: Int, outcome: String, at: Long = 1) =
        Item("c$at", "call", patchOf("from" to from, "outcome" to outcome, "at" to at), createdAt = "x")

    @Test
    fun directionAndMissedDependOnWhoCalled() {
        assertTrue(Calls.isMissed(call(2, "missed"), 1))
        assertFalse(Calls.isMissed(call(1, "missed"), 1))
        assertFalse(Calls.isMissed(call(2, "declined"), 1))
        assertEquals("No answer", Calls.label(call(1, "missed"), 1))
        assertEquals("Missed", Calls.label(call(2, "busy"), 1))
        assertEquals("Incoming", Calls.label(call(2, "answered"), 1))
    }

    @Test
    fun answeredIsNeverOverwrittenAndHistoryIsNewestFirst() {
        assertFalse(Calls.mayRecord(call(1, "answered"), "missed"))
        assertTrue(Calls.mayRecord(call(1, "missed"), "answered"))
        assertTrue(Calls.mayRecord(null, "missed"))
        assertEquals(listOf("c9", "c2"), Calls.history(listOf(call(1, "missed", 2), call(1, "missed", 9))).map { it.id })
    }

    @Test
    fun durationsReadLikeAClock() {
        assertEquals("00:07", Calls.duration(7))
        assertEquals("12:05", Calls.duration(725))
        assertEquals("1:00:01", Calls.duration(3601))
    }

    @Test
    fun onlyMissingScriptRefusalsAreRetried() {
        assertTrue(Op("o", "i", "call", patchOf(), error = "violates check constraint \"items_kind_check\"").waitingForUpdate)
        assertFalse(Op("o", "i", "message", patchOf(), error = "not_owner").waitingForUpdate)
        assertFalse(Op("o", "i", "call", patchOf()).waitingForUpdate)
    }
}
