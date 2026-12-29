package com.mapgie.kitchensync.decisions

import android.app.Application
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.MealLabel
import com.mapgie.kitchensync.data.model.PlannerData
import com.mapgie.kitchensync.data.planner.FakeDao
import com.mapgie.kitchensync.data.planner.PlannerRepository
import com.mapgie.kitchensync.ui.components.LocalShowMealtimes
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

    private fun show(ready: String, mealtimes: Boolean = true, content: @Composable (PlannerData) -> Unit) {
        screen.setContent {
            CompositionLocalProvider(LocalShowMealtimes provides mealtimes) {
                KitchenSyncTheme { Surface { viewModel.data.collectAsState().value?.let { content(it) } } }
            }
        }
        screen.waitUntil(5_000) { screen.onAllNodes(hasText(ready)).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    @Decision("Creating a meal gives the chance to label it breakfast, lunch, dinner and so on.")
    fun `a new meal can be labelled in one tap, or not at all`() {
        viewModel.newMeal(labelled = true)
        show("Breakfast") { MealEditScreen(it, viewModel, {}, {}, {}) }
        screen.onNodeWithText("Dinner").assertIsDisplayed().assertIsSelected()

        screen.onNodeWithText("Lunch").performClick().assertIsSelected()
        screen.onNodeWithText("Dinner").assertIsNotSelected()
        assertEquals("lunch", viewModel.mealDraft?.label)

        screen.onNodeWithText("Lunch").performClick().assertIsNotSelected()
        assertEquals("", viewModel.mealDraft?.label)
    }

    /** The line with the times, which is read out as one. */
    private fun times(serve: String) = hasContentDescription("serve at $serve", substring = true, ignoreCase = true)
    private fun icon(label: String) = hasContentDescription(", $label", substring = true)

    @Test
    @Decision("\"Show mealtime indicators\" is a setting that shows an icon for breakfast, lunch, dinner or snack on a meal's card.")
    fun `with mealtime indicators on, a meal's card shows its icon after the serving time, and nothing when it has no label`() {
        planPieAndSoup()
        show("Soup") { MealsScreen(it, viewModel, {}, {}, {}, {}) }
        screen.onNode(times("18:00") and icon("dinner")).assertIsDisplayed()
        screen.onNode(times("12:30")).assertIsDisplayed()
        MealLabel.entries.filter { it != MealLabel.DINNER }.forEach { screen.onAllNodes(icon(it.title.lowercase())).assertCountEquals(0) }
    }

    @Test
    @Decision("\"Show mealtime indicators\" is a setting that shows an icon for breakfast, lunch, dinner or snack on a meal's card.")
    fun `with mealtime indicators off, a meal's card has no icon but keeps its label`() {
        planPieAndSoup()
        show("Soup", mealtimes = false) { MealsScreen(it, viewModel, {}, {}, {}, {}) }
        screen.onNode(times("18:00")).assertIsDisplayed()
        screen.onAllNodes(icon("dinner")).assertCountEquals(0)
        assertEquals("dinner", viewModel.data.value!!.meals.single { it.id == "pie" }.label)
    }

    @Test
    fun `with mealtime indicators off, the meal form doesn't ask for a label, and a new meal has none`() {
        show("Plan a meal", mealtimes = false) { data ->
            if (viewModel.mealDraft == null) MealsScreen(data, viewModel, {}, {}, {}, {}) else MealEditScreen(data, viewModel, {}, {}, {})
        }
        screen.onNodeWithText("Plan a meal").performClick()
        screen.onNodeWithText("Name").assertIsDisplayed()
        screen.onAllNodes(hasText("Dinner")).assertCountEquals(0)
        assertEquals("", viewModel.mealDraft?.label)
    }

    @Test
    fun `editing a labelled meal with mealtime indicators off keeps its label`() {
        planPieAndSoup()
        show("Name", mealtimes = false) { data ->
            if (viewModel.mealDraft == null) viewModel.editMeal(data.meals.single { it.id == "pie" })
            MealEditScreen(data, viewModel, {}, {}, {})
        }
        assertEquals("dinner", viewModel.mealDraft?.label)
    }

    @Test
    fun `a dinner made again keeps its label, unless it's moved to a time that suggests another`() {
        val today = LocalDate.now()
        val pie = Meal("pie", "Pie", "2020-01-01", "18:00", label = "dinner")
        viewModel.makeAgain(pie, today, "19:00")
        viewModel.makeAgain(pie, today, "12:30")
        show("Pie") { MealsScreen(it, viewModel, {}, {}, {}, {}) }
        screen.onNode(times("19:00") and icon("dinner")).assertIsDisplayed()
        screen.onNode(times("12:30") and icon("lunch")).assertIsDisplayed()
    }

    private fun planPieAndSoup() = runBlocking {
        val today = LocalDate.now().toString()
        planner.addMeal(Meal("pie", "Pie", today, "18:00", label = "dinner"))
        planner.addMeal(Meal("soup", "Soup", today, "12:30"))
    }
}
