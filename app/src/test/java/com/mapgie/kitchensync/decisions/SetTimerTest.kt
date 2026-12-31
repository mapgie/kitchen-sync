package com.mapgie.kitchensync.decisions

import android.app.Application
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.mapgie.kitchensync.alarm.CookTimer
import com.mapgie.kitchensync.alarm.CookingTimers
import com.mapgie.kitchensync.alarm.PastTimer
import com.mapgie.kitchensync.alarm.TimerOffer
import com.mapgie.kitchensync.alarm.TimerPhone
import com.mapgie.kitchensync.data.model.CookMethod
import com.mapgie.kitchensync.data.model.CookStep
import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.MealItem
import com.mapgie.kitchensync.data.model.MethodKind
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.data.model.SpecialFrom
import com.mapgie.kitchensync.data.model.SpecialStep
import com.mapgie.kitchensync.data.planner.FakeDao
import com.mapgie.kitchensync.data.planner.PlannerRepository
import com.mapgie.kitchensync.ui.planner.PlannerViewModel
import com.mapgie.kitchensync.ui.screens.cook.CookScreen
import com.mapgie.kitchensync.ui.screens.cook.StepTimer
import com.mapgie.kitchensync.ui.theme.KitchenSyncTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

/** Runs the real screens. Potatoes go in the oven at 17:15, for serving at 18:00 tomorrow, so the time of day the test runs can't matter. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w400dp-h800dp")
class SetTimerTest {

    @get:Rule(order = 0) val decisions = ProtectsDecisions()

    @get:Rule(order = 1) val emptyActivity = EmptyActivity()
    @get:Rule(order = 2) val screen = createComposeRule()

    private val planner = PlannerRepository(FakeDao())
    private val viewModel = PlannerViewModel(planner)
    private val dinner = Meal("m", "Dinner", serve = "18:00", items = listOf(MealItem("potatoes")), date = "${LocalDate.now().plusDays(1)}")

    @Before
    fun planDinner() = runBlocking {
        planner.saveSettings(PlannerSettings(methods = listOf(CookMethod("oven", "Oven", MethodKind.OVEN))))
        planner.saveFood(Food("potatoes", "Potatoes", cook = listOf(CookStep("oven", 40.0, temp = "200"))))
        planner.addMeal(dinner)
    }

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

    private fun showCook() = screen.setContent {
        KitchenSyncTheme {
            Surface {
                viewModel.data.collectAsState().value?.let {
                    CookScreen(it, viewModel, phone.timers.collectAsState().value, { change -> runBlocking { timers.change() } }, onEditMeal = {}, onNewFood = {}, onKitchen = {})
                }
            }
        }
    }

    private fun waitFor(text: String) = screen.waitUntil(5_000) { screen.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    @Test
    @Decision("Set timer appears once a step is ticked off, and a timer is only set by tapping it.")
    fun `ticking a step offers a timer, and tapping it sets one`() {
        showCook()
        waitFor("Then at 17:15")
        screen.onAllNodesWithText("Set timer").assertCountEquals(0)

        runBlocking { planner.tick(dinner.id, listOf("potatoes-c0"), true) }
        waitFor("Set timer")
        assertTrue(phone.timers.value.isEmpty())

        screen.onAllNodesWithText("Set timer").onFirst().performClick()
        waitFor("Timer: 40 min left")
        assertEquals("Potatoes out", phone.timers.value.single().title)
    }

    @Test
    fun `turning food whose whole cooking is being timed asks for no other timer`() {
        runBlocking {
            planner.saveFood(
                Food(
                    "potatoes", "Potatoes", cook = listOf(CookStep("oven", 40.0, temp = "200")),
                    special = listOf(SpecialStep("Turn", from = SpecialFrom.HALF)),
                ),
            )
            planner.tick(dinner.id, listOf("potatoes-c0"), true)
        }
        showCook()
        // In the card at the top: one for the turn, then one for the whole time
        waitFor("Timer for: Potatoes out")
        screen.onAllNodesWithText("Set timer")[1].performClick()
        waitFor("Timer: 40 min left")

        runBlocking { planner.tick(dinner.id, listOf("potatoes-s0"), true) }
        screen.waitUntil(5_000) { screen.onAllNodesWithText("Timer for: Potatoes: turn").fetchSemanticsNodes().isEmpty() }
        screen.onAllNodesWithText("Set timer").assertCountEquals(0)
        assertEquals("Potatoes out", phone.timers.value.single().title)
    }

    /** Potatoes went in [minutesAgo], for 40 minutes. */
    private fun showOffer(minutesAgo: Long) {
        val now = Instant.now()
        val offer = TimerOffer("m", "Dinner", listOf("in"), 45, "Potatoes out", "", 40, now.plus(Duration.ofMinutes(40 - minutesAgo)), listOf("out"), listOf("out"))
        screen.setContent { KitchenSyncTheme { StepTimer(offer, emptyList(), now, { null }, onSet = { set += it }, onCancel = {}) } }
        screen.onNodeWithText("Set timer").performClick()
    }
    private val set = mutableListOf<CookTimer>()

    @Test
    @Decision("Set timer takes one tap when there's only one length to choose.")
    fun `straight after a step, Set timer starts the timer`() {
        showOffer(minutesAgo = 0)
        assertEquals("Potatoes out", set.single().title)
        screen.onAllNodesWithText("40 minute alarm").assertCountEquals(0)
    }

    @Test
    fun `some minutes after a step, Set timer asks for the whole time or what's left`() {
        showOffer(minutesAgo = 5)
        assertTrue(set.isEmpty())
        screen.onNodeWithText("40 minute alarm").assertExists()
        screen.onNodeWithText("Time remaining: 35 min").performClick()
        assertEquals("Potatoes out", set.single().title)
    }
}
