package com.mapgie.kitchensync.data.sharing

import com.mapgie.kitchensync.data.db.dao.PlannerDocDao
import com.mapgie.kitchensync.data.db.entities.PlannerDoc
import com.mapgie.kitchensync.data.planner.PendingChange
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

data class SharedDoc(val collection: String, val id: String, val data: JsonObject)

/** The household's shared copy. Throws when it can't be reached or this account isn't allowed in. */
interface SharedKitchen {
    suspend fun read(): List<SharedDoc>
    suspend fun write(collection: String, id: String, change: PendingChange)
}

/** Sends this phone's changes and takes in everyone else's. Not safe to run twice at once. */
class PlannerSync(private val dao: PlannerDocDao, private val kitchen: SharedKitchen) {

    /** [joining] is true the first time this phone shares with this kitchen. */
    suspend fun sync(joining: Boolean) {
        val shared = kitchen.read()
        // An empty kitchen is a new or reset one, never a reason to empty this phone
        dao.changeAll { reconcile(it, shared, joining || shared.isEmpty()) }
        if (push()) {
            val after = kitchen.read()
            dao.changeAll { reconcile(it, after, joining = false) }
        }
    }

    /** Returns whether there was anything to send. */
    private suspend fun push(): Boolean {
        val waiting = dao.all().filter { it.pending != null }
        waiting.forEach { sent ->
            kitchen.write(sent.collection, sent.id, PendingChange.decode(sent.pending!!))
            dao.changeAll { docs ->
                docs.mapNotNull { doc ->
                    when {
                        // Changed again while it was being sent, so it still needs sending
                        !doc.isSameAs(sent) || doc.pending != sent.pending -> doc
                        PendingChange.decode(sent.pending) is PendingChange.Delete -> null
                        else -> doc.copy(pending = null)
                    }
                }
            }
        }
        return waiting.isNotEmpty()
    }

    private fun PlannerDoc.isSameAs(other: PlannerDoc) = collection == other.collection && id == other.id
}

/**
 * What this phone should hold, given what's shared. Changes it hasn't sent yet stay on
 * top. When [joining], what's already shared wins, and anything only this phone has is
 * added to it.
 */
internal fun reconcile(local: List<PlannerDoc>, shared: List<SharedDoc>, joining: Boolean): List<PlannerDoc> {
    val theirs = shared.associateBy { it.collection to it.id }
    val ours = local.mapNotNull { doc ->
        val data = theirs[doc.collection to doc.id]?.data
        val change = doc.pending?.let(PendingChange::decode)
        when {
            joining -> when {
                data != null -> doc.copy(data = data.toString(), pending = null)
                change is PendingChange.Delete -> null
                else -> doc.copy(pending = PendingChange.Set(Json.parseToJsonElement(doc.data).jsonObject).encode())
            }
            change is PendingChange.Delete -> doc
            change != null -> change.applyTo(data)?.let { doc.copy(data = it.toString()) }
            else -> data?.let { doc.copy(data = it.toString()) }
        }
    }
    val known = local.mapTo(HashSet()) { it.collection to it.id }
    return ours + shared.filter { (it.collection to it.id) !in known }
        .map { PlannerDoc(it.collection, it.id, it.data.toString()) }
}
