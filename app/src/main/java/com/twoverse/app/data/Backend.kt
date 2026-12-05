package com.twoverse.app.data

import kotlinx.coroutines.flow.Flow

/** The app's only view of the server, so screens and logic can be tested without one. */
interface Backend {
    val session: Flow<SessionState>

    suspend fun signUp(name: String, email: String, password: String): SignUpResult
    suspend fun signIn(email: String, password: String)
    suspend fun signOut()

    suspend fun fetchSnapshot(): Snapshot
    suspend fun createSpace(name: String)
    suspend fun createInvite(): Invite
    suspend fun redeemInvite(code: String): RedeemResult
    suspend fun renameSpace(name: String)

    /** The complete shared data as a portable "twoverse.backup" document. */
    suspend fun exportBackup(): String

    /** Merges a backup document into the shared world; returns the entries added. */
    suspend fun restoreBackup(document: String): Int

    /** The signed-in account, if known without contacting the server. */
    fun currentUserId(): String?

    /** Emits whenever shared data for the caller changes on the server. */
    fun changes(): Flow<Unit>
}

/**
 * Last known server state per account, kept on the device. Entries are removed
 * only when the user signs out on purpose, never because of a server problem.
 */
interface SnapshotCache {
    suspend fun load(userId: String): Snapshot?
    suspend fun latest(): Snapshot?
    suspend fun save(snapshot: Snapshot)
    suspend fun delete(userId: String)
}
