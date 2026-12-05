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

class SchedulerDbTest {
    companion object {
        private lateinit var pg: EmbeddedPostgres

        @BeforeClass @JvmStatic
        fun start() {
            pg = EmbeddedPostgres.start()
            pg.postgresDatabase.connection.use { c ->
                c.createStatement().use { it.execute(SchedulerDbTest::class.java.getResource("/supabase_stub.sql")!!.readText()) }
                File(System.getProperty("migrations.dir")).listFiles()!!.filter { it.extension == "sql" }
                    .sortedBy { it.name }.forEach { f -> c.createStatement().use { it.execute(f.readText()) } }
            }
        }

        @AfterClass @JvmStatic
        fun stop() = pg.close()
    }

    private lateinit var alice: UUID
    private lateinit var bob: UUID

    @Before
    fun couple() {
        // Earlier tests' bills and reminders must not ring in this one.
        owner { it.createStatement().execute("delete from public.couple_spaces") }
        alice = newUser("Alice")
        bob = newUser("Bob")
        alice.value("select public.create_couple_space('W')")
        assertEquals("joined", bob.value("select public.redeem_invite(?)", alice.value("select public.create_invite() ->> 'code'")!!))
    }

    private fun <T> owner(block: (Connection) -> T): T = pg.postgresDatabase.connection.use(block)

    private fun newUser(name: String): UUID {
        val id = UUID.randomUUID()
        owner { c ->
            c.prepareStatement("insert into auth.users values (?, jsonb_build_object('display_name', ?::text))").use {
                it.setObject(1, id); it.setString(2, name); it.executeUpdate()
            }
        }
        return id
    }

    private fun UUID.value(sql: String, vararg args: Any): String? = owner { c ->
        c.createStatement().use {
            it.execute("select set_config('request.jwt.claim.sub', '$this', false)")
            it.execute("set role authenticated")
        }
        c.prepareStatement(sql).use { st ->
            args.forEachIndexed { i, a -> st.setObject(i + 1, a) }
            st.executeQuery().use { if (it.next()) it.getString(1) else null }
        }
    }

    private fun text(sql: String): String? = owner { c ->
        c.createStatement().executeQuery(sql).use { if (it.next()) it.getString(1) else null }
    }

    private fun UUID.push(id: UUID, kind: String, patch: String, deleted: Boolean? = null): String? {
        val op = """[{"op_id":"${UUID.randomUUID()}","id":"$id","kind":"$kind","patch":$patch${deleted?.let { ",\"deleted\":$it" } ?: ""}}]"""
        return value("select public.push_items(?::jsonb) #>> '{0,error}'", op)
    }

    private fun run(at: String) = text("select public.run_due_reminders('$at')")!!.toInt()
    private fun targets(user: UUID) = user.value("select coalesce(string_agg(target, ';' order by id), '') from public.notifications where type = 'reminder'")!!
    private fun stable(vararg parts: Any) = UUID.nameUUIDFromBytes(parts.joinToString(":").toByteArray())

    /** Records are made "long ago" so test times in the past count as due. */
    private fun backdate() = owner { it.createStatement().execute("update public.items set created_at = '2026-01-01', updated_at = '2026-01-01'") }

    @Test
    fun theDatabaseAndAppDeriveTheSameIds() {
        listOf("payment:abc:2026-12", "nudgelog:x:2026-12-05:2", "cycle:é:1").forEach {
            assertEquals(UUID.nameUUIDFromBytes(it.toByteArray()).toString(), text("select public.stable_id('$it')::text"))
        }
    }

    @Test
    fun billsRingBothOnceInTheirOwnTimeZone() {
        val bill = UUID.randomUUID()
        alice.push(bill, "recurring", """{"name":"Amma","amount":1500000,"freq":"monthly","day":25,"time":"08:00","tz":"Asia/Kolkata","start":"2026-12-01","enabled":true}""")
        backdate()
        assertEquals(0, run("2026-12-25 02:29:00+00"))
        assertEquals(2, run("2026-12-25 02:30:00+00"))
        assertEquals(0, run("2026-12-25 02:31:00+00"))
        assertEquals("pay|$bill|2026-12|2026-12-25", targets(bob))
        assertTrue(bob.value("select body from public.notifications limit 1")!!.startsWith("Amma – ₹15,000.00 is due"))
    }

    @Test
    fun snoozeRingsNextDayAndPaidStopsEverything() {
        val bill = UUID.randomUUID()
        alice.push(bill, "recurring", """{"name":"Wi-Fi","amount":60000,"freq":"monthly","day":25,"time":"08:00","tz":"UTC","start":"2026-12-01"}""")
        backdate()
        assertEquals(2, run("2026-12-25 08:00:00+00"))
        val cycle = stable("cycle", bill, "2026-12")
        bob.push(cycle, "cycle", """{"recurring":"$bill","cycle":"2026-12","snoozedTo":"2026-12-26"}""")
        assertEquals(0, run("2026-12-25 12:00:00+00"))
        assertEquals(2, run("2026-12-26 08:00:00+00"))
        bob.push(cycle, "cycle", """{"snoozedTo":"2026-12-27"}""")
        assertEquals(2, run("2026-12-27 08:01:00+00"))
        val payment = stable("payment", bill, "2026-12")
        bob.push(cycle, "cycle", """{"snoozedTo":"2026-12-28"}""")
        alice.push(payment, "txn", """{"type":"expense","amount":60000,"recurring":"$bill","cycle":"2026-12","paidAt":1,"paidBy":1,"date":"2026-12-27"}""")
        assertEquals(0, run("2026-12-28 08:00:00+00"))
        // The next month is a new cycle.
        assertEquals(2, run("2027-01-25 08:00:00+00"))
    }

    @Test
    fun twoPaidTapsMakeOneExpenseAndKeepTheFirst() {
        val payment = UUID.randomUUID()
        alice.push(payment, "txn", """{"type":"expense","amount":100,"paidAt":1,"paidBy":1,"date":"2026-12-25"}""")
        assertEquals(null, bob.push(payment, "txn", """{"type":"expense","amount":999,"paidAt":2,"paidBy":2,"date":"2026-12-26"}""", false))
        assertEquals("1", bob.value("select count(*) from public.items where kind = 'txn'"))
        assertEquals("1/1/100/2026-12-25", bob.value("select concat_ws('/', data ->> 'paidAt', data ->> 'paidBy', data ->> 'amount', data ->> 'date') from public.items"))
    }

    @Test
    fun nudgesReachTheChosenPersonAndRespectDoneSnoozeAndPause() {
        val nudge = UUID.randomUUID()
        alice.push(nudge, "nudge", """{"message":"Drink water.","emoji":"💧","to":2,"date":"2026-12-07","time":"11:00","tz":"UTC","repeat":"daily"}""")
        backdate()
        assertEquals(1, run("2026-12-07 11:00:00+00"))
        assertEquals("", targets(alice))
        assertEquals("Alice", bob.value("select title from public.notifications where type = 'reminder'"))
        val log = stable("nudgelog", nudge, "2026-12-07", 2)
        val until = java.time.Instant.parse("2026-12-07T11:10:00Z").toEpochMilli()
        bob.push(log, "nudgelog", """{"snoozeUntil":$until,"snoozes":1}""")
        assertEquals(0, run("2026-12-07 11:05:00+00"))
        assertEquals(1, run("2026-12-07 11:10:00+00"))
        assertTrue(targets(bob).endsWith("nudge|$nudge|2026-12-07|2|1"))
        bob.push(stable("nudgelog", nudge, "2026-12-08", 2), "nudgelog", """{"done":true}""")
        assertEquals(0, run("2026-12-08 11:00:00+00"))
        // An outage of under half a day delays; a longer one is skipped.
        assertEquals(1, run("2026-12-09 20:00:00+00"))
        assertEquals(0, run("2026-12-11 02:00:00+00"))
        alice.push(nudge, "nudge", """{"enabled":false}""")
        backdate()
        assertEquals(0, run("2026-12-12 11:00:00+00"))
    }

    @Test
    fun onlyTheSenderCanChangeOrDeleteAReminder() {
        val nudge = UUID.randomUUID()
        alice.push(nudge, "nudge", """{"message":"mine"}""")
        assertTrue(bob.push(nudge, "nudge", """{"message":"theirs"}""")!!.contains("not_owner"))
        assertTrue(bob.push(nudge, "nudge", "{}", true)!!.contains("not_owner"))
        assertEquals("mine", bob.value("select data ->> 'message' from public.items"))
        assertThrows(SQLException::class.java) { bob.value("select public.run_due_reminders(now())") }
    }

    private fun UUID.names() = value(
        "select string_agg((m ->> 'display_name') || '=' || (m ->> 'account_name'), ',' order by m ->> 'slot') " +
            "from jsonb_array_elements(public.get_snapshot() -> 'members') m",
    )

    @Test
    fun partnerNicknamesAreSharedAndAccountNamesNeverChange() {
        assertEquals("ok", alice.value("select public.set_partner_nickname('My King 👑', '')"))
        assertEquals("ok", bob.value("select public.set_partner_nickname('My Queen ❤️', '')"))
        listOf(alice, bob).forEach { assertEquals("My Queen ❤️=Alice,My King 👑=Bob", it.names()) }
        assertEquals("Alice,Bob", alice.value("select string_agg(display_name, ',' order by display_name) from public.profiles"))
        // An edit based on an old value is refused.
        assertEquals("stale", alice.value("select public.set_partner_nickname('Other', '')"))
        assertEquals("ok", alice.value("select public.set_partner_nickname('', 'My King 👑')"))
        assertEquals("My Queen ❤️=Alice,Bob=Bob", bob.names())
        alice.value("select public.create_couple_space('x')")
        val outsider = newUser("Eve")
        assertThrows(SQLException::class.java) { outsider.value("select public.set_partner_nickname('hi', '')") }
        assertEquals("0", outsider.value("select count(*) from public.partner_names"))
        assertThrows(SQLException::class.java) { bob.value("update public.partner_names set nickname = 'x' returning 1") }
        assertThrows(SQLException::class.java) { bob.value("select public.set_partner_nickname(repeat('x', 41), '')") }
        // Notifications use the shared name.
        alice.push(UUID.randomUUID(), "message", """{"text":"yo"}""")
        assertEquals("My Queen ❤️", bob.value("select title from public.notifications order by id desc limit 1"))
    }
}
