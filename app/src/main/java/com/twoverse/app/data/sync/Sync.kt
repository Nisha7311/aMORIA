package com.twoverse.app.data.sync

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import java.io.File

/** One shared record of any module. [rev] is 0 until the server has it. */
@Serializable
data class Item(
    val id: String,
    val kind: String,
    val data: JsonObject,
    val deleted: Boolean = false,
    val restored: Boolean = false,
    val rev: Long = 0,
    /** Revision at creation; unlike [rev] it does not move when edited or pinned. */
    @SerialName("created_rev") val createdRev: Long = 0,
    @SerialName("created_at") val createdAt: String,
    /** Which partner made it: 1 or 2. */
    val slot: Int = 0,
)

/** A change waiting to reach the server. */
@Serializable
data class Op(
    @SerialName("op_id") val opId: String,
    val id: String,
    val kind: String,
    val patch: JsonObject,
    val deleted: Boolean? = null,
    val error: String? = null,
)

@Serializable
data class OpResult(@SerialName("op_id") val opId: String, val error: String? = null)

/** Refused only because the server lacks a newer database script; worth sending again. */
val Op.waitingForUpdate: Boolean get() = error?.contains("items_kind_check") == true

@Serializable
data class Page(val items: List<Item>, @SerialName("partner_seen") val partnerSeen: String? = null)

@Serializable
data class Notice(val id: Long, val type: String, val title: String, val body: String, val target: String)

@Serializable
data class Signal(
    val id: Long,
    @SerialName("call_id") val callId: String,
    val type: String,
    val payload: JsonObject,
    val age: Int = 0,
)

/** The server operations behind shared content. */
interface ContentRemote {
    suspend fun pull(since: Long): Page
    suspend fun push(ops: List<Op>): List<OpResult>
    suspend fun upload(coupleId: String, fileId: String, file: File, mime: String)
    suspend fun download(coupleId: String, fileId: String): ByteArray
    suspend fun notices(after: Long): List<Notice>
    suspend fun touchPresence()
    suspend fun registerDevice(token: String)
    suspend fun unregisterDevice(token: String)
    suspend fun sendSignal(callId: String, type: String, payload: JsonObject)
    suspend fun signals(after: Long): List<Signal>
    suspend fun restoreItems(itemsJson: String): Int
}

data class Upload(val fileId: String, val mime: String)

/** Device storage for one account in one world, identified by [space]. */
interface ItemStore {
    suspend fun items(space: String): List<Item>
    suspend fun saveItems(space: String, items: List<Item>)
    suspend fun cursor(space: String): Long
    suspend fun setCursor(space: String, cursor: Long)
    suspend fun ops(space: String): List<Op>
    suspend fun addOp(space: String, op: Op)
    suspend fun removeOps(space: String, opIds: List<String>)
    suspend fun failOp(space: String, opId: String, error: String)
    suspend fun uploads(space: String): List<Upload>
    suspend fun addUpload(space: String, upload: Upload)
    suspend fun removeUpload(space: String, fileId: String)
    suspend fun wipe(space: String)
}
