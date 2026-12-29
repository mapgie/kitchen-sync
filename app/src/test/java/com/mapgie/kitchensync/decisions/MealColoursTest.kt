package com.mapgie.kitchensync.decisions

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.mapgie.kitchensync.data.model.CookMethod
import com.mapgie.kitchensync.data.model.CookStep
import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.MealItem
import com.mapgie.kitchensync.data.model.MealLook
import com.mapgie.kitchensync.data.model.MealTag
import com.mapgie.kitchensync.data.model.MealTagGroup
import com.mapgie.kitchensync.data.model.MethodKind
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.data.planner.FakeDao
import com.mapgie.kitchensync.data.planner.PlannerRepository
import com.mapgie.kitchensync.ui.planner.CookingTime
import com.mapgie.kitchensync.ui.planner.PlannerViewModel
import com.mapgie.kitchensync.ui.screens.meals.MealEditScreen
import com.mapgie.kitchensync.ui.screens.meals.MealsScreen
import com.mapgie.kitchensync.ui.screens.settings.MealLookSettings
import com.mapgie.kitchensync.ui.screens.settings.MealTagsSubScreen
import com.mapgie.kitchensync.ui.theme.KitchenSyncTheme
import com.mapgie.kitchensync.ui.theme.dot
import com.mapgie.kitchensync.ui.theme.tagStrip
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
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

private const val BY_TAG = "Meals can be coloured by their tags, in whichever tag category someone picks. The app doesn't decide what a colour means."
private const val TAG_SHOWN = "Colouring meals by tag doesn't show the tag, unless it's asked for. Then it's a small badge."
private const val PATTERNS = "With \"WCAG accessible colours\" on, each tag colour has a very fine pattern of its own."
private const val DOTS = "A dot before a meal's length shows how long it takes, from green to red."

/** Runs the real screens on made-up meals. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, qualifiers = "w400dp-h800dp-xhdpi") // so that thin lines are drawn in their own colour
class MealColoursTest {

    @get:Rule(order = 0) val decisions = ProtectsDecisions()
    @get:Rule(order = 1) val emptyActivity = EmptyActivity()
    @get:Rule(order = 2) val screen = createComposeRule()

    private val planner = PlannerRepository(FakeDao())
    private val viewModel = PlannerViewModel(planner)
    private val cuisine = MealTagGroup("c", "Cuisine", listOf(MealTag("b", "British", "amber"), MealTag("i", "Italian", "green")))
    private val season = MealTagGroup("s", "Season", listOf(MealTag("w", "Winter", "violet")))

    private var look by mutableStateOf(MealLook())
    private var wcag by mutableStateOf(false)
    private lateinit var view: View
    private lateinit var scheme: ColorScheme

    @Before
    fun someMeals() = runBlocking {
        planner.saveSettings(PlannerSettings(methods = listOf(CookMethod("hob", "Hob", MethodKind.HOB)), mealTags = listOf(cuisine, season)))
        planner.saveFood(Food("pasta", "Pasta", cook = listOf(CookStep("hob", 7.0))))
        planner.saveFood(Food("stew", "Beef stew", cook = listOf(CookStep("hob", 150.0))))
        fun day(n: Long) = LocalDate.now().plusDays(n).toString()
        planner.addMeal(Meal("p", "Pesto", day(1), "18:30", items = listOf(MealItem("pasta")), tags = listOf("i", "w")))
        planner.addMeal(Meal("s", "Stew", day(2), "18:30", items = listOf(MealItem("stew")), tags = listOf("b")))
        planner.addMeal(Meal("c", "Bread and cheese", day(3), "18:30"))
    }

    private fun show(content: @androidx.compose.runtime.Composable () -> Unit) = screen.setContent {
        view = LocalView.current
        KitchenSyncTheme(wcag = wcag) {
            scheme = MaterialTheme.colorScheme
            Surface { content() }
        }
    }

    private fun showMeals() {
        show { viewModel.data.collectAsState().value?.let { MealsScreen(it, viewModel, {}, {}, {}, {}, look = look) } }
        waitFor("Pesto")
    }

    private fun waitFor(text: String) = screen.waitUntil(5_000) { screen.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    private fun waitForTags(done: (List<MealTagGroup>) -> Boolean) = screen.waitUntil(5_000) {
        screen.waitForIdle()
        shadowOf(Looper.getMainLooper()).idle()
        done(runBlocking { planner.data.first().settings.mealTags })
    }

    /** How often each colour is in the date strip beside [meal]. */
    private fun stripColours(meal: String): Map<Int, Int> {
        screen.waitForIdle()
        val picture = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(picture))
        val dp = view.resources.displayMetrics.density
        val y = screen.onNodeWithText(meal).fetchSemanticsNode().boundsInRoot.center.y / dp
        fun pixels(from: Float, to: Float) = (from * dp).toInt() until (to * dp).toInt()
        return pixels(18f, 78f).flatMap { x -> pixels(y - 15, y + 70).map { picture.getPixel(x, it) } }.groupingBy { it }.eachCount()
    }

    private fun mostly(meal: String) = stripColours(meal).maxBy { it.value }.key

    @Test
    @Decision(BY_TAG)
    fun `the date takes the colour of the tag in the category picked, and is plain without one`() {
        showMeals()
        assertEquals(scheme.surfaceVariant.toArgb(), mostly("Pesto"))
        look = MealLook(colourByTag = true, group = "c")
        assertEquals(scheme.tagStrip("green", false).fill.toArgb(), mostly("Pesto"))
        assertEquals(scheme.tagStrip("amber", false).fill.toArgb(), mostly("Stew"))
        look = MealLook(colourByTag = true, group = "s")
        assertEquals(scheme.tagStrip("violet", false).fill.toArgb(), mostly("Pesto"))
        assertEquals(scheme.surfaceVariant.toArgb(), mostly("Stew"))
    }

    @Test
    @Decision(TAG_SHOWN)
    fun `the tag is only on the card when it's asked for, and a screen reader always says it`() {
        look = MealLook(colourByTag = true, group = "c")
        showMeals()
        listOf(false, true).forEach {
            wcag = it
            screen.waitForIdle()
            screen.onAllNodesWithText("Italian").assertCountEquals(0)
            screen.onNode(hasContentDescription("Italian", substring = true)).assertExists()
        }
        look = look.copy(badges = true)
        screen.waitForIdle()
        screen.onNodeWithText("Italian").assertIsDisplayed()
        screen.onAllNodes(hasContentDescription("Italian", substring = true)).assertCountEquals(0)
        screen.onAllNodesWithText("Winter").assertCountEquals(0)
    }

    @Test
    @Decision(PATTERNS)
    fun `the pattern is only there with accessible colours on`() {
        look = MealLook(colourByTag = true, group = "c")
        showMeals()
        fun lines() = stripColours("Pesto")[scheme.tagStrip("green", wcag = true).ink.toArgb()] ?: 0
        assertEquals(0, lines())
        wcag = true
        screen.waitForIdle()
        assertTrue("${lines()}", lines() > 200)
    }

    @Test
    @Decision(DOTS)
    fun `the dot is by the length of each meal that has one, when it's turned on`() {
        showMeals()
        fun has(meal: String, time: CookingTime) = time.dot.toArgb() in stripColours(meal)
        assertFalse(has("Pesto", CookingTime.UNDER_15))
        look = MealLook(timeDots = true)
        assertEquals(listOf(CookingTime.UNDER_15), CookingTime.entries.filter { has("Pesto", it) })
        assertEquals(listOf(CookingTime.LONGER), CookingTime.entries.filter { has("Stew", it) })
        CookingTime.entries.forEach { assertFalse(has("Bread and cheese", it)) }
    }

    @Test
    @Decision("Tags take one line on the meal form, and none until there's a tag category.")
    fun `tags open from one line on the meal form, and are saved with the meal`() {
        viewModel.newMeal()
        viewModel.mealDraft = viewModel.mealDraft!!.copy(name = "Soup", items = listOf(MealItem("pasta")))
        show { viewModel.data.collectAsState().value?.let { data -> if (viewModel.mealDraft != null) MealEditScreen(data, viewModel, {}, {}, {}) } }
        waitFor("none")
        screen.onAllNodesWithText("Cuisine").assertCountEquals(0)
        screen.onNodeWithText("none").performClick()
        screen.onNodeWithText("British").performClick()
        screen.onNodeWithText("Winter").performClick()
        screen.onNodeWithText("British").assertIsSelected()
        screen.onNodeWithText("Tags").performClick()
        screen.onNodeWithText("British, Winter").assertIsDisplayed()

        runBlocking { planner.changeMealTags { emptyList() } }
        screen.waitUntil(5_000) { screen.onAllNodesWithText("British, Winter").fetchSemanticsNodes().isEmpty() }
        screen.onAllNodesWithText("Tags", substring = true).assertCountEquals(0)

        viewModel.saveMeal()
        screen.waitUntil(5_000) { runBlocking { planner.data.first().meals }.any { it.name == "Soup" && it.tags == listOf("b", "w") } }
    }

    @Test
    fun `making a meal again keeps its tags`() {
        showMeals()
        viewModel.makeAgain(viewModel.data.value!!.meals.first { it.id == "p" }, LocalDate.now().plusDays(9), "18:00")
        screen.waitUntil(5_000) { runBlocking { planner.data.first().meals }.count { it.tags == listOf("i", "w") } == 2 }
    }

    private fun showTags() {
        show { viewModel.data.collectAsState().value?.let { MealTagsSubScreen(it, viewModel, onBack = {}) } }
        waitFor("Cuisine")
        screen.onNodeWithText("Cuisine").performClick()
        screen.waitForIdle()
    }

    @Test
    @Decision("A meal tag's colour is given to it, and can be changed where it is.")
    fun `a tag's name and colour are changed in place`() {
        showTags()
        screen.onNodeWithText("Italian").performClick()
        screen.onNodeWithContentDescription("teal").performScrollTo().performClick()
        waitForTags { it[0].tags[1].colour == "teal" }
        screen.onNode(hasSetTextAction() and hasText("Italian")).performScrollTo().performTextReplacement("Roman")
        screen.onNodeWithText("Done").performScrollTo().performClick()
        waitForTags { it[0].tags == listOf(MealTag("b", "British", "amber"), MealTag("i", "Roman", "teal")) }
    }

    @Test
    fun `dragging a tag by its handle moves it, and deleting one leaves the others`() {
        showTags()
        screen.onNodeWithText("British").performTouchInput {
            down(Offset(24.dp.toPx(), centerY))
            repeat(8) { moveBy(Offset(0f, 10.dp.toPx())) }
            up()
        }
        waitForTags { all -> all[0].tags.map { it.id } == listOf("i", "b") }
        screen.onNodeWithText("Italian").performClick()
        screen.onNodeWithText("Delete tag").performScrollTo().performClick()
        screen.onNodeWithText("Used by 1 meal. Delete Italian? The meals stay.").assertIsDisplayed()
        screen.onAllNodesWithText("Delete tag")[1].performClick()
        waitForTags { all -> all[0].tags.map { it.id } == listOf("b") }
        assertEquals(3, runBlocking { planner.data.first().meals.size })
    }

    @Test
    fun `the settings offer the household's own categories, and somewhere to make the first`() {
        var tags by mutableStateOf(listOf(cuisine, season))
        var opened = 0
        show { MealLookSettings(look, PlannerSettings(mealTags = tags), { look = it }) { opened++ } }
        screen.onAllNodesWithText("Show the tag on each meal").assertCountEquals(0)
        screen.onNodeWithText("Colour meals by tag").performClick()
        assertEquals(MealLook(colourByTag = true), look)
        screen.onNodeWithText("Italian").assertIsDisplayed()
        screen.onNodeWithText("Show the tag on each meal").performClick()
        assertTrue(look.badges)
        tags = emptyList()
        screen.onNodeWithText("Add meal tags").performClick()
        assertEquals(1, opened)
    }
}
