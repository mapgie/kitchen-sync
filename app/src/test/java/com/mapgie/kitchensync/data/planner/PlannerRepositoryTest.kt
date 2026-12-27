package com.mapgie.kitchensync.data.planner

import com.mapgie.kitchensync.data.db.dao.PlannerDocDao
import com.mapgie.kitchensync.data.db.entities.PlannerDoc
import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.PlannerData
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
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

    private class FakeDao : PlannerDocDao {
        val docs = MutableStateFlow(emptyList<PlannerDoc>())
        override fun observeAll() = docs
        override suspend fun all() = docs.value
        override suspend fun find(collection: String, id: String) =
            docs.value.find { it.collection == collection && it.id == id }

        override suspend fun upsert(docs: List<PlannerDoc>) {
            this.docs.value = (this.docs.value + docs).associateBy { it.collection to it.id }.values.toList()
        }

        override suspend fun remove(collection: String, id: String) {
            docs.value = docs.value.filterNot { it.collection == collection && it.id == id }
        }
    }
}
