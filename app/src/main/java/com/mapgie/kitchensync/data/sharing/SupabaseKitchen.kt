package com.mapgie.kitchensync.data.sharing

import com.mapgie.kitchensync.data.planner.PendingChange
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** The shared copy in a Supabase project, through the functions in supabase/schema.sql. */
class SupabaseKitchen(private val client: SupabaseClient) : SharedKitchen {

    override suspend fun read(): List<SharedDoc> =
        Json.parseToJsonElement(client.postgrest.rpc("kitchen_read").data).jsonArray.map { row ->
            val doc = row.jsonObject
            SharedDoc(
                collection = doc.getValue("collection").jsonPrimitive.content,
                id = doc.getValue("id").jsonPrimitive.content,
                data = doc.getValue("data").jsonObject,
            )
        }

    override suspend fun write(collection: String, id: String, change: PendingChange) {
        client.postgrest.rpc(
            "kitchen_write",
            buildJsonObject {
                put("p_collection", collection)
                put("p_id", id)
                when (change) {
                    is PendingChange.Set -> { put("p_op", "set"); put("p_data", change.data) }
                    is PendingChange.Patch -> { put("p_op", "update"); put("p_data", change.data) }
                    PendingChange.Delete -> put("p_op", "delete")
                }
            },
        )
    }
}
