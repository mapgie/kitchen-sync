package com.mapgie.kitchensync.data.sharing

import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.OneOff
import com.mapgie.kitchensync.data.planner.FakeDao
import com.mapgie.kitchensync.data.planner.PendingChange
import com.mapgie.kitchensync.data.planner.PlannerRepository
import com.mapgie.kitchensync.decisions.Decision
import com.mapgie.kitchensync.decisions.ProtectsDecisions
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.IOException
import java.util.Base64

class PlannerSyncTest {

    @get:Rule val decisions = ProtectsDecisions()

    private class FakeKitchen : SharedKitchen {
        val docs = linkedMapOf<Pair<String, String>, JsonObject>()
        var beforeWrite: suspend () -> Unit = {}
        var offline = false

        override suspend fun read() = docs.map { (key, data) -> SharedDoc(key.first, key.second, data) }

        override suspend fun write(collection: String, id: String, change: PendingChange) {
            if (offline) throw IOException()
            beforeWrite()
            val after = change.applyTo(docs[collection to id])
            if (after == null) docs.remove(collection to id) else docs[collection to id] = after
        }
    }

    private class Phone(kitchen: SharedKitchen) {
        val dao = FakeDao()
        val planner = PlannerRepository(dao)
        val sync = PlannerSync(dao, kitchen)
        suspend fun foods() = planner.data.first().foods.map { it.name }
        suspend fun ticks() = planner.data.first().meals.single().ticks
        suspend fun times() = planner.data.first().meals.single().log
        val waiting get() = dao.docs.value.count { it.pending != null }
    }

    private val kitchen = FakeKitchen()
    private val mine = Phone(kitchen)
    private val theirs = Phone(kitchen)

    private fun sharing(test: suspend () -> Unit) = runBlocking {
        mine.planner.addMeal(Meal("tea", "Tea"))
        mine.planner.saveFood(Food("peas", "Peas"))
        mine.sync.sync(joining = true)
        theirs.sync.sync(joining = true)
        test()
    }

    @Test
    fun `a second phone gets what the first one shared`() = sharing {
        assertEquals(listOf("Peas"), theirs.foods())
        assertEquals(0, mine.waiting)
    }

    @Test
    @Decision("Ticks and logged times are shared between phones.")
    fun `both phones keep their ticks`() = sharing {
        mine.planner.tick("tea", listOf("a"), true)
        theirs.planner.tick("tea", listOf("b"), true)
        mine.sync.sync(joining = false)
        theirs.sync.sync(joining = false)
        mine.sync.sync(joining = false)
        assertEquals(mapOf("a" to true, "b" to true), mine.ticks())
        assertEquals(mine.ticks(), theirs.ticks())
    }

    @Test
    @Decision("Ticks and logged times are shared between phones.")
    fun `a time logged on one phone shows on the other, and so does taking it away`() = sharing {
        mine.planner.logTime("tea", listOf("a"), 17 * 60 + 25)
        mine.sync.sync(joining = false)
        theirs.sync.sync(joining = false)
        assertEquals(mapOf("a" to 17 * 60 + 25), theirs.times())
        assertEquals(mapOf("a" to true), theirs.ticks())

        theirs.planner.logTime("tea", listOf("a"), null)
        theirs.sync.sync(joining = false)
        mine.sync.sync(joining = false)
        assertTrue(mine.times().isEmpty())
        assertEquals(mapOf("a" to false), mine.ticks())
    }

    @Test
    fun `a deleted food goes from both phones, even if it was being changed`() = sharing {
        theirs.planner.setFavouriteFood("peas", true)
        mine.planner.deleteFood("peas")
        mine.sync.sync(joining = false)
        theirs.sync.sync(joining = false)
        assertTrue(mine.foods().isEmpty())
        assertTrue(theirs.foods().isEmpty())
        assertTrue(kitchen.docs.keys.none { it.second == "peas" })
    }

    @Test
    fun `changes wait while offline`() = sharing {
        mine.planner.tick("tea", listOf("a"), true)
        kitchen.offline = true
        runCatching { mine.sync.sync(joining = false) }
        assertEquals(1, mine.waiting)
        kitchen.offline = false
        mine.sync.sync(joining = false)
        assertEquals(0, mine.waiting)
        assertEquals(mapOf("a" to true), mine.ticks())
    }

    @Test
    fun `a change made while sending is sent too`() = sharing {
        mine.planner.tick("tea", listOf("a"), true)
        kitchen.beforeWrite = {
            kitchen.beforeWrite = {}
            mine.planner.tick("tea", listOf("b"), true)
        }
        mine.sync.sync(joining = false)
        assertEquals(1, mine.waiting)
        mine.sync.sync(joining = false)
        assertEquals(mapOf("a" to true, "b" to true), mine.ticks())
        assertEquals(0, mine.waiting)
    }

    @Test
    fun `an emptied database is filled again rather than emptying the phone`() = sharing {
        kitchen.docs.clear()
        mine.sync.sync(joining = false)
        assertEquals(listOf("Peas"), mine.foods())
        assertEquals(2, kitchen.docs.size)
    }

    @Test
    fun `joining takes what's shared and adds what only this phone has`() = sharing {
        val late = Phone(kitchen)
        late.planner.saveFood(Food("peas", "Old peas"))
        late.planner.saveFood(Food("chips", "Chips"))
        late.sync.sync(joining = true)
        assertEquals(listOf("Chips", "Peas"), late.foods())
        assertNotNull(kitchen.docs["foods" to "chips"])
    }

    @Test
    fun `secret keys and plain http are turned away`() {
        fun jwt(role: String) = "x.${Base64.getUrlEncoder().withoutPadding().encodeToString("""{"role":"$role"}""".toByteArray())}.x"
        val url = "https://example.supabase.co"
        assertNull(connectionProblem(url, "sb_publishable_abc"))
        assertNull(connectionProblem(url, jwt("anon")))
        assertNotNull(connectionProblem(url, "sb_secret_abc"))
        assertNotNull(connectionProblem(url, jwt("service_role")))
        assertNotNull(connectionProblem("http://example.supabase.co", "sb_publishable_abc"))
        assertNotNull(connectionProblem("example", "sb_publishable_abc"))
    }

    @Test
    fun `problems never show the request`() {
        val error = IllegalStateException("odd failure\nURL: https://example.supabase.co\nHeaders: [apikey=abc]")
        assertEquals("Sharing isn’t working right now (IllegalStateException).", error.sharingProblem())
        assertEquals("That email or password isn’t right.", IllegalStateException("Invalid login credentials").sharingProblem())
    }

    private suspend fun Phone.steps() = planner.data.first().meals.single().oneOffs.map { it.name }

    @Test
    fun `a step added on each phone at once leaves both, on both`() = sharing {
        mine.planner.saveOneOff("tea", OneOff("a", "Fillet", 20))
        theirs.planner.saveOneOff("tea", OneOff("b", "Pie", 10))
        repeat(2) { mine.sync.sync(joining = false); theirs.sync.sync(joining = false) }
        assertEquals(setOf("Fillet", "Pie"), mine.steps().toSet())
        assertEquals(mine.steps().toSet(), theirs.steps().toSet())

        mine.planner.removeOneOff("tea", OneOff("a", "Fillet", 20))
        mine.sync.sync(joining = false); theirs.sync.sync(joining = false)
        assertEquals(listOf("Pie"), theirs.steps())
    }
}
