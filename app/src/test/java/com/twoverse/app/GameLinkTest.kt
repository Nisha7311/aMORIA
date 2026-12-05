package com.twoverse.app

import com.twoverse.app.domain.GameLink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GameLinkTest {
    @Test fun bothPartnersGetTheSameRoom() {
        val couple = "7f0c2c1e-0000-4000-8000-000000000001"
        val code = GameLink.room(couple)
        assertEquals(code, GameLink.room(couple))
        assertEquals(GameLink.LENGTH, code.length)
        assertTrue(code.all { it in GameLink.ALPHABET })
        assertNotEquals(code, GameLink.room("7f0c2c1e-0000-4000-8000-000000000002"))
    }

    @Test fun onlyTheGameProcessIsTreatedAsTheGame() {
        assertTrue(GameLink.isGameProcess("com.twoverse.app:game"))
        assertFalse(GameLink.isGameProcess("com.twoverse.app"))
        assertFalse(GameLink.isGameProcess(null))
    }
}
