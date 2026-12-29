package com.mapgie.kitchensync.decisions

import android.app.Application
import android.view.View
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.SwipeAction
import com.mapgie.kitchensync.data.model.SwipeDirection
import com.mapgie.kitchensync.data.model.SwipeList
import com.mapgie.kitchensync.data.model.SwipePair
import com.mapgie.kitchensync.data.planner.FakeDao
import com.mapgie.kitchensync.data.planner.PlannerRepository
import com.mapgie.kitchensync.data.preferences.AppPreferencesStore
import com.mapgie.kitchensync.ui.planner.PlannerViewModel
import com.mapgie.kitchensync.ui.screens.foods.FoodEditScreen
import com.mapgie.kitchensync.ui.screens.foods.FoodsScreen
import com.mapgie.kitchensync.ui.screens.meals.MealViewScreen
import com.mapgie.kitchensync.ui.screens.meals.MealsScreen
import com.mapgie.kitchensync.ui.screens.settings.SwipeSubScreen
import com.mapgie.kitchensync.ui.theme.KitchenSyncTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.LocalDate

private const val SWIPES = "Swiping a card from the left is to favourite it. Swiping it from the right is to edit it or make it again."
private const val TAPPED = "A swipe only uncovers buttons. Nothing happens until one is tapped."
private const val CONFIGURABLE = "What each swipe does can be chosen in Settings."

/** Swipes the cards on the real Meals and Foods screens. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w400dp-h800dp-mdpi")
class SwipeActionsTest {

    @get:Rule(order = 0) val decisions = ProtectsDecisions()
    @get:Rule(order = 1) val emptyActivity = EmptyActivity()
    @get:Rule(order = 2) val screen = createComposeRule()

    private val planner = PlannerRepository(FakeDao())
    private val viewModel = PlannerViewModel(planner)
    private val pie = Meal("pie", "Pie", LocalDate.now().plusDays(1).toString(), "18:00")
    private val stew = Meal("stew", "Stew", LocalDate.now().plusDays(2).toString(), "18:00")
    private var edits = 0
    private lateinit var view: View

    private fun favourites() = runBlocking { planner.data.first() }.let { data -> data.meals.filter { it.favourite }.map { it.id } + data.foods.filter { it.favourite }.map { it.id } }

    private fun waitForFavourites(vararg ids: String) = screen.waitUntil(5_000) { screen.waitForIdle(); favourites() == ids.toList() }

    private fun meals(swipes: SwipePair = SwipeList.MEALS.usual) {
        runBlocking { listOf(pie, stew).forEach { planner.addMeal(it) } }
        screen.setContent {
            view = LocalView.current
            KitchenSyncTheme { Surface { viewModel.data.collectAsState().value?.let { MealsScreen(it, viewModel, { edits++ }, {}, {}, {}, swipes) } } }
        }
        screen.waitUntil(5_000) { screen.onAllNodesWithText("Pie").fetchSemanticsNodes().isNotEmpty() }
    }

    private fun foods(swipes: SwipePair = SwipeList.FOODS.usual) {
        runBlocking { planner.saveFood(Food("peas", "Peas")) }
        screen.setContent {
            KitchenSyncTheme { Surface { viewModel.data.collectAsState().value?.let { FoodsScreen(it, viewModel, { edits++ }, swipes) } } }
        }
        screen.waitUntil(5_000) { screen.onAllNodesWithText("Peas").fetchSemanticsNodes().isNotEmpty() }
    }

    /** Pulls a card [by] this many dp, [from] a point across it, then lets go. */
    private fun pull(name: String, by: Float, from: Float = 180f, end: TouchInjectionScope.() -> Unit = { up() }) {
        screen.onNodeWithText(name).performTouchInput {
            down(Offset(from, 20f))
            repeat(10) { moveBy(Offset(by / 10, 0f)) }
            end()
        }
        screen.waitForIdle()
    }

    private fun tap(button: String) {
        screen.onNodeWithText(button).performClick()
        screen.waitForIdle()
    }

    private fun left(name: String) = screen.onNodeWithText(name).getUnclippedBoundsInRoot().left

    @Test
    @Decision(SWIPES)
    fun `swiping a meal right and tapping Favourite makes it one, and the same takes it off`() {
        meals()
        pull("Pie", 150f)
        tap("Favourite")
        waitForFavourites("pie")
        screen.onNode(hasText("Pie") and hasContentDescription("Favourite")).assertIsDisplayed()
        assertEquals(16.dp, left("Pie"))
        pull("Pie", 150f)
        tap("Remove")
        waitForFavourites()
    }

    @Test
    @Decision(TAPPED)
    fun `a swipe alone does nothing, however far it goes`() {
        meals()
        pull("Pie", 210f, from = 100f)
        screen.onNodeWithText("Favourite").assertIsDisplayed().assertHeightIsAtLeast(44.dp)
        assertEquals("It stays open", 16.dp + 92.dp, left("Pie"))
        assertEquals(emptyList<String>(), favourites())
        pull("Pie", -100f)
        assertEquals(16.dp, left("Pie"))
        assertEquals(emptyList<String>(), favourites())
    }

    @Test
    @Decision(TAPPED)
    fun `swiping a food does nothing until its button is tapped either`() {
        foods()
        pull("Peas", 210f, from = 100f)
        screen.onNodeWithText("Favourite").assertIsDisplayed()
        assertEquals(emptyList<String>(), favourites())
        pull("Peas", -100f)
        pull("Peas", -210f, from = 300f)
        screen.onNodeWithText("Edit").assertIsDisplayed()
        assertEquals(0, edits)
    }

    @Test
    @Decision(SWIPES)
    fun `swiping a meal left uncovers Edit and Make again, which wait to be tapped`() {
        meals()
        pull("Pie", -150f)
        screen.onNodeWithText("Make again").assertIsDisplayed().assertHeightIsAtLeast(44.dp)
        assertEquals(0, edits)
        screen.onNodeWithText("Edit").performClick()
        assertEquals("Pie", viewModel.mealDraft?.name)
        assertEquals(1, edits)
        assertEquals(16.dp, left("Pie"))

        pull("Pie", -150f)
        screen.onNodeWithText("Make again").performClick()
        screen.onNodeWithText("Cook today").assertExists()
    }

    @Test
    @Decision(SWIPES)
    fun `swiping a food right is to favourite it, and left is to edit it`() {
        foods()
        pull("Peas", 150f)
        tap("Favourite")
        waitForFavourites("peas")
        assertEquals(0, edits)
        pull("Peas", -150f)
        tap("Edit")
        assertEquals("Peas", viewModel.foodDraft?.name)
        assertEquals(1, edits)
    }

    @Test
    fun `a short swipe, or one that something else takes over, does nothing`() {
        meals()
        pull("Pie", 40f)
        pull("Pie", -40f)
        pull("Pie", 150f) { cancel() }
        pull("Pie", -150f) { cancel() }
        assertEquals(emptyList<String>(), favourites())
        screen.onAllNodesWithText("Edit").assertCountEquals(0)
        assertEquals(16.dp, left("Pie"))
        assertEquals(null, viewModel.cookingId)
    }

    @Test
    fun `scrolling up and down doesn't pull a card, even with some sideways drift`() {
        meals()
        screen.onNodeWithText("Pie").performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(12f, -25f)) }
            up()
        }
        screen.waitForIdle()
        assertEquals(emptyList<String>(), favourites())
    }

    @Test
    fun `a swipe from the edge of the screen is left to Android's back gesture`() {
        meals()
        screen.runOnUiThread {
            val edges = WindowInsetsCompat.Builder().setInsets(WindowInsetsCompat.Type.systemGestures(), Insets.of(40, 0, 40, 0)).build()
            view.dispatchApplyWindowInsets(edges.toWindowInsets())
        }
        screen.waitForIdle()
        // The card starts 16 from the edge
        pull("Pie", 150f, from = 10f)
        pull("Pie", -150f, from = 350f)
        assertEquals(emptyList<String>(), favourites())
        screen.onAllNodesWithText("Edit").assertCountEquals(0)
        screen.onAllNodesWithText("Favourite").assertCountEquals(0)
        pull("Pie", 150f, from = 40f)
        tap("Favourite")
        waitForFavourites("pie")
    }

    @Test
    fun `an open card closes when it's tapped or swiped back, or another is swiped`() {
        meals()
        pull("Pie", -150f)
        // What's left of the card on the screen is its left side
        screen.onNodeWithText("Pie").performTouchInput { click(Offset(200f, 10f)) }
        screen.waitForIdle()
        screen.onAllNodesWithText("Edit").assertCountEquals(0)
        assertEquals(null, viewModel.cookingId)

        pull("Pie", -150f)
        pull("Pie", 250f, from = 200f)
        screen.onAllNodesWithText("Edit").assertCountEquals(0)
        assertEquals("Closing it isn't making it a favourite", emptyList<String>(), favourites())

        pull("Pie", -150f)
        pull("Stew", -150f)
        screen.onAllNodesWithText("Edit").assertCountEquals(1)
        assertEquals(16.dp, left("Pie"))
    }

    @Test
    fun `View has the heart, Edit and Make again for anyone who can't swipe`() {
        runBlocking { planner.addMeal(pie) }
        viewModel.viewingId = "pie"
        screen.setContent {
            KitchenSyncTheme { Surface { viewModel.data.collectAsState().value?.let { MealViewScreen(it, viewModel, {}, { edits++ }, {}) } } }
        }
        screen.waitUntil(5_000) { screen.onAllNodesWithText("Pie").fetchSemanticsNodes().isNotEmpty() }
        screen.onNodeWithText("Make again…").assertIsDisplayed()
        screen.onNodeWithContentDescription("Favourite Pie").performClick()
        waitForFavourites("pie")
        screen.onNodeWithContentDescription("Edit Pie").performClick()
        assertEquals("Pie", viewModel.mealDraft?.name)
        assertEquals(1, edits)
    }

    @Test
    fun `tapping a food edits it, and its heart is there too`() {
        var editing by mutableStateOf(false)
        runBlocking { planner.saveFood(Food("peas", "Peas")) }
        screen.setContent {
            KitchenSyncTheme {
                Surface {
                    viewModel.data.collectAsState().value?.let { if (editing) FoodEditScreen(it, viewModel) {} else FoodsScreen(it, viewModel, { editing = true }) }
                }
            }
        }
        screen.waitUntil(5_000) { screen.onAllNodesWithText("Peas").fetchSemanticsNodes().isNotEmpty() }
        screen.onNodeWithText("Peas").performClick()
        screen.onNodeWithContentDescription("Favourite Peas").performClick()
        waitForFavourites("peas")
    }

    @Test
    fun `a screen reader offers everything on the card itself, whatever the swipes do`() {
        meals(SwipePair(SwipeAction.NONE, SwipeAction.NONE))
        fun actions() = screen.onNodeWithText("Pie").fetchSemanticsNode().config[SemanticsActions.CustomActions]
        assertEquals(listOf("View", "Add to favourites", "Edit", "Make again"), actions().map { it.label })
        screen.runOnUiThread { actions()[1].action() }
        waitForFavourites("pie")
        assertEquals("Remove from favourites", actions()[1].label)
    }

    @Test
    @Decision(CONFIGURABLE)
    fun `the swipes do what's chosen, either way round`() {
        meals(SwipePair(left = SwipeAction.FAVOURITE, right = SwipeAction.EDIT_AND_MAKE_AGAIN))
        pull("Pie", -150f)
        tap("Favourite")
        waitForFavourites("pie")
        pull("Pie", 150f)
        screen.onNodeWithText("Edit").assertIsDisplayed().performClick()
        assertEquals("Pie", viewModel.mealDraft?.name)
    }

    @Test
    @Decision(CONFIGURABLE)
    fun `a swipe that's turned off doesn't move the card`() {
        meals(SwipePair(left = SwipeAction.NONE, right = SwipeAction.MAKE_AGAIN))
        pull("Pie", -150f) {}
        assertEquals(16.dp, left("Pie"))
        screen.onNodeWithText("Pie").performTouchInput { up() }
        pull("Pie", 150f)
        tap("Make again")
        screen.onNodeWithText("Cook today").assertExists()
    }

    @Test
    @Decision(CONFIGURABLE)
    fun `the choice for each list and swipe is kept on the phone`() {
        val store = AppPreferencesStore(RuntimeEnvironment.getApplication())
        val shown = mutableStateOf(SwipeList.entries.associateWith { it.usual })
        screen.setContent {
            KitchenSyncTheme {
                SwipeSubScreen(shown.value, { list, way, action -> runBlocking { store.setSwipe(list, way, action); shown.value = store.preferences.first().swipes } }, {})
            }
        }
        fun choice(group: String, action: String) = screen.onNode(hasText(action) and hasAnyAncestor(hasContentDescription(group)))
        choice("Meals, Swipe left", "Edit and make again").assertIsSelected()
        choice("Foods, Swipe left", "Edit").performScrollTo().assertIsSelected()

        choice("Meals, Swipe left", "Favourite").performScrollTo().performClick()
        choice("Foods, Swipe right", "Nothing").performScrollTo().performClick()
        screen.waitForIdle()
        choice("Meals, Swipe left", "Favourite").assertIsSelected()
        assertEquals(SwipePair(SwipeAction.FAVOURITE, SwipeAction.FAVOURITE), shown.value[SwipeList.MEALS])
        assertEquals(SwipePair(SwipeAction.EDIT, SwipeAction.NONE), shown.value[SwipeList.FOODS])
    }

    @Test
    fun `a saved choice that a list can't do goes back to the usual one`() {
        assertEquals(SwipeList.FOODS.usual, SwipeList.FOODS.saved("MAKE_AGAIN", "from a newer version"))
        assertEquals(SwipePair(SwipeAction.NONE, SwipeAction.EDIT), SwipeList.MEALS.saved("NONE", "EDIT"))
        assertFalse(SwipeAction.MAKE_AGAIN in SwipeList.FOODS.choices)
        assertTrue(SwipeList.entries.all { it.usual.left in it.choices && it.usual.right in it.choices })
    }

    @Test
    fun `an empty list of favourites says how to add one, with the swipes as they are`() {
        assertEquals("No favourites yet. Swipe a meal to the right, then tap Favourite.", SwipeList.MEALS.usual.noFavourites("a meal"))
        assertEquals("No favourites yet. Swipe a food to the left, then tap Favourite.", SwipePair(SwipeAction.FAVOURITE, SwipeAction.EDIT).noFavourites("a food"))
        assertEquals("No favourites yet. Open a food and tap its heart to add it.", SwipePair(SwipeAction.EDIT, SwipeAction.NONE).noFavourites("a food"))
    }
}
