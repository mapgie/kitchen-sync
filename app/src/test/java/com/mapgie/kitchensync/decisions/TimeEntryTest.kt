package com.mapgie.kitchensync.decisions

import android.app.Application
import android.os.Looper
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import com.mapgie.kitchensync.data.model.CookMethod
import com.mapgie.kitchensync.data.model.CookStep
import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.MealItem
import com.mapgie.kitchensync.data.model.MethodKind
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.data.planner.FakeDao
import com.mapgie.kitchensync.data.planner.PlannerRepository
import com.mapgie.kitchensync.ui.planner.PlannerViewModel
import com.mapgie.kitchensync.ui.screens.cook.CookScreen
import com.mapgie.kitchensync.ui.screens.meals.MealEditScreen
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

/** Runs the real screens. Potatoes go in the oven at 17:15, for serving at 18:00. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w400dp-h800dp")
class TimeEntryTest {

    @get:Rule(order = 0) val decisions = ProtectsDecisions()

    @get:Rule(order = 1) val emptyActivity = EmptyActivity()
    @get:Rule(order = 2) val screen = createComposeRule()

    private val planner = PlannerRepository(FakeDao())
    private val viewModel = PlannerViewModel(planner)
    private val dinner = Meal("m", "Dinner", serve = "18:00", items = listOf(MealItem("potatoes")))

    @Before
    fun planDinner() = runBlocking {
        planner.saveSettings(PlannerSettings(methods = listOf(CookMethod("oven", "Oven", MethodKind.OVEN))))
        planner.saveFood(Food("potatoes", "Potatoes", cook = listOf(CookStep("oven", 40.0, temp = "200"))))
        planner.addMeal(dinner)
    }

    private fun showCook() = screen.setContent {
        KitchenSyncTheme { Surface { viewModel.data.collectAsState().value?.let { CookScreen(it, viewModel, emptyList(), {}, onEditMeal = {}, onNewFood = {}, onKitchen = {}) } } }
    }

    private fun savedMeal() = runBlocking { planner.data.first().meals.single() }

    /** Saving finishes on the main thread, which only runs here when it's told to. */
    private fun waitForSave(done: (Meal) -> Boolean) = screen.waitUntil(5_000) {
        screen.waitForIdle()
        shadowOf(Looper.getMainLooper()).idle()
        done(savedMeal())
    }

    private fun assertNothingOverTheScreen() = screen.onAllNodes(isDialog()).assertCountEquals(0)

    @Test
    @Decision("Times are entered in place under the step, never in a dialog over the screen.")
    fun `tapping a step's time opens the time entry right under that step`() {
        showCook()
        val step = hasContentDescription("17:15, Potatoes", substring = true)
        screen.waitUntil(5_000) { screen.onAllNodes(hasScrollToNodeAction()).fetchSemanticsNodes().isNotEmpty() }
        screen.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(step)
        screen.onNode(step).performClick()

        assertNothingOverTheScreen()
        screen.onNodeWithText("I did this at").performScrollTo().assertIsDisplayed()
        val stepBox = screen.onNode(step).getUnclippedBoundsInRoot()
        val entry = screen.onNodeWithText("I did this at").getUnclippedBoundsInRoot()
        assertTrue("the entry starts at ${entry.top}, but the step ends at ${stepBox.bottom}", entry.top >= stepBox.bottom)
        assertTrue("the entry is ${entry.top - stepBox.bottom} below its step", (entry.top - stepBox.bottom).value < 80)

        screen.onNodeWithText("Save").performScrollTo().performClick()
        waitForSave { it.log.isNotEmpty() }
        assertEquals(17 * 60 + 15, savedMeal().log["potatoes-c0"])
    }

    @Test
    @Decision("\"Serve at\" is changed in place too, never in a dialog over the screen.")
    fun `the serving time is changed on the Cook screen itself`() {
        showCook()
        val change = hasContentDescription("Change serving time")
        screen.waitUntil(5_000) { screen.onAllNodes(change).fetchSemanticsNodes().isNotEmpty() }
        screen.onNode(change).performClick()

        assertNothingOverTheScreen()
        pick("Hour", from = "18", to = "19")
        screen.onNodeWithText("Save").performScrollTo().performClick()
        waitForSave { it.serve == "19:00" }
    }

    @Test
    @Decision("\"Serve at\" is changed in place too, never in a dialog over the screen.")
    fun `the serving time is changed on the meal form itself`() {
        viewModel.editMeal(dinner)
        screen.setContent {
            KitchenSyncTheme { Surface { viewModel.data.collectAsState().value?.let { MealEditScreen(it, viewModel, {}, {}, {}) } } }
        }
        screen.waitUntil(5_000) { screen.onAllNodes(hasContentDescription("Hour, 18")).fetchSemanticsNodes().isNotEmpty() }
        pick("Hour", from = "18", to = "19")
        assertEquals("19:00", viewModel.mealDraft?.serve)
    }

    @Test
    @Decision("The view with a bar for each step is called \"Timeline\".")
    fun `the meal form calls the bar view the Timeline`() {
        viewModel.editMeal(dinner)
        screen.setContent {
            KitchenSyncTheme { Surface { viewModel.data.collectAsState().value?.let { MealEditScreen(it, viewModel, {}, {}, {}) } } }
        }
        screen.waitUntil(5_000) { screen.onAllNodes(hasContentDescription("Hour, 18")).fetchSemanticsNodes().isNotEmpty() }
        screen.onNodeWithText("Timeline").assertExists()
        screen.onAllNodes(hasText("chart", substring = true, ignoreCase = true)).assertCountEquals(0)
    }

    private fun pick(list: String, from: String, to: String) {
        screen.onNode(hasContentDescription("$list, $from")).performScrollTo().performClick()
        assertNothingOverTheScreen()
        screen.onNodeWithText(to).performClick()
    }
}
