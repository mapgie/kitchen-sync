package com.mapgie.kitchensync.decisions

import android.app.Application
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.mapgie.kitchensync.data.model.Appliance
import com.mapgie.kitchensync.data.model.CookMethod
import com.mapgie.kitchensync.data.model.CookStep
import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.Kitchen
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.MealItem
import com.mapgie.kitchensync.data.model.MethodKind
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.data.model.SpecialFrom
import com.mapgie.kitchensync.data.model.SpecialStep
import com.mapgie.kitchensync.data.planner.FakeDao
import com.mapgie.kitchensync.data.planner.PlannerRepository
import com.mapgie.kitchensync.engine.PlanJob
import com.mapgie.kitchensync.engine.planMeal
import com.mapgie.kitchensync.ui.planner.PlannerViewModel
import com.mapgie.kitchensync.ui.planner.tidied
import com.mapgie.kitchensync.ui.screens.foods.FoodEditScreen
import com.mapgie.kitchensync.ui.theme.KitchenSyncTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val CHOSEN_STEP = "You can say which cooking step a special instruction belongs to."

/** Sprouts take 5 minutes in the microwave, then 12 on the hob. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w400dp-h800dp")
class InstructionStepTest {

    @get:Rule(order = 0) val decisions = ProtectsDecisions()

    @get:Rule(order = 1) val emptyActivity = EmptyActivity()
    @get:Rule(order = 2) val screen = createComposeRule()

    private val settings = PlannerSettings(
        methods = listOf(CookMethod("microwave", "Microwave", MethodKind.MICROWAVE), CookMethod("hob", "Hob", MethodKind.HOB)),
        kitchen = Kitchen(appliances = listOf(Appliance("Oven"))),
    )
    private val butter = SpecialStep("Add butter", 2, SpecialFrom.START)
    private val sprouts = Food(
        "sprouts", "Sprouts",
        cook = listOf(CookStep("microwave", 5.0), CookStep("hob", 12.0)),
        special = listOf(butter),
    )

    private fun jobs(vararg special: SpecialStep, food: Food = sprouts): Map<String, PlanJob> {
        val meal = Meal("m", "Dinner", serve = "18:00", items = listOf(MealItem(food.id)))
        val plan = planMeal(meal, mapOf(food.id to food.copy(special = special.toList())), settings)
        return plan.jobs.flatMap { job -> job.keys.map { it.removePrefix("${food.id}-") to job } }.toMap()
    }

    /** How long after [step] goes on the instruction is done. */
    private fun Map<String, PlanJob>.minutesAfter(step: String) = getValue(step).before - getValue("s0").before

    @Test
    @Decision(CHOSEN_STEP)
    fun `an instruction is timed from the start, the end or the middle of its own step`() {
        assertEquals(2, jobs(butter.copy(step = 0)).minutesAfter("c0"))
        assertEquals(2, jobs(butter.copy(step = 1)).minutesAfter("c1"))
        assertEquals(3, jobs(butter.copy(step = 0, from = SpecialFrom.END)).minutesAfter("c0"))
        assertEquals(10, jobs(butter.copy(step = 1, from = SpecialFrom.END)).minutesAfter("c1"))
        assertEquals(6, jobs(butter.copy(step = 1, from = SpecialFrom.HALF)).minutesAfter("c1"))
        assertEquals(6, jobs(butter.copy(step = 1, at = 1, from = SpecialFrom.TIMES)).let { it.getValue("c1").before - it.getValue("s0-1").before })
    }

    @Test
    @Decision(CHOSEN_STEP)
    fun `the Cook screen says which step an instruction is for`() {
        assertEquals("During the hob step.", jobs(butter.copy(step = 1)).getValue("s0").detail)
        val boiled = sprouts.copy(cook = listOf(sprouts.cook[0], sprouts.cook[1].copy(label = "Boil")))
        assertEquals("During the boil step.", jobs(butter.copy(step = 1), food = boiled).getValue("s0").detail)
    }

    @Test
    fun `an instruction never falls outside its step, however many minutes it says`() {
        val late = jobs(butter.copy(step = 0, at = 30))
        assertEquals(5, late.minutesAfter("c0"))
        val early = jobs(butter.copy(step = 1, at = 30, from = SpecialFrom.END))
        assertEquals(0, early.minutesAfter("c1"))
    }

    @Test
    fun `an instruction with no step is timed over all the cooking, as before`() {
        assertEquals(2, jobs(butter).minutesAfter("c0"))
        assertEquals("", jobs(butter).getValue("s0").detail)
        assertEquals(jobs(butter), jobs(butter.copy(step = 9)))
    }

    @Test
    @Decision(CHOSEN_STEP)
    fun `removing a cooking step leaves the other instructions with their own steps`() {
        val food = sprouts.copy(special = listOf(butter.copy(step = 0), butter.copy(step = 1), butter))
        assertEquals(listOf(null, 0, null), food.withCookSteps { it != 0 }.special.map { it.step })
        // A step added but never filled in goes when the food is saved
        val messy = food.copy(cook = listOf(food.cook[0], CookStep("", 0.0), food.cook[1]), special = listOf(butter.copy(step = 2)))
        assertEquals(1, tidied(messy).special.single().step)
    }

    private fun openTheForm(food: Food) {
        runBlocking { PlannerRepository(FakeDao()).also { it.saveSettings(settings) } }.let { planner ->
            val viewModel = PlannerViewModel(planner)
            viewModel.editFood(food)
            draft = { viewModel.foodDraft }
            screen.setContent {
                KitchenSyncTheme { Surface { viewModel.data.collectAsState().value?.let { FoodEditScreen(it, viewModel, onClose = {}) } } }
            }
        }
        screen.waitUntil(5_000) { screen.onAllNodes(hasText("Add butter")).fetchSemanticsNodes().isNotEmpty() }
    }

    private lateinit var draft: () -> Food?

    @Test
    @Decision(CHOSEN_STEP)
    fun `the step is chosen on the food form`() {
        openTheForm(sprouts)
        screen.onNodeWithText("No particular step").performScrollTo().performClick()
        screen.onNodeWithText("Step 2: Hob").performClick()
        screen.waitForIdle()
        assertEquals(1, draft()?.special?.single()?.step)
    }

    @Test
    fun `a food with one cooking step isn't asked which step`() {
        openTheForm(sprouts.copy(cook = sprouts.cook.take(1)))
        screen.onAllNodes(hasText("Cooking step")).assertCountEquals(0)
    }
}
