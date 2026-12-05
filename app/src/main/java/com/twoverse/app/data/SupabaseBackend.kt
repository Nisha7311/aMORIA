package com.twoverse.app.data

import com.twoverse.app.data.sync.ContentRemote
import com.twoverse.app.data.sync.Notice
import com.twoverse.app.data.sync.Op
import com.twoverse.app.data.sync.OpResult
import com.twoverse.app.data.sync.Page
import com.twoverse.app.data.sync.Signal
import io.github.jan.supabase.storage.Storage
import io.github.jan.supabase.storage.storage
import io.ktor.http.ContentType
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import java.io.File
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.SignOutScope
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.Realtime
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.postgresChangeFlow
import io.github.jan.supabase.realtime.realtime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.util.UUID

class SupabaseBackend(url: String, anonKey: String) : Backend, ContentRemote, PreferencesRemote, SoundRemote {

    override suspend fun loadSounds(): String? {
        val id = currentUserId() ?: error("not signed in")
        val rows = client.postgrest.from("user_preferences").select { filter { eq("user_id", id) } }.data
        return ((Json.parseToJsonElement(rows) as JsonArray).firstOrNull()
            ?.let { (it as JsonObject)["sounds"] } as? JsonObject)?.toString()
    }

    override suspend fun saveSounds(document: String) {
        val id = currentUserId() ?: error("not signed in")
        client.postgrest.from("user_preferences").upsert(
            buildJsonObject {
                put("user_id", id)
                put("sounds", Json.parseToJsonElement(document))
            },
        )
    }

    override suspend fun loadPreferences(): String? {
        val id = currentUserId() ?: error("not signed in")
        val rows = client.postgrest.from("user_preferences").select { filter { eq("user_id", id) } }.data
        return (Json.parseToJsonElement(rows) as JsonArray).firstOrNull()
            ?.let { (it as JsonObject)["appearance"]?.toString() }
    }

    override suspend fun savePreferences(document: String) {
        val id = currentUserId() ?: error("not signed in")
        client.postgrest.from("user_preferences").upsert(
            buildJsonObject {
                put("user_id", id)
                put("appearance", Json.parseToJsonElement(document))
            },
        )
    }

    private val client: SupabaseClient = createSupabaseClient(url, anonKey) {
        install(Auth)
        install(Postgrest)
        install(Realtime)
        install(Storage)
    }

    private val wire = Json { ignoreUnknownKeys = true; explicitNulls = false }

    override suspend fun pull(since: Long): Page =
        wire.decodeFromString(client.postgrest.rpc("pull_items", buildJsonObject { put("p_since", since) }).data)

    override suspend fun push(ops: List<Op>): List<OpResult> =
        wire.decodeFromString(
            client.postgrest.rpc(
                "push_items",
                buildJsonObject { put("p_ops", wire.encodeToJsonElement(ListSerializer(Op.serializer()), ops)) },
            ).data,
        )

    override suspend fun upload(coupleId: String, fileId: String, file: File, mime: String) {
        val bytes = withContext(Dispatchers.IO) { file.readBytes() }
        client.storage.from(BUCKET).upload("$coupleId/$fileId", bytes) {
            upsert = true
            contentType = runCatching { ContentType.parse(mime) }.getOrDefault(ContentType.Application.OctetStream)
        }
    }

    override suspend fun download(coupleId: String, fileId: String): ByteArray =
        client.storage.from(BUCKET).downloadAuthenticated("$coupleId/$fileId")

    override suspend fun notices(after: Long): List<Notice> =
        wire.decodeFromString(
            client.postgrest.rpc("pull_notifications", buildJsonObject { put("p_after", after) }).data,
        )

    override suspend fun touchPresence() {
        client.postgrest.rpc("touch_presence")
    }

    override suspend fun registerDevice(token: String) {
        client.postgrest.rpc("register_device", buildJsonObject { put("p_token", token) })
    }

    override suspend fun unregisterDevice(token: String) {
        client.postgrest.rpc("unregister_device", buildJsonObject { put("p_token", token) })
    }

    override suspend fun sendSignal(callId: String, type: String, payload: JsonObject) {
        client.postgrest.rpc(
            "send_signal",
            buildJsonObject {
                put("p_call", callId)
                put("p_type", type)
                put("p_payload", payload)
            },
        )
    }

    override suspend fun signals(after: Long): List<Signal> =
        wire.decodeFromString(client.postgrest.rpc("pull_signals", buildJsonObject { put("p_after", after) }).data)

    override suspend fun restoreItems(itemsJson: String): Int =
        client.postgrest.rpc(
            "restore_items",
            buildJsonObject { put("p_items", Json.parseToJsonElement(itemsJson)) },
        ).decodeAs()

    override val session: Flow<SessionState> = client.auth.sessionStatus.map {
        when (it) {
            is SessionStatus.Initializing -> SessionState.LOADING
            is SessionStatus.Authenticated -> SessionState.SIGNED_IN
            is SessionStatus.NotAuthenticated -> SessionState.SIGNED_OUT
            is SessionStatus.RefreshFailure -> SessionState.OFFLINE
        }
    }.distinctUntilChanged()

    override suspend fun signUp(name: String, email: String, password: String): SignUpResult {
        client.auth.signUpWith(Email) {
            this.email = email
            this.password = password
            data = buildJsonObject { put("display_name", name) }
        }
        // With email confirmation enabled, sign-up returns no session yet.
        return if (client.auth.currentSessionOrNull() == null) {
            SignUpResult.CONFIRM_EMAIL
        } else {
            SignUpResult.SIGNED_IN
        }
    }

    override suspend fun signIn(email: String, password: String) {
        client.auth.signInWith(Email) {
            this.email = email
            this.password = password
        }
    }

    override suspend fun signOut() {
        try {
            client.auth.signOut()
        } catch (e: Exception) {
            // The server could not be told; still forget the session on this phone.
            client.auth.clearSession()
        }
    }

    override suspend fun fetchSnapshot(): Snapshot =
        client.postgrest.rpc("get_snapshot").decodeAs()

    override suspend fun createSpace(name: String) {
        client.postgrest.rpc("create_couple_space", buildJsonObject { put("p_name", name) })
    }

    override suspend fun createInvite(): Invite =
        client.postgrest.rpc("create_invite").decodeAs()

    override suspend fun redeemInvite(code: String): RedeemResult =
        RedeemResult.fromWire(
            client.postgrest.rpc("redeem_invite", buildJsonObject { put("p_code", code) })
                .decodeAs<String>(),
        )

    override suspend fun renameSpace(name: String) {
        client.postgrest.rpc("rename_couple_space", buildJsonObject { put("p_name", name) })
    }

    override suspend fun exportBackup(): String =
        client.postgrest.rpc("export_backup").data

    override suspend fun restoreBackup(document: String): Int =
        client.postgrest.rpc(
            "restore_backup",
            buildJsonObject { put("p_backup", Json.parseToJsonElement(document)) },
        ).decodeAs()

    override fun currentUserId(): String? = client.auth.currentSessionOrNull()?.user?.id

    fun currentEmail(): String = client.auth.currentSessionOrNull()?.user?.email.orEmpty()

    /** Proves the person holding the phone knows this account's password. */
    suspend fun confirmPassword(password: String) {
        val address = currentEmail().ifEmpty { error("not signed in") }
        signIn(address, password)
    }

    /** Returns false if the name changed elsewhere since it was shown. */
    suspend fun updateName(name: String, expected: String): Boolean =
        client.postgrest.rpc(
            "set_display_name",
            buildJsonObject {
                put("p_name", name)
                put("p_current", expected)
            },
        ).decodeAs<String>() == "ok"

    /** Names the partner for both phones. False if it changed elsewhere meanwhile. */
    suspend fun setPartnerNickname(nickname: String, expected: String): Boolean =
        client.postgrest.rpc(
            "set_partner_nickname",
            buildJsonObject {
                put("p_nickname", nickname)
                put("p_expected", expected)
            },
        ).decodeAs<String>() == "ok"

    suspend fun changePassword(password: String) {
        client.auth.updateUser { this.password = password }
        // Anyone else signed in to this account is signed out.
        client.auth.signOut(SignOutScope.OTHERS)
    }

    private companion object {
        const val BUCKET = "media"
    }

    override fun changes(): Flow<Unit> = channelFlow {
        // A fresh topic per subscription avoids reusing a channel that is still closing.
        val channel = client.channel("shared-${UUID.randomUUID()}")
        listOf("activity_log", "items", "notifications", "call_signals", "partner_names").forEach { name ->
            val actions = channel.postgresChangeFlow<PostgresAction>(schema = "public") { table = name }
            launch { actions.collect { send(Unit) } }
        }
        // Each (re)connection triggers a refetch, covering anything missed while offline.
        launch {
            channel.status.collect {
                if (it == io.github.jan.supabase.realtime.RealtimeChannel.Status.SUBSCRIBED) send(Unit)
            }
        }
        try {
            channel.subscribe()
            kotlinx.coroutines.awaitCancellation()
        } finally {
            withContext(NonCancellable) { client.realtime.removeChannel(channel) }
        }
    }
}
