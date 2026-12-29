package com.mapgie.kitchensync.decisions

import android.app.Application
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.OnBackPressedDispatcher
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.MealItem
import com.mapgie.kitchensync.data.model.MealTag
import com.mapgie.kitchensync.data.model.MealTagGroup
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.data.planner.FakeDao
import com.mapgie.kitchensync.data.planner.PlannerRepository
import com.mapgie.kitchensync.ui.planner.PlannerViewModel
import com.mapgie.kitchensync.ui.screens.meals.MealsScreen
import com.mapgie.kitchensync.ui.theme.KitchenSyncTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

private const val AT_THE_TOP = "Meal search is an icon at the top of Meals, beside Plan a meal."
private const val ALL_TABS = "Searching meals looks through upcoming and past meals together."

/** Searches the real Meals screen. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE) // measures words at their real width
@Config(application = Application::class, qualifiers = "w400dp-h800dp")
class MealSearchScreenTest {

    @get:Rule(order = 0) val decisions = ProtectsDecisions()
    @get:Rule(order = 1) val emptyActivity = EmptyActivity()
    @get:Rule(order = 2) val screen = createComposeRule()

    private val planner = PlannerRepository(FakeDao())
    private val viewModel = PlannerViewModel(planner)
    private lateinit var back: OnBackPressedDispatcher

    private fun showMeals(vararg meals: Meal, textSize: Float = 1f) {
        runBlocking { meals.forEach { planner.addMeal(it) } }
        screen.setContent {
            back = LocalOnBackPressedDispatcherOwner.current!!.onBackPressedDispatcher
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, textSize)) {
                KitchenSyncTheme { Surface { viewModel.data.collectAsState().value?.let { MealsScreen(it, viewModel, {}, {}, {}, {}) } } }
            }
        }
        screen.waitUntil(5_000) { isThere("Upcoming") }
    }

    private fun meal(name: String, daysAway: Long, vararg foods: String) =
        Meal(name, name, LocalDate.now().plusDays(daysAway).toString(), "00:00", items = foods.map { MealItem(it) })

    private fun addFoods(vararg names: String) = runBlocking { names.forEach { planner.saveFood(Food(it, it)) } }
    private fun openSearch() = screen.onNodeWithContentDescription("Search meals").performClick()
    private fun type(text: String) {
        screen.onNode(hasSetTextAction()).performTextReplacement(text)
        screen.waitForIdle()
    }
    private fun isThere(text: String) = screen.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    private fun listed(vararg names: String) = names.filter(::isThere).sortedBy { screen.onNodeWithText(it).getUnclippedBoundsInRoot().top }

    /** The parts of [text] that stand out, as a person would see them. */
    private fun marked(text: String, substring: Boolean = false): List<String> {
        val layouts = mutableListOf<TextLayoutResult>()
        screen.onNode(hasText(text, substring), useUnmergedTree = true).fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!(layouts)
        return layouts.single().layoutInput.text.let { all -> all.spanStyles.map { all.text.substring(it.start, it.end) } }
    }

    @Test
    @Decision(AT_THE_TOP)
    fun `the search icon is beside Plan a meal, and easy to hit`() {
        showMeals(meal("Pie", 1))
        val icon = screen.onNodeWithContentDescription("Search meals").assertHeightIsAtLeast(44.dp).assertWidthIsAtLeast(44.dp).getUnclippedBoundsInRoot()
        val plan = screen.onNodeWithText("Plan a meal").getUnclippedBoundsInRoot()
        assertTrue(icon.right <= plan.left && icon.top < plan.bottom && icon.bottom > plan.top)
    }

    @Test
    fun `with no meals there's nothing to search`() {
        showMeals()
        assertEquals(0, screen.onAllNodesWithContentDescription("Search meals").fetchSemanticsNodes().size)
    }

    @Test
    @Decision(ALL_TABS)
    fun `a search finds upcoming meals, then past ones, whichever tab was open`() {
        addFoods("Chicken")
        showMeals(meal("Old curry", -9, "Chicken"), meal("Chicken pie", -2), meal("Roast", 4, "Chicken"), meal("Fajitas", 1, "Chicken"), meal("Soup", 2))
        openSearch()
        screen.onNode(hasSetTextAction()).assertIsFocused()
        type("chick")
        assertEquals(
            listOf("Upcoming", "Fajitas", "Roast", "Past", "Chicken pie", "Old curry"),
            listed("Old curry", "Chicken pie", "Roast", "Fajitas", "Soup", "Upcoming", "Past"),
        )
        assertEquals(listOf("Chick"), marked("Chicken pie"))
    }

    @Test
    fun `a search that finds nothing says so, and clearing it brings every meal back`() {
        showMeals(meal("Pie", 1), meal("Stew", -1))
        openSearch()
        type("pizza")
        screen.onNodeWithText("No meals found", substring = true).assertIsDisplayed()
        screen.onNodeWithContentDescription("Clear the search").performClick()
        assertEquals(listOf("Pie", "Stew"), listed("Pie", "Stew"))
    }

    @Test
    fun `going back, or the arrow, leaves the search and returns to the tabs`() {
        showMeals(meal("Pie", 1), meal("Stew", -1))
        listOf({ screen.runOnUiThread { back.onBackPressed() } }, { screen.onNodeWithContentDescription("Stop searching").performClick(); Unit }).forEach { leave ->
            openSearch()
            type("stew")
            assertEquals(listOf("Stew"), listed("Pie", "Stew"))
            leave()
            screen.waitForIdle()
            assertEquals(listOf("Pie"), listed("Pie", "Stew"))
            screen.onNodeWithText("Favourites").assertIsDisplayed()
        }
    }

    @Test
    fun `a meal that was found opens as it does on its tab`() {
        showMeals(meal("Pie", 1), meal("Pie crust", -1))
        openSearch()
        type("crust")
        screen.onNodeWithText("Pie crust").performClick()
        assertEquals("Pie crust", viewModel.viewingId)
        type("pie")
        screen.onNodeWithText("Pie").performClick()
        assertEquals("Pie", viewModel.cookingId)
    }

    @Test
    fun `the food searched for shows even on a meal with more foods than fit`() {
        val foods = (1..12).map { "Something long $it" } + "Zebra cake"
        addFoods(*foods.toTypedArray())
        showMeals(meal("Feast", 1, *foods.toTypedArray()))
        openSearch()
        type("zebra")
        assertEquals(listOf("Zebra"), marked("Zebra cake", substring = true))
    }

    @Test
    fun `a meal found by its tag says which`() {
        runBlocking { planner.saveSettings(PlannerSettings(mealTags = listOf(MealTagGroup("g", "Cuisine", listOf(MealTag("i", "Italian")))))) }
        showMeals(meal("Pasta", 1).copy(tags = listOf("i")), meal("Pie", 2))
        assertFalse(isThere("Tagged Italian"))
        openSearch()
        type("ital")
        assertEquals(listOf("Pasta"), listed("Pasta", "Pie"))
        assertEquals(listOf("Ital"), marked("Tagged Italian"))
    }

    @Test
    fun `typing something new goes back to the top of the list`() {
        showMeals(*(1L..15L).map { meal("Pie $it", it) }.toTypedArray())
        openSearch()
        type("pi")
        screen.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)).performScrollToNode(hasText("Pie 15"))
        assertFalse(isThere("Pie 1"))
        type("pie")
        screen.onNodeWithText("Pie 1").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w320dp-h568dp")
    fun `searching fits a small phone with double-size text`() {
        showMeals(meal("Pie", 1), textSize = 2f)
        screen.onNodeWithContentDescription("Search meals").assertIsDisplayed()
        screen.onNodeWithText("Plan a meal").assertIsDisplayed()
        openSearch()
        type("pie")
        listOf("Stop searching", "Clear the search").forEach {
            val button = screen.onNodeWithContentDescription(it).assertIsDisplayed().getUnclippedBoundsInRoot()
            assertTrue(it, button.left >= 0.dp && button.right <= 320.dp)
        }
        screen.onNode(hasSetTextAction()).assertWidthIsAtLeast(200.dp)
    }
}
