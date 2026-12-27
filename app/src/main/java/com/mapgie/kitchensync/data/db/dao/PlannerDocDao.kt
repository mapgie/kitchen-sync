package com.mapgie.kitchensync.data.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.mapgie.kitchensync.data.db.entities.PlannerDoc
import kotlinx.coroutines.flow.Flow

@Dao
interface PlannerDocDao {
    @Query("SELECT * FROM planner_docs")
    fun observeAll(): Flow<List<PlannerDoc>>

    @Query("SELECT * FROM planner_docs")
    suspend fun all(): List<PlannerDoc>

    @Query("SELECT * FROM planner_docs WHERE collection = :collection AND id = :id")
    suspend fun find(collection: String, id: String): PlannerDoc?

    @Upsert
    suspend fun upsert(docs: List<PlannerDoc>)

    @Query("DELETE FROM planner_docs WHERE collection = :collection AND id = :id")
    suspend fun remove(collection: String, id: String)

    /** Reads and rewrites one document without another write slipping in between. */
    @Transaction
    suspend fun change(collection: String, id: String, change: (PlannerDoc?) -> PlannerDoc?) {
        change(find(collection, id))?.let { upsert(listOf(it)) }
    }

    /** Rewrites everything at once. Documents missing from the result are removed. */
    @Transaction
    suspend fun changeAll(change: (List<PlannerDoc>) -> List<PlannerDoc>) {
        val before = all()
        val after = change(before)
        val kept = after.mapTo(HashSet()) { it.collection to it.id }
        before.filter { (it.collection to it.id) !in kept }.forEach { remove(it.collection, it.id) }
        upsert(after.filter { it !in before })
    }
}
