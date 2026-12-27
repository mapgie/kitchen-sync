package com.mapgie.kitchensync.data.planner

import com.mapgie.kitchensync.data.db.dao.PlannerDocDao
import com.mapgie.kitchensync.data.db.entities.PlannerDoc
import kotlinx.coroutines.flow.MutableStateFlow

/** The planner's documents, kept in memory. */
class FakeDao : PlannerDocDao {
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
