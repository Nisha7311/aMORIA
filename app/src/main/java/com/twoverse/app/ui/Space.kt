package com.twoverse.app.ui

import android.widget.Toast
import com.twoverse.app.TwoVerseApp
import com.twoverse.app.data.Snapshot
import com.twoverse.app.domain.AppearancePrefs
import com.twoverse.app.data.sync.Item
import com.twoverse.app.data.sync.SpaceState
import com.twoverse.app.domain.Chat
import com.twoverse.app.domain.SharedFile
import com.twoverse.app.domain.newId
import com.twoverse.app.domain.patchOf
import com.twoverse.app.domain.stableId
import com.twoverse.app.notify.SyncWorker
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject

/** What every screen needs: the shared data, who we are, and how to change it. */
class Space(
    val app: TwoVerseApp,
    val snapshot: Snapshot,
    val state: SpaceState,
    val navigate: (String) -> Unit,
) {
    val items get() = state.items
    val mySlot get() = snapshot.me?.slot ?: 0
    val myName get() = snapshot.me?.displayName.orEmpty()
    val partnerName get() = snapshot.partner?.displayName ?: "Partner"
    val currency get() = app.settings.currency

    fun nameOf(slot: Long) = when (slot.toInt()) {
        mySlot -> myName
        snapshot.partner?.slot -> partnerName
        else -> "Both"
    }

    /** "Both", "Me", partner: the choices for assigning something. */
    val people: List<Pair<String, String>>
        get() = listOf("0" to "Both", "$mySlot" to "Me", "${snapshot.partner?.slot ?: 0}" to partnerName).distinctBy { it.first }

    /** Saves on the phone immediately, then synchronises. Editing sends only changed fields. */
    fun save(kind: String, patch: JsonObject, existing: Item? = null, id: String = existing?.id ?: newId(), deleted: Boolean? = null) {
        val changes = if (existing == null) patch else JsonObject(patch.filter { existing.data[it.key] != it.value })
        if (existing != null && changes.isEmpty() && deleted == null) return
        app.scope.launch {
            app.engine.write(kind, id, changes, deleted)
            SyncWorker.soon(app)
            app.syncAndNotify()
        }
    }

    fun delete(item: Item) = save(item.kind, patchOf(), item, deleted = true)

    fun send(text: String, style: String = "normal", file: SharedFile? = null, replyTo: String? = null, voiceSeconds: Int = 0) {
        val body = text.trim().take(4000)
        if (body.isEmpty() && file == null) return
        val fields = mutableListOf<Pair<String, Any?>>("text" to body, "style" to style, "at" to System.currentTimeMillis())
        if (file != null) fields += "file" to file.toJson()
        if (replyTo != null) fields += "replyTo" to replyTo
        if (voiceSeconds > 0) fields += "voice" to voiceSeconds
        save("message", patchOf(*fields.toTypedArray()))
    }

    fun react(message: Item, emoji: String) {
        val id = stableId("reaction", message.id, mySlot)
        val old = items.firstOrNull { it.id == id }
        val same = old != null && !old.deleted && old.data["emoji"] == patchOf("e" to emoji)["e"]
        save("reaction", patchOf("message" to message.id, "emoji" to emoji), old, id, deleted = same)
    }

    fun markRead() {
        val latest = Chat.latestFrom(items, mySlot)
        val mine = Chat.receipt(items, state.coupleId, mySlot)
        val field = if (app.settings.readReceipts) "read" else "seen"
        if (latest > 0 && latest > (mine?.data?.get(field)?.toString()?.toLongOrNull() ?: 0)) {
            save("receipt", patchOf(field to latest, "delivered" to latest), mine, stableId("receipt", state.coupleId, mySlot))
        }
    }

    /** Changes only the signed-in account's appearance. */
    fun setAppearance(next: AppearancePrefs) {
        app.appearance.update(next)
        app.scope.launch { app.appearance.sync(snapshot.userId) }
    }

    fun toast(message: String) = Toast.makeText(app, message, Toast.LENGTH_LONG).show()
}
