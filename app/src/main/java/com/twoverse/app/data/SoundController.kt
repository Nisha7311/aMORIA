package com.twoverse.app.data

import com.twoverse.app.domain.SoundCategory
import com.twoverse.app.domain.SoundChoice
import com.twoverse.app.domain.SoundPrefs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Device storage of sound choices, one entry per account id. */
interface SoundStore {
    fun read(userId: String): String?
    fun write(userId: String, document: String)
}

/** The account's own copy on the server. Only that account can read or write it. */
interface SoundRemote {
    suspend fun loadSounds(): String?
    suspend fun saveSounds(document: String)
}

/**
 * Keeps each account's sound choices, in the same way as its appearance: used at once
 * from the phone, and copied to the account. [changed] runs after every change so the
 * Android channels can follow.
 */
class SoundController(
    private val store: SoundStore,
    firstUser: String,
    private val remote: () -> SoundRemote?,
    private val changed: (SoundPrefs) -> Unit = {},
) {
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    private val lock = Mutex()
    private var userId = firstUser

    private val _prefs = MutableStateFlow(read(userId))
    val prefs: StateFlow<SoundPrefs> = _prefs.asStateFlow()

    private fun read(id: String): SoundPrefs = decode(store.read(id)) ?: SoundPrefs()

    private fun decode(document: String?): SoundPrefs? =
        document?.let { runCatching { json.decodeFromString<SoundPrefs>(it) }.getOrNull() }

    private fun set(next: SoundPrefs) {
        _prefs.value = next
        changed(next)
    }

    fun use(id: String) {
        if (id.isEmpty() || id == userId) return
        userId = id
        set(read(id))
    }

    fun update(next: SoundPrefs, now: Long = System.currentTimeMillis()) {
        val stamped = next.copy(updatedAt = maxOf(now, _prefs.value.updatedAt + 1))
        store.write(userId, json.encodeToString(stamped))
        set(stamped)
    }

    fun choose(category: SoundCategory, choice: SoundChoice) {
        val picked = choice.sound != _prefs.value.choice(category).sound
        update(_prefs.value.with(category, if (picked) choice.copy(elsewhere = false) else choice))
    }

    fun reset(category: SoundCategory) = update(_prefs.value.with(category, category.defaults))

    fun resetAll() = update(SoundPrefs())

    /** Whichever copy changed last wins. Returns false if the server was unavailable. */
    suspend fun sync(signedInAs: String): Boolean = lock.withLock {
        use(signedInAs)
        val server = remote() ?: return@withLock false
        try {
            val saved = decode(server.loadSounds())
            // The account may have changed while waiting for the reply.
            if (userId != signedInAs) return@withLock false
            val mine = _prefs.value
            if (saved != null && saved.updatedAt > mine.updatedAt) {
                val merged = mine.accepting(saved)
                store.write(signedInAs, json.encodeToString(merged))
                set(merged)
            } else if (mine.updatedAt > (saved?.updatedAt ?: 0)) {
                server.saveSounds(json.encodeToString(mine.portable()))
            }
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            false
        }
    }
}
