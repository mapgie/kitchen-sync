package com.mapgie.kitchensync.data.planner

import com.mapgie.kitchensync.data.db.entities.PlannerDoc
import com.mapgie.kitchensync.data.model.CookMethod
import com.mapgie.kitchensync.data.model.CookStep
import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.MealItem
import com.mapgie.kitchensync.data.model.MethodKind
import com.mapgie.kitchensync.data.model.PlannerData
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.engine.clockTime
import com.mapgie.kitchensync.engine.planMeal
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlannerRepositoryTest {

    private val dao = FakeDao()
    private val repository = PlannerRepository(dao)

    private fun data() = runBlocking { repository.data.first() }
    private fun pending(id: String) = dao.docs.value.first { it.id == id }.pending?.let(PendingChange::decode)

    @Test
    fun `a new phone starts with the default kitchen`() {
        assertEquals(PlannerData(DEFAULT_SETTINGS, emptyList(), emptyList()), data())
    }

    @Test
    fun `ticking a job only shares the tick`() = runBlocking {
        dao.upsert(listOf(PlannerDoc("meals", "tea", """{"id":"tea","name":"Tea","serve":"18:00"}""")))
        repository.tick("tea", listOf("a", "b"), true)

        assertEquals(mapOf("a" to true, "b" to true), data().meals.single().ticks)
        assertEquals("""{"ticks":{"a":true,"b":true}}""", (pending("tea") as PendingChange.Patch).data.toString())
    }

    @Test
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
}
