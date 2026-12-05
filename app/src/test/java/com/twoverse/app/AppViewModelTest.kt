package com.twoverse.app

import com.twoverse.app.data.Activity
import com.twoverse.app.data.Backend
import com.twoverse.app.domain.Backups
import com.twoverse.app.data.Couple
import com.twoverse.app.data.Invite
import com.twoverse.app.data.Member
import com.twoverse.app.data.RedeemResult
import com.twoverse.app.data.SessionState
import com.twoverse.app.data.SignUpResult
import com.twoverse.app.data.Snapshot
import com.twoverse.app.data.SnapshotCache
import com.twoverse.app.ui.AppViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

private val alone = Snapshot("a", Couple("c", "W"), listOf(Member("a", "A", 1)))
private val paired = alone.copy(members = alone.members + Member("b", "B", 2))

private class FakeBackend : Backend {
    override val session = MutableStateFlow(SessionState.LOADING)
    val remoteChanges = MutableSharedFlow<Unit>()
    var server = alone
    var failure: Exception? = null
    var redeemResult = RedeemResult.JOINED
    var redeemed = mutableListOf<String>()

    private fun check() { failure?.let { throw it } }
    override suspend fun signUp(name: String, email: String, password: String) = SignUpResult.CONFIRM_EMAIL
    override suspend fun signIn(email: String, password: String) { check(); session.value = SessionState.SIGNED_IN }
    override suspend fun signOut() { session.value = SessionState.SIGNED_OUT }
    override suspend fun fetchSnapshot(): Snapshot { check(); return server }
    override suspend fun createSpace(name: String) = check()
    override suspend fun createInvite() = Invite("ABCDE23456", "later")
    override suspend fun redeemInvite(code: String): RedeemResult { redeemed += code; return redeemResult }
    override suspend fun renameSpace(name: String) = check()
    override fun changes(): Flow<Unit> = remoteChanges
    var userId: String? = "a"
    var restored = mutableListOf<String>()
    override fun currentUserId() = userId
    override suspend fun exportBackup(): String { check(); return fullBackup }
    override suspend fun restoreBackup(document: String): Int { check(); restored += document; return 3 }
}

private const val fullBackup =
    """{"format":"twoverse.backup","version":1,"exported_at":"x","complete":true,"couple":{"name":"W"},"activity":[]}"""

private fun entry(id: Long, day: Int) =
    Activity(id, "c:$id", summary = "s$id", createdAt = "2026-12-0${day}T10:00:00+00:00")

private class FakeCache(var stored: Snapshot? = null) : SnapshotCache {
    override suspend fun load(userId: String) = stored?.takeIf { it.userId == userId }
    override suspend fun latest() = stored
    override suspend fun save(snapshot: Snapshot) { stored = snapshot }
    override suspend fun delete(userId: String) { if (stored?.userId == userId) stored = null }
}

@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModelTest {
    private val backend = FakeBackend()
    private val cache = FakeCache()

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    private fun signedIn() = AppViewModel(backend, cache).also { backend.session.value = SessionState.SIGNED_IN }

    @Test
    fun partnerJoiningElsewhereUpdatesThisPhoneAndClearsInvite() = runTest {
        val vm = signedIn()
        vm.createInvite()
        assertEquals("ABCDE23456", vm.state.value.invite?.code)
        backend.server = paired
        backend.remoteChanges.emit(Unit)
        assertTrue(vm.state.value.snapshot!!.isPaired)
        assertNull(vm.state.value.invite)
        assertEquals(paired, cache.stored)
    }

    @Test
    fun offlineKeepsCachedData() = runTest {
        cache.stored = paired
        backend.failure = IOException("no network")
        val vm = signedIn()
        assertEquals(paired, vm.state.value.snapshot)
        assertTrue(vm.state.value.offline)
        backend.failure = null
        backend.server = paired
        vm.refresh()
        assertFalse(vm.state.value.offline)
    }

    @Test
    fun expiredSessionWithoutNetworkStillShowsCache() = runTest {
        cache.stored = paired
        val vm = AppViewModel(backend, cache)
        backend.session.value = SessionState.OFFLINE
        assertEquals(paired, vm.state.value.snapshot)
        assertTrue(vm.state.value.offline)
    }

    @Test
    fun resumingBeforeSessionLoadsDoesNothing() = runTest {
        backend.failure = IOException("not signed in yet")
        val vm = AppViewModel(backend, cache)
        vm.onForeground()
        assertNull(vm.state.value.message)
        assertFalse(vm.state.value.offline)
    }

    @Test
    fun signOutWipesLocalData() = runTest {
        val vm = signedIn()
        vm.signOut()
        assertNull(cache.stored)
        assertNull(vm.state.value.snapshot)
        assertEquals(SessionState.SIGNED_OUT, vm.state.value.session)
    }

    @Test
    fun lostSessionKeepsLocalDataAndOffersTheCopy() = runTest {
        backend.server = paired
        val vm = signedIn()
        backend.session.value = SessionState.SIGNED_OUT // rejected by the server, not by the user
        assertEquals(paired, cache.stored)
        assertEquals(paired, vm.state.value.savedCopy)
        vm.openSavedCopy()
        var saved = ""
        vm.saveBackup { saved = it }
        assertEquals(false, Backups.parse(saved)?.complete)
    }

    @Test
    fun anotherAccountNeverSeesTheCachedCopyAsItsOwn() = runTest {
        cache.stored = paired
        backend.userId = "z"
        backend.failure = IOException("no network")
        val vm = signedIn()
        assertNull(vm.state.value.snapshot)
    }

    @Test
    fun serverLosingTheWorldDoesNotOverwriteThePhone() = runTest {
        cache.stored = paired
        backend.server = Snapshot("a")
        val vm = signedIn()
        assertEquals(paired, cache.stored)
        assertEquals(paired, vm.state.value.snapshot)
        assertTrue(vm.state.value.offline)
    }

    @Test
    fun correctedNamesReplaceCachedOnesOnlyForTheirOwner() = runTest {
        cache.stored = paired.copy(
            activity = listOf(entry(1, 1).copy(actorId = "b", actorName = "Wrong"), entry(2, 1).copy(actorId = "a", actorName = "A")),
        )
        backend.server = paired
        signedIn()
        assertEquals(mapOf("c:1" to "B", "c:2" to "A"), cache.stored!!.activity.associate { it.key to it.actorName })
    }

    @Test
    fun olderHistoryStaysOnThePhone() = runTest {
        cache.stored = paired.copy(activity = listOf(entry(1, 1)))
        backend.server = paired.copy(activity = listOf(entry(2, 2)))
        signedIn()
        assertEquals(listOf("c:2", "c:1"), cache.stored!!.activity.map { it.key })
    }

    @Test
    fun backupIsFullWhenOnlineAndLocalWhenNot() = runTest {
        backend.server = paired.copy(activity = listOf(entry(1, 1)))
        val vm = signedIn()
        var saved = ""
        vm.saveBackup { saved = it }
        assertEquals(fullBackup, saved)
        backend.failure = IOException("quota")
        vm.saveBackup { saved = it }
        val local = Backups.parse(saved)!!
        assertFalse(local.complete)
        assertEquals(listOf("c:1"), local.activity.map { it.key })
    }

    @Test
    fun foreignFilesAreNotSentToTheServer() = runTest {
        val vm = signedIn()
        vm.restoreBackup { "{\"hello\":1}" }
        assertTrue(backend.restored.isEmpty())
        assertEquals(AppViewModel.NOT_A_BACKUP, vm.state.value.message)
        vm.restoreBackup { fullBackup }
        assertEquals(1, backend.restored.size)
    }

    @Test
    fun quotaAndPauseErrorsSaySoPlainly() {
        listOf("cannot execute INSERT in a read-only transaction", "exceed_db_size_quota", "project is paused")
            .forEach { assertTrue(it, "kept" in AppViewModel.describe(Exception(it))) }
    }

    @Test
    fun malformedCodeNeverReachesServer() = runTest {
        val vm = signedIn()
        vm.redeem("nope")
        assertTrue(backend.redeemed.isEmpty())
        backend.server = paired
        vm.redeem("abcde-23456")
        assertEquals(listOf("ABCDE23456"), backend.redeemed)
        assertTrue(vm.state.value.snapshot!!.isPaired)
    }

    @Test
    fun refusedCodeExplainsWhy() = runTest {
        val vm = signedIn()
        backend.redeemResult = RedeemResult.RATE_LIMITED
        vm.redeem("ABCDE23456")
        assertEquals(RedeemResult.RATE_LIMITED.message, vm.state.value.message)
        assertFalse(vm.state.value.busy)
    }

    @Test
    fun errorsDoNotLeakServerText() {
        assertEquals("Wrong email or password.", AppViewModel.describe(Exception("Invalid login credentials")))
        assertEquals("Something went wrong. Please try again.", AppViewModel.describe(Exception("secret https://x apikey=1")))
    }
}
