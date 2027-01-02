package com.mapgie.kitchensync.ui.planner

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.mapgie.kitchensync.KitchenSyncApplication
import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.MealItem
import com.mapgie.kitchensync.data.model.MealLabel
import com.mapgie.kitchensync.data.model.MealTagGroup
import com.mapgie.kitchensync.data.model.MethodKind
import com.mapgie.kitchensync.data.model.OneOff
import com.mapgie.kitchensync.data.model.PlannerData
import com.mapgie.kitchensync.data.model.PlannerJson
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.data.model.servedAt
import com.mapgie.kitchensync.data.planner.PlannerRepository
import com.mapgie.kitchensync.engine.TickChange
import com.mapgie.kitchensync.engine.withBowlName
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime

/** Shared by the planner's screens, so a half-finished food or meal survives moving between them. */
class PlannerViewModel(private val repository: PlannerRepository) : ViewModel() {

    /** Null until the saved foods and meals have loaded. */
    val data: StateFlow<PlannerData?> =
        repository.data.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** The meal chosen on the Cook screen, or null to follow the next one coming up. */
    var cookingId by mutableStateOf<String?>(null)

    /** The meal open in the read-only view. */
    var viewingId by mutableStateOf<String?>(null)

    /** The unsaved food or meal, or null when none is being edited. A blank id means it's new. */
    var foodDraft by mutableStateOf<Food?>(null)
    var mealDraft by mutableStateOf<Meal?>(null)

    /** Set when a food is being added from the meal form, so it's added to the meal once saved. */
    var addingToMeal by mutableStateOf(false)
        private set

    private fun save(block: suspend PlannerRepository.() -> Unit) {
        viewModelScope.launch { repository.block() }
    }

    // Cooking

    fun tick(mealId: String, keys: List<String>, done: Boolean) = save { tick(mealId, keys, done) }
    fun change(mealId: String, ticks: List<TickChange>) = save { ticks.forEach { tick(mealId, it.keys, it.done) } }
    fun skip(mealId: String, keys: List<String>, skipped: Boolean) = save { skip(mealId, keys, skipped) }
    fun logTime(mealId: String, keys: List<String>, minuteOfDay: Int?) = save { logTime(mealId, keys, minuteOfDay) }
    fun setServe(mealId: String, serve: String, keepMoves: Boolean = false) = save { setServe(mealId, serve, keepMoves) }
    fun moveFoods(mealId: String, times: Map<String, Int?>) = save { moveFoods(mealId, times) }
    fun setOvenTemp(mealId: String, key: String, temp: Double) = save { setOvenTemp(mealId, key, temp) }
    fun restart(meal: Meal) = save { restart(meal) }

    /** The meal the add a step page is for, and the step being changed there, or null for a new one. */
    var addingStepTo by mutableStateOf<String?>(null)
        private set
    var changingStep by mutableStateOf<OneOff?>(null)
        private set

    fun openStep(mealId: String, step: OneOff?) {
        addingStepTo = mealId
        changingStep = step
    }

    fun saveOneOff(mealId: String, step: OneOff) =
        save { saveOneOff(mealId, step.copy(id = step.id.ifEmpty { PlannerRepository.newId(step.name) })) }
    fun removeOneOff(mealId: String, step: OneOff) = save { removeOneOff(mealId, step) }

    /** Begins [meal] this minute and opens it on the Cook screen. */
    fun startNow(meal: Meal) {
        cookingId = meal.id
        save { startNow(meal.id, LocalDateTime.now())?.let { cookingId = it } }
    }

    /** The meal the Postpone page is for. */
    var postponingId by mutableStateOf<String?>(null)

    /** Cook then shows what's left. [onDone] is given its id. */
    fun postpone(meal: Meal, day: LocalDate, serve: String, onDone: suspend (String) -> Unit = {}) = save {
        postpone(meal.id, day, serve, LocalDate.now(), PlannerRepository.newId(meal.name))?.let { cookingId = it; onDone(it) }
    }

    // Favourites

    fun setFavouriteFood(id: String, favourite: Boolean) = save { setFavouriteFood(id, favourite) }
    fun setFavouriteMeal(id: String, favourite: Boolean) = save { setFavouriteMeal(id, favourite) }

    // Meals

    /** Only starts with a label if [labelled], as otherwise nobody would see it had one. */
    fun newMeal(labelled: Boolean = false) {
        val label = if (labelled) MealLabel.DINNER.id else ""
        mealDraft = Meal(id = "", name = "", date = LocalDate.now().toString(), serve = "18:00", label = label)
    }

    fun editMeal(meal: Meal) {
        mealDraft = meal
    }

    /**
     * Plans [meal] again as a new meal, and leaves this one as it is. The new one isn't a favourite too,
     * or the favourites would fill up with copies. If it's for today, it's ready to open on the Cook screen.
     */
    fun makeAgain(meal: Meal, day: LocalDate, serve: String) {
        // Its label is asked for as a new meal's, so a dinner made again at midday becomes a lunch
        val label = meal.copy(id = "").servedAt(serve).label
        val again = meal.uncooked()
            .copy(id = PlannerRepository.newId(meal.name), date = day.toString(), serve = serve, label = label, favourite = false)
        save { addMeal(again) }
        if (day == LocalDate.now()) cookingId = again.id
    }

    /** Returns what's missing, or null once saved. */
    fun saveMeal(): String? {
        val draft = mealDraft ?: return null
        if (draft.items.isEmpty()) return "Pick at least one food first."
        val name = draft.name.trim().ifEmpty {
            data.value?.foods?.find { it.id == draft.items.first().food }?.name ?: "Meal"
        }
        val isNew = draft.id.isEmpty()
        val meal = draft.copy(id = draft.id.ifEmpty { PlannerRepository.newId(name) }, name = name)
        save { if (isNew) addMeal(meal) else updateMealPlan(meal) }
        cookingId = meal.id
        mealDraft = null
        return null
    }

    fun deleteMeal(id: String) {
        mealDraft = null
        if (cookingId == id) cookingId = null
        save { deleteMeal(id) }
    }

    // Foods

    fun newFood(forMeal: Boolean = false) {
        addingToMeal = forMeal
        foodDraft = Food(id = "", name = "")
    }

    fun editFood(food: Food) {
        addingToMeal = false
        foodDraft = food
    }

    fun copyFood() {
        foodDraft = foodDraft?.let { it.copy(id = "", name = "${it.name} copy", favourite = false) }
    }

    /** Returns what's missing, or null once saved. */
    fun saveFood(): String? {
        val draft = foodDraft ?: return null
        val now = data.value ?: return null
        foodProblem(draft, now.settings)?.let { return it }
        // It may have been made a favourite while this draft was waiting to be saved
        val favourite = now.foods.find { it.id == draft.id }?.favourite ?: draft.favourite
        val food = tidied(draft).copy(id = draft.id.ifEmpty { PlannerRepository.newId(draft.name.trim()) }, favourite = favourite)
        save { saveFood(food) }
        if (addingToMeal) {
            mealDraft = mealDraft?.let { it.copy(items = it.items + MealItem(food.id)) }
        }
        foodDraft = null
        return null
    }

    fun deleteFood(id: String) {
        foodDraft = null
        save { deleteFood(id) }
    }

    // Kitchen and lists

    fun saveSettings(settings: PlannerSettings) = save { saveSettings(settings) }

    fun changeMealTags(how: (List<MealTagGroup>) -> List<MealTagGroup>) = save { changeMealTags(how) }

    fun saveKitchen(settings: PlannerSettings, was: List<Int?>) = save { saveKitchen(settings, was) }

    /** Renames a prep or finishing job in the list and in every food that uses it. */
    fun renamePrep(settings: PlannerSettings, from: String, to: String) = renameInFoods(settings) { food ->
        food.copy(prep = food.prep.map { if (it.what == from) it.copy(what = to) else it })
    }

    fun renameFinish(settings: PlannerSettings, from: String, to: String) = renameInFoods(settings) { food ->
        food.copy(finish = food.finish.map { if (it.what == from) it.copy(what = to) else it })
    }

    /** Renames a tag everywhere and sorts it into the tag category [group], blank for none. */
    fun changeTag(from: String, to: String, group: String) {
        val settings = data.value?.settings ?: return
        renameInFoods(settings.copy(tagIn = settings.tagIn - from + (to to group))) { food ->
            food.copy(tags = food.tags.map { if (it == from) to else it }.distinct())
        }
    }

    fun deleteTag(tag: String) {
        val settings = data.value?.settings ?: return
        renameInFoods(settings.copy(tagIn = settings.tagIn - tag)) { it.copy(tags = it.tags - tag) }
    }

    private fun renameInFoods(settings: PlannerSettings, change: (Food) -> Food) {
        val foods = data.value?.foods.orEmpty()
        save {
            saveSettings(settings)
            foods.forEach { food -> change(food).takeIf { it != food }?.let { saveFood(it) } }
        }
    }

    // Import and export

    /** Adds everything in a web planner export, and says how it went. */
    fun import(text: String, onDone: (String) -> Unit) {
        viewModelScope.launch {
            onDone(
                try {
                    val imported = PlannerJson.parseExport(text)
                    repository.import(imported)
                    "Added ${plural(imported.foods.size, "food", "foods")} and ${plural(imported.meals.size, "meal", "meals")}."
                } catch (e: PlannerJson.NotAPlannerFile) {
                    e.message.orEmpty()
                },
            )
        }
    }

    fun export(): String? = data.value?.let(PlannerJson::export)

    class Factory(private val app: KitchenSyncApplication) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = PlannerViewModel(app.plannerRepository) as T
    }
}

/** What stops [food] being saved, or null when it's fine. */
internal fun foodProblem(food: Food, settings: PlannerSettings): String? {
    if (food.name.isBlank()) return "Give it a name first."
    food.cook.filter { it.method.isNotEmpty() }.forEach { step ->
        val kind = step.kind(settings)
        val name = settings.methods.find { it.id == step.method }?.name?.lowercase() ?: "cooking"
        if (kind != MethodKind.NONE && step.minutes <= 0) return "Add the minutes for the $name step."
        if (kind == MethodKind.OVEN && step.ovenTemp <= 0) return "Add a temperature for the $name step."
    }
    return null
}

/** Drops rows that were added but never filled in. */
internal fun tidied(food: Food): Food = food.withCookSteps { food.cook[it].method.isNotEmpty() }.run {
    copy(
        name = name.trim(),
        prep = prep.map { it.withBowlName().copy(later = it.later && it.usedIn != null) }.filter { it.what.isNotEmpty() },
        cook = cook.map { step -> step.copy(also = step.also.filter { it.temp > 0 && it.minutes > 0 }) },
        special = special.filter { it.text.isNotBlank() }.map { it.copy(text = it.text.trim()) },
        finish = finish.filter { it.what.isNotEmpty() },
    )
}
