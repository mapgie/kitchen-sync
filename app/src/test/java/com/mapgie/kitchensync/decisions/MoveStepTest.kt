package com.mapgie.kitchensync.decisions

import android.app.Application
import android.os.Looper
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import com.mapgie.kitchensync.data.model.Appliance
import com.mapgie.kitchensync.data.model.ApplianceJob
import com.mapgie.kitchensync.data.model.CookMethod
import com.mapgie.kitchensync.data.model.CookStep
import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.Kitchen
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.MealItem
import com.mapgie.kitchensync.data.model.MethodKind
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.data.planner.FakeDao
import com.mapgie.kitchensync.data.planner.PlannerRepository
import com.mapgie.kitchensync.engine.MealPlan
import com.mapgie.kitchensync.engine.clockTime
import com.mapgie.kitchensync.engine.planMeal
import com.mapgie.kitchensync.ui.planner.PlannerViewModel
import com.mapgie.kitchensync.ui.screens.cook.CookScreen
import com.mapgie.kitchensync.ui.theme.KitchenSyncTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Drags steps on the real Cook screen. Everything is on the hob, for serving at 18:00. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w400dp-h900dp")
class MoveStepTest {
    @get:Rule(order = 0) val decisions = ProtectsDecisions()
    @get:Rule(order = 1) val emptyActivity = EmptyActivity()
    @get:Rule(order = 2) val screen = createComposeRule()

    private val planner = PlannerRepository(FakeDao())
    private val viewModel = PlannerViewModel(planner)
    private val foods = listOf("Rice" to 50.0, "Lentils" to 42.0, "Carrots" to 26.0, "Gravy" to 20.0, "Peas" to 10.0)
        .map { (name, minutes) -> Food(name.lowercase(), name, cook = listOf(CookStep("hob", minutes))) }

    @Before
    fun planDinner() = runBlocking {
        planner.saveSettings(
            PlannerSettings(methods = listOf(CookMethod("hob", "Hob", MethodKind.HOB)), kitchen = Kitchen(appliances = listOf(Appliance("Hob", setOf(ApplianceJob.HOB), rings = 6)))),
        )
        foods.forEach { planner.saveFood(it) }
        planner.addMeal(Meal("m", "Dinner", serve = "18:00", items = foods.map { MealItem(it.id) }))
    }

    private fun meal() = runBlocking { planner.data.first() }.meals.single()
    private fun plan(): MealPlan = runBlocking { planner.data.first() }.let { data -> planMeal(data.meals.single(), data.foods.associateBy { it.id }, data.settings) }
    private fun MealPlan.job(key: String) = jobs.single { key in it.keys }
    private fun MealPlan.at(key: String) = clockTime(serve, job(key).before)
    private fun MealPlan.times() = jobs.flatMap { job -> job.keys.map { it to clockTime(serve, job.before) } }.toMap()
    private fun row(key: String) = hasContentDescription(", ${plan().job(key).title}. Enter the real time", substring = true)
    private fun top(key: String) = screen.onNode(row(key)).getUnclippedBoundsInRoot().top.value
    private val list get() = screen.onNode(hasScrollToNodeAction())

    private fun showCook() {
        screen.setContent {
            KitchenSyncTheme { Surface { viewModel.data.collectAsState().value?.let { CookScreen(it, viewModel, emptyList(), {}, onEditMeal = {}, onNewFood = {}, onKitchen = {}) } } }
        }
        screen.waitUntil(5_000) { screen.onAllNodes(hasScrollToNodeAction()).fetchSemanticsNodes().isNotEmpty() }
        list.performScrollToNode(hasContentDescription("Serve up"))
    }

    /** Saving finishes on the main thread, which only runs here when it's told to. */
    private fun waitForSave(done: (Meal) -> Boolean) {
        screen.waitUntil(5_000) {
            screen.waitForIdle()
            shadowOf(Looper.getMainLooper()).idle()
            done(meal()) && viewModel.data.value?.meals?.single() == meal()
        }
        shadowOf(Looper.getMainLooper()).idle()
        screen.waitForIdle()
    }

    private fun hold(key: String) {
        val at = screen.onNodeWithText(plan().job(key).title).fetchSemanticsNode().boundsInRoot.center
        list.performTouchInput {
            down(Offset(at.x, at.y))
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            move()
        }
        screen.waitForIdle()
    }

    /** In small steps, as a finger does. */
    private fun drag(by: Float) = repeat(20) {
        list.performTouchInput { moveBy(Offset(0f, by / 20)) }
        screen.waitForIdle()
    }

    private fun letGo() = list.performTouchInput { up() }

    @Test
    @Decision("Press and hold a step to drag it later or sooner. It saves as soon as it's let go, with Undo beside it.")
    fun `a dragged step shows its new time, saves when let go, and can be undone`() {
        showCook()
        val before = plan()
        val top = top("gravy-c0")
        hold("gravy-c0")
        screen.onNodeWithText("Drag to move").assertIsDisplayed()
        drag(110f)
        screen.onNodeWithText("Moving from ${before.at("gravy-c0")}").assertIsDisplayed()
        screen.onNodeWithText("Moves too, from ${before.at("gravy-out")}").assertExists()
        screen.onNodeWithText("Ready at", substring = true).assertIsDisplayed()
        assertEquals("it isn't under the finger", top + 110, top("gravy-c0"), 25f)
        assertEquals("nothing is saved until it's let go", emptyMap<String, Int>(), meal().moves)
        letGo()
        waitForSave { "gravy" in it.moves }

        val after = plan()
        assertTrue(after.job("gravy-c0").before < before.job("gravy-c0").before)
        assertEquals(before.times().filterKeys { !it.startsWith("gravy") }, after.times().filterKeys { !it.startsWith("gravy") })
        assertEquals("moving isn't doing", emptyMap<String, Boolean>(), meal().ticks)
        screen.onNodeWithText("Moved from ${before.at("gravy-c0")}").assertIsDisplayed()

        screen.onNodeWithContentDescription("Undo moving Gravy onto the hob").performClick()
        waitForSave { it.moves.isEmpty() }
        assertEquals(before.times(), plan().times())
        screen.onAllNodesWithText("Moved from", substring = true).assertCountEquals(0)
    }

    @Test
    fun `holding a step and letting go without dragging changes nothing, and presses no button`() {
        showCook()
        hold("peas-c0")
        letGo()
        screen.waitForIdle()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(Meal("m", "Dinner", serve = "18:00", items = foods.map { MealItem(it.id) }), meal())
        screen.onAllNodesWithText("Drag to move").assertCountEquals(0)
    }

    @Test
    fun `a drag that starts at once still scrolls the list`() {
        showCook()
        val top = top("gravy-c0")
        list.performTouchInput { down(center); repeat(10) { moveBy(Offset(0f, 20f)) }; up() }
        screen.waitForIdle()
        assertTrue(top("gravy-c0") > top + 50)
        assertEquals(emptyMap<String, Int>(), meal().moves)
    }

    @Test
    @Decision("Food moved past serving time leaves serving alone, says how late it is, and offers to move serving.")
    fun `a step dragged past serving offers to move serving, and keeps its own time`() {
        showCook()
        hold("gravy-out")
        drag(560f)
        letGo()
        waitForSave { "gravy" in it.moves }
        val gravy = plan().at("gravy-c0")
        assertTrue("it's ready ${plan().times.getValue("gravy").ready} min before serving", plan().times.getValue("gravy").ready < 0)
        assertEquals("18:00", meal().serve)
        list.performScrollToNode(hasText("Move serving to", substring = true))
        screen.onNodeWithText("Move serving to", substring = true).performClick()
        waitForSave { it.serve != "18:00" }
        assertEquals(gravy, plan().at("gravy-c0"))
        screen.onAllNodesWithText("after you serve", substring = true).assertCountEquals(0)
    }

    @Test
    @Decision("Once a food is cooking, its later steps can't be moved. They depend on when it went in.")
    fun `holding a step of food that's cooking says why it can't move`() {
        runBlocking { planner.tick("m", listOf("carrots-c0"), true) }
        showCook()
        val before = plan().times()
        hold("carrots-out")
        drag(80f)
        letGo()
        screen.onNodeWithText("This food is already cooking", substring = true).assertExists()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(before, plan().times())
    }

    @Test
    @Decision("Tapping a step's time asks \"I did this at\" or \"I'll do this at\". The second moves it, for anyone who can't drag.")
    fun `a step can be moved without dragging`() {
        showCook()
        val before = plan()
        screen.onNode(row("gravy-c0")).performClick()
        screen.onNodeWithText("I’ll do this at").performScrollTo().performClick()
        screen.onNodeWithText("5 min later").performScrollTo().performClick()
        screen.onNodeWithText("Other foods stay where they are.", substring = true).assertExists()
        screen.onNodeWithText("Save").performScrollTo().performClick()
        waitForSave { "gravy" in it.moves }
        assertEquals(before.job("gravy-c0").before - 5, plan().job("gravy-c0").before)
        assertEquals(emptyMap<String, Boolean>(), meal().ticks)

        // A screen reader offers it by name
        val action = screen.onNode(row("peas-c0")).fetchSemanticsNode().config[SemanticsActions.CustomActions].single { it.label == "Choose when to do it" }
        screen.runOnUiThread { action.action() }
        screen.waitForIdle()
        screen.onNodeWithText("5 min later").assertExists()
    }
}
