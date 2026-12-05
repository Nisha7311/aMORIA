package com.twoverse.db

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres
import org.junit.AfterClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import java.io.File
import java.sql.Connection
import java.sql.SQLException
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class CoupleLinkingDbTest {

    companion object {
        private lateinit var pg: EmbeddedPostgres

        @BeforeClass @JvmStatic
        fun start() {
            pg = EmbeddedPostgres.start()
            pg.postgresDatabase.connection.use { c ->
                val stub = CoupleLinkingDbTest::class.java.getResource("/supabase_stub.sql")!!.readText()
                c.createStatement().use { it.execute(stub) }
                File(System.getProperty("migrations.dir")).listFiles()!!
                    .filter { it.extension == "sql" }
                    .sortedBy { it.name }
                    .forEach { file -> c.createStatement().use { it.execute(file.readText()) } }
            }
        }

        @AfterClass @JvmStatic
        fun stop() = pg.close()
    }

    private lateinit var alice: UUID
    private lateinit var bob: UUID
    private lateinit var eve: UUID

    @Before
    fun users() {
        alice = newUser("Alice")
        bob = newUser("Bob")
        eve = newUser("Eve")
    }

    private fun newUser(name: String): UUID {
        val id = UUID.randomUUID()
        pg.postgresDatabase.connection.use { c ->
            c.prepareStatement("insert into auth.users values (?, jsonb_build_object('display_name', ?::text))").use {
                it.setObject(1, id)
                it.setString(2, name)
                it.executeUpdate()
            }
        }
        return id
    }

    /** Runs [block] with the privileges and identity a signed-in app user has. */
    private fun <T> asUser(user: UUID?, role: String = "authenticated", block: (Connection) -> T): T =
        pg.postgresDatabase.connection.use { c ->
            c.createStatement().use {
                it.execute("select set_config('request.jwt.claim.sub', '${user ?: ""}', false)")
                it.execute("set role $role")
            }
            block(c)
        }

    private fun Connection.value(sql: String, vararg args: Any): String? =
        prepareStatement(sql).use { st ->
            args.forEachIndexed { i, a -> st.setObject(i + 1, a) }
            st.executeQuery().use { if (it.next()) it.getString(1) else null }
        }

    private fun UUID.value(sql: String, vararg args: Any): String? =
        asUser(this) { it.value(sql, *args) }

    private fun createSpace(user: UUID, name: String = "Our World") =
        user.value("select public.create_couple_space(?)", name)!!

    private fun invite(user: UUID) = user.value("select public.create_invite() ->> 'code'")!!

    private fun redeem(user: UUID, code: String) = user.value("select public.redeem_invite(?)", code)

    private fun pair() {
        createSpace(alice)
        assertEquals("joined", redeem(bob, invite(alice)))
    }

    @Test
    fun partnersSeeTheSameSpaceMembersAndHistory() {
        pair()
        listOf(alice, bob).forEach { user ->
            assertEquals("2", user.value("select count(*) from public.couple_members"))
            assertEquals("2", user.value("select count(*) from public.profiles"))
            assertEquals("2", user.value("select count(*) from public.activity_log"))
            assertEquals("2", user.value("select jsonb_array_length(public.get_snapshot() -> 'members')"))
        }
        assertEquals(
            alice.value("select public.get_snapshot() #>> '{couple,id}'"),
            bob.value("select public.get_snapshot() #>> '{couple,id}'"),
        )
    }

    @Test
    fun bothPartnersCanRenameAndItIsAudited() {
        pair()
        bob.value("select public.rename_couple_space('Moon Castle')")
        assertEquals("Moon Castle", alice.value("select name from public.couple_spaces"))
        assertEquals(
            bob.toString(),
            alice.value("select actor_id from public.activity_log order by id desc limit 1"),
        )
    }

    @Test
    fun outsiderSeesNothingOfAnotherCouple() {
        pair()
        assertEquals("0", eve.value("select count(*) from public.couple_spaces"))
        assertEquals("0", eve.value("select count(*) from public.couple_members"))
        assertEquals("0", eve.value("select count(*) from public.activity_log"))
        assertEquals("1", eve.value("select count(*) from public.profiles"))
    }

    @Test
    fun clientsCannotWriteTablesOrReadInvites() {
        createSpace(alice)
        invite(alice)
        val forbidden = listOf(
            "insert into public.couple_members select id, '$eve', 2 from public.couple_spaces returning 1",
            "insert into public.activity_log (couple_id, action, summary) select id, 'x', 'x' from public.couple_spaces returning 1",
            "delete from public.activity_log returning 1",
            "update public.couple_spaces set name = 'x' returning 1",
            "select code from public.couple_invites",
            "delete from public.invite_attempts returning 1",
            "select public.handle_new_user()",
        )
        forbidden.forEach { sql -> assertThrows(sql, SQLException::class.java) { alice.value(sql) } }
    }

    @Test
    fun anonymousCallersAreRefused() {
        listOf(
            "select public.get_snapshot()",
            "select public.create_couple_space('x')",
            "select public.redeem_invite('ABCDEFGHJK')",
            "select count(*) from public.profiles",
        ).forEach { sql ->
            assertThrows(sql, SQLException::class.java) { asUser(null, "anon") { it.value(sql) } }
        }
    }

    @Test
    fun eachAccountChangesOnlyItsOwnNameAndItIsRecorded() {
        pair()
        // Direct writes are refused, for the other person and for oneself.
        listOf(alice to bob, alice to alice).forEach { (who, target) ->
            assertThrows(SQLException::class.java) {
                who.value("update public.profiles set display_name = 'Hacked' where id = ? returning 1", target)
            }
        }
        assertEquals("ok", alice.value("select public.set_display_name(' Ally ', 'Alice')"))
        listOf(alice, bob).forEach { viewer ->
            assertEquals("Ally,Bob", viewer.value(
                "select string_agg(m ->> 'display_name', ',' order by m ->> 'slot') " +
                    "from jsonb_array_elements(public.get_snapshot() -> 'members') m"))
        }
        assertEquals("Alice>Ally", bob.value("select old_name || '>' || new_name from public.profile_changes"))
        assertEquals(alice.toString(), bob.value("select changed_by from public.profile_changes"))
        assertEquals("Changed their display name", bob.value("select summary from public.activity_log order by id desc limit 1"))
        assertEquals("0", eve.value("select count(*) from public.profile_changes"))
    }

    @Test
    fun staleOrInvalidNameChangesAreRefused() {
        pair()
        assertEquals("stale", bob.value("select public.set_display_name('New', 'Alice')"))
        listOf("'   '", "repeat('x', 41)", "'a' || chr(10) || 'b'").forEach {
            assertThrows(it, SQLException::class.java) { bob.value("select public.set_display_name($it, 'Bob')") }
        }
        assertThrows(SQLException::class.java) {
            asUser(null, "anon") { it.value("select public.set_display_name('x', 'Bob')") }
        }
        assertEquals("Bob", alice.value("select display_name from public.profiles where id = ?", bob))
        assertEquals("0", bob.value("select count(*) from public.profile_changes"))
    }

    @Test
    fun repeatedRequestsDoNotDuplicate() {
        assertEquals(createSpace(alice), createSpace(alice, "Again"))
        val code = invite(alice)
        assertEquals("joined", redeem(bob, code))
        assertEquals("joined", redeem(bob, code))
        assertEquals("2", alice.value("select count(*) from public.activity_log"))
    }

    @Test
    fun aThirdPersonCannotJoin() {
        createSpace(alice)
        val code = invite(alice)
        assertEquals("joined", redeem(bob, code))
        assertEquals("invalid", redeem(eve, code))
        assertThrows(SQLException::class.java) { invite(alice) }
    }

    @Test
    fun simultaneousRedemptionAdmitsExactlyOne() {
        createSpace(alice)
        val code = invite(alice)
        val go = CountDownLatch(1)
        val pool = Executors.newFixedThreadPool(2)
        val results = listOf(bob, eve).map { user ->
            pool.submit<String?> { go.await(); redeem(user, code) }
        }
        go.countDown()
        val statuses = results.map { it.get(30, TimeUnit.SECONDS)!! }.sorted()
        pool.shutdown()
        assertEquals(listOf("invalid", "joined"), statuses)
        assertEquals("2", alice.value("select count(*) from public.couple_members"))
    }

    @Test
    fun newInviteRevokesOldAndExpiredInviteFails() {
        createSpace(alice)
        val first = invite(alice)
        val second = invite(alice)
        assertNotEquals(first, second)
        assertTrue(second.matches(Regex("[A-HJ-NP-Z2-9]{10}")))
        assertEquals("invalid", redeem(bob, first))
        pg.postgresDatabase.connection.use { c ->
            c.createStatement().use {
                it.execute("update public.couple_invites set expires_at = now() - interval '1 minute' where code = '$second'")
            }
        }
        assertEquals("invalid", redeem(bob, second))
    }

    @Test
    fun typedCodeIsNormalisedAndOwnCodeIsRejected() {
        createSpace(alice)
        val code = invite(alice)
        assertEquals("own_code", redeem(alice, code))
        val typed = " " + code.lowercase().chunked(5).joinToString("-") + " "
        assertEquals("joined", redeem(bob, typed))
    }

    @Test
    fun soloSpaceIsReplacedButPairedUserCannotMove() {
        createSpace(bob, "Bob alone")
        pair()
        assertEquals("1", bob.value("select count(*) from public.couple_spaces"))
        assertEquals("Our World", bob.value("select name from public.couple_spaces"))
        createSpace(eve)
        assertEquals("already_paired", redeem(bob, invite(eve)))
    }

    private fun export(user: UUID) = user.value("select public.export_backup()::text")!!

    private fun restore(user: UUID, backup: String) =
        user.value("select public.restore_backup(?::jsonb)", backup)!!.toInt()

    private fun history(user: UUID) = user.value("select count(*) from public.activity_log")!!.toInt()

    @Test
    fun backupRestoresIntoANewWorldOnceAndIsMarked() {
        pair()
        bob.value("select public.rename_couple_space('Moon Castle')")
        val backup = export(alice)
        val carol = newUser("Carol")
        createSpace(carol, "Fresh")
        assertEquals(3, restore(carol, backup))
        assertEquals(0, restore(carol, backup))
        assertEquals("Moon Castle", carol.value("select name from public.couple_spaces"))
        assertEquals(5, history(carol)) // own creation + 3 restored + one restore record
        assertEquals(
            "3",
            carol.value("select count(*) from public.activity_log where restored_key is not null and actor_id is null"),
        )
        assertEquals(
            "Bob",
            carol.value(
                "select e ->> 'actor_name' from jsonb_array_elements(public.get_snapshot() -> 'activity') e " +
                    "where e ->> 'summary' = 'Joined the shared world'",
            ),
        )
        // A backup of the restored world restores back without duplicating originals.
        assertEquals(2, restore(alice, export(carol)))
    }

    @Test
    fun restoringIntoTheSameWorldDuplicatesNothing() {
        pair()
        val backup = export(alice)
        val before = history(alice)
        assertEquals(0, restore(bob, backup))
        assertEquals(before, history(alice))
    }

    @Test
    fun badBackupsAndOutsidersChangeNothing() {
        pair()
        assertEquals(null, eve.value("select public.export_backup()::text"))
        assertThrows(SQLException::class.java) { restore(eve, export(alice)) }
        listOf(
            """{"format":"other","version":1,"couple":{"name":"x"},"activity":[]}""",
            """{"format":"twoverse.backup","version":2,"couple":{"name":"x"},"activity":[]}""",
            """{"format":"twoverse.backup","version":1,"couple":{"name":"x"},"activity":[{"key":"k"}]}""",
            """{"format":"twoverse.backup","version":1,"couple":{"name":""},"activity":[]}""",
            """{}""",
        ).forEach { assertThrows(it, SQLException::class.java) { restore(alice, it) } }
        assertEquals(2, history(alice))
        assertThrows(SQLException::class.java) { asUser(null, "anon") { it.value("select public.export_backup()") } }
    }

    @Test
    fun guessingIsRateLimited() {
        createSpace(alice)
        val code = invite(alice)
        repeat(10) { assertEquals("invalid", redeem(eve, "WRONG$it")) }
        assertEquals("rate_limited", redeem(eve, code))
        assertEquals("joined", redeem(bob, code))
    }
}
