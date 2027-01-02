package com.mapgie.kitchensync.ui.screens

import android.app.Application
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.MealItem
import com.mapgie.kitchensync.data.model.PlannerData
import com.mapgie.kitchensync.data.planner.FakeDao
import com.mapgie.kitchensync.data.planner.PlannerRepository
import com.mapgie.kitchensync.decisions.EmptyActivity
import com.mapgie.kitchensync.ui.planner.PlannerViewModel
import com.mapgie.kitchensync.ui.screens.foods.FoodsScreen
import com.mapgie.kitchensync.ui.screens.meals.MealEditScreen
import com.mapgie.kitchensync.ui.screens.meals.MealViewScreen
import com.mapgie.kitchensync.ui.screens.meals.MealsScreen
import com.mapgie.kitchensync.ui.theme.KitchenSyncTheme
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w400dp-h1600dp")
class LastCookedScreenTest {
    @get:Rule(order = 0) val emptyActivity = EmptyActivity()
    @get:Rule(order = 1) val screen = createComposeRule()

    private val planner = PlannerRepository(FakeDao())
    private val viewModel = PlannerViewModel(planner)

    private fun pie(id: String, daysAway: Long, ticked: Boolean) =
        Meal(id, "Pie night", LocalDate.now().plusDays(daysAway).toString(), items = listOf(MealItem("pie")), ticks = if (ticked) mapOf("pie-c0" to true) else emptyMap())

    private fun show(vararg meals: Meal, content: @Composable (PlannerData) -> Unit) {
        runBlocking {
            planner.saveFood(Food("pie", "Fish pie"))
            meals.forEach { planner.addMeal(it) }
        }
        screen.setContent { KitchenSyncTheme { Surface { viewModel.data.collectAsState().value?.let { content(it) } } } }
        waitFor("Pie night", "Fish pie")
    }

    private fun waitFor(vararg any: String) =
        screen.waitUntil(5_000) { any.any { screen.onAllNodes(hasText(it, substring = true)).fetchSemanticsNodes().isNotEmpty() } }

    @Test
    fun `Foods says when a food was last cooked`() {
        show(pie("a", -1, ticked = true)) { FoodsScreen(it, viewModel, {}) }
        screen.onNodeWithText("Last cooked yesterday", substring = true).assertExists()
    }

    @Test
    fun `choosing foods for a meal says when each was last cooked`() {
        viewModel.newMeal(false)
        show(pie("a", -1, ticked = true)) { MealEditScreen(it, viewModel, {}, {}, {}) }
        screen.onNodeWithText("Last cooked yesterday", substring = true).assertExists()
    }

    @Test
    fun `a meal made again says when it was last cooked, and the old one doesn't repeat its own date`() {
        show(pie("a", -1, ticked = true), pie("b", 2, ticked = false)) { MealsScreen(it, viewModel, {}, {}, {}, {}) }
        screen.onNodeWithText("Last cooked yesterday", substring = true).assertExists()
        screen.onNodeWithText("Past").performClick()
        screen.waitForIdle()
        screen.onAllNodesWithText("Last cooked", substring = true).fetchSemanticsNodes().let { assert(it.isEmpty()) }
    }

    @Test
    fun `a past meal nobody ticked can be said to have been cooked, and that can be undone`() {
        viewModel.viewingId = "a"
        show(pie("a", -1, ticked = false)) { MealViewScreen(it, viewModel, {}, {}, {}) }
        screen.onNodeWithText("Yes, I cooked it").performClick()
        waitFor("You cooked this")
        assert(viewModel.data.value!!.meals.single().cooked)
        screen.onNodeWithText("Undo").performClick()
        waitFor("Did you cook this?")
        assert(!viewModel.data.value!!.meals.single().cooked)
    }

    @Test
    fun `a meal that's ticked, or still to come, isn't asked about`() {
        viewModel.viewingId = "a"
        show(pie("a", -1, ticked = true), pie("b", 2, ticked = false)) { MealViewScreen(it, viewModel, {}, {}, {}) }
        screen.onAllNodesWithText("Did you cook this?").fetchSemanticsNodes().let { assert(it.isEmpty()) }
        viewModel.viewingId = "b"
        waitFor("Cook")
        screen.onAllNodesWithText("Did you cook this?").fetchSemanticsNodes().let { assert(it.isEmpty()) }
    }
}
