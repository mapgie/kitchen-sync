package com.mapgie.kitchensync.decisions

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.mapgie.kitchensync.KitchenSyncApplication
import com.mapgie.kitchensync.MainActivity
import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.HelpIntro
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.People
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val PROMPTED = "Someone who opens the app with no data is asked to set up their own kitchen, and can skip it."

/** Opens the app itself with nothing saved. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w400dp-h800dp")
class WelcomeTest {

    @get:Rule(order = 0) val decisions = ProtectsDecisions()
    @get:Rule(order = 1) val app = createAndroidComposeRule<MainActivity>()

    private val application get() = app.activity.application as KitchenSyncApplication
    private val planner get() = application.plannerRepository
    private val saved get() = runBlocking { planner.data.first() }

    /** What's saved outlives each test, as they all run in one process. */
    @Before
    fun startWithNothing() = runBlocking {
        val database = application.database
        withContext(Dispatchers.IO) { database.clearAllTables() }
        application.preferencesStore.setWelcomed(false)
        application.preferencesStore.setHelpIntro(HelpIntro.CARD)
    }

    private fun waitFor(text: String) = app.waitUntil(10_000) { app.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    private fun tap(text: String) {
        waitFor(text)
        app.onNode(hasText(text) and hasClickAction()).performClick()
    }

    @Test
    @Decision(PROMPTED)
    fun `a new user sets up a kitchen without a microwave, and Cook shows what's next`() {
        tap("Set up my kitchen")
        waitFor("What’s in your kitchen?")
        app.onNodeWithText("Oven").assertIsDisplayed()
        app.onNodeWithText("Hob").assertIsDisplayed()
        app.onAllNodesWithText("Microwave").assertCountEquals(0)
        app.onNodeWithText("Save kitchen").performClick()

        tap("Got it")
        waitFor("Three steps to your first meal")
        app.onNodeWithText("Oven, Hob. Cooking for 2.").assertIsDisplayed()
        app.onNodeWithText("Add a food").assertIsDisplayed()
        app.onAllNodesWithText("Plan a meal").assertCountEquals(1) // Its name, with no button yet
        assertEquals(listOf("Oven", "Hob"), saved.settings.kitchen.appliances.map { it.name })
        assertEquals(People(adults = 2), saved.settings.kitchen.people)
    }

    @Test
    @Decision(PROMPTED)
    fun `skipping it is remembered, and the kitchen is still there to set up on Cook`() {
        tap("Skip for now")
        tap("Got it")
        waitFor("Three steps to your first meal")
        assertTrue(runBlocking { application.preferencesStore.preferences.first().welcomed })
        assertTrue("Skipping saves no kitchen", saved.nothingSaved)

        tap("Set up")
        waitFor("What’s in your kitchen?")
        app.onNodeWithText("Cancel").performClick()
        waitFor("Three steps to your first meal")
    }

    @Test
    fun `a phone with foods and a meal is never welcomed`() {
        // It opened with nothing, and what a real welcome leads to isn't wanted here
        app.waitUntil(10_000) { runBlocking { application.preferencesStore.preferences.first().helpIntro } == HelpIntro.PAGE }
        runBlocking { application.preferencesStore.setHelpIntro(HelpIntro.DONE) }
        runBlocking {
            planner.saveFood(Food("peas", "Peas"))
            planner.addMeal(Meal("tea", "Tea"))
        }
        waitFor("Tea")
        app.onAllNodesWithText("Set up my kitchen").assertCountEquals(0)
        app.onAllNodesWithText("Three steps to your first meal").assertCountEquals(0)
    }

    @Test
    fun `Foods and Meals say how to start while they're empty`() {
        tap("Skip for now")
        tap("Got it")
        tap("Meals")
        waitFor("Your meals will show up here")
        tap("Foods")
        waitFor("Start with one thing you cook often")
        tap("Meals")
        tap("Add a food")
        waitFor("Save food")
    }

    @Test
    fun `joining a shared kitchen opens the sign-in, and Back returns to the welcome`() {
        tap("Join a kitchen someone shares")
        waitFor("Publishable key")
        app.runOnUiThread { app.activity.onBackPressedDispatcher.onBackPressed() }
        waitFor("Set up my kitchen")
    }
}
