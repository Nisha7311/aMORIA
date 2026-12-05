package com.twoverse.app

import com.twoverse.app.data.SoundController
import com.twoverse.app.data.SoundRemote
import com.twoverse.app.data.SoundStore
import com.twoverse.app.domain.BundledSound
import com.twoverse.app.domain.ChannelPlan
import com.twoverse.app.domain.ImportedSound
import com.twoverse.app.domain.SoundCategory
import com.twoverse.app.domain.SoundChoice
import com.twoverse.app.domain.SoundPrefs
import com.twoverse.app.domain.SoundRef
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException
import java.util.UUID

private class SoundPhone : SoundStore {
    val saved = mutableMapOf<String, String>()
    override fun read(userId: String) = saved[userId]
    override fun write(userId: String, document: String) { saved[userId] = document }
}

private class SoundAccount : SoundRemote {
    var document: String? = null
    var online = true
    override suspend fun loadSounds(): String? { if (!online) throw IOException(); return document }
    override suspend fun saveSounds(document: String) { if (!online) throw IOException(); this.document = document }
}

class SoundsTest {
    private val file = UUID.randomUUID().toString()
    private fun controller(phone: SoundPhone, account: SoundAccount, applied: MutableList<SoundPrefs> = mutableListOf()) =
        SoundController(phone, "me", { account }) { applied += it }

    @Test
    fun everyCategoryHasItsOwnChannelAndCallsAreSplit() {
        assertEquals(SoundCategory.entries.size, SoundCategory.entries.map { it.id }.toSet().size)
        assertEquals(SoundCategory.VIDEO_CALL, SoundCategory.forNotice("call", "Incoming video call"))
        assertEquals(SoundCategory.VOICE_CALL, SoundCategory.forNotice("call", "Incoming audio call"))
        assertEquals(SoundCategory.GAME_INVITE, SoundCategory.forNotice("game_invite", ""))
        assertEquals(SoundCategory.OTHER, SoundCategory.forNotice("something_new", ""))
    }

    @Test
    fun soundReferencesRoundTripAndRejectForeignAddresses() {
        listOf(SoundRef.Default, SoundRef.Bundled("tone_chime"), SoundRef.Imported(file), SoundRef.Phone("content://media/internal/audio/media/7"))
            .forEach { assertEquals(it, SoundRef.parse(it.text)) }
        listOf("app:missing", "file:../../session", "system:file:///data/x", "system:content://evil/x", "nonsense")
            .forEach { assertEquals(SoundRef.Default, SoundRef.parse(it)) }
    }

    @Test
    fun everyBuiltInToneIsShipped() {
        BundledSound.entries.forEach { assertTrue(it.resource, File("src/main/res/raw/${it.resource}.wav").length() > 1000) }
    }

    @Test
    fun onlySupportedAudioIsAccepted() {
        assertEquals("mp3", ImportedSound.extensionFor("Song.MP3", ""))
        assertEquals("m4a", ImportedSound.extensionFor("recording", "audio/mp4"))
        assertEquals("ogg", ImportedSound.extensionFor("a.ogg", "application/octet-stream"))
        assertNull(ImportedSound.extensionFor("photo.jpg", "image/jpeg"))
        assertTrue(ImportedSound.isFileName("$file.wav"))
        listOf("../$file.wav", "$file.exe", "settings.xml").forEach { assertFalse(it, ImportedSound.isFileName(it)) }
    }

    @Test
    fun aChannelIsReplacedOnlyWhenTheChoiceChanges() {
        val call = SoundCategory.VOICE_CALL
        val default = ChannelPlan.signature(call.defaults)
        val chime = ChannelPlan.signature(call.defaults.copy(sound = "app:tone_chime"))
        // An existing install keeps its channel, and what the user set for it in Android.
        assertEquals(0, ChannelPlan.revision(call, 0, null, default))
        assertEquals("call", ChannelPlan.id(call, 0))
        assertEquals(1, ChannelPlan.revision(call, 0, null, chime))
        assertEquals(1, ChannelPlan.revision(call, 1, chime, chime))
        // Going back never reuses an old id, which Android would restore with old settings.
        assertEquals(2, ChannelPlan.revision(call, 1, chime, default))
        assertEquals(
            ChannelPlan.signature(SoundChoice("app:tone_pop", soundOn = false)),
            ChannelPlan.signature(SoundChoice("default", soundOn = false)),
        )
    }

    @Test
    fun choicesSurviveARestartAndStayWithTheirAccount() {
        val phone = SoundPhone()
        val applied = mutableListOf<SoundPrefs>()
        val first = controller(phone, SoundAccount(), applied)
        first.choose(SoundCategory.MESSAGE, SoundChoice("app:tone_chime", vibrate = true))
        assertEquals(1, applied.size)
        val restarted = controller(phone, SoundAccount())
        assertEquals("app:tone_chime", restarted.prefs.value.choice(SoundCategory.MESSAGE).sound)
        restarted.use("partner")
        assertEquals(SoundCategory.MESSAGE.defaults, restarted.prefs.value.choice(SoundCategory.MESSAGE))
        restarted.use("me")
        restarted.reset(SoundCategory.MESSAGE)
        assertTrue(restarted.prefs.value.choices.isEmpty())
    }

    @Test
    fun deletingAnImportedSoundRestoresTheDefault() {
        val prefs = SoundPrefs()
            .with(SoundCategory.MESSAGE, SoundChoice("file:$file", vibrate = true))
            .with(SoundCategory.TASK, SoundChoice("app:tone_pop"))
            .without(file)
        assertEquals("default", prefs.choice(SoundCategory.MESSAGE).sound)
        assertTrue(prefs.choice(SoundCategory.MESSAGE).vibrate)
        assertEquals("app:tone_pop", prefs.choice(SoundCategory.TASK).sound)
    }

    @Test
    fun filesStayOnThePhoneWhileTheRestSynchronises() = runTest {
        val account = SoundAccount()
        val mine = controller(SoundPhone(), account)
        mine.choose(SoundCategory.MESSAGE, SoundChoice("file:$file"))
        mine.choose(SoundCategory.TASK, SoundChoice("app:tone_pop"))
        assertTrue(mine.sync("me"))
        assertFalse(account.document!!.contains(file))

        val newPhone = controller(SoundPhone(), account)
        assertTrue(newPhone.sync("me"))
        assertEquals("app:tone_pop", newPhone.prefs.value.choice(SoundCategory.TASK).sound)
        assertEquals("default", newPhone.prefs.value.choice(SoundCategory.MESSAGE).sound)

        // A later change elsewhere keeps this phone's own file.
        newPhone.update(newPhone.prefs.value.copy(ringVolume = 0.5f), now = Long.MAX_VALUE / 2)
        assertTrue(newPhone.sync("me"))
        assertTrue(mine.sync("me"))
        assertEquals(0.5f, mine.prefs.value.ringVolume, 0f)
        assertEquals("file:$file", mine.prefs.value.choice(SoundCategory.MESSAGE).sound)
    }

    @Test
    fun offlineChangesAreKeptAndSentLater() = runTest {
        val account = SoundAccount().apply { online = false }
        val mine = controller(SoundPhone(), account)
        mine.choose(SoundCategory.TASK, SoundChoice("app:tone_pop"))
        assertFalse(mine.sync("me"))
        account.online = true
        assertTrue(mine.sync("me"))
        assertTrue(account.document!!.contains("tone_pop"))
    }
}
