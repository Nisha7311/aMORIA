package com.twoverse.app.data.sync

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import java.io.File
import java.time.Instant
import java.util.UUID

data class SpaceState(
    val coupleId: String = "",
    val slot: Int = 0,
    val items: List<Item> = emptyList(),
    /** Ids with changes not yet on the server. */
    val pending: Set<String> = emptySet(),
    val failed: Int = 0,
    val partnerSeen: String? = null,
    val offline: Boolean = false,
    val loaded: Boolean = false,
)

/**
 * Offline-first synchronisation. Every change is saved on the phone first and
 * queued; [sync] uploads the queue in order and then fetches what changed.
 */
class SyncEngine(
    private val store: ItemStore,
    private val remote: ContentRemote,
    private val mediaRoot: File,
) {
    private val _state = MutableStateFlow(SpaceState())
    val state: StateFlow<SpaceState> = _state.asStateFlow()

    private val local = Mutex()
    private val network = Mutex()
    private var space = ""

    suspend fun open(userId: String, coupleId: String, slot: Int) = local.withLock {
        val next = "$userId/$coupleId"
        if (next != space || !_state.value.loaded) {
            space = next
            _state.value = SpaceState(coupleId = coupleId, slot = slot)
            publish()
        }
    }

    fun close() {
        space = ""
        _state.value = SpaceState()
    }

    /** Removes this space from the phone. Only used for a deliberate sign-out. */
    suspend fun wipe() {
        network.withLock {
            local.withLock {
                if (space.isEmpty()) return@withLock
                store.wipe(space)
                mediaDir(_state.value.coupleId).deleteRecursively()
                close()
            }
        }
    }

    suspend fun write(kind: String, id: String, patch: JsonObject, deleted: Boolean? = null) = local.withLock {
        check(space.isNotEmpty()) { "no space open" }
        store.addOp(space, Op(UUID.randomUUID().toString(), id, kind, patch, deleted))
        publish()
    }

    fun mediaDir(coupleId: String = _state.value.coupleId) = File(mediaRoot, coupleId).apply { mkdirs() }

    fun mediaFile(fileId: String) = File(mediaDir(), safe(fileId))

    /** Queues a file already copied to [mediaFile] for upload. */
    suspend fun queueUpload(fileId: String, mime: String) = local.withLock {
        store.addUpload(space, Upload(fileId, mime))
    }

    /** Returns the local copy of a shared file, downloading it once if needed. */
    suspend fun fetch(fileId: String): File? {
        val file = mediaFile(fileId)
        if (file.exists()) return file
        return try {
            val bytes = remote.download(_state.value.coupleId, safe(fileId))
            withContext(Dispatchers.IO) {
                val part = File(file.path + ".part")
                part.writeBytes(bytes)
                if (part.renameTo(file)) file else null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    /** Returns true when the phone and server agree. Never throws for network trouble. */
    suspend fun sync(): Boolean = network.withLock {
        val current = space
        if (current.isEmpty()) return@withLock false
        try {
            val waitingFiles = uploadFiles(current)
            val acknowledged = pushQueue(current, waitingFiles)
            var cursor = store.cursor(current)
            var seen: String?
            do {
                val page = remote.pull(cursor)
                seen = page.partnerSeen
                if (page.items.isNotEmpty()) {
                    cursor = page.items.maxOf { it.rev }
                    store.saveItems(current, page.items)
                    store.setCursor(current, cursor)
                }
            } while (page.items.size >= PAGE)
            local.withLock {
                // Removed only after the pull, so a change never flickers out of view.
                store.removeOps(current, acknowledged)
                if (current == space) {
                    _state.value = _state.value.copy(offline = false, partnerSeen = seen)
                    publish()
                }
            }
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (current == space) _state.value = _state.value.copy(offline = true)
            false
        }
    }

    private suspend fun uploadFiles(current: String): Set<String> {
        val waiting = mutableSetOf<String>()
        for (upload in store.uploads(current)) {
            val file = mediaFile(upload.fileId)
            if (!file.exists()) {
                store.removeUpload(current, upload.fileId)
                continue
            }
            try {
                remote.upload(_state.value.coupleId, upload.fileId, file, upload.mime)
                store.removeUpload(current, upload.fileId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Quota or network: keep the file and its record queued; send everything else.
                waiting += upload.fileId
            }
        }
        return waiting
    }

    private suspend fun pushQueue(current: String, waitingFiles: Set<String>): List<String> {
        val blocked = mutableSetOf<String>()
        val ready = store.ops(current).filter { op ->
            if (op.error != null && !op.waitingForUpdate) return@filter false
            if (waitingFiles.any { it in op.patch.toString() }) blocked += op.id
            op.id !in blocked
        }
        val done = mutableListOf<String>()
        for (batch in ready.chunked(BATCH)) {
            for (result in remote.push(batch)) {
                if (result.error == null) done += result.opId
                else store.failOp(current, result.opId, result.error)
            }
        }
        return done
    }

    private suspend fun publish() {
        val ops = store.ops(space)
        val map = LinkedHashMap<String, Item>()
        store.items(space).forEach { map[it.id] = it }
        ops.forEach { op ->
            if (op.error != null && !op.waitingForUpdate) return@forEach
            val old = map[op.id]
            map[op.id] = old?.copy(
                data = JsonObject(old.data + op.patch),
                deleted = op.deleted ?: old.deleted,
            ) ?: Item(
                id = op.id,
                kind = op.kind,
                data = op.patch,
                deleted = op.deleted ?: false,
                createdAt = Instant.now().toString(),
                slot = _state.value.slot,
            )
        }
        _state.value = _state.value.copy(
            items = map.values.toList(),
            pending = ops.filter { it.error == null }.map { it.id }.toSet(),
            failed = ops.count { it.error != null },
            loaded = true,
        )
    }

    companion object {
        const val PAGE = 500
        const val BATCH = 50
        private val fileName = Regex("[A-Za-z0-9-]{1,64}")

        /** File ids come from shared data, so they must never act as paths. */
        fun safe(fileId: String): String {
            require(fileName.matches(fileId)) { "bad file id" }
            return fileId
        }
    }
}
