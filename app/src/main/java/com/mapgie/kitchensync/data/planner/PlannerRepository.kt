package com.mapgie.kitchensync.data.planner

import com.mapgie.kitchensync.data.db.dao.PlannerDocDao
import com.mapgie.kitchensync.data.db.entities.PlannerDoc
import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.MealTagGroup
import com.mapgie.kitchensync.data.model.OneOff
import com.mapgie.kitchensync.data.model.PlannerData
import com.mapgie.kitchensync.data.model.PlannerJson
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.engine.MealPlan
import com.mapgie.kitchensync.engine.keys
import com.mapgie.kitchensync.engine.ovenTempsOf
import com.mapgie.kitchensync.engine.ovensOf
import com.mapgie.kitchensync.engine.movesFor
import com.mapgie.kitchensync.engine.oneOffFood
import com.mapgie.kitchensync.engine.partsOf
import com.mapgie.kitchensync.engine.planMeal
import com.mapgie.kitchensync.engine.postponed
import com.mapgie.kitchensync.engine.startNow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.random.Random

/** The foods, meals and kitchen settings on this phone. Changes save here first and are shared afterwards. */
class PlannerRepository(private val dao: PlannerDocDao) {

    private val changingTags = Mutex()

    val data: Flow<PlannerData> = dao.observeAll()
        .map { docs -> docs.filter { it.pending != DELETED } }
        .map(::read)
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)

    suspend fun saveFood(food: Food) = change(FOODS, food.id, PendingChange.Set(PlannerJson.toJson(food)))

    suspend fun deleteFood(id: String) = change(FOODS, id, PendingChange.Delete)

    /** Shares only the favourite, so it can't undo what the other phone changed in the same food. */
    suspend fun setFavouriteFood(id: String, favourite: Boolean) = change(FOODS, id, PendingChange.Patch(favouritePatch(favourite)))

    /** A meal cooked over two days has one heart between its parts. */
    suspend fun setFavouriteMeal(id: String, favourite: Boolean) =
        data.first().meals.partsOf(id).forEach { change(MEALS, it.id, PendingChange.Patch(favouritePatch(favourite))) }

    /** For a meal nobody ticked. Shares only this, like a favourite. */
    suspend fun setCooked(mealId: String, cooked: Boolean) = patchMeal(mealId) { put("cooked", cooked) }

    private fun favouritePatch(favourite: Boolean) = buildJsonObject { put("favourite", favourite) }

    suspend fun addMeal(meal: Meal) = change(MEALS, meal.id, PendingChange.Set(PlannerJson.toJson(meal)))

    /** Saves what the meal form edits, leaving ticks and times as they are. */
    suspend fun updateMealPlan(meal: Meal) {
        val moves = data.first().meals.find { it.id == meal.id }?.movesFor(meal.serve).orEmpty()
        change(MEALS, meal.id, PendingChange.Patch(JsonObject(PlannerJson.planPatch(meal) + if (moves.isEmpty()) emptyMap() else mapOf("moves" to PlannerJson.movesJson(moves)))))
    }

    /** If it was the rest of another meal, that one has its steps back, or is joined to the part after this one. */
    suspend fun deleteMeal(id: String) {
        val meals = data.first().meals
        val first = meals.find { it.finishedIn?.meal == id }
        val last = meals.find { it.startedIn?.meal == id }
        change(MEALS, id, PendingChange.Delete)
        if (first != null) patchMeal(first.id) { put("finishedIn", last?.let { PlannerJson.otherPartJson(first.finishedIn!!.copy(meal = it.id, day = it.date)) } ?: JsonNull) }
        if (first != null && last != null) patchMeal(last.id) { put("startedIn", PlannerJson.otherPartJson(last.startedIn!!.copy(meal = first.id, day = first.date))) }
    }

    /** Food that has been moved goes with the rest when serving changes, unless [keepMoves], for serving that waits for it. */
    suspend fun setServe(mealId: String, serve: String, keepMoves: Boolean = false) {
        val moves = if (keepMoves) emptyMap() else data.first().meals.find { it.id == mealId }?.movesFor(serve).orEmpty()
        patchMeal(mealId) {
            put("serve", serve)
            if (moves.isNotEmpty()) put("moves", PlannerJson.movesJson(moves))
        }
    }

    /** Has foods go in at a minute of the day, or null to leave it to the plan again. The rest of their steps go with them. */
    suspend fun moveFoods(mealId: String, times: Map<String, Int?>) = patchMeal(mealId) { put("moves", PlannerJson.movesJson(times)) }

    /** Sets an oven whose foods want different temperatures. [key] is the shared oven's. */
    suspend fun setOvenTemp(mealId: String, key: String, temp: Double) = patchMeal(mealId) { put("ovenTemps", PlannerJson.numbers(mapOf(key to temp))) }

    /**
     * Ticks jobs off, or takes the ticks away. A ticked job is done, so the time and oven the
     * plan shows for it are saved too, and nothing entered later can move it.
     */
    suspend fun tick(mealId: String, keys: List<String>, done: Boolean) = if (done) {
        markDone(mealId, keys) { plan ->
            plan.jobs.flatMap { job -> job.keys.map { it to (plan.serve - job.before).mod(24 * 60) } }.toMap().filterKeys { it in keys }
        }
    } else {
        markNotDone(mealId, keys)
    }

    /** Marks jobs as ones nobody will do, or takes that back. Their times stay, so nothing else moves. */
    suspend fun skip(mealId: String, keys: List<String>, skipped: Boolean) =
        patchMeal(mealId) { put("skips", JsonObject(keys.associateWith { JsonPrimitive(skipped) })) }

    /** Changes one of the timers a meal's phones share, leaving the rest of it and the others as they are. */
    suspend fun patchTimer(mealId: String, timerId: String, patch: JsonObject) =
        patchMeal(mealId) { put("timers", JsonObject(mapOf(timerId to patch))) }

    /** Records when jobs really happened, as a minute of the day. Null takes the time away again. */
    suspend fun logTime(mealId: String, keys: List<String>, minuteOfDay: Int?) =
        if (minuteOfDay != null) markDone(mealId, keys) { keys.associateWith { minuteOfDay } } else markNotDone(mealId, keys)

    /** Jobs without a time in the plan, such as prep to do first, only get a tick. */
    private suspend fun markDone(mealId: String, keys: List<String>, times: (MealPlan) -> Map<String, Int>) {
        val now = data.first()
        val meal = now.meals.find { it.id == mealId } ?: return
        val plan = planMeal(meal, now.foods.associateBy { it.id }, now.settings)
        patchDone(mealId, keys, true, times(plan).mapValues { JsonPrimitive(it.value) }, plan.ovensOf(keys).mapValues { JsonPrimitive(it.value) }, keys.filter { it in meal.skips }, plan.ovenTempsOf(keys))
    }

    private suspend fun markNotDone(mealId: String, keys: List<String>) {
        val meal = data.first().meals.find { it.id == mealId } ?: return
        val ovens = meal.ovens.keys.filter { key -> keys.any { key == it || key.endsWith("-$it") } }
        patchDone(mealId, keys, false, keys.filter { it in meal.log }.associateWith { JsonNull }, ovens.associateWith { JsonNull }, keys.filter { it in meal.skips })
    }

    private suspend fun patchDone(
        mealId: String, keys: List<String>, done: Boolean, times: Map<String, JsonElement>, ovens: Map<String, JsonElement>,
        skips: List<String>, ovenTemps: Map<String, Double> = emptyMap(),
    ) = patchMeal(mealId) {
        put("ticks", JsonObject(keys.associateWith { JsonPrimitive(done) }))
        // Doing a skipped step after all, or unticking one, leaves it neither done nor skipped
        if (skips.isNotEmpty()) put("skips", JsonObject(skips.associateWith { JsonPrimitive(false) }))
        if (times.isNotEmpty()) put("log", JsonObject(times))
        if (ovens.isNotEmpty()) put("ovens", JsonObject(ovens))
        if (ovenTemps.isNotEmpty()) put("ovenTemps", PlannerJson.numbers(ovenTemps))
    }

    /** Clears every tick, time and leftover from [meal]. It's still the same cook of it, so its one-off steps stay, and so does what was done on another day. */
    suspend fun restart(meal: Meal) = addMeal(meal.uncooked().copy(oneOffs = meal.oneOffs, startedIn = meal.startedIn))

    /** Adds a step to this meal only, or changes one it has. */
    suspend fun saveOneOff(mealId: String, step: OneOff) {
        val isMoved = data.first().meals.find { it.id == mealId }?.moves.orEmpty().containsKey(step.oneOffFood)
        patchMeal(mealId) {
            put("oneOffs", PlannerJson.oneOffsJson(listOf(step)))
            // The time just given to it wins
            if (isMoved) put("moves", PlannerJson.movesJson(mapOf(step.oneOffFood to null)))
        }
    }

    /** Takes a one-off step away, along with anything that was ticked for it. */
    suspend fun removeOneOff(mealId: String, step: OneOff) = patchMeal(mealId) {
        val gone = JsonObject(step.keys().associateWith { JsonNull })
        put("oneOffs", JsonObject(mapOf(step.id to JsonNull)))
        put("ticks", gone)
        put("log", gone)
        put("ovens", gone)
        put("moves", JsonObject(mapOf(step.oneOffFood to JsonNull)))
    }

    /**
     * Starts a meal at [now] and returns the id of the one to cook: a new meal when this one
     * has been cooked before, which isn't a favourite as well. Null when it can't be, say because the other phone has just begun it.
     */
    suspend fun startNow(mealId: String, now: LocalDateTime): String? {
        val current = data.first()
        val meal = current.meals.find { it.id == mealId } ?: return null
        val start = startNow(meal, current.foods.associateBy { it.id }, current.settings, now) ?: return null
        if (start.again) return newId(meal.name).also { addMeal(start.meal.copy(id = it, favourite = false)) }
        patchMeal(mealId) {
            put("date", start.meal.date)
            put("serve", start.meal.serve)
            if (meal.moves.isNotEmpty()) put("moves", PlannerJson.movesJson(meal.moves.mapValues { null }))
        }
        return mealId
    }

    /**
     * Puts off everything that isn't done to [day], served at [serve]. If some of it is done, that stays where it is
     * and a new meal called [newId] has the rest. Returns the id of the meal that's left to cook, or null if it has gone.
     */
    suspend fun postpone(mealId: String, day: LocalDate, serve: String, today: LocalDate, newId: String): String? {
        val now = data.first()
        val meal = now.meals.find { it.id == mealId && it.finishedIn == null } ?: return null
        val after = meal.postponed(planMeal(meal, now.foods.associateBy { it.id }, now.settings), day, serve, today, newId)
        after.rest?.let { addMeal(it) }
        fun gone(keys: Set<String>) = JsonObject(keys.associateWith { JsonNull })
        patchMeal(mealId) {
            put("date", after.meal.date)
            val finishedIn = after.meal.finishedIn
            if (finishedIn != null) {
                put("finishedIn", PlannerJson.otherPartJson(finishedIn))
            } else {
                put("serve", after.meal.serve)
                put("ticks", gone(meal.ticks.keys))
                put("log", gone(meal.log.keys))
                put("ovens", gone(meal.ovens.keys))
                put("moves", gone(meal.moves.keys))
                if (after.meal.oneOffs.isNotEmpty()) put("oneOffs", PlannerJson.oneOffsJson(after.meal.oneOffs))
            }
        }
        return after.next.id
    }

    suspend fun saveSettings(settings: PlannerSettings) =
        change(SETTINGS, SETTINGS_ID) { saved ->
            PendingChange.Set(if (saved == null) PlannerJson.toJson(settings) else PlannerJson.toJson(settings, saved))
        }

    /** Saves the kitchen. [was] is the place each appliance had before, or null for a new one, so meals keep the ones they chose. */
    suspend fun saveKitchen(settings: PlannerSettings, was: List<Int?>) {
        val meals = data.first().meals
        saveSettings(settings)
        meals.forEach { meal ->
            val after = meal.withAppliancesMoved { n -> was.indexOf(n).takeIf { it >= 0 } }
            if (after != meal) change(MEALS, meal.id, PendingChange.Patch(PlannerJson.appliancePatch(meal, after)))
        }
    }

    /** Changes the meal tags as they are now, so that two quick changes can't undo each other. */
    suspend fun changeMealTags(how: (List<MealTagGroup>) -> List<MealTagGroup>) = changingTags.withLock {
        val now = data.first().settings
        val changed = how(now.mealTags)
        if (changed != now.mealTags) saveSettings(now.copy(mealTags = changed))
    }

    /** Adds everything in [data]. Foods and meals with the same id are replaced; others stay, and so do meal tags if [data] has none. */
    suspend fun import(data: PlannerData) = dao.changeAll { docs ->
        val settings = data.settings.takeIf { it.mealTags.isNotEmpty() }
            ?: data.settings.copy(mealTags = read(docs.filter { it.pending != DELETED }).settings.mealTags)
        val incoming = data.foods.map { imported(FOODS, it.id, PlannerJson.toJson(it)) } +
            data.meals.map { imported(MEALS, it.id, PlannerJson.toJson(it)) } +
            imported(SETTINGS, SETTINGS_ID, PlannerJson.toJson(settings))
        (docs + incoming).associateBy { it.collection to it.id }.values.toList()
    }

    private fun imported(collection: String, id: String, json: JsonObject) =
        PlannerDoc(collection, id, json.toString(), PendingChange.Set(json).encode())

    private suspend fun patchMeal(id: String, patch: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit) =
        change(MEALS, id, PendingChange.Patch(buildJsonObject(patch)))

    private suspend fun change(collection: String, id: String, change: PendingChange) = change(collection, id) { change }

    /** [how] is given what's saved now, or null when there's nothing. */
    private suspend fun change(collection: String, id: String, how: (JsonObject?) -> PendingChange) =
        dao.change(collection, id) { doc ->
            val current = doc?.takeIf { it.pending != DELETED }
            val saved = current?.let { Json.parseToJsonElement(it.data).jsonObject }
            val change = how(saved)
            val data = change.applyTo(saved)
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
            nothingSaved = docs.isEmpty(),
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
