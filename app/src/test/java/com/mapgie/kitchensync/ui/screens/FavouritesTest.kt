package com.mapgie.kitchensync.ui.screens

import android.app.Application
import android.os.Looper
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.PlannerData
import com.mapgie.kitchensync.data.planner.DEFAULT_SETTINGS
import com.mapgie.kitchensync.data.planner.FakeDao
import com.mapgie.kitchensync.data.planner.PlannerRepository
import com.mapgie.kitchensync.decisions.Decision
import com.mapgie.kitchensync.decisions.EmptyActivity
import com.mapgie.kitchensync.decisions.ProtectsDecisions
import com.mapgie.kitchensync.ui.planner.PlannerViewModel
import com.mapgie.kitchensync.ui.screens.foods.FoodsScreen
import com.mapgie.kitchensync.ui.screens.meals.MealEditScreen
import com.mapgie.kitchensync.ui.screens.meals.MealsScreen
import com.mapgie.kitchensync.ui.theme.KitchenSyncTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDate

/** Runs the real Foods and Meals screens with two of each. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w400dp-h800dp")
class FavouritesTest {

    @get:Rule(order = 0) val decisions = ProtectsDecisions()
    @get:Rule(order = 1) val emptyActivity = EmptyActivity()
    @get:Rule(order = 2) val screen = createComposeRule()

    private val planner = PlannerRepository(FakeDao())
    private val viewModel = PlannerViewModel(planner)
    private val saved get() = runBlocking { planner.data.first() }

    @Before
    fun addFoodsAndMeals() = runBlocking {
        planner.import(
            PlannerData(
                DEFAULT_SETTINGS,
                listOf(Food("peas", "Peas"), Food("chips", "Chips")),
                listOf(Meal("tea", "Tea", "2020-01-01"), Meal("roast", "Roast", "2020-01-02")),
            ),
        )
    }

    private fun show(foods: Boolean) {
        screen.setContent {
            KitchenSyncTheme {
                Surface {
                    viewModel.data.collectAsState().value?.let {
                        if (foods) FoodsScreen(it, viewModel, onEdit = {}) else MealsScreen(it, viewModel, onEdit = {}, onView = {}, onCook = {}, onNewFood = {})
                    }
                }
            }
        }
        waitFor { count("Favourites") == 1 }
    }

    private fun count(text: String) = screen.onAllNodes(hasText(text)).fetchSemanticsNodes().size

    private fun waitFor(done: () -> Boolean) = screen.waitUntil(5_000) {
        screen.waitForIdle()
        shadowOf(Looper.getMainLooper()).idle()
        done()
    }

    @Test
    @Decision("Foods and meals can be made favourites.")
    fun `swiping a food right and tapping Favourite makes it one, and Favourites shows only those`() {
        show(foods = true)
        screen.onNodeWithText("Favourites").performClick()
        screen.onNodeWithText("No favourites yet. Swipe a food to the right, then tap Favourite.").assertIsDisplayed()
        screen.onNodeWithText("Favourites").performClick()

        screen.onNodeWithText("Peas").performTouchInput { swipeRight() }
        screen.onNodeWithText("Favourite").performClick()
        waitFor { saved.foods.single { it.id == "peas" }.favourite }
        screen.onNodeWithText("Favourites").performClick()
        waitFor { count("Chips") == 0 }
        screen.onNodeWithText("Peas").assert(hasContentDescription("Favourite"))
    }

    @Test
    @Decision("Foods and meals can be made favourites.")
    fun `swiping a meal right and tapping Favourite makes it one, and Favourites shows only those, however old`() {
        show(foods = false)
        screen.onNodeWithText("Past").performClick()
        screen.onNodeWithText("Tea").performTouchInput { swipeRight() }
        screen.onNodeWithText("Favourite").performClick()
        waitFor { saved.meals.single { it.id == "tea" }.favourite }
        screen.onNodeWithText("Favourites").performClick()
        waitFor { count("Roast") == 0 }
        screen.onNodeWithText("Tea").assertIsDisplayed()
    }

    @Test
    @Decision("Hearts aren't shown beside foods when planning a meal.")
    fun `planning a meal shows no hearts, even on favourites`() {
        runBlocking { planner.setFavouriteFood("peas", true) }
        viewModel.newMeal()
        screen.setContent {
            KitchenSyncTheme {
                Surface { viewModel.data.collectAsState().value?.let { MealEditScreen(it, viewModel, onClose = {}, onSaved = {}, onNewFood = {}) } }
            }
        }
        waitFor { count("Peas") == 1 }
        screen.onAllNodes(hasContentDescription("Favourite", substring = true), useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun `a food made a favourite while it's being edited is still one once saved`() {
        show(foods = true)
        viewModel.editFood(saved.foods.single { it.id == "peas" })
        viewModel.setFavouriteFood("peas", true)
        waitFor { viewModel.data.value!!.foods.any { it.favourite } }
        viewModel.foodDraft = viewModel.foodDraft!!.copy(name = "Garden peas")
        assertEquals(null, viewModel.saveFood())
        waitFor { saved.foods.any { it.name == "Garden peas" } }
        assertTrue(saved.foods.single { it.id == "peas" }.favourite)
    }

    @Test
    fun `copying a favourite food, or making a favourite meal again, doesn't make another favourite`() {
        viewModel.editFood(Food("peas", "Peas", favourite = true))
        viewModel.copyFood()
        assertFalse(viewModel.foodDraft!!.favourite)

        viewModel.makeAgain(Meal("tea", "Tea", favourite = true), LocalDate.now(), "18:00")
        waitFor { saved.meals.size == 3 }
        assertFalse(saved.meals.any { it.favourite })
    }
}
