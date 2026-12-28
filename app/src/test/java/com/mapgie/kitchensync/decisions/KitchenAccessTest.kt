package com.mapgie.kitchensync.decisions

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres
import org.junit.AfterClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.sql.Connection
import java.sql.SQLException

/** Runs supabase/schema.sql on a real, throwaway database, set up the way Supabase sets up a new project. */
class KitchenAccessTest {

    @get:Rule val decisions = ProtectsDecisions()

    @Before
    fun startWithOneMeal(): Unit = database.connection.use { db ->
        db.run("TRUNCATE public.kitchen_docs, public.kitchen_members")
        db.run("INSERT INTO public.kitchen_members (user_id) VALUES ('$MEMBER')")
        db.run("INSERT INTO public.kitchen_docs (collection, id, data) VALUES ('meals', 'tea', '{\"name\":\"Tea\"}')")
        Unit
    }

    @Test
    @Decision(ONLY_MEMBERS)
    fun `someone with only the address and key can't read or change the kitchen`() = asPerson(null) { db ->
        EVERY_WAY_IN.forEach { sql -> assertRefused(db, sql) }
    }

    @Test
    @Decision(ONLY_MEMBERS)
    fun `someone signed in who isn't a member can't read or change the kitchen`() {
        asPerson(STRANGER) { db ->
            // Supabase answers a direct read with no rows rather than a refusal
            assertEquals(0, db.number("SELECT count(*) FROM public.kitchen_docs"))
            assertEquals(0, db.run("UPDATE public.kitchen_docs SET data = '{}'"))
            assertEquals(0, db.run("DELETE FROM public.kitchen_docs"))
            (EVERY_WAY_IN - READS_AND_CHANGES_ROWS).forEach { sql -> assertRefused(db, sql) }
        }
        database.connection.use { assertEquals(1, it.number("SELECT count(*) FROM public.kitchen_docs WHERE data->>'name' = 'Tea'")) }
    }

    @Test
    @Decision(ONLY_MEMBERS)
    fun `nobody can add themselves to the kitchen, or see who is in it`() {
        listOf(null, STRANGER, MEMBER).forEach { person ->
            asPerson(person) { db ->
                assertRefused(db, "INSERT INTO public.kitchen_members (user_id) VALUES ('$STRANGER')")
                assertRefused(db, "SELECT * FROM public.kitchen_members")
            }
        }
    }

    @Test
    @Decision(ONLY_MEMBERS)
    fun `a member can read and change the kitchen`() = asPerson(MEMBER) { db ->
        assertTrue(db.text("SELECT public.kitchen_read()").contains("Tea"))
        db.run("SELECT public.kitchen_write('meals', 'tea', 'update', '{\"serve\":\"18:00\"}')")
        assertTrue(db.text("SELECT public.kitchen_read()").contains("18:00"))
    }

    /** Runs [block] as the app would reach the database. Null has the address and key, but no sign-in. */
    private fun asPerson(id: String?, block: (Connection) -> Unit) = database.connection.use { db ->
        db.run("SELECT set_config('request.jwt.claim.sub', '${id.orEmpty()}', false)")
        db.run("SET ROLE ${if (id == null) "anon" else "authenticated"}")
        block(db)
    }

    private fun assertRefused(db: Connection, sql: String) {
        val refusal = assertThrows("This was allowed: $sql", SQLException::class.java) { db.run(sql) }
        assertEquals("$sql failed for another reason: ${refusal.message}", NOT_ALLOWED, refusal.sqlState)
    }

    private companion object {
        const val ONLY_MEMBERS = "Only members of a kitchen can read or change it, whoever has the app, its address or its key."

        const val MEMBER = "00000000-0000-0000-0000-000000000001"
        const val STRANGER = "00000000-0000-0000-0000-000000000002"
        const val NOT_ALLOWED = "42501"

        val READS_AND_CHANGES_ROWS = listOf(
            "SELECT * FROM public.kitchen_docs",
            "UPDATE public.kitchen_docs SET data = '{}'",
            "DELETE FROM public.kitchen_docs",
        )
        val EVERY_WAY_IN = READS_AND_CHANGES_ROWS + listOf(
            "INSERT INTO public.kitchen_docs (collection, id, data) VALUES ('meals', 'mine', '{}')",
            "SELECT public.kitchen_read()",
            "SELECT public.kitchen_write('meals', 'mine', 'set', '{}')",
            "SELECT public.kitchen_write('meals', 'tea', 'update', '{}')",
            "SELECT public.kitchen_write('meals', 'tea', 'delete')",
        )

        /** The parts of a new Supabase project the schema relies on, including that new tables start open to everyone. */
        val NEW_SUPABASE_PROJECT = """
            CREATE ROLE anon;
            CREATE ROLE authenticated;
            CREATE SCHEMA auth;
            CREATE TABLE auth.users (id uuid PRIMARY KEY);
            CREATE FUNCTION auth.uid() RETURNS uuid LANGUAGE sql STABLE
              AS ${'$'}${'$'} SELECT nullif(current_setting('request.jwt.claim.sub', true), '')::uuid ${'$'}${'$'};
            GRANT USAGE ON SCHEMA auth, public TO anon, authenticated;
            ALTER DEFAULT PRIVILEGES IN SCHEMA public GRANT ALL ON TABLES TO anon, authenticated;
            ALTER DEFAULT PRIVILEGES IN SCHEMA public GRANT ALL ON FUNCTIONS TO anon, authenticated;
            CREATE PUBLICATION supabase_realtime;
            INSERT INTO auth.users VALUES ('$MEMBER'), ('$STRANGER');
        """

        lateinit var server: EmbeddedPostgres
        val database get() = server.postgresDatabase

        @BeforeClass
        @JvmStatic
        fun setUpDatabase() {
            server = EmbeddedPostgres.start()
            database.connection.use { db ->
                db.run(NEW_SUPABASE_PROJECT)
                // Twice, because every deploy runs the whole file again
                repeat(2) { db.run(File("../supabase/schema.sql").readText()) }
            }
        }

        @AfterClass
        @JvmStatic
        fun stopDatabase() = server.close()

        /** Returns how many rows changed. */
        fun Connection.run(sql: String): Int = createStatement().use { if (it.execute(sql)) 0 else it.updateCount }

        fun Connection.text(sql: String): String =
            createStatement().use { it.executeQuery(sql).run { next(); getString(1) } }

        fun Connection.number(sql: String): Int = text(sql).toInt()
    }
}
