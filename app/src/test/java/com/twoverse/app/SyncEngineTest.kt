package com.twoverse.app

import com.twoverse.app.data.sync.ContentRemote
import com.twoverse.app.data.sync.Item
import com.twoverse.app.data.sync.ItemStore
import com.twoverse.app.data.sync.Notice
import com.twoverse.app.data.sync.Op
import com.twoverse.app.data.sync.OpResult
import com.twoverse.app.data.sync.Page
import com.twoverse.app.data.sync.Signal
import com.twoverse.app.data.sync.SyncEngine
import com.twoverse.app.data.sync.Upload
import com.twoverse.app.domain.patchOf
import com.twoverse.app.domain.text
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class MemoryStore : ItemStore {
    val items = mutableMapOf<String, MutableMap<String, Item>>()
    val ops = mutableMapOf<String, MutableList<Op>>()
    private val cursors = mutableMapOf<String, Long>()
    private val uploads = mutableMapOf<String, MutableList<Upload>>()
    override suspend fun items(space: String) = items[space]?.values?.toList().orEmpty()
    override suspend fun saveItems(space: String, items: List<Item>) {
        items.forEach { this.items.getOrPut(space) { mutableMapOf() }[it.id] = it }
    }
    override suspend fun cursor(space: String) = cursors[space] ?: 0
    override suspend fun setCursor(space: String, cursor: Long) { cursors[space] = cursor }
    override suspend fun ops(space: String) = ops[space]?.toList().orEmpty()
    override suspend fun addOp(space: String, op: Op) { ops.getOrPut(space) { mutableListOf() } += op }
    override suspend fun removeOps(space: String, opIds: List<String>) { ops[space]?.removeAll { it.opId in opIds } }
    override suspend fun failOp(space: String, opId: String, error: String) {
        ops[space]?.replaceAll { if (it.opId == opId) it.copy(error = error) else it }
    }
    override suspend fun uploads(space: String) = uploads[space]?.toList().orEmpty()
    override suspend fun addUpload(space: String, upload: Upload) { uploads.getOrPut(space) { mutableListOf() } += upload }
    override suspend fun removeUpload(space: String, fileId: String) { uploads[space]?.removeAll { it.fileId == fileId } }
    override suspend fun wipe(space: String) { items.remove(space); ops.remove(space); uploads.remove(space); cursors.remove(space) }
}

/** A tiny server with the same merge rule as push_items. */
class FakeServer : ContentRemote {
    val records = linkedMapOf<String, Item>()
    private val applied = mutableSetOf<String>()
    private var rev = 0L
    var online = true
    var storageFull = false
    var refuse: String? = null
    var loseReply = false
    val uploaded = mutableListOf<String>()
    private fun check() { if (!online) throw IOException("offline") }

    override suspend fun pull(since: Long): Page { check(); return Page(records.values.filter { it.rev > since }.sortedBy { it.rev }) }
    override suspend fun push(ops: List<Op>): List<OpResult> {
        check()
        val results = ops.map { op ->
            if (op.id == refuse) return@map OpResult(op.opId, "not_owner")
            if (applied.add(op.opId)) {
                val old = records[op.id]
                rev++
                records[op.id] = old?.copy(data = JsonObject(old.data + op.patch), deleted = op.deleted ?: old.deleted, rev = rev)
                    ?: Item(op.id, op.kind, op.patch, op.deleted ?: false, rev = rev, createdRev = rev, createdAt = "x", slot = 1)
            }
            OpResult(op.opId)
        }
        if (loseReply) { loseReply = false; throw IOException("reply lost") }
        return results
    }
    override suspend fun upload(coupleId: String, fileId: String, file: File, mime: String) {
        check()
        if (storageFull) throw IOException("quota")
        uploaded += fileId
    }
    override suspend fun download(coupleId: String, fileId: String): ByteArray { check(); return byteArrayOf(1) }
    override suspend fun notices(after: Long) = emptyList<Notice>()
    override suspend fun touchPresence() = Unit
    override suspend fun registerDevice(token: String) = Unit
    override suspend fun unregisterDevice(token: String) = Unit
    override suspend fun sendSignal(callId: String, type: String, payload: JsonObject) = Unit
    override suspend fun signals(after: Long) = emptyList<Signal>()
    override suspend fun restoreItems(itemsJson: String) = 0
}

class SyncEngineTest {
    @get:Rule val folder = TemporaryFolder()
    private val server = FakeServer()
    private val store = MemoryStore()

    private suspend fun phone(user: String = "a", on: MemoryStore = store) =
        SyncEngine(on, server, folder.newFolder()).also { it.open(user, "c", 1) }

    private fun SyncEngine.title(id: String) = state.value.items.first { it.id == id }.text("title")

    @Test
    fun offlineChangesAreVisibleAtOnceAndSentLater() = runTest {
        val engine = phone()
        server.online = false
        engine.write("task", "1", patchOf("title" to "Milk"))
        assertEquals("Milk", engine.title("1"))
        assertFalse(engine.sync())
        assertTrue(engine.state.value.offline)
        assertEquals(setOf("1"), engine.state.value.pending)
        server.online = true
        assertTrue(engine.sync())
        assertTrue(engine.state.value.pending.isEmpty())
        assertEquals(1, server.records.size)
    }

    @Test
    fun queueSurvivesRestart() = runTest {
        server.online = false
        phone().write("task", "1", patchOf("title" to "Milk"))
        assertEquals("Milk", phone().title("1"))
    }

    @Test
    fun twoPhonesEditingDifferentFieldsKeepBoth() = runTest {
        val a = phone()
        val b = phone("b", MemoryStore())
        a.write("task", "1", patchOf("title" to "Milk", "notes" to ""))
        a.sync(); b.sync()
        a.write("task", "1", patchOf("title" to "Oat milk"))
        b.write("task", "1", patchOf("notes" to "2 litres"))
        a.sync(); b.sync(); a.sync()
        listOf(a, b).forEach {
            assertEquals("Oat milk", it.title("1"))
            assertEquals("2 litres", it.state.value.items.single().text("notes"))
        }
    }

    @Test
    fun lostReplyDoesNotDuplicateOrOverwrite() = runTest {
        val engine = phone()
        engine.write("task", "1", patchOf("title" to "first"))
        server.loseReply = true
        assertFalse(engine.sync())
        assertTrue(engine.sync())
        assertEquals(1L, server.records.getValue("1").rev)
        assertEquals(1, engine.state.value.items.size)
    }

    @Test
    fun refusedChangeIsKeptAndOthersContinue() = runTest {
        val engine = phone()
        server.refuse = "1"
        engine.write("task", "1", patchOf("title" to "no"))
        engine.write("task", "2", patchOf("title" to "yes"))
        assertTrue(engine.sync())
        assertEquals(1, engine.state.value.failed)
        assertEquals(setOf("2"), server.records.keys)
        assertEquals(1, store.ops("a/c").size)
    }

    @Test
    fun fullStorageHoldsBackOnlyTheFileRecordAndDeletesNothing() = runTest {
        val engine = phone()
        engine.mediaFile("f1").writeText("data")
        engine.queueUpload("f1", "image/png")
        engine.write("memory", "1", patchOf("title" to "photo", "file" to patchOf("id" to "f1")))
        engine.write("task", "2", patchOf("title" to "text"))
        server.storageFull = true
        engine.sync()
        assertEquals(setOf("2"), server.records.keys)
        assertEquals(setOf("1"), engine.state.value.pending)
        assertTrue(engine.mediaFile("f1").exists())
        server.storageFull = false
        engine.sync()
        assertEquals(listOf("f1"), server.uploaded)
        assertEquals(2, server.records.size)
    }

    @Test
    fun accountsAreSeparateAndWipeRemovesOnlyOne() = runTest {
        server.online = false
        phone("a").write("task", "1", patchOf("title" to "a"))
        val other = phone("z")
        assertTrue(other.state.value.items.isEmpty())
        other.wipe()
        assertEquals(1, phone("a").state.value.items.size)
    }

    @Test
    fun fileIdsCannotEscapeTheMediaFolder() = runTest {
        val engine = phone()
        listOf("../x", "a/b", "..", "").forEach { assertThrows(IllegalArgumentException::class.java) { engine.mediaFile(it) } }
    }
}
