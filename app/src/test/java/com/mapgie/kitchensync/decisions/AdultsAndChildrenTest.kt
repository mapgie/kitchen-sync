package com.mapgie.kitchensync.decisions

import android.app.Application
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.mapgie.kitchensync.data.model.Kitchen
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.People
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.data.planner.DEFAULT_SETTINGS
import com.mapgie.kitchensync.data.planner.FakeDao
import com.mapgie.kitchensync.data.planner.PlannerRepository
import com.mapgie.kitchensync.ui.planner.PlannerViewModel
import com.mapgie.kitchensync.ui.screens.meals.MealEditScreen
import com.mapgie.kitchensync.ui.screens.settings.KitchenSubScreen
import com.mapgie.kitchensync.ui.theme.KitchenSyncTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val SEPARATELY = "The number of people can include adults and children separately."

/** Runs the real meal form and Kitchen settings. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, qualifiers = "w400dp-h800dp-xhdpi")
class AdultsAndChildrenTest {

    @get:Rule(order = 0) val decisions = ProtectsDecisions()

    @get:Rule(order = 1) val emptyActivity = EmptyActivity()
    @get:Rule(order = 2) val screen = createComposeRule()

    private val planner = PlannerRepository(FakeDao())
    private val viewModel = PlannerViewModel(planner)

    private fun openTheForm(household: People?) {
        runBlocking { planner.saveSettings(DEFAULT_SETTINGS.copy(kitchen = Kitchen(people = household))) }
        viewModel.editMeal(Meal("tea", "Tea", serve = "18:00"))
        screen.setContent {
            KitchenSyncTheme { Surface { viewModel.data.collectAsState().value?.let { MealEditScreen(it, viewModel, {}, {}, {}) } } }
        }
        screen.waitUntil(5_000) { screen.onAllNodes(hasText("Serve at")).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun tap(button: String, times: Int = 1) = repeat(times) { screen.onNodeWithContentDescription(button).performClick() }

    @Test
    @Decision("How many people a meal is for takes one small line, and opens for the meals that need changing.")
    fun `people and days are one line that shows the household until it's tapped`() {
        openTheForm(People(4, 3))
        screen.onNodeWithText("4 adults, 3 children").assertIsDisplayed()
        listOf("Adults", "Children", "Days").forEach { screen.onAllNodesWithText(it).assertCountEquals(0) }
        screen.onNodeWithText("4 adults, 3 children").performClick()
        listOf("Adults", "Children", "Days").forEach { screen.onNodeWithText(it).assertIsDisplayed() }
        assertNull(viewModel.mealDraft?.people)
    }

    @Test
    @Decision(SEPARATELY)
    fun `a meal can be for more people than the household, or only children`() {
        openTheForm(People(4, 3))
        screen.onNodeWithText("4 adults, 3 children").performClick()
        tap("Adults: one more", 2)
        assertEquals(People(6, 3), viewModel.mealDraft?.people)
        tap("Adults: one fewer", 6)
        screen.onNodeWithText("3 children").assertIsDisplayed()
        assertEquals(People(0, 3), viewModel.mealDraft?.people)
        tap("Days: one more")
        screen.onNodeWithText("3 children, 2 days").assertIsDisplayed()
    }

    @Test
    @Decision(SEPARATELY)
    fun `the household size is set in adults and children`() {
        var saved: Kitchen? = null
        screen.setContent { KitchenSyncTheme { Surface { KitchenSubScreen(PlannerSettings(), { settings, _ -> saved = settings.kitchen }, {}) } } }
        screen.onNodeWithText("Children").performScrollTo()
        tap("Adults: one more", 4)
        tap("Children: one more", 3)
        screen.onNodeWithText("Save kitchen").performClick()
        assertEquals(People(4, 3), saved?.people)
    }

    @Test
    fun `a new kitchen has no household size until someone sets one`() {
        assertNull(DEFAULT_SETTINGS.kitchen.people)
        openTheForm(null)
        screen.onNodeWithText("How many people and days").assertIsDisplayed()
    }
}
