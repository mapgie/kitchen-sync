package com.mapgie.kitchensync.decisions

import android.app.Application
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isOff
import androidx.compose.ui.test.isOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.PlannerData
import com.mapgie.kitchensync.data.planner.FakeDao
import com.mapgie.kitchensync.data.planner.PlannerRepository
import com.mapgie.kitchensync.ui.planner.PlannerViewModel
import com.mapgie.kitchensync.ui.screens.meals.MealEditScreen
import com.mapgie.kitchensync.ui.screens.meals.MealsScreen
import com.mapgie.kitchensync.ui.theme.KitchenSyncTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/** Runs the real meal form and Meals screen. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w400dp-h800dp")
class MealLabelScreenTest {

    @get:Rule(order = 0) val decisions = ProtectsDecisions()
    @get:Rule(order = 1) val emptyActivity = EmptyActivity()
    @get:Rule(order = 2) val screen = createComposeRule()

    private val planner = PlannerRepository(FakeDao())
    private val viewModel = PlannerViewModel(planner)

    private fun show(ready: String, content: @Composable (PlannerData) -> Unit) {
        screen.setContent { KitchenSyncTheme { Surface { viewModel.data.collectAsState().value?.let { content(it) } } } }
        screen.waitUntil(5_000) { screen.onAllNodes(hasText(ready)).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    @Decision("Creating a meal gives the chance to label it breakfast, lunch, dinner and so on.")
    fun `a new meal can be labelled in one tap, or not at all`() {
        viewModel.newMeal()
        show("Breakfast") { MealEditScreen(it, viewModel, {}, {}, {}) }
        screen.onNodeWithText("Dinner").assertIsDisplayed().assert(isOn())

        screen.onNodeWithText("Lunch").performClick().assert(isOn())
        screen.onNodeWithText("Dinner").assert(isOff())
        assertEquals("lunch", viewModel.mealDraft?.label)

        screen.onNodeWithText("Lunch").performClick().assert(isOff())
        assertEquals("", viewModel.mealDraft?.label)
    }

    @Test
    fun `a meal's card shows its label beside the serving time, and nothing when it has none`() {
        val today = LocalDate.now().toString()
        runBlocking {
            planner.addMeal(Meal("pie", "Pie", today, "18:00", label = "dinner"))
            planner.addMeal(Meal("soup", "Soup", today, "12:30"))
        }
        show("Soup") { MealsScreen(it, viewModel, {}, {}) }
        screen.onNode(hasContentDescription("Serve at") and hasText("18:00, dinner")).assertIsDisplayed()
        screen.onAllNodes(hasText("12:30")).assertCountEquals(1)
    }
}
