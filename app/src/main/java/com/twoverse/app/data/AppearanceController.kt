package com.twoverse.app.data

import com.twoverse.app.domain.AppearancePrefs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Device storage of appearance choices, one entry per account id. */
interface AppearanceStore {
    fun read(userId: String): String?
    fun write(userId: String, document: String)
    var lastUser: String
}

/** The account's own copy on the server. Only that account can read or write it. */
interface PreferencesRemote {
    suspend fun loadPreferences(): String?
    suspend fun savePreferences(document: String)
}

/**
 * Keeps each account's appearance separately: shown at once from the phone,
 * copied to the account so it returns after reinstalling or on another phone.
 */
class AppearanceController(private val store: AppearanceStore, private val remote: () -> PreferencesRemote?) {
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    private val lock = Mutex()
    private var userId = store.lastUser

    val lastAccount: String get() = userId
    private val _prefs = MutableStateFlow(read(userId))
    val prefs: StateFlow<AppearancePrefs> = _prefs.asStateFlow()

    private fun read(id: String): AppearancePrefs =
        store.read(id)?.let { runCatching { json.decodeFromString<AppearancePrefs>(it) }.getOrNull() } ?: AppearancePrefs()

    /** Switches to an account. A sign-out keeps the last look for the sign-in screen. */
    fun use(id: String) {
        if (id.isEmpty() || id == userId) return
        userId = id
        store.lastUser = id
        _prefs.value = read(id)
    }

    fun update(next: AppearancePrefs, now: Long = System.currentTimeMillis()) {
        val stamped = next.copy(updatedAt = maxOf(now, _prefs.value.updatedAt + 1))
        _prefs.value = stamped
        if (userId.isNotEmpty()) store.write(userId, json.encodeToString(stamped))
    }

    /** Whichever copy changed last wins. Returns false if the server was unavailable. */
    suspend fun sync(signedInAs: String): Boolean = lock.withLock {
        use(signedInAs)
        val server = remote() ?: return@withLock false
        try {
            val saved = server.loadPreferences()?.let { runCatching { json.decodeFromString<AppearancePrefs>(it) }.getOrNull() }
            // The account may have changed while waiting for the reply.
            if (userId != signedInAs) return@withLock false
            val mine = _prefs.value
            if (saved != null && saved.updatedAt > mine.updatedAt) {
                _prefs.value = saved
                store.write(signedInAs, json.encodeToString(saved))
            } else if (mine.updatedAt > (saved?.updatedAt ?: 0)) {
                server.savePreferences(json.encodeToString(mine))
            }
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            false
        }
    }
}
