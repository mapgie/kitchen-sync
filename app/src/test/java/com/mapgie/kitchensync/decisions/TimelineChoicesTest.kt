package com.mapgie.kitchensync.decisions

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.isOn
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import com.mapgie.kitchensync.KitchenSyncApplication
import com.mapgie.kitchensync.MainActivity
import com.mapgie.kitchensync.ui.theme.AppTheme
import com.mapgie.kitchensync.ui.theme.TimelineColour
import com.mapgie.kitchensync.ui.theme.chartColorsFor
import com.mapgie.kitchensync.ui.theme.colorSchemeFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Picks a look in Settings, in the app itself, and checks that the timeline drawn there changes. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w400dp-h1600dp")
class TimelineChoicesTest {

    @get:Rule(order = 0) val decisions = ProtectsDecisions()
    @get:Rule(order = 1) val app = createAndroidComposeRule<MainActivity>()

    private val colours = chartColorsFor(AppTheme.PEACH_LILAC, colorSchemeFor(AppTheme.PEACH_LILAC))

    @Before
    fun skipTheWelcome() = runBlocking {
        (app.activity.application as KitchenSyncApplication).preferencesStore.setWelcomed(true)
    }

    private fun tap(what: SemanticsMatcher) {
        app.waitUntil(10_000) { app.onAllNodes(what).fetchSemanticsNodes().isNotEmpty() }
        app.onNode(what).performClick()
        app.waitForIdle()
    }

    private fun openTimeline() = tap(hasText("Colours and patterns for each oven", substring = true) and hasClickAction())

    /** How many pixels are in [colour]. */
    private fun amountOf(colour: TimelineColour): Int {
        app.waitForIdle()
        val view = app.activity.window.decorView
        val picture = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        app.runOnUiThread { view.draw(Canvas(picture)) }
        val pixels = IntArray(view.width * view.height).also { picture.getPixels(it, 0, view.width, 0, 0, view.width, view.height) }
        return pixels.count { it == colours.shown(colour).toArgb() }
    }

    @Test
    @Decision("Users choose the Timeline's colours and patterns in Settings.")
    fun `a colour and a pattern picked in Settings are the ones drawn`() {
        tap(hasText("Settings") and hasClickAction())
        openTimeline()
        assertEquals("What starts with a pattern", listOf("Preheating", "Waiting", "Resting"), patterned())
        assertEquals(0, amountOf(TimelineColour.GOLD))
        assertTrue(amountOf(TimelineColour.PINK) > 0)

        tap(hasText("Hob") and hasClickAction())
        tap(hasContentDescription("Hob: Gold"))
        // Closes the row, so its dots don't count
        tap(hasText("Hob") and hasClickAction())
        app.waitUntil(10_000) { amountOf(TimelineColour.PINK) == 0 }
        val plain = amountOf(TimelineColour.GOLD)
        assertTrue(plain > 0)

        tap(hasContentDescription("Hob: dots"))
        app.waitUntil(10_000) { amountOf(TimelineColour.GOLD) < plain }
        assertTrue(amountOf(TimelineColour.GOLD) > 0)

        // A pattern picked for a bar that has none switches it on
        assertTrue("Microwave" !in patterned())
        tap(hasText("Microwave") and hasClickAction())
        tap(hasContentDescription("Microwave: Rings"))
        app.waitUntil(10_000) { "Microwave" in patterned() }
        app.onNode(hasContentDescription("Microwave: rings") and isToggleable()).assertIsOn()
        tap(hasContentDescription("Microwave: rings") and isToggleable())
        app.waitUntil(10_000) { "Microwave" !in patterned() }

        tap(hasContentDescription("Waiting: arrows"))
        app.waitUntil(10_000) { patterned() == listOf("Preheating", "Hob", "Resting") }
    }

    /** The bars whose pattern switch is on. */
    private fun patterned(): List<String> = app.onAllNodes(isToggleable() and isOn() and hasContentDescription(": ", substring = true))
        .fetchSemanticsNodes().map { it.config[SemanticsProperties.ContentDescription].first().substringBefore(":") }
}
