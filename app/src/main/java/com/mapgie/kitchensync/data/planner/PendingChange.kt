package com.mapgie.kitchensync.data.planner

import com.mapgie.kitchensync.data.model.PlannerJson
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** A change made on this phone that hasn't been shared yet. */
sealed interface PendingChange {
    data class Set(val data: JsonObject) : PendingChange

    /** Only the fields that changed, so it can't undo what the other phone changed elsewhere in the document. */
    data class Patch(val data: JsonObject) : PendingChange

    data object Delete : PendingChange

    /** The one change that does the same as this followed by [next]. */
    fun then(next: PendingChange): PendingChange = when {
        next !is Patch -> next
        this is Set -> Set(PlannerJson.merge(data, next.data))
        this is Patch -> Patch(PlannerJson.merge(data, next.data))
        else -> this
    }

    /** What a document becomes with this change, or null if it's gone. Patching something deleted does nothing. */
    fun applyTo(data: JsonObject?): JsonObject? = when (this) {
        is Set -> this.data
        is Patch -> data?.let { PlannerJson.merge(it, this.data) }
        Delete -> null
    }

    fun encode(): String = buildJsonObject {
        when (this@PendingChange) {
            is Set -> { put("op", "set"); put("data", data) }
            is Patch -> { put("op", "update"); put("data", data) }
            Delete -> put("op", "delete")
        }
    }.toString()

    companion object {
        fun decode(text: String): PendingChange {
            val o = Json.parseToJsonElement(text).jsonObject
            return when (o.getValue("op").jsonPrimitive.content) {
                "set" -> Set(o.getValue("data").jsonObject)
                "update" -> Patch(o.getValue("data").jsonObject)
                else -> Delete
            }
        }
    }
}
