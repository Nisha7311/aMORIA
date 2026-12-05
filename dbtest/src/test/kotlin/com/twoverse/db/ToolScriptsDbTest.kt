package com.twoverse.db

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The owner-run scripts must work against the schema the migrations produce. */
class ToolScriptsDbTest {
    @Test
    fun verifyAndExportScriptsRunAndOnlyRead() {
        EmbeddedPostgres.start().use { pg ->
            pg.postgresDatabase.connection.use { c ->
                val run = { sql: String -> c.createStatement().use { it.execute(sql) } }
                run(ToolScriptsDbTest::class.java.getResource("/supabase_stub.sql")!!.readText())
                run("alter table auth.users add column email text; alter table storage.objects add column if not exists owner uuid")
                val root = File(System.getProperty("migrations.dir"))
                root.listFiles()!!.filter { it.extension == "sql" }.sortedBy { it.name }.forEach { run(it.readText()) }
                run("insert into auth.users (id, email) values (gen_random_uuid(), 'a@example.test')")
                val tools = File(root.parentFile, "tools")
                c.createStatement().use { it.execute("set default_transaction_read_only = on") }
                val checks = mutableMapOf<String, Boolean>()
                c.createStatement().executeQuery(File(tools, "verify_state.sql").readText()).use {
                    while (it.next()) checks[it.getString(1)] = it.getBoolean(2)
                }
                assertEquals(10, checks.size)
                // The local database has no pg_cron; everything else must be satisfied.
                assertEquals(listOf("reminder scheduler job"), checks.filterValues { !it }.keys.toList())
                c.createStatement().executeQuery(File(tools, "export_data.sql").readText()).use {
                    assertTrue(it.next())
                    assertTrue(it.getString(1).contains("a@example.test"))
                }
            }
        }
    }
}
