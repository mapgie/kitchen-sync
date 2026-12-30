package com.mapgie.kitchensync.decisions

import android.app.Application
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.mapgie.kitchensync.alarm.CookTimer
import com.mapgie.kitchensync.alarm.CookingTimers
import com.mapgie.kitchensync.alarm.PastTimer
import com.mapgie.kitchensync.alarm.TimerPhone
import com.mapgie.kitchensync.data.planner.FakeDao
import com.mapgie.kitchensync.data.planner.PlannerRepository
import com.mapgie.kitchensync.ui.screens.timers.TimersScreen
import com.mapgie.kitchensync.ui.theme.KitchenSyncTheme
import java.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Runs the real Timers screen, tall enough that nothing needs scrolling, which would wait for ever on a stopped clock. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w400dp-h1600dp")
class NameTimerTest {

    @get:Rule(order = 0) val decisions = ProtectsDecisions()

    @get:Rule(order = 1) val emptyActivity = EmptyActivity()
    @get:Rule(order = 2) val screen = createComposeRule()

    private val planner = PlannerRepository(FakeDao())
    private val phone = object : TimerPhone {
        override suspend fun id() = "mine"
        override val timers = MutableStateFlow(emptyList<CookTimer>())
        override suspend fun save(timers: List<CookTimer>) { this.timers.value = timers }
        override val past = MutableStateFlow(emptyList<PastTimer>())
        override suspend fun savePast(past: List<PastTimer>) { this.past.value = past }
        override fun wakeAt(at: Instant?) = Unit
        override fun ring(ringing: List<CookTimer>) = true
        override fun clear() = Unit
    }
    private val timers = CookingTimers(phone, planner, sync = {})

    /** The countdown never stops changing, so the screen is moved on by hand. */
    private fun waitFor(text: String) = settleUntil { screen.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    private fun settleUntil(ready: () -> Boolean) {
        repeat(50) { screen.mainClock.advanceTimeBy(100); if (ready()) return }
        error("The screen never got there")
    }
    private fun tap(description: String) {
        screen.onNodeWithContentDescription(description).performClick()
        screen.mainClock.advanceTimeBy(500)
    }
    private fun names() = phone.timers.value.map { it.title }

    @Test
    @Decision("Any timer can be named.")
    fun `a timer can be named as it's set, renamed while it runs, and started again under that name`() {
        screen.mainClock.autoAdvance = false
        screen.setContent {
            KitchenSyncTheme {
                Surface {
                    TimersScreen(phone.timers.collectAsState().value, phone.past.collectAsState().value, listOf(5, 10), { change -> runBlocking { timers.change() } })
                }
            }
        }
        screen.onNodeWithText("Name (optional)").performTextInput("Eggs")
        tap("Start a 10 minute timer")
        waitFor("Rename")
        assertEquals(listOf("Eggs"), names())

        tap("Rename Eggs")
        screen.onNode(hasSetTextAction() and hasText("Eggs")).performTextReplacement("Fusilli")
        screen.mainClock.advanceTimeBy(500)
        screen.onNodeWithText("Save").performClick()
        settleUntil { names() == listOf("Fusilli") }

        tap("Cancel Fusilli")
        waitFor("Start again")
        screen.mainClock.advanceTimeBy(500)
        assertTrue(names().isEmpty())
        tap("Start Fusilli again, 10 min")
        waitFor("Rename")
        assertEquals(listOf("Fusilli"), names())
    }
}
