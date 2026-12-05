package com.twoverse.app

import com.twoverse.app.data.RedeemResult
import com.twoverse.app.data.Snapshot
import com.twoverse.app.domain.Rules
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RulesTest {
    @Test
    fun parsesTypedAndScannedInvites() {
        assertEquals("ABCDE23456", Rules.parseInvite(" abcde-23456 "))
        assertEquals("ABCDE23456", Rules.parseInvite(Rules.inviteLink("ABCDE23456")))
        assertEquals("ABCDE-23456", Rules.formatInvite("ABCDE23456"))
    }

    @Test
    fun rejectsBadInvites() {
        listOf("", "ABC", "ABCDE2345O", "ABCDE234567", "https://example.com/ABCDE23456")
            .forEach { assertNull(it, Rules.parseInvite(it)) }
    }

    @Test
    fun validatesAccountFields() {
        assertNull(Rules.emailError("a@b.co"))
        assertNotNull(Rules.emailError("a@b"))
        assertNotNull(Rules.passwordError("1234567"))
        assertNull(Rules.passwordError("12345678"))
        assertNotNull(Rules.displayNameError("   "))
        assertNotNull(Rules.spaceNameError("x".repeat(61)))
    }

    @Test
    fun decodesServerSnapshot() {
        val snapshot = Json.decodeFromString<Snapshot>(
            """{"user_id":"b","couple":{"id":"c","name":"W"},
                "members":[{"user_id":"a","display_name":"A","slot":1},{"user_id":"b","display_name":"B","slot":2}],
                "activity":[{"id":1,"key":"c:1","restored":false,"actor_id":null,"actor_name":null,"summary":"s","created_at":"2026-12-05T10:00:00+00:00"}]}""",
        )
        assertTrue(snapshot.isPaired)
        assertEquals("A", snapshot.partner?.displayName)
        assertEquals(RedeemResult.OWN_CODE, RedeemResult.fromWire("own_code"))
        assertEquals(RedeemResult.INVALID, RedeemResult.fromWire("something_new"))
    }
}
