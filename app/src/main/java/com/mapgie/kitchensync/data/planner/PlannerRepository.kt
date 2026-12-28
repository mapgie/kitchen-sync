package com.mapgie.kitchensync.data.planner

import com.mapgie.kitchensync.data.db.dao.PlannerDocDao
import com.mapgie.kitchensync.data.db.entities.PlannerDoc
import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.PlannerData
import com.mapgie.kitchensync.data.model.PlannerJson
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.engine.planMeal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlin.random.Random

/** The foods, meals and kitchen settings on this phone. Changes save here first and are shared afterwards. */
class PlannerRepository(private val dao: PlannerDocDao) {

    val data: Flow<PlannerData> = dao.observeAll()
        .map { docs -> docs.filter { it.pending != DELETED } }
        .map(::read)
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)

    suspend fun saveFood(food: Food) = change(FOODS, food.id, PendingChange.Set(PlannerJson.toJson(food)))

    suspend fun deleteFood(id: String) = change(FOODS, id, PendingChange.Delete)

    /** Remembers how many meals a pack made, without touching the rest of the food. */
    suspend fun setPackLasts(foodId: String, meals: Int?) = change(
        FOODS, foodId, PendingChange.Patch(buildJsonObject { put("lasts", meals?.let(::JsonPrimitive) ?: JsonPrimitive("")) }),
    )

    suspend fun addMeal(meal: Meal) = change(MEALS, meal.id, PendingChange.Set(PlannerJson.toJson(meal)))

    /** Saves what the meal form edits, leaving ticks and times as they are. */
    suspend fun updateMealPlan(meal: Meal) = change(MEALS, meal.id, PendingChange.Patch(PlannerJson.planPatch(meal)))

    suspend fun deleteMeal(id: String) = change(MEALS, id, PendingChange.Delete)

    suspend fun setServe(mealId: String, serve: String) = patchMeal(mealId) { put("serve", serve) }

    suspend fun setExtraMeals(mealId: String, extra: Int) = patchMeal(mealId) { put("extra", extra) }

    /**
     * Ticks jobs off, or takes the ticks away. A ticked job is done, so the time the plan
     * shows for it is saved too, and nothing entered later can move it.
     */
    suspend fun tick(mealId: String, keys: List<String>, done: Boolean) {
        val times = if (done) plannedTimes(mealId, keys) else loggedKeys(mealId, keys).associateWith { JsonNull }
        patchMeal(mealId) {
            put("ticks", JsonObject(keys.associateWith { JsonPrimitive(done) }))
            if (times.isNotEmpty()) put("log", JsonObject(times))
        }
    }

    private suspend fun loggedKeys(mealId: String, keys: List<String>): Set<String> =
        data.first().meals.find { it.id == mealId }?.log.orEmpty().keys.intersect(keys.toSet())

    /** The minute of the day the plan shows for each of [keys]. Jobs without a time, such as prep to do first, are left out. */
    private suspend fun plannedTimes(mealId: String, keys: List<String>): Map<String, JsonPrimitive> {
        val now = data.first()
        val meal = now.meals.find { it.id == mealId } ?: return emptyMap()
        val plan = planMeal(meal, now.foods.associateBy { it.id }, now.settings)
        return plan.jobs.flatMap { job -> job.keys.map { it to JsonPrimitive((plan.serve - job.before).mod(24 * 60)) } }
            .toMap().filterKeys { it in keys }
    }

    /** Records when jobs really happened, as a minute of the day. Null takes the time away again. */
    suspend fun logTime(mealId: String, keys: List<String>, minuteOfDay: Int?) = patchMeal(mealId) {
        put("log", JsonObject(keys.associateWith { minuteOfDay?.let(::JsonPrimitive) ?: JsonNull }))
        put("ticks", JsonObject(keys.associateWith { JsonPrimitive(minuteOfDay != null) }))
    }

    /** Clears every tick, time and leftover from [meal]. */
    suspend fun restart(meal: Meal) = addMeal(meal.copy(ticks = emptyMap(), log = emptyMap(), extra = 0))

    suspend fun saveSettings(settings: PlannerSettings) =
        change(SETTINGS, SETTINGS_ID, PendingChange.Set(PlannerJson.toJson(settings)))

    /** Adds everything in [data]. Foods and meals with the same id are replaced; others stay. */
    suspend fun import(data: PlannerData) = dao.changeAll { docs ->
        val incoming = data.foods.map { imported(FOODS, it.id, PlannerJson.toJson(it)) } +
            data.meals.map { imported(MEALS, it.id, PlannerJson.toJson(it)) } +
            imported(SETTINGS, SETTINGS_ID, PlannerJson.toJson(data.settings))
        (docs + incoming).associateBy { it.collection to it.id }.values.toList()
    }

    private fun imported(collection: String, id: String, json: JsonObject) =
        PlannerDoc(collection, id, json.toString(), PendingChange.Set(json).encode())

    private suspend fun patchMeal(id: String, patch: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit) =
        change(MEALS, id, PendingChange.Patch(buildJsonObject(patch)))

    private suspend fun change(collection: String, id: String, change: PendingChange) =
        dao.change(collection, id) { doc ->
            val current = doc?.takeIf { it.pending != DELETED }
            val data = change.applyTo(current?.let { Json.parseToJsonElement(it.data).jsonObject })
            when {
                data != null -> PlannerDoc(
                    collection, id, data.toString(),
                    (current?.pending?.let(PendingChange::decode)?.then(change) ?: change).encode(),
                )
                // Kept, marked as deleted, until the other phone has been told
                change is PendingChange.Delete -> doc?.copy(pending = DELETED)
                else -> null
            }
        }

    private fun read(docs: List<PlannerDoc>): PlannerData {
        val byCollection = docs.groupBy({ it.collection }) { Json.parseToJsonElement(it.data).jsonObject }
        return PlannerData(
            settings = byCollection[SETTINGS]?.firstOrNull()?.let(PlannerJson::settings) ?: DEFAULT_SETTINGS,
            foods = byCollection[FOODS].orEmpty().map(PlannerJson::food).sortedBy { it.name.lowercase() },
            // Newest first
            meals = byCollection[MEALS].orEmpty().map(PlannerJson::meal)
                .sortedWith(compareByDescending<Meal> { it.date }.thenByDescending { it.serve }),
        )
    }

    companion object {
        const val FOODS = "foods"
        const val MEALS = "meals"
        const val SETTINGS = "settings"
        const val SETTINGS_ID = "main"
        internal val DELETED = PendingChange.Delete.encode()

        /** A readable id that won't clash with one made on the other phone. */
        fun newId(name: String): String {
            val slug = name.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').take(40).ifEmpty { "item" }
            val suffix = (1..5).map { "abcdefghijklmnopqrstuvwxyz0123456789"[Random.nextInt(36)] }.joinToString("")
            return "$slug-$suffix"
        }
    }
}
