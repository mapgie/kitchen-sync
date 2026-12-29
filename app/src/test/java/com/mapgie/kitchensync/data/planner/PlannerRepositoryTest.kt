package com.mapgie.kitchensync.data.planner

import com.mapgie.kitchensync.data.db.entities.PlannerDoc
import com.mapgie.kitchensync.data.model.Appliance
import com.mapgie.kitchensync.data.model.ApplianceJob
import com.mapgie.kitchensync.data.model.CookMethod
import com.mapgie.kitchensync.data.model.CookStep
import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.Kitchen
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.MealItem
import com.mapgie.kitchensync.data.model.MealTagGroup
import com.mapgie.kitchensync.data.model.MethodKind
import com.mapgie.kitchensync.data.model.OneOff
import com.mapgie.kitchensync.data.model.PlannerData
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.decisions.Decision
import com.mapgie.kitchensync.decisions.ProtectsDecisions
import com.mapgie.kitchensync.engine.clockTime
import com.mapgie.kitchensync.engine.planMeal
import java.time.LocalDateTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class PlannerRepositoryTest {
    @get:Rule
    val decisions = ProtectsDecisions()

    private val dao = FakeDao()
    private val repository = PlannerRepository(dao)

    private fun data() = runBlocking { repository.data.first() }
    private fun pending(id: String) = dao.docs.value.first { it.id == id }.pending?.let(PendingChange::decode)

    @Test
    fun `a new phone starts with the default kitchen`() {
        assertEquals(PlannerData(DEFAULT_SETTINGS, emptyList(), emptyList(), nothingSaved = true), data())
    }

    @Test
    fun `ticking a job only shares the tick`() = runBlocking {
        dao.upsert(listOf(PlannerDoc("meals", "tea", """{"id":"tea","name":"Tea","serve":"18:00"}""")))
        repository.tick("tea", listOf("a", "b"), true)

        assertEquals(mapOf("a" to true, "b" to true), data().meals.single().ticks)
        assertEquals("""{"ticks":{"a":true,"b":true}}""", (pending("tea") as PendingChange.Patch).data.toString())
    }

    @Test
    @Decision("Ticking a step sets it in stone. It never moves, whatever is logged or changed later.")
    fun `ticking a step sets its time, so moving dinner doesn't move it`() = runBlocking {
        repository.saveSettings(PlannerSettings(methods = listOf(CookMethod("hob", "Hob", MethodKind.HOB))))
        repository.saveFood(Food("peas", "Peas", cook = listOf(CookStep("hob", 10.0))))
        repository.addMeal(Meal("tea", "Tea", serve = "18:00", items = listOf(MealItem("peas"))))
        suspend fun start(): String {
            val now = data()
            val plan = planMeal(now.meals.single(), now.foods.associateBy { it.id }, now.settings)
            return clockTime(plan.serve, plan.jobs.first { "peas-c0" in it.keys }.before)
        }
        val planned = start()

        repository.tick("tea", listOf("peas-c0"), true)
        repository.setServe("tea", "18:30")
        assertEquals(planned, start())

        repository.tick("tea", listOf("peas-c0"), false)
        assertTrue(data().meals.single().log.isEmpty())
        assertNotEquals(planned, start())
    }

    @Test
    @Decision("Ticking a step sets it in stone. It never moves, whatever is logged or changed later.")
    fun `food that has gone in stays in that oven when another food is taken off the meal`() = runBlocking {
        repository.saveSettings(
            PlannerSettings(
                methods = listOf(CookMethod("oven", "Oven", MethodKind.OVEN)),
                kitchen = Kitchen(appliances = listOf(Appliance("Oven 1"), Appliance("Oven 2"))),
            ),
        )
        repository.saveFood(Food("pie", "Pie", cook = listOf(CookStep("oven", 40.0, temp = "180"))))
        repository.saveFood(Food("chips", "Chips", cook = listOf(CookStep("oven", 25.0, temp = "220"))))
        repository.addMeal(Meal("tea", "Tea", serve = "18:00", items = listOf(MealItem("pie"), MealItem("chips"))))
        suspend fun plan() = data().let { now -> planMeal(now.meals.single(), now.foods.associateBy { it.id }, now.settings) }
        suspend fun ovenOf(food: String) = plan().jobs.single { "$food-c0" in it.keys }.oven
        suspend fun without(food: String) = data().meals.single().let { tea ->
            repository.updateMealPlan(tea.copy(items = tea.items.filter { it.food != food }))
        }
        // Whichever is in the second oven is the one that would swap
        val food = listOf("pie", "chips").single { ovenOf(it) == 1 }
        val other = if (food == "pie") "chips" else "pie"

        listOf("$food-c0", "heat1").forEach { key ->
            val whole = data().meals.single()
            repository.tick("tea", listOf(key), true)
            without(other)
            assertEquals("after ticking $key", 1, ovenOf(food))

            repository.tick("tea", listOf(key), false)
            assertEquals("after unticking $key", 0, ovenOf(food))
            assertTrue(data().meals.single().ovens.isEmpty())
            repository.updateMealPlan(whole)
        }
    }

    @Test
    fun `a logged time ticks the job, and removing it unticks it`() = runBlocking {
        repository.addMeal(Meal("tea", "Tea"))
        repository.logTime("tea", listOf("a"), 1020)
        assertEquals(1020, data().meals.single().log["a"])

        repository.logTime("tea", listOf("a"), null)
        val tea = data().meals.single()
        assertTrue(tea.log.isEmpty())
        assertEquals(false, tea.ticks["a"])
    }

    @Test
    fun `saving settings keeps what a newer version added, and still lets things be taken away`() = runBlocking {
        val newer = """{"tagIn":{"roast":"type"},"dishwasher":"yes","kitchen":{"ovens":[{"name":"Main","trays":2}],"smoker":"2"}}"""
        dao.upsert(listOf(PlannerDoc("settings", "main", newer)))
        val settings = data().settings
        repository.saveSettings(settings.copy(tagIn = emptyMap(), kitchen = settings.kitchen.copy(appliances = settings.kitchen.appliances.take(1))))

        assertEquals(emptyMap<String, String>(), data().settings.tagIn)
        assertEquals(listOf("Main"), data().settings.kitchen.appliances.map { it.name })
        val shared = (pending("main") as PendingChange.Set).data.toString()
        assertTrue(shared, """"dishwasher":"yes"""" in shared && """"smoker":"2"""" in shared)
    }

    @Test
    fun `meals keep the appliances they chose when one is taken out of the kitchen`() = runBlocking {
        val ovens = listOf("Old", "Main", "Small").map { Appliance(it) }
        repository.saveSettings(PlannerSettings(kitchen = Kitchen(ovens)))
        repository.addMeal(
            Meal("tea", "Tea", items = listOf(MealItem("pie", oven = 3), MealItem("tart", oven = 1)), ovens = mapOf("pie-c0" to 2, "tart-c0" to 0), leaveOut = setOf(0, 1)),
        )
        repository.addMeal(Meal("lunch", "Lunch"))
        dao.upsert(dao.docs.value.map { it.copy(pending = null) })

        repository.saveKitchen(PlannerSettings(kitchen = Kitchen(ovens.drop(1))), was = listOf(1, 2))
        val tea = data().meals.single { it.id == "tea" }
        assertEquals(listOf(2, null), tea.items.map { it.oven })
        assertEquals(mapOf("pie-c0" to 1), tea.ovens)
        assertEquals(setOf(0), tea.leaveOut)
        assertEquals("a meal that chose nothing isn't touched", null, pending("lunch"))
    }

    @Test
    fun `a deleted food disappears but is remembered until it's shared`() = runBlocking {
        repository.saveFood(Food("peas", "Peas"))
        repository.deleteFood("peas")
        assertTrue(data().foods.isEmpty())
        assertEquals(PendingChange.Delete, pending("peas"))
    }

    @Test
    fun `importing keeps foods that were already here`() = runBlocking {
        repository.saveFood(Food("peas", "Peas"))
        repository.import(PlannerData(DEFAULT_SETTINGS, listOf(Food("chips", "Chips")), listOf(Meal("tea", "Tea"))))
        assertEquals(listOf("Chips", "Peas"), data().foods.map { it.name })
        assertEquals(1, data().meals.size)
    }

    @Test
    fun `making a food or meal a favourite only shares that, and it can be taken away again`() = runBlocking {
        dao.upsert(
            listOf(
                PlannerDoc("foods", "peas", """{"id":"peas","name":"Peas"}"""),
                PlannerDoc("meals", "tea", """{"id":"tea","name":"Tea"}"""),
            ),
        )
        repository.setFavouriteFood("peas", true)
        repository.setFavouriteMeal("tea", true)
        assertEquals(listOf(true, true), listOf(data().foods.single().favourite, data().meals.single().favourite))
        listOf("peas", "tea").forEach {
            assertEquals("""{"favourite":true}""", (pending(it) as PendingChange.Patch).data.toString())
        }

        repository.setFavouriteFood("peas", false)
        repository.setFavouriteMeal("tea", false)
        assertEquals(listOf(false, false), listOf(data().foods.single().favourite, data().meals.single().favourite))
    }

    @Test
    fun `starting a past favourite now makes a new meal that isn't another favourite`() = runBlocking {
        repository.saveSettings(PlannerSettings(methods = listOf(CookMethod("hob", "Hob", MethodKind.HOB))))
        repository.saveFood(Food("peas", "Peas", cook = listOf(CookStep("hob", 10.0))))
        repository.addMeal(Meal("tea", "Tea", "2026-01-01", ticks = mapOf("peas-c0" to true, "serve" to true), favourite = true))
        repository.updateMealPlan(data().meals.single().copy(items = listOf(MealItem("peas"))))

        val started = repository.startNow("tea", LocalDateTime.of(2026, 1, 5, 17, 0))
        assertNotEquals("tea", started)
        assertEquals(mapOf("tea" to true, started to false), data().meals.associate { it.id to it.favourite })
    }

    @Test
    fun `two quick changes to meal tags are both kept`() = runBlocking {
        listOf("Cuisine", "Season").map { name -> launch { repository.changeMealTags { it + MealTagGroup(name, name) } } }.joinAll()
        assertEquals(setOf("Cuisine", "Season"), data().settings.mealTags.map { it.name }.toSet())
    }

    @Test
    fun `importing a planner that has no meal tags keeps the ones here`() = runBlocking {
        repository.changeMealTags { listOf(MealTagGroup("c", "Cuisine")) }
        repository.import(PlannerData(PlannerSettings(), emptyList(), emptyList()))
        assertEquals(listOf("Cuisine"), data().settings.mealTags.map { it.name })
        repository.import(PlannerData(PlannerSettings(mealTags = listOf(MealTagGroup("s", "Season"))), emptyList(), emptyList()))
        assertEquals(listOf("Season"), data().settings.mealTags.map { it.name })
    }

    @Test
    fun `the last meal tag, and the last tag category, can be taken away`() = runBlocking {
        val newer = """{"dishwasher":"yes","mealTags":[{"id":"c","name":"Cuisine","tags":[{"id":"i","name":"Italian","colour":"green"}]}]}"""
        dao.upsert(listOf(PlannerDoc("settings", "main", newer)))
        repository.changeMealTags { all -> all.map { it.copy(tags = emptyList()) } }
        assertEquals(listOf(MealTagGroup("c", "Cuisine")), data().settings.mealTags)
        repository.changeMealTags { emptyList() }
        assertEquals(emptyList<MealTagGroup>(), data().settings.mealTags)
        val shared = (pending("main") as PendingChange.Set).data
        assertTrue("$shared", "mealTags" !in shared && "dishwasher" in shared)
    }

    @Test
    fun `an added step stays when the meal is changed, skipped, ticked or started again, and not when it's made again`() = runBlocking {
        val step = OneOff("f", "Fillet", 20, ApplianceJob.BAKE, 0, 200.0, start = 17 * 60)
        repository.addMeal(Meal("tea", "Tea", serve = "18:00"))
        repository.saveOneOff("tea", step)
        // The form was opened before the step was added
        repository.updateMealPlan(Meal("tea", "Late tea", serve = "18:00"))
        repository.tick("tea", listOf("oneoff-f-in"), true)
        assertEquals(listOf(step), data().meals.single().oneOffs)
        assertEquals(mapOf("oneoff-f-in" to 17 * 60), data().meals.single().log)

        repository.restart(data().meals.single())
        assertEquals(listOf(step), data().meals.single().oneOffs)
        assertEquals(emptyMap<String, Boolean>(), data().meals.single().ticks)
        assertEquals(emptyList<OneOff>(), data().meals.single().uncooked().oneOffs)
    }

    @Test
    fun `changing an added step replaces its time, and removing it takes its ticks too`() = runBlocking {
        repository.addMeal(Meal("tea", "Tea", serve = "18:00"))
        repository.saveOneOff("tea", OneOff("f", "Fillet", 20, start = 17 * 60))
        repository.saveOneOff("tea", OneOff("f", "Fillet", 25))
        assertEquals(listOf(OneOff("f", "Fillet", 25)), data().meals.single().oneOffs)

        repository.tick("tea", listOf("oneoff-f-in"), true)
        repository.removeOneOff("tea", OneOff("f", "Fillet", 25))
        val meal = data().meals.single()
        assertEquals(emptyList<OneOff>(), meal.oneOffs)
        assertEquals(emptyMap<String, Int>(), meal.log)
        assertTrue(!meal.isDone("oneoff-f-in"))
    }

    /** Potatoes at 200 and carrots at 180 share the only oven, which hasn't been ticked as heated. */
    private suspend fun shareAnOven() {
        repository.saveSettings(PlannerSettings(methods = listOf(CookMethod("oven", "Oven", MethodKind.OVEN)), kitchen = Kitchen(listOf(Appliance("Oven", trays = 3)))))
        repository.saveFood(Food("potatoes", "Potatoes", cook = listOf(CookStep("oven", 60.0, temp = "200"))))
        repository.saveFood(Food("carrots", "Carrots", cook = listOf(CookStep("oven", 30.0, temp = "180"))))
        repository.addMeal(Meal("tea", "Tea", serve = "18:00", items = listOf(MealItem("potatoes"), MealItem("carrots"))))
    }

    private fun oven() = data().let { now -> planMeal(now.meals.single(), now.foods.associateBy { it.id }, now.settings).ovens.single() }

    @Test
    fun `an added step that's in a shared oven settles its temperature`() = runBlocking {
        shareAnOven()
        repository.setOvenTemp("tea", oven().shared!!.key, 180.0)
        repository.saveOneOff("tea", OneOff("f", "Fillet", 20, ApplianceJob.BAKE, 0, 180.0))
        assertEquals(false, oven().shared!!.started)

        repository.tick("tea", listOf("oneoff-f-in"), true)
        assertEquals(true, oven().shared!!.started)
        assertEquals(180.0, oven().temp)

        // Even when what's sharing it changes
        repository.updateMealPlan(data().meals.single().copy(items = listOf(MealItem("potatoes"))))
        assertEquals(180.0, oven().temp)
    }

    @Test
    fun `food that joins an oven heated for an added step doesn't change its temperature`() = runBlocking {
        shareAnOven()
        val meal = data().meals.single()
        repository.addMeal(meal.copy(items = emptyList()))
        repository.saveOneOff("tea", OneOff("f", "Fillet", 20, ApplianceJob.BAKE, 0, 160.0))
        repository.tick("tea", listOf("oneoff-f-heat"), true)
        listOf(listOf("potatoes"), listOf("carrots"), listOf("potatoes", "carrots")).forEach { foods ->
            repository.updateMealPlan(meal.copy(items = foods.map(::MealItem)))
            assertEquals(160.0, oven().temp)
        }
        repository.removeOneOff("tea", data().meals.single().oneOffs.single())
        assertEquals(200.0, oven().temp)
    }

    private fun moves() = data().meals.single().moves

    @Test
    fun `moving a food only shares its new time, and undoing leaves other moves alone`() = runBlocking {
        dao.upsert(listOf(PlannerDoc("meals", "tea", """{"id":"tea","name":"Tea","serve":"18:00"}""")))
        repository.moveFoods("tea", mapOf("gravy" to 1070))
        assertEquals("""{"moves":{"gravy":1070}}""", (pending("tea") as PendingChange.Patch).data.toString())

        repository.moveFoods("tea", mapOf("peas" to 1060))
        repository.moveFoods("tea", mapOf("gravy" to null))
        assertEquals(mapOf("peas" to 1060), moves())
    }

    @Test
    fun `moved food goes with the rest when serving changes, unless serving is waiting for it`() = runBlocking {
        repository.addMeal(Meal("tea", "Tea", serve = "18:00"))
        repository.moveFoods("tea", mapOf("gravy" to 1070))
        repository.setServe("tea", "18:15")
        assertEquals(mapOf("gravy" to 1085), moves())
        repository.setServe("tea", "18:30", keepMoves = true)
        assertEquals(mapOf("gravy" to 1085), moves())
    }

    @Test
    fun `moved food stays moved when the meal is changed, and not when it's started again`() = runBlocking {
        repository.addMeal(Meal("tea", "Tea", serve = "18:00"))
        repository.moveFoods("tea", mapOf("gravy" to 1070))
        repository.updateMealPlan(Meal("tea", "Late tea", serve = "18:00"))
        assertEquals(mapOf("gravy" to 1070), moves())
        repository.updateMealPlan(Meal("tea", "Late tea", serve = "18:10"))
        assertEquals(mapOf("gravy" to 1080), moves())
        repository.restart(data().meals.single())
        assertEquals(emptyMap<String, Int>(), moves())
    }
}
