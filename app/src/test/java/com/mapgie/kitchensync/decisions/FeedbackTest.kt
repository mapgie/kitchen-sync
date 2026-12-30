package com.mapgie.kitchensync.decisions

import android.content.Intent
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.mapgie.kitchensync.KitchenSyncApplication
import com.mapgie.kitchensync.MainActivity
import com.mapgie.kitchensync.ui.screens.settings.DISCORD_URL
import com.mapgie.kitchensync.ui.screens.settings.SUPPORT_URL
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Opens the app itself, and follows the links in Settings. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w400dp-h800dp")
class FeedbackTest {

    @get:Rule val app = createAndroidComposeRule<MainActivity>()

    @Before
    fun skipTheWelcome() = runBlocking {
        (app.activity.application as KitchenSyncApplication).preferencesStore.setWelcomed(true)
    }

    private fun linkFrom(text: String): String? {
        val tab = hasText("Settings") and hasClickAction()
        app.waitUntil(10_000) { app.onAllNodes(tab).fetchSemanticsNodes().isNotEmpty() }
        app.onNode(tab).performClick()
        app.onNode(hasText(text) and hasClickAction()).performScrollTo().performClick()
        app.waitForIdle()
        val opened = shadowOf(app.activity).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, opened?.action)
        return opened?.dataString
    }

    @Test
    fun `reporting a bug or suggesting a feature opens Discord`() {
        assertEquals(DISCORD_URL, linkFrom("Report a bug or suggest a feature"))
    }

    @Test
    fun `Support opens the page for supporting the app`() {
        assertEquals(SUPPORT_URL, linkFrom("Support"))
    }
}
