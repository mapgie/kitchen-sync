package com.mapgie.kitchensync.decisions

import android.app.Application
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
import com.mapgie.kitchensync.ui.theme.KitchenSyncTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Runs the real Cook screen, on a phone tall enough to show all of it. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w400dp-h2400dp")
class AddStepTest {
    @get:Rule(order = 0) val decisions = ProtectsDecisions()
    @get:Rule(order = 1) val emptyActivity = EmptyActivity()
    @get:Rule(order = 2) val screen = createComposeRule()

    @Test
    @Decision("The Add a step button sits above the list of steps on Cook. It doesn't float over the screen.")
    fun `Add a step is between the heading and the first step`() {
        val planner = PlannerRepository(FakeDao())
        val viewModel = PlannerViewModel(planner)
        runBlocking {
            planner.saveSettings(PlannerSettings(methods = listOf(CookMethod("oven", "Oven", MethodKind.OVEN))))
            planner.saveFood(Food("potatoes", "Potatoes", cook = listOf(CookStep("oven", 40.0, temp = "200"))))
            planner.addMeal(Meal("m", "Dinner", serve = "18:00", items = listOf(MealItem("potatoes"))))
        }
        var opened: String? = null
        screen.setContent {
            KitchenSyncTheme {
                Surface {
                    viewModel.data.collectAsState().value?.let {
                        CookScreen(it, viewModel, emptyList(), {}, {}, {}, {}, onAddStep = { meal, step -> assertEquals(null, step); opened = meal.id })
                    }
                }
            }
        }
        screen.waitUntil(5_000) { screen.onAllNodesWithText("Add a step").fetchSemanticsNodes().isNotEmpty() }
        fun top(text: String) = screen.onNodeWithText(text).fetchSemanticsNode().boundsInRoot.top
        val firstStep = screen.onAllNodesWithText("Allow about 20 minutes", substring = true).fetchSemanticsNodes().maxOf { it.boundsInRoot.top }
        assertTrue(top("What to do when") < top("Add a step") && top("Add a step") < firstStep)

        screen.onNode(hasText("Add a step") and hasAnyAncestor(hasScrollToNodeAction())).assertExists("It's part of the list, so it scrolls away with it")
        screen.onNodeWithText("Add a step").performClick()
        assertEquals("m", opened)
    }
}
