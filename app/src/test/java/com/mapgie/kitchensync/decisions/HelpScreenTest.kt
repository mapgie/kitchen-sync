package com.mapgie.kitchensync.decisions

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.mapgie.kitchensync.KitchenSyncApplication
import com.mapgie.kitchensync.MainActivity
import com.mapgie.kitchensync.data.model.CookMethod
import com.mapgie.kitchensync.data.model.CookStep
import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.HelpIntro
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.MealItem
import com.mapgie.kitchensync.data.model.MethodKind
import com.mapgie.kitchensync.data.model.PlannerData
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.ui.planner.FirstLook
import com.mapgie.kitchensync.ui.planner.HelpFix
import com.mapgie.kitchensync.ui.planner.HelpTopic
import com.mapgie.kitchensync.ui.planner.TimelineNumber
import com.mapgie.kitchensync.ui.screens.cook.isCooking
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

private const val FIRST_LOOK = "Someone new is shown three light pages on what the app does for them, once, and can skip them."
private const val FIXES = "Putting something right is kept apart from learning to make the most of the app."
private const val MAKE_THE_MOST = "Make the most of it"
private const val CARD = "Someone who had the app before Help is told about it once on Cook, but never while a meal is under way."

/** Opens the app itself. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w400dp-h800dp")
class HelpScreenTest {

    @get:Rule(order = 0) val decisions = ProtectsDecisions()
    @get:Rule(order = 1) val app = createAndroidComposeRule<MainActivity>()

    private val application get() = app.activity.application as KitchenSyncApplication
    private val store get() = application.preferencesStore
    private val intro get() = runBlocking { store.preferences.first().helpIntro }

    private val settings = PlannerSettings(methods = listOf(CookMethod("oven", "Oven", MethodKind.OVEN)))
    private val potatoes = Food("potatoes", "Potatoes", cook = listOf(CookStep("oven", 40.0, temp = "200")))
    private fun dinner(day: LocalDate) = Meal("m", "Dinner", date = "$day", serve = "18:00", items = listOf(MealItem("potatoes")))

    @Before
    fun startWithNothing() = runBlocking {
        val database = application.database
        withContext(Dispatchers.IO) { database.clearAllTables() }
        store.setWelcomed(false)
        store.setHelpIntro(HelpIntro.CARD)
    }

    /** The other tests share what's saved. */
    @After
    fun leaveNothing() = runBlocking {
        val database = application.database
        withContext(Dispatchers.IO) { database.clearAllTables() }
        store.setHelpIntro(HelpIntro.CARD)
    }

    private fun waitFor(text: String) = app.waitUntil(10_000) { app.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    private fun waitForIntro(intro: HelpIntro) = app.waitUntil(10_000) { this.intro == intro }
    private fun tap(text: String) {
        waitFor(text)
        app.onNode(hasText(text) and hasClickAction()).performClick()
    }
    private fun goBack() = app.runOnUiThread { app.activity.onBackPressedDispatcher.onBackPressed() }

    private fun useItAlready() {
        // The welcome sets this as it opens, which could otherwise be after it's set below
        waitForIntro(HelpIntro.PAGE)
        runBlocking {
            application.plannerRepository.saveSettings(settings)
            application.plannerRepository.saveFood(potatoes)
            application.plannerRepository.addMeal(dinner(LocalDate.now().plusDays(3)))
            store.setHelpIntro(HelpIntro.CARD)
        }
        waitFor("There’s a Help section now")
    }

    @Test
    @Decision(FIRST_LOOK)
    fun `a new user sees what the app does for them after the welcome, a page at a time, and not again`() {
        tap("Skip for now")
        FirstLook.entries.forEach { page ->
            waitFor(page.title)
            app.onNodeWithText(page.title).assertIsDisplayed()
            page.points.forEach { app.onNodeWithText(it.title).performScrollTo().assertIsDisplayed() }
            if (page != FirstLook.entries.last()) tap("Next")
            app.waitForIdle()
        }
        goBack()
        app.waitUntil(10_000) { app.onAllNodesWithText("Next").fetchSemanticsNodes().isNotEmpty() }
        tap("Next")
        tap("Let’s cook")
        waitFor("Three steps to your first meal")
        assertEquals(HelpIntro.DONE, intro)
        app.onAllNodesWithText("There’s a Help section now").assertCountEquals(0)
    }

    @Test
    @Decision(FIRST_LOOK)
    fun `the first pages can be skipped`() {
        tap("Skip for now")
        waitFor(FirstLook.TOGETHER.title)
        tap("Skip")
        waitFor("Three steps to your first meal")
        waitForIntro(HelpIntro.DONE)
    }

    @Test
    @Decision(CARD)
    fun `the card on Cook opens Help, Back returns to Cook, and the card has gone`() {
        useItAlready()
        tap("Open Help")
        waitFor(MAKE_THE_MOST)
        goBack()
        waitFor("Dinner")
        waitForIntro(HelpIntro.DONE)
        app.onAllNodesWithText("There’s a Help section now").assertCountEquals(0)
    }

    @Test
    @Decision(CARD)
    fun `the card can be dismissed for good`() {
        useItAlready()
        app.onNodeWithContentDescription("Dismiss the note about Help").performClick()
        waitForIntro(HelpIntro.DONE)
        app.waitUntil(10_000) { app.onAllNodesWithText("There’s a Help section now").fetchSemanticsNodes().isEmpty() }
    }

    @Test
    @Decision(CARD)
    fun `a meal is under way from its first step until it's served`() {
        val day = LocalDate.of(2026, 6, 10)
        val data = PlannerData(foods = listOf(potatoes), meals = listOf(dinner(day)), settings = settings)
        assertFalse(data.isCooking(day.atTime(12, 0)))
        assertTrue(data.isCooking(day.atTime(17, 30)))
        assertFalse(data.isCooking(day.atTime(20, 0)))
        assertFalse(data.isCooking(day.plusDays(1).atTime(17, 30)))
    }

    @Test
    @Decision(FIXES)
    fun `everything in Help opens and closes, and fixes are on a page of their own`() {
        useItAlready()
        tap("Settings")
        tap("How to use Kitchen Sync")
        waitFor(MAKE_THE_MOST)
        HelpTopic.entries.forEach { topic ->
            app.onAllNodesWithText(topic.points.last().text.plain()).assertCountEquals(0)
            app.onNode(hasText(topic.about) and hasClickAction()).performScrollTo().performClick()
            app.onNodeWithText(topic.points.last().text.plain()).performScrollTo().assertIsDisplayed()
            app.onNode(hasText(topic.about) and hasClickAction()).performScrollTo().performClick()
            app.onAllNodesWithText(topic.points.last().text.plain()).assertCountEquals(0)
        }
        HelpFix.entries.forEach { app.onAllNodesWithText(it.title).assertCountEquals(0) }

        app.onNode(hasText("Something not working?") and hasClickAction()).performScrollTo().performClick()
        HelpFix.entries.forEach { fix ->
            app.onNode(hasText(fix.title) and hasClickAction()).performScrollTo().performClick()
            app.onNodeWithText(fix.lines.last().plain()).performScrollTo().assertIsDisplayed()
        }
        goBack()
        waitFor(MAKE_THE_MOST)
        goBack()
        waitFor("How to use Kitchen Sync")
    }

    @Test
    fun `examples in Help are only pictures, with nothing in them to tap or read out`() {
        useItAlready()
        tap("Open Help")
        waitFor(MAKE_THE_MOST)
        HelpTopic.entries.forEach { app.onNode(hasText(it.about) and hasClickAction()).performScrollTo().performClick() }
        listOf("Set timer", "Undo", "Potatoes into the oven", "Tap a coloured section to see its times.").forEach { app.onAllNodesWithText(it).assertCountEquals(0) }
        TimelineNumber.entries.forEach { app.onNodeWithContentDescription(it.spoken).performScrollTo().assertIsDisplayed() }
    }

    private fun String.plain() = replace("**", "")
}
