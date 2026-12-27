package com.mapgie.kitchensync.data.db.entities

import androidx.room.Entity

/**
 * One saved food, meal or settings document, kept as the web planner's JSON.
 *
 * [pending] is the change still to be shared with the other phone, as a
 * [com.mapgie.kitchensync.data.planner.PendingChange], or null once it has been.
 */
@Entity(tableName = "planner_docs", primaryKeys = ["collection", "id"])
data class PlannerDoc(
    val collection: String,
    val id: String,
    val data: String,
    val pending: String? = null,
)
