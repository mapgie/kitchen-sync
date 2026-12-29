package com.mapgie.kitchensync.decisions

import android.app.Application
import android.os.Looper
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.mapgie.kitchensync.data.model.Appliance
import com.mapgie.kitchensync.data.model.ApplianceJob
import com.mapgie.kitchensync.data.model.CookMethod
import com.mapgie.kitchensync.data.model.CookStep
import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.Kitchen
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.MealItem
import com.mapgie.kitchensync.data.model.MethodKind
import com.mapgie.kitchensync.data.model.OneOff
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.data.planner.FakeDao
import com.mapgie.kitchensync.data.planner.PlannerRepository
import com.mapgie.kitchensync.engine.MealPlan
import com.mapgie.kitchensync.engine.keys
import com.mapgie.kitchensync.engine.planMeal
import com.mapgie.kitchensync.ui.planner.PlannerViewModel
import com.mapgie.kitchensync.ui.screens.cook.CookScreen
import com.mapgie.kitchensync.ui.theme.KitchenSyncTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Runs the real Cook screen, with enough steps that they don't all fit on it. Chips and nuggets can come out of the oven together. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w400dp-h800dp")
class StepStaysPutTest {

    @get:Rule(order = 0) val decisions = ProtectsDecisions()

    @get:Rule(order = 1) val emptyActivity = EmptyActivity()
    @get:Rule(order = 2) val screen = createComposeRule()

    private val planner = PlannerRepository(FakeDao())
    private val viewModel = PlannerViewModel(planner)

    private val foods = listOf("Rice" to 50.0, "Lentils" to 42.0, "Potatoes" to 34.0, "Carrots" to 26.0, "Beans" to 18.0, "Peas" to 10.0)
        .map { (name, minutes) -> Food(name.lowercase(), name, cook = listOf(CookStep("hob", minutes))) } +
        listOf("Chips" to 30.0, "Nuggets" to 20.0).map { (name, minutes) -> Food(name.lowercase(), name, cook = listOf(CookStep("oven", minutes, temp = "200"))) }

    @Before
    fun planDinner() = runBlocking {
        planner.saveSettings(
            PlannerSettings(
                methods = listOf(CookMethod("hob", "Hob", MethodKind.HOB), CookMethod("oven", "Oven", MethodKind.OVEN)),
                kitchen = Kitchen(appliances = listOf(Appliance("Oven"))),
            ),
        )
        foods.forEach { planner.saveFood(it) }
        planner.addMeal(Meal("m", "Dinner", serve = "18:00", items = foods.map { MealItem(it.id) }))
    }

    private fun plan(): MealPlan = runBlocking { planner.data.first() }.let { data -> planMeal(data.meals.single(), data.foods.associateBy { it.id }, data.settings) }
    private fun place(key: String) = plan().jobs.indexOfFirst { key in it.keys }
    private fun title(key: String) = plan().jobs.single { key in it.keys }.title

    /** The time of a step, which is always at the start of its row. */
    private fun time(key: String) = hasContentDescription(", ${title(key)}. Enter the real time", substring = true)
    private fun top(key: String) = screen.onNode(time(key)).getUnclippedBoundsInRoot().top.value

    private fun showCook(at: String) {
        screen.setContent {
            KitchenSyncTheme { Surface { viewModel.data.collectAsState().value?.let { CookScreen(it, viewModel, emptyList(), {}, onEditMeal = {}, onNewFood = {}, onKitchen = {}) } } }
        }
        screen.waitUntil(5_000) { screen.onAllNodes(hasScrollToNodeAction()).fetchSemanticsNodes().isNotEmpty() }
        screen.onNode(hasScrollToNodeAction()).performScrollToNode(time(at))
    }

    /** Saving finishes on the main thread, which only runs here when it's told to. */
    private fun waitForSave(done: (Meal) -> Boolean) {
        screen.waitUntil(5_000) {
            screen.waitForIdle()
            shadowOf(Looper.getMainLooper()).idle()
            done(runBlocking { planner.data.first() }.meals.single())
        }
        screen.waitForIdle()
    }

    private fun changeHour(key: String, to: String) {
        screen.onNode(time(key)).performClick()
        screen.onNodeWithContentDescription("Hour, 17").performScrollTo().performClick()
        screen.onNodeWithText(to).performClick()
        screen.onNodeWithText("Save").performScrollTo()
    }

    @Test
    @Decision("When a step's time is changed, that step stays where it is on the screen and is marked, in words too.")
    fun `a step given an earlier time stays put, says it was changed, and has its timer beside it`() {
        showCook("beans-c0")
        val was = place("beans-c0")
        changeHour("beans-c0", "16")
        val top = top("beans-c0")
        screen.onNodeWithText("Save").performClick()
        waitForSave { "beans-c0" in it.log }

        assertTrue("the step didn't move in the list, so this shows nothing", place("beans-c0") < was - 1)
        assertEquals(top.coerceAtLeast(0f), top("beans-c0"), 8f)
        screen.onNode(time("beans-c0")).assertIsDisplayed()
        val mark = screen.onNodeWithText("Last changed").assertIsDisplayed().getUnclippedBoundsInRoot().top.value
        assertEquals("the mark is on another step", top("beans-c0"), mark, 30f)
        // The card at the top of the screen can offer it too
        val timers = screen.onAllNodes(hasContentDescription("Set timer for Beans", substring = true)).fetchSemanticsNodes().map { it.positionInRoot.y }
        val next = top(plan().jobs[place("beans-c0") + 1].keys.first())
        assertTrue("the timers are at $timers, but the step is from $mark to $next", timers.any { it in mark..next })
    }

    @Test
    @Decision("When a step's time is changed, that step stays where it is on the screen and is marked, in words too.")
    fun `a step given a later time stays put`() {
        // Already on, so they don't move later with it
        runBlocking { planner.tick("m", listOf("beans-c0", "peas-c0"), true) }
        showCook("carrots-c0")
        val was = place("carrots-c0")
        changeHour("carrots-c0", "18")
        val top = top("carrots-c0")
        screen.onNodeWithText("Save").performClick()
        waitForSave { "carrots-c0" in it.log }

        assertNotEquals("the step didn't move in the list, so this shows nothing", was, place("carrots-c0"))
        assertEquals(top.coerceAtLeast(0f), top("carrots-c0"), 8f)
    }

    @Test
    fun `steps done together stay put when a time splits them into two`() {
        // Few enough to take them out together, with nothing else to do that minute
        runBlocking { planner.data.first().meals.single().let { planner.addMeal(it.copy(items = listOf("rice", "chips", "nuggets").map(::MealItem))) } }
        showCook("chips-out")
        assertEquals(place("chips-out"), place("nuggets-out"))
        changeHour("chips-out", "16")
        val top = top("chips-out")
        screen.onNodeWithText("Save").performClick()
        waitForSave { "chips-out" in it.log }

        assertNotEquals(place("chips-out"), place("nuggets-out"))
        assertEquals(top.coerceAtLeast(0f), top("chips-out"), 8f)
        screen.onAllNodesWithText("Last changed").assertCountEquals(2)
    }

    @Test
    fun `the mark goes once another step is ticked, and the ticked one stays put`() {
        showCook("beans-c0")
        changeHour("beans-c0", "16")
        screen.onNodeWithText("Save").performClick()
        waitForSave { "beans-c0" in it.log }
        screen.onNode(hasScrollToNodeAction()).performScrollToNode(time("carrots-c0"))
        val top = top("carrots-c0")
        screen.onNodeWithContentDescription(title("carrots-c0")).performClick()
        waitForSave { "carrots-c0" in it.log }

        assertEquals(top, top("carrots-c0"), 1f)
        screen.onAllNodesWithText("Last changed").assertCountEquals(0)
    }

    @Test
    @Decision("When a step's time is changed, that step stays where it is on the screen and is marked, in words too.")
    fun `a step added just for this meal stays put and is marked too`() {
        val fillet = OneOff("fillet", "Fillet", 12, job = ApplianceJob.HOB, start = 17 * 60 + 38)
        runBlocking { planner.saveOneOff("m", fillet) }
        val (goesIn) = fillet.keys().filter { key -> plan().jobs.any { key in it.keys } }
        showCook(goesIn)
        val was = place(goesIn)
        changeHour(goesIn, "16")
        val top = top(goesIn)
        screen.onNodeWithText("Save").performClick()
        waitForSave { goesIn in it.log }

        assertTrue("the step didn't move in the list, so this shows nothing", place(goesIn) < was - 1)
        assertEquals(top.coerceAtLeast(0f), top(goesIn), 8f)
        val mark = screen.onNodeWithText("Last changed").assertIsDisplayed().getUnclippedBoundsInRoot().top.value
        assertEquals("the mark is on another step", top(goesIn), mark, 30f)
    }

    @Test
    fun `starting the meal again takes the mark away`() {
        showCook("rice-c0")
        changeHour("rice-c0", "16")
        screen.onNodeWithText("Save").performClick()
        waitForSave { "rice-c0" in it.log }
        screen.onNodeWithText("Last changed").assertExists()
        screen.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Start again"))
        screen.onNodeWithText("Start again").performClick()
        screen.onNode(hasText("Start again") and hasAnyAncestor(isDialog())).performClick()
        waitForSave { it.log.isEmpty() }
        screen.onNode(hasScrollToNodeAction()).performScrollToNode(time("rice-c0"))
        screen.onAllNodesWithText("Last changed").assertCountEquals(0)
    }

    /** The step at the very top of the screen, which can be part-way off it. */
    private fun firstStep(): String {
        val times = SemanticsMatcher("a step's time") { node ->
            node.config.getOrNull(SemanticsProperties.ContentDescription)?.any { it.endsWith("Enter the real time") } == true
        }
        val title = screen.onAllNodes(times).fetchSemanticsNodes().minBy { it.positionInRoot.y }
            .config[SemanticsProperties.ContentDescription].single().substringAfter(", ").substringBefore(". Enter")
        return plan().jobs.first { it.title == title }.keys.first()
    }

    @Test
    fun `a time changed on the other phone doesn't carry the list away with that step`() {
        // Already on, so that only the carrots move
        runBlocking { planner.tick("m", foods.map { "${it.id}-c0" } - "carrots-c0", true) }
        showCook("beans-c0")
        // Far enough that a step is at the top of the screen, as the list follows whatever is there
        screen.onNode(hasScrollToNodeAction()).performTouchInput { swipeUp(startY = bottom - 100, endY = bottom - 450, durationMillis = 2_000) }
        screen.waitForIdle()
        val first = firstStep()
        val other = plan().jobs[place(first) + 1].keys.first()
        val top = top(other)
        val was = place(first)
        runBlocking { planner.logTime("m", listOf(first), 16 * 60) }
        waitForSave { first in it.log }

        assertTrue("the step didn't move in the list, so this shows nothing", place(first) < was)
        assertEquals(top, top(other), 1f)
    }

    @Test
    fun `a time being entered stays put when the other phone changes a step`() {
        showCook("beans-c0")
        screen.onNode(time("beans-c0")).performClick()
        screen.onNodeWithText("Save").performScrollTo()
        val top = top("beans-c0")
        val was = place("beans-c0")
        runBlocking { planner.logTime("m", listOf("peas-c0"), 16 * 60) }
        waitForSave { "peas-c0" in it.log }

        assertNotEquals("nothing moved past the step, so this shows nothing", was, place("beans-c0"))
        assertEquals(top, top("beans-c0"), 1f)
        screen.onNodeWithText("I did this at").assertExists()
    }
}
