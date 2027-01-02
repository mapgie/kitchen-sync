package com.mapgie.kitchensync.decisions

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import com.mapgie.kitchensync.KitchenSyncApplication
import com.mapgie.kitchensync.MainActivity
import com.mapgie.kitchensync.data.model.CookMethod
import com.mapgie.kitchensync.data.model.CookStep
import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.MealItem
import com.mapgie.kitchensync.data.model.MethodKind
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.ui.theme.AppTheme
import com.mapgie.kitchensync.ui.theme.ChartColors
import com.mapgie.kitchensync.ui.theme.buildCustomColorScheme
import com.mapgie.kitchensync.ui.theme.chartColorsFor
import com.mapgie.kitchensync.ui.theme.colorSchemeFor
import com.mapgie.kitchensync.ui.theme.grounds
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/** Opens the app itself, as someone who has just installed it and skipped the welcome. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w400dp-h800dp")
class WholeAppTest {

    @get:Rule(order = 0) val decisions = ProtectsDecisions()
    @get:Rule(order = 1) val app = createAndroidComposeRule<MainActivity>()

    private val tabs = listOf("Cook", "Meals", "Foods", "Settings")
    private val preferences get() = (app.activity.application as KitchenSyncApplication).preferencesStore
    private val planner get() = (app.activity.application as KitchenSyncApplication).plannerRepository

    @Before
    fun skipTheWelcome() = runBlocking { preferences.setWelcomed(true) }

    private fun openTab(name: String) {
        val tab = hasText(name) and hasClickAction()
        app.waitUntil(10_000) { app.onAllNodes(tab).fetchSemanticsNodes().isNotEmpty() }
        app.onNode(tab).performClick()
        app.waitForIdle()
    }

    @Test
    @Decision("The app shows its name.")
    fun `the app's name is on every tab, and under its icon`() {
        tabs.forEach { tab ->
            openTab(tab)
            app.onNodeWithText("Kitchen Sync").assertIsDisplayed()
        }
        val phone = app.activity.packageManager
        assertEquals("Kitchen Sync", app.activity.applicationInfo.loadLabel(phone).toString())
    }

    @Test
    @Decision("Users choose their own colour theme, and it applies to the whole app.")
    fun `every tab takes its colours from the chosen theme`() {
        listOf(AppTheme.GREEN, AppTheme.CORAL_DARK).forEach { theme ->
            runBlocking { preferences.setTheme(theme.name) }
            assertTabsUse(theme.name, theme, colorSchemeFor(theme))
        }
    }

    @Test
    @Decision("Users choose their own colour theme, and it applies to the whole app.")
    fun `every tab takes its colours from a theme someone made themselves`() {
        val (primary, secondary, tertiary) = listOf(0xFF1565C0.toInt(), 0xFF2E7D32.toInt(), 0xFFAD1457.toInt())
        val background = 0xFFD7E8FF.toInt()
        runBlocking {
            preferences.setCustomArgbs(primary, secondary, tertiary)
            preferences.setCustomBackgroundArgbs(background, 0)
            preferences.setCustomThemeMode("LIGHT")
            preferences.setTheme(AppTheme.CUSTOM.name)
        }
        val saved = runBlocking { preferences.preferences.first() }
        val scheme = buildCustomColorScheme(
            saved.customPrimaryHue, saved.customSecondaryHue, saved.customTertiaryHue,
            primary, secondary, tertiary, background, isDark = false,
        )
        assertTabsUse("the custom theme", AppTheme.CUSTOM, scheme)
    }

    @Test
    @Decision("When something was last cooked is in its details. It's only on the cards too if that's turned on in Settings, outside Appearance.")
    fun `Show last cooked on cards starts off, and turning it on in Settings puts it on the cards`() {
        planRice(-1)
        runBlocking { planner.setCooked("curry", true) }
        openTab("Foods")
        app.waitUntil(10_000) { app.onAllNodesWithText("Rice").fetchSemanticsNodes().isNotEmpty() }
        app.onAllNodesWithText("Last cooked yesterday").assertCountEquals(0)
        openTab("Settings")
        app.onNodeWithText("Appearance").performScrollTo().performClick()
        app.onAllNodesWithText("Show last cooked on cards").assertCountEquals(0)
        app.onAllNodesWithText("Show mealtime indicators").assertCountEquals(0)
        app.onNodeWithContentDescription("Back").performClick()
        app.onNodeWithText("Foods and meals").performScrollTo().performClick()
        app.onNodeWithText("Show mealtime indicators").assertIsDisplayed()
        app.onNodeWithText("Show last cooked on cards").performScrollTo().performClick()
        app.waitUntil(10_000) { runBlocking { preferences.preferences.first().showLastCooked } }
        openTab("Foods")
        app.waitUntil(10_000) { app.onAllNodesWithText("Last cooked yesterday").fetchSemanticsNodes().isNotEmpty() }
        runBlocking { preferences.setShowLastCooked(false) }
    }

    /** The only meal there is: rice, [daysAway] from today. Leaves the app on Meals. */
    private fun planRice(daysAway: Long): Meal {
        val meal = Meal("curry", "Curry", LocalDate.now().plusDays(daysAway).toString(), "00:00", items = listOf(MealItem("rice")))
        runBlocking {
            // The database outlives each test
            planner.data.first().meals.forEach { planner.deleteMeal(it.id) }
            planner.saveSettings(PlannerSettings(methods = listOf(CookMethod("hob", "Hob", MethodKind.HOB))))
            planner.saveFood(Food("rice", "Rice", cook = listOf(CookStep("hob", 12.0))))
            planner.addMeal(meal)
        }
        openTab("Meals")
        app.waitUntil(10_000) { app.onAllNodesWithText(if (daysAway < 0) "Past" else "Curry").fetchSemanticsNodes().size == 1 }
        return meal
    }

    /** Opens a planned meal on Cook from its card, and checks only Cook has Start now. */
    private fun cookFromMeals(daysAway: Long) {
        planRice(daysAway)
        app.onAllNodesWithText("Start now").assertCountEquals(0)
        app.onNodeWithText("Curry").performClick()
        waitForStartNow()
    }

    private fun waitForStartNow() {
        app.waitUntil(10_000) { app.onAllNodesWithText("Start now").fetchSemanticsNodes().isNotEmpty() }
        app.onNodeWithText("Curry").assertIsDisplayed()
        app.onNodeWithText("Start now").assertIsDisplayed()
    }

    private fun startNow(name: String) {
        app.onNodeWithText("Start now").performClick()
        app.onNodeWithText("Start $name now?").assertIsDisplayed()
        app.onNode(hasText("Start now") and hasAnyAncestor(isDialog())).performClick()
        app.waitUntil(10_000) { app.onAllNodesWithText("Done").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    @Decision("Start now makes the first step this minute, and all the other times shift with it.")
    fun `starting a planned meal on Cook makes its first step due`() {
        cookFromMeals(3)
        startNow("Curry")
        app.onNodeWithText("Curry").assertIsDisplayed()
        app.onNodeWithText("Done").assertIsDisplayed()
        app.onAllNodesWithText("Rice onto the hob").onFirst().assertIsDisplayed()
    }

    @Test
    @Decision("Start now is part of cooking a meal: it's on the Cook screen, not on the cards in Meals.")
    fun `today's meal can be started from Cook, not from its card`() {
        cookFromMeals(0)
    }

    @Test
    @Decision("Start now is part of cooking a meal: it's on the Cook screen, not on the cards in Meals.")
    fun `an upcoming meal can be started from Cook, not from its card`() {
        cookFromMeals(3)
    }

    @Test
    @Decision("Tapping a meal only opens it on Cook. It doesn't start it, or change the one being cooked.")
    fun `opening a later meal leaves it, and the one being cooked, as they were`() {
        val curry = planRice(0)
        val stew = curry.copy(id = "stew", name = "Stew", date = LocalDate.now().plusDays(3).toString())
        runBlocking { planner.addMeal(stew) }
        app.waitUntil(10_000) { app.onAllNodesWithText("Stew").fetchSemanticsNodes().isNotEmpty() }
        app.onNodeWithText("Curry").performClick()
        waitForStartNow()
        startNow("Curry")
        fun meals() = runBlocking { planner.data.first().meals.associateBy { it.name } }
        val before = meals()
        openTab("Meals")
        app.onNodeWithText("Stew").performClick()
        app.waitUntil(10_000) { app.onAllNodesWithText("Start now").fetchSemanticsNodes().isNotEmpty() }
        app.onNodeWithText("Stew").assertIsDisplayed()
        assertEquals(before, meals())
        assertEquals(stew, meals()["Stew"])
    }

    @Test
    @Decision("Start now is part of cooking a meal: it's on the Cook screen, not on the cards in Meals.")
    fun `a past meal can be made again today and started, from its View`() {
        val old = planRice(-7)
        app.onNodeWithText("Past").performClick()
        app.onNodeWithText("Curry").performClick()
        app.onNodeWithText("Make again…").performClick()
        app.onNodeWithText("Cook today").performClick()
        waitForStartNow()
        startNow("Curry")
        val meals = runBlocking { planner.data.first().meals }
        assertEquals(2, meals.size)
        assertEquals(old, meals.single { it.id == old.id })
    }

    @Test
    @Decision("The Cook screen finishes with serving up. It doesn't ask what's left over or how long each pack lasted.")
    fun `nothing is asked after serving up, and a meal for two days still says to chill the rest`() {
        val planner = (app.activity.application as KitchenSyncApplication).plannerRepository
        runBlocking {
            planner.saveSettings(PlannerSettings(methods = listOf(CookMethod("hob", "Hob", MethodKind.HOB))))
            planner.saveFood(Food("rice", "Rice", cook = listOf(CookStep("hob", 12.0)), lasts = 3.0))
            planner.addMeal(Meal("curry", "Curry", LocalDate.now().toString(), "18:00", days = 2, items = listOf(MealItem("rice")), extra = 2))
        }
        openTab("Cook")
        app.waitUntil(10_000) { app.onAllNodesWithText("Curry").fetchSemanticsNodes().isNotEmpty() }
        val steps = app.onNode(hasScrollToNodeAction())
        steps.performScrollToNode(hasText("Serve up"))
        steps.performScrollToNode(hasText("Chill the leftovers"))
        listOf("Afterwards", "What’s left over", "How many meals did each pack last?").forEach { asked ->
            assertThrows(asked, AssertionError::class.java) { steps.performScrollToNode(hasText(asked)) }
        }
    }

    /** Anything that fills a good part of a tab has to be one of the theme's own colours. */
    private fun assertTabsUse(name: String, theme: AppTheme, scheme: ColorScheme) {
        val chart = chartColorsFor(theme, scheme)
        val own = (scheme.grounds().map { it.second } + scheme.fills() + chart.fills()).map { it.toArgb() }.toSet()
        tabs.forEach { tab ->
            openTab(tab)
            val large = largeAreas()
            assertTrue("$tab has no large areas of colour, so nothing was checked", large.isNotEmpty())
            val foreign = large - own
            assertTrue("$tab has colours that aren't from $name: ${foreign.map { "%08X".format(it) }}", foreign.isEmpty())
        }
    }

    private fun ColorScheme.fills(): List<Color> = listOf(
        background, surface, primary, secondary, tertiary, primaryContainer, secondaryContainer, tertiaryContainer,
    )

    private fun ChartColors.fills(): List<Color> = listOf(deck, panel)

    /** Every colour that covers at least a twentieth of the screen. */
    private fun largeAreas(): Set<Int> {
        val view = app.activity.window.decorView
        val picture = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        app.runOnUiThread { view.draw(Canvas(picture)) }
        val pixels = IntArray(view.width * view.height).also { picture.getPixels(it, 0, view.width, 0, 0, view.width, view.height) }
        return pixels.toList().groupingBy { it }.eachCount().filterValues { it >= pixels.size / 20 }.keys
    }
}
