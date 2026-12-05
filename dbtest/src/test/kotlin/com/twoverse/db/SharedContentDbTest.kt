package com.twoverse.db

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres
import org.junit.AfterClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import java.io.File
import java.sql.Connection
import java.sql.SQLException
import java.util.UUID

class SharedContentDbTest {
    companion object {
        private lateinit var pg: EmbeddedPostgres

        @BeforeClass @JvmStatic
        fun start() {
            pg = EmbeddedPostgres.start()
            pg.postgresDatabase.connection.use { c ->
                val stub = SharedContentDbTest::class.java.getResource("/supabase_stub.sql")!!.readText()
                c.createStatement().use { it.execute(stub.replace("create role", "create role")) }
                File(System.getProperty("migrations.dir")).listFiles()!!.filter { it.extension == "sql" }
                    .sortedBy { it.name }.forEach { f -> c.createStatement().use { it.execute(f.readText()) } }
            }
        }

        @AfterClass @JvmStatic
        fun stop() = pg.close()
    }

    private lateinit var alice: UUID
    private lateinit var bob: UUID
    private lateinit var eve: UUID

    @Before
    fun couple() {
        alice = newUser("Alice")
        bob = newUser("Bob")
        eve = newUser("Eve")
        alice.value("select public.create_couple_space('W')")
        val code = alice.value("select public.create_invite() ->> 'code'")!!
        assertEquals("joined", bob.value("select public.redeem_invite(?)", code))
        eve.value("select public.create_couple_space('Other')")
    }

    private fun newUser(name: String): UUID {
        val id = UUID.randomUUID()
        pg.postgresDatabase.connection.use { c ->
            c.prepareStatement("insert into auth.users values (?, jsonb_build_object('display_name', ?::text))").use {
                it.setObject(1, id); it.setString(2, name); it.executeUpdate()
            }
        }
        return id
    }

    private fun <T> asRole(user: UUID?, role: String = "authenticated", block: (Connection) -> T): T =
        pg.postgresDatabase.connection.use { c ->
            c.createStatement().use {
                it.execute("select set_config('request.jwt.claim.sub', '${user ?: ""}', false)")
                it.execute("set role $role")
            }
            block(c)
        }

    private fun UUID.value(sql: String, vararg args: Any): String? = asRole(this) { c ->
        c.prepareStatement(sql).use { st ->
            args.forEachIndexed { i, a -> st.setObject(i + 1, a) }
            st.executeQuery().use { if (it.next()) it.getString(1) else null }
        }
    }

    private fun op(id: UUID, kind: String, patch: String, deleted: Boolean? = null, opId: UUID = UUID.randomUUID()) =
        """{"op_id":"$opId","id":"$id","kind":"$kind","patch":$patch${deleted?.let { ",\"deleted\":$it" } ?: ""}}"""

    /** Returns the error of the single operation, or null when accepted. */
    private fun UUID.push(op: String) = value("select public.push_items(?::jsonb) #>> '{0,error}'", "[$op]")

    private fun UUID.field(id: UUID, expression: String) =
        value("select $expression from public.items where id = ?", id)

    private fun UUID.notices() = value("select coalesce(string_agg(type, ',' order by id), '') from public.notifications")

    @Test
    fun bothPartnersSeeRecordsAndFieldEditsMerge() {
        val id = UUID.randomUUID()
        assertEquals(null, alice.push(op(id, "task", """{"title":"Wifi","assignee":0,"done":false}""")))
        assertEquals(null, bob.push(op(id, "task", """{"done":true}""")))
        assertEquals(null, alice.push(op(id, "task", """{"title":"Pay Wi-Fi"}""")))
        assertEquals("Pay Wi-Fi/true", bob.field(id, "concat(data ->> 'title', '/', data ->> 'done')"))
        assertEquals("1", alice.value("select jsonb_array_length(public.pull_items(0) -> 'items')"))
        assertEquals("1", bob.value("select public.pull_items(0) #>> '{items,0,slot}'"))
        assertEquals("2", alice.value("select count(*) from public.item_history"))
    }

    @Test
    fun retriesDoNotApplyTwice() {
        val id = UUID.randomUUID()
        val first = op(id, "txn", """{"type":"expense","amount":100,"category":"Food"}""")
        alice.push(first)
        val rev = alice.field(id, "rev")
        assertEquals(null, alice.push(first))
        assertEquals(rev, alice.field(id, "rev"))
        assertEquals("expense", bob.notices())
        assertEquals("Expense added: Food 1.00", bob.value("select body from public.notifications"))
    }

    @Test
    fun onlyTheSenderMayChangeOrDeleteAMessage() {
        val id = UUID.randomUUID()
        alice.push(op(id, "message", """{"text":"Miss you!","style":"love"}"""))
        val created = alice.field(id, "created_rev")
        assertTrue(bob.push(op(id, "message", """{"text":"forged"}"""))!!.contains("not_owner"))
        assertTrue(bob.push(op(id, "message", "{}", deleted = true))!!.contains("not_owner"))
        assertEquals(null, bob.push(op(id, "message", """{"pinned":true}""")))
        assertEquals("Miss you!", bob.field(id, "data ->> 'text'"))
        assertEquals(created, bob.field(id, "created_rev"))
        assertEquals("love", bob.notices())
        assertEquals("pinned", alice.notices())
    }

    @Test
    fun oneBadOperationDoesNotBlockOthers() {
        val good = UUID.randomUUID()
        val result = alice.value(
            "select public.push_items(?::jsonb)::text",
            "[${op(UUID.randomUUID(), "nonsense", "{}")},${op(good, "memory", """{"title":"Beach"}""")}]",
        )!!
        assertTrue(result.contains("items_kind_check"))
        assertEquals("memory", alice.field(good, "kind"))
    }

    @Test
    fun notificationsGoOnlyToTheRightPerson() {
        alice.push(op(UUID.randomUUID(), "task", """{"title":"mine","assignee":1}"""))
        assertEquals("", bob.notices())
        alice.push(op(UUID.randomUUID(), "task", """{"title":"yours","assignee":2}"""))
        alice.push(op(UUID.randomUUID(), "task", """{"title":"r","assignee":0,"reminder":true}"""))
        listOf("event", "memory", "goal", "progress").forEach { alice.push(op(UUID.randomUUID(), it, """{"title":"x"}""")) }
        assertEquals("task,reminder,event,memory,goal,goal", bob.notices())
        assertEquals("", alice.notices())
        assertEquals("", eve.notices())
        assertEquals("6", bob.value("select jsonb_array_length(public.pull_notifications(0))"))
    }

    @Test
    fun outsidersSeeAndChangeNothing() {
        val id = UUID.randomUUID()
        alice.push(op(id, "message", """{"text":"private"}"""))
        alice.value("select public.send_signal(?, 'offer', '{\"sdp\":\"x\"}')", UUID.randomUUID())
        listOf("items", "item_history", "notifications", "call_signals").forEach {
            assertEquals(it, "0", eve.value("select count(*) from public.$it"))
        }
        // The same id in another world is a different record and touches nothing.
        eve.push(op(id, "message", """{"text":"mine"}"""))
        assertEquals("private", bob.field(id, "data ->> 'text'"))
        listOf(
            "update public.items set data = '{}' returning 1",
            "delete from public.items returning 1",
            "select token from public.device_tokens",
            "select public.notify_partner(gen_random_uuid(), gen_random_uuid(), 'a', 'b', 'c', null)",
        ).forEach { assertThrows(it, SQLException::class.java) { bob.value(it) } }
        assertThrows(SQLException::class.java) { asRole(null, "anon") { c -> c.createStatement().executeQuery("select public.pull_items(0)") } }
    }

    @Test
    fun signalsReachOnlyThePartner() {
        val call = UUID.randomUUID()
        alice.value("select public.send_signal(?, 'offer', '{\"sdp\":\"x\",\"video\":true}')", call)
        assertEquals("1", bob.value("select jsonb_array_length(public.pull_signals(0))"))
        assertEquals("0", alice.value("select jsonb_array_length(public.pull_signals(0))"))
        assertEquals("Incoming video call", bob.value("select body from public.notifications"))
    }

    @Test
    fun mediaIsLimitedToTheOwnCouple() {
        val couple = alice.value("select public.my_couple_id()::text")!!
        alice.value("insert into storage.objects (bucket_id, name) values ('media', ?) returning 1", "$couple/file1")
        assertEquals("1", bob.value("select count(*) from storage.objects where name like ?", "$couple/%"))
        assertEquals("0", eve.value("select count(*) from storage.objects where name like ?", "$couple/%"))
        assertThrows(SQLException::class.java) {
            eve.value("insert into storage.objects (bucket_id, name) values ('media', ?) returning 1", "$couple/evil")
        }
        assertEquals(null, bob.value("delete from storage.objects returning 1"))
    }

    @Test
    fun restoreAddsOnceAndNeverOverwrites() {
        val kept = UUID.randomUUID()
        alice.push(op(kept, "memory", """{"title":"current"}"""))
        val added = UUID.randomUUID()
        val items = """[{"id":"$kept","kind":"memory","data":{"title":"old"},"slot":1},
            {"id":"$added","kind":"message","data":{"text":"hi"},"slot":2,"created_at":"2026-01-01T00:00:00Z"}]"""
        assertEquals("1", bob.value("select public.restore_items(?::jsonb)", items))
        assertEquals("0", bob.value("select public.restore_items(?::jsonb)", items))
        assertEquals("current", alice.field(kept, "data ->> 'title'"))
        assertEquals("true", alice.value("select restored::text from public.items where id = ?", added))
        assertEquals(bob.toString(), alice.field(added, "created_by"))
    }

    @Test
    fun callHistoryIsSharedAndRingingReachesTheCaller() {
        val call = UUID.randomUUID()
        assertEquals(null, alice.push(op(call, "call", """{"from":1,"video":true}""")))
        assertEquals(null, bob.push(op(call, "call", """{"outcome":"answered","seconds":42}""")))
        assertEquals("1/answered/42", alice.field(call, "concat_ws('/', data ->> 'from', data ->> 'outcome', data ->> 'seconds')"))
        assertEquals("0", eve.value("select count(*) from public.items"))
        bob.value("select public.send_signal(?, 'ringing', '{}')", call)
        assertEquals("ringing", alice.value("select public.pull_signals(0) #>> '{0,type}'"))
    }

    @Test
    fun appearanceIsPrivateToItsOwnAccount() {
        alice.value("insert into public.user_preferences (appearance) values ('{\"themeId\":\"rose_pink\"}') returning 1")
        bob.value("insert into public.user_preferences (appearance) values ('{\"themeId\":\"royal_blue\"}') returning 1")
        assertEquals("rose_pink", alice.value("select string_agg(appearance ->> 'themeId', ',') from public.user_preferences"))
        assertEquals("royal_blue", bob.value("select string_agg(appearance ->> 'themeId', ',') from public.user_preferences"))
        assertEquals(null, bob.value("update public.user_preferences set appearance = '{}' where user_id = ? returning 1", alice))
        assertThrows(SQLException::class.java) { bob.value("insert into public.user_preferences (user_id, appearance) values (?, '{}') returning 1", eve) }
        assertEquals("rose_pink", alice.value("select appearance ->> 'themeId' from public.user_preferences"))
    }

    @Test
    fun soundChoicesArePrivateAndNeedNoAppearanceFirst() {
        alice.value("insert into public.user_preferences (sounds) values ('{\"updatedAt\":1}') returning 1")
        assertEquals("{}", alice.value("select appearance::text from public.user_preferences"))
        assertEquals("0", bob.value("select count(*) from public.user_preferences"))
        assertEquals(null, bob.value("update public.user_preferences set sounds = '{}' where user_id = ? returning 1", alice))
        assertThrows(SQLException::class.java) { alice.value("update public.user_preferences set sounds = '[]' returning 1") }
    }

    @Test
    fun deviceTokenMovesWithTheSignedInUser() {
        alice.value("select public.register_device('token-0123456789')")
        bob.value("select public.register_device('token-0123456789')")
        alice.value("select public.unregister_device('token-0123456789')")
        pg.postgresDatabase.connection.use { c ->
            val rs = c.createStatement().executeQuery("select user_id::text from public.device_tokens where token = 'token-0123456789'")
            assertTrue(rs.next())
            assertEquals(bob.toString(), rs.getString(1))
        }
    }
}
