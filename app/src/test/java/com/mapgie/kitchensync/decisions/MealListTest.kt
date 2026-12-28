package com.mapgie.kitchensync.decisions

import android.app.Application
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.mapgie.kitchensync.data.model.CookStep
import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.MealItem
import com.mapgie.kitchensync.data.planner.FakeDao
import com.mapgie.kitchensync.data.planner.PlannerRepository
import com.mapgie.kitchensync.ui.planner.PlannerViewModel
import com.mapgie.kitchensync.ui.screens.meals.MealsScreen
import com.mapgie.kitchensync.ui.theme.KitchenSyncTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/** Runs the real Meals screen. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE) // measures words at their real width
@Config(application = Application::class, qualifiers = "w400dp-h800dp")
class MealListTest {

    @get:Rule(order = 0) val decisions = ProtectsDecisions()

    @get:Rule(order = 1) val emptyActivity = EmptyActivity()
    @get:Rule(order = 2) val screen = createComposeRule()

    private val planner = PlannerRepository(FakeDao())
    private val viewModel = PlannerViewModel(planner)
    private val header = hasText("Past meals") and hasClickAction()

    private fun showMeals(vararg meals: Meal) {
        runBlocking { meals.forEach { planner.addMeal(it) } }
        screen.setContent {
            KitchenSyncTheme { Surface { viewModel.data.collectAsState().value?.let { MealsScreen(it, viewModel, {}, {}) } } }
        }
        screen.waitUntil(5_000) { screen.onAllNodes(hasText("Upcoming meals")).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun meal(name: String, daysAway: Long) =
        Meal(name, name, date = LocalDate.now().plusDays(daysAway).toString(), serve = "00:00")

    @Test
    @Decision("Meals in the past are hidden under a \"Past meals\" cut.")
    fun `past meals stay folded away until Past meals is tapped`() {
        showMeals(meal("Pie today", 0), meal("Boxing Day", -2))
        screen.onNodeWithText("Pie today").assertIsDisplayed()
        screen.onAllNodesWithText("Boxing Day").assertCountEquals(0)

        screen.onNode(header).performClick()
        screen.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Boxing Day"))
        screen.onNodeWithText("Boxing Day").assertIsDisplayed()

        screen.onNode(hasScrollToNodeAction()).performScrollToNode(header)
        screen.onNode(header).performClick()
        screen.onAllNodesWithText("Boxing Day").assertCountEquals(0)
    }

    @Test
    @Decision("Planned upcoming meals can be seen on the Meals screen.")
    fun `upcoming meals have their own heading under today's, soonest first`() {
        showMeals(meal("Later", 9), meal("Pie today", 0), meal("Soon", 1))
        val names = listOf("Pie today", "Upcoming meals", "Soon", "Later")
        assertEquals(names, names.sortedBy { screen.onNodeWithText(it).getUnclippedBoundsInRoot().top })
    }

    @Test
    @Config(qualifiers = "w360dp-h800dp")
    @Decision("All the buttons on a meal's card fit on one line.")
    fun `a meal's four buttons share one line, even on a narrow phone`() {
        runBlocking { planner.saveFood(Food("pie", "Pie", cook = listOf(CookStep("oven", 30.0, temp = "180")))) }
        showMeals(meal("Pie", 1).copy(items = listOf(MealItem("pie"))))
        val tops = listOf("Cook", "Start now", "Edit", "Cook again").map { screen.onNodeWithText(it).getUnclippedBoundsInRoot().top }
        assertEquals(tops.toString(), 1, tops.toSet().size)
    }

    @Test
    @Decision("A meal's card doesn't say how many people it's for.")
    fun `a meal's card leaves out the number of people, but says if it lasts more than a day`() {
        showMeals(meal("Pie", 1).copy(people = 2), meal("Stew", 2).copy(people = 4, days = 2))
        screen.onAllNodes(hasText("people", substring = true)).assertCountEquals(0)
        screen.onNodeWithText("Over 2 days", substring = true).assertIsDisplayed()
    }

    @Test
    fun `a screen reader says what the time on a meal's card is`() {
        showMeals(meal("Pie", 1))
        screen.onNode(hasContentDescription("Serve at") and hasText("00:00")).assertIsDisplayed()
    }

    @Test
    fun `with only past meals, it says nothing is planned`() {
        showMeals(meal("Boxing Day", -2))
        screen.onNodeWithText("Nothing planned yet. Plan a meal and choose its day.").assertIsDisplayed()
        screen.onNode(header).assertIsDisplayed()
    }
}
