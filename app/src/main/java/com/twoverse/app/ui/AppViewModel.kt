package com.twoverse.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.twoverse.app.data.Backend
import com.twoverse.app.data.Invite
import com.twoverse.app.data.RedeemResult
import com.twoverse.app.data.SessionState
import com.twoverse.app.data.SignUpResult
import com.twoverse.app.data.Snapshot
import com.twoverse.app.data.SnapshotCache
import com.twoverse.app.domain.Backups
import com.twoverse.app.domain.Rules
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException
import java.time.OffsetDateTime

data class UiState(
    val session: SessionState = SessionState.LOADING,
    val snapshot: Snapshot? = null,
    val invite: Invite? = null,
    val busy: Boolean = false,
    val offline: Boolean = false,
    val message: String? = null,
    /** A copy left on this phone after the session ended without the user signing out. */
    val savedCopy: Snapshot? = null,
)

class AppViewModel(
    private val backend: Backend,
    private val cache: SnapshotCache,
    /** Removes everything else stored for the account on a deliberate sign-out. */
    private val forget: suspend () -> Unit = {},
) : ViewModel() {

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private val refreshLock = Mutex()
    private var liveUpdates: Job? = null

    init {
        viewModelScope.launch {
            backend.session.collectLatest { session ->
                when (session) {
                    SessionState.LOADING -> _state.update { it.copy(session = session) }
                    SessionState.SIGNED_OUT -> {
                        stopLiveUpdates()
                        refreshLock.withLock {
                            // A lost or rejected session must not destroy local data.
                            _state.value = UiState(
                                session = session,
                                message = _state.value.message,
                                savedCopy = cache.latest()?.takeIf { it.couple != null },
                            )
                        }
                    }
                    SessionState.SIGNED_IN, SessionState.OFFLINE -> {
                        val userId = backend.currentUserId()
                        val cached = if (userId != null) cache.load(userId) else cache.latest()
                        _state.update {
                            it.copy(
                                session = session,
                                snapshot = it.snapshot?.takeIf { s -> userId == null || s.userId == userId } ?: cached,
                                offline = session == SessionState.OFFLINE,
                                savedCopy = null,
                            )
                        }
                        if (session == SessionState.SIGNED_IN) {
                            refresh()
                            startLiveUpdates()
                        }
                    }
                }
            }
        }
    }

    private fun startLiveUpdates() {
        if (liveUpdates?.isActive == true) return
        liveUpdates = viewModelScope.launch {
            backend.changes()
                .retryWhen { cause, attempt ->
                    if (cause is CancellationException) {
                        false
                    } else {
                        delay(minOf(30_000L, 1_000L shl minOf(attempt, 5L).toInt()))
                        true
                    }
                }
                .collect { refresh() }
        }
    }

    private fun stopLiveUpdates() {
        liveUpdates?.cancel()
        liveUpdates = null
    }

    /** Pulls the server state. Safe to call at any time; calls never overlap. */
    suspend fun refresh() = refreshLock.withLock {
        // Nothing to ask the server for until a stored or new session is known.
        val session = _state.value.session
        if (session == SessionState.LOADING || session == SessionState.SIGNED_OUT) return@withLock
        try {
            val server = backend.fetchSnapshot()
            val local = cache.load(server.userId)
            if (local?.isPaired == true && server.couple == null) {
                _state.update {
                    it.copy(
                        snapshot = local,
                        offline = true,
                        message = "The server no longer has your shared world. The copy on this phone is kept; save a backup.",
                    )
                }
                return@withLock
            }
            val snapshot = keepHistory(local, server)
            cache.save(snapshot)
            _state.update {
                it.copy(
                    snapshot = snapshot,
                    offline = false,
                    invite = if (snapshot.isPaired) null else it.invite,
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.update { it.copy(offline = true, message = describe(e)) }
        }
    }

    fun onForeground() {
        viewModelScope.launch { refresh() }
    }

    fun signIn(email: String, password: String) {
        val error = Rules.emailError(email) ?: Rules.passwordError(password)
        if (error != null) return show(error)
        run { backend.signIn(email.trim(), password) }
    }

    fun signUp(name: String, email: String, password: String) {
        val error = Rules.displayNameError(name)
            ?: Rules.emailError(email)
            ?: Rules.passwordError(password)
        if (error != null) return show(error)
        run {
            if (backend.signUp(name.trim(), email.trim(), password) == SignUpResult.CONFIRM_EMAIL) {
                show("Check your email to confirm the account, then sign in.")
            }
        }
    }

    /** The one deliberate action that removes this account's data from the phone. */
    fun signOut() = run {
        val userId = _state.value.snapshot?.userId ?: backend.currentUserId()
        stopLiveUpdates()
        refreshLock.withLock {
            forget()
            backend.signOut()
            if (userId != null) cache.delete(userId)
        }
    }

    fun openSavedCopy() = _state.update { it.copy(snapshot = it.savedCopy, offline = true) }

    fun closeSavedCopy() = _state.update { it.copy(snapshot = null) }

    /** Saves the full server backup, or what this phone holds if the server is unreachable. */
    fun saveBackup(note: () -> String = { "" }, write: suspend (String) -> Unit) = run {
        val snapshot = _state.value.snapshot ?: return@run
        val full = if (_state.value.session == SessionState.SIGNED_IN) {
            try {
                backend.exportBackup().takeIf { Backups.parse(it) != null }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
        } else {
            null
        }
        val document = full ?: Backups.fromDevice(snapshot) ?: return@run show("There is nothing to back up yet.")
        write(document)
        show(
            (if (full != null) "Full backup saved."
            else "Server unreachable: saved only what is on this phone.") + note(),
        )
    }

    /** [content] restores the module records after the world and history. */
    fun restoreBackup(content: suspend () -> Int = { 0 }, read: suspend () -> String) = run {
        val document = read()
        if (Backups.parse(document) == null) return@run show(NOT_A_BACKUP)
        val added = backend.restoreBackup(document)
        val records = content()
        refresh()
        show("Backup restored. History entries added: $added. Records added: $records.")
    }

    fun createSpace(name: String) {
        Rules.spaceNameError(name)?.let { return show(it) }
        run {
            backend.createSpace(name.trim())
            refresh()
        }
    }

    fun renameSpace(name: String) {
        Rules.spaceNameError(name)?.let { return show(it) }
        run {
            backend.renameSpace(name.trim())
            refresh()
        }
    }

    fun createInvite() = run {
        val invite = backend.createInvite()
        _state.update { it.copy(invite = invite) }
    }

    fun redeem(input: String) {
        val code = Rules.parseInvite(input)
            ?: return show("An invite code has ${Rules.INVITE_LENGTH} letters and numbers.")
        run {
            val result = backend.redeemInvite(code)
            if (result == RedeemResult.JOINED) {
                _state.update { it.copy(invite = null) }
                // The joiner may have switched worlds, so listen again from scratch.
                stopLiveUpdates()
                refresh()
                startLiveUpdates()
            } else {
                result.message?.let(::show)
            }
        }
    }

    fun show(message: String) = _state.update { it.copy(message = message) }

    fun messageShown() = _state.update { it.copy(message = null) }

    private fun run(block: suspend () -> Unit) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, message = null) }
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                show(describe(e))
            } finally {
                _state.update { it.copy(busy = false) }
            }
        }
    }

    companion object {
        const val NOT_A_BACKUP = "That file is not a TwoVerse backup."

        /** Server history is capped per request, so older entries already on the phone are kept. */
        fun keepHistory(local: Snapshot?, server: Snapshot): Snapshot {
            if (local?.couple == null || local.couple.id != server.couple?.id) return server
            val merged = (server.activity + local.activity)
                .distinctBy { it.key }
                .sortedByDescending { runCatching { OffsetDateTime.parse(it.createdAt).toInstant() }.getOrNull() }
            val names = server.members.associate { it.userId to it.displayName }
            return server.copy(
                activity = merged.map { entry -> names[entry.actorId]?.let { entry.copy(actorName = it) } ?: entry },
            )
        }

        /** Turns failures into short text. Server internals and request details are never shown. */
        fun describe(e: Throwable): String {
            val text = e.message.orEmpty().lowercase()
            return when {
                "invalid login credentials" in text || "invalid_credentials" in text -> "Wrong email or password."
                "email not confirmed" in text || "email_not_confirmed" in text -> "Confirm your email first, then sign in."
                "already registered" in text || "user_already_exists" in text -> "That email already has an account."
                "couple_full" in text -> "Your world already has two people."
                "rate limit" in text -> "Too many attempts. Please wait a moment."
                "invalid_name" in text -> "That name is not allowed."
                "set_display_name" in text -> "Name changes need the latest database update (SQL file 0005)."
                "invalid_backup" in text -> NOT_A_BACKUP
                listOf("quota", "read-only transaction", "project is paused", "project paused").any { it in text } ->
                    "The free cloud limit or a paused project is blocking sync. Data on this phone is kept."
                e is IOException || "unable to resolve host" in text || "timeout" in text ->
                    "Can't reach the server. Check your internet connection."
                else -> "Something went wrong. Please try again."
            }
        }
    }
}
