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
import com.mapgie.kitchensync.ui.planner.HelpPage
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

private const val START_PAGE = "Someone new is shown one page on how the app works, once, and the same page is in Settings under Help."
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
    @Decision(START_PAGE)
    fun `a new user sees how it works after the welcome, and not again`() {
        tap("Skip for now")
        waitFor("How it works")
        HelpPage.HOW_IT_WORKS.points.forEach { app.onNodeWithText(it.title).performScrollTo().assertIsDisplayed() }
        tap("Got it")
        waitFor("Three steps to your first meal")
        assertEquals(HelpIntro.DONE, intro)
        app.onAllNodesWithText("There’s a Help section now").assertCountEquals(0)

        tap("Settings")
        tap("How to use Kitchen Sync")
        tap("How it works")
        HelpPage.HOW_IT_WORKS.points.forEach { app.onNodeWithText(it.title).performScrollTo().assertIsDisplayed() }
    }

    @Test
    @Decision(CARD)
    fun `the card on Cook opens Help, Back returns to Cook, and the card has gone`() {
        useItAlready()
        tap("Open Help")
        waitFor("Start here")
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
    fun `every Help page opens, and Back returns to the list and then to Settings`() {
        useItAlready()
        tap("Settings")
        tap("How to use Kitchen Sync")
        waitFor("Start here")
        HelpPage.entries.forEach { page ->
            app.onNode(hasText(page.about) and hasClickAction()).performScrollTo().performClick()
            app.onNodeWithText(page.points.last().title).performScrollTo().assertIsDisplayed()
            goBack()
            waitFor("Start here")
        }
        goBack()
        waitFor("How to use Kitchen Sync")
    }
}
