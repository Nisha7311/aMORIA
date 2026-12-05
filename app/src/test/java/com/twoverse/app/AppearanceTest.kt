package com.twoverse.app

import com.twoverse.app.data.AppearanceController
import com.twoverse.app.data.AppearanceStore
import com.twoverse.app.data.PreferencesRemote
import com.twoverse.app.domain.AppearancePrefs
import com.twoverse.app.domain.BorderLook
import com.twoverse.app.domain.ButtonShape
import com.twoverse.app.domain.Colour
import com.twoverse.app.domain.FontChoice
import com.twoverse.app.domain.IconLook
import com.twoverse.app.domain.Mode
import com.twoverse.app.domain.Scene
import com.twoverse.app.domain.Style
import com.twoverse.app.domain.Styles
import com.twoverse.app.domain.TextSize
import com.twoverse.app.domain.Themes
import com.twoverse.app.domain.Tweaks
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

private class Phone : AppearanceStore {
    val saved = mutableMapOf<String, String>()
    override fun read(userId: String) = saved[userId]
    override fun write(userId: String, document: String) { saved[userId] = document }
    override var lastUser = ""
}

/** One account's server row; the app only ever reaches the signed-in account's. */
private class Account : PreferencesRemote {
    var document: String? = null
    var online = true
    override suspend fun loadPreferences(): String? { if (!online) throw IOException(); return document }
    override suspend fun savePreferences(document: String) { if (!online) throw IOException(); this.document = document }
}

class AppearanceTest {
    private val nishaChoice = AppearancePrefs(themeId = "rose_pink", headingFont = FontChoice.SCRIPT, bodyFont = FontChoice.SCRIPT)
    private val ranjithChoice = AppearancePrefs(themeId = "royal_blue", headingFont = FontChoice.BOLD, bodyFont = FontChoice.BOLD)

    @Test
    fun thereAreEighteenDistinctThemesIncludingCustom() {
        assertEquals(18, Themes.presets.size)
        assertEquals(18, Themes.presets.map { it.id }.toSet().size)
        assertEquals(18, Themes.presets.map { Triple(it.skyTop, it.card, it.button) }.toSet().size)
        assertEquals("amoria", AppearancePrefs().theme().id)
        assertEquals(0xFFFFFFFF, Styles.resolve(AppearancePrefs()).onButton)
        assertEquals(11, FontChoice.entries.size)
        val custom = Styles.custom("Mine", 0xFF000000, 0xFF222222, 0xFF111111, 0xFFFF0000, 0xFF00FF00, 0xFFFFFFFF, Scene.SNOW, ButtonShape.CUT, BorderLook.GLOW, IconLook.MONO)
        assertEquals("Mine", AppearancePrefs(themeId = Themes.CUSTOM, custom = custom).theme().name)
    }

    private fun assertReadable(label: String, s: Style) {
        listOf(s.skyTop, s.skyBottom).forEach { sky ->
            val card = Colour.mix(sky, s.card, s.cardAlpha)
            assertTrue("$label text", Colour.contrast(s.text, card) >= 4.5)
            assertTrue("$label soft text", Colour.contrast(s.softText, card) >= 4.5)
            assertTrue("$label accent", Colour.contrast(s.accent, card) >= 3.0)
        }
        assertTrue("$label button", Colour.contrast(s.onButton, s.button) >= 4.5)
        assertTrue("$label bubble", Colour.contrast(s.onMine, s.mine) >= 4.5)
    }

    @Test
    fun everyThemeStaysReadableLightAndDark() {
        Themes.presets.forEach { theme ->
            Mode.entries.forEach { mode ->
                assertReadable("${theme.name} $mode", Styles.resolve(AppearancePrefs(themeId = theme.id, mode = mode)))
            }
        }
    }

    @Test
    fun unreadableChoicesAreCorrected() {
        val bad = AppearancePrefs(tweaks = Tweaks(card = 0xFFFFFFFF, text = 0xFFFEFEFE, accent = 0xFFFFFFF0, button = 0xFF777777))
        assertReadable("white on white", Styles.resolve(bad))
        assertNotEquals(0xFFFEFEFE, Styles.resolve(bad).text)
    }

    @Test
    fun switchingThemesDropsOldTweaksAndResetKeepsFavourites() {
        val tweaked = AppearancePrefs(tweaks = Tweaks(button = 0xFF00FF00), size = TextSize.LARGE).toggleFavourite("ocean")
        val moved = tweaked.withTheme("ocean")
        assertEquals(Tweaks(), moved.tweaks)
        assertEquals(listOf("ocean"), moved.recents)
        val reset = moved.reset()
        assertEquals(Themes.DEFAULT, reset.themeId)
        assertEquals(TextSize.MEDIUM, reset.size)
        assertEquals(listOf("ocean"), reset.favourites)
    }

    @Test
    fun twoAccountsOnOnePhoneNeverAffectEachOther() = runTest {
        val phone = Phone()
        val app = AppearanceController(phone) { null }
        app.use("nisha")
        app.update(nishaChoice)
        app.use("ranjith")
        assertEquals(Themes.DEFAULT, app.prefs.value.themeId)
        app.update(ranjithChoice)
        app.update(app.prefs.value.copy(headingFont = FontChoice.CLEAN))
        app.use("nisha")
        assertEquals("rose_pink", app.prefs.value.themeId)
        assertEquals(FontChoice.SCRIPT, app.prefs.value.headingFont)
        // A restart, and a sign-out followed by sign-in, both bring it back.
        assertEquals("rose_pink", AppearanceController(phone) { null }.prefs.value.themeId)
        app.use("")
        assertEquals("rose_pink", app.prefs.value.themeId)
    }

    @Test
    fun eachPhoneRestoresItsOwnAccountFromTheServer() = runTest {
        val nisha = Account()
        val ranjith = Account()
        val first = AppearanceController(Phone()) { nisha }
        first.use("nisha")
        first.update(nishaChoice, now = 100)
        assertTrue(first.sync("nisha"))
        val other = AppearanceController(Phone()) { ranjith }
        other.use("ranjith")
        other.update(ranjithChoice, now = 100)
        other.sync("ranjith")
        val reinstalled = AppearanceController(Phone()) { nisha }
        reinstalled.sync("nisha")
        assertEquals("rose_pink", reinstalled.prefs.value.themeId)
        assertFalse(ranjith.document!!.contains("rose_pink"))
    }

    @Test
    fun offlineChangesWinLaterAndOlderServerCopiesDoNot() = runTest {
        val server = Account()
        val app = AppearanceController(Phone()) { server }
        app.use("nisha")
        app.update(nishaChoice, now = 100)
        app.sync("nisha")
        server.online = false
        app.update(nishaChoice.withTheme("sakura"), now = 200)
        assertFalse(app.sync("nisha"))
        assertEquals("sakura", app.prefs.value.themeId)
        server.online = true
        app.sync("nisha")
        assertTrue(server.document!!.contains("sakura"))
    }
}
