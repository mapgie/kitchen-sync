package com.mapgie.kitchensync.decisions

import android.app.Application
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.mapgie.kitchensync.alarm.CookTimer
import com.mapgie.kitchensync.alarm.CookingTimers
import com.mapgie.kitchensync.alarm.PastTimer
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
import com.mapgie.kitchensync.engine.planMeal
import com.mapgie.kitchensync.ui.planner.PlannerViewModel
import com.mapgie.kitchensync.ui.screens.cook.CookScreen
import com.mapgie.kitchensync.ui.theme.KitchenSyncTheme
import java.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Runs the real Cook screen. Potatoes go in the oven at 17:15, get turned at 17:35 and come out at 17:55. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w400dp-h800dp")
class SkipStepTest {

    @get:Rule(order = 0) val decisions = ProtectsDecisions()

    @get:Rule(order = 1) val emptyActivity = EmptyActivity()
    @get:Rule(order = 2) val screen = createComposeRule()

    private val planner = PlannerRepository(FakeDao())
    private val viewModel = PlannerViewModel(planner)
    private val dinner = Meal("m", "Dinner", serve = "18:00", items = listOf(MealItem("potatoes")))

    @Before
    fun planDinner() = runBlocking {
        planner.saveSettings(PlannerSettings(methods = listOf(CookMethod("oven", "Oven", MethodKind.OVEN))))
        planner.saveFood(Food("potatoes", "Potatoes", cook = listOf(CookStep("oven", 40.0, temp = "200")), special = listOf(SpecialStep("Turn", from = SpecialFrom.HALF))))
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

    private fun tap(description: String) {
        screen.waitUntil(5_000) {
            screen.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Potatoes: turn"))
            screen.onAllNodesWithContentDescription(description).fetchSemanticsNodes().isNotEmpty()
        }
        screen.onAllNodesWithContentDescription(description).onFirst().performClick()
    }

    @Test
    @Decision("A step that food can do without can be skipped. It says Skipped, and skipping can be undone.")
    fun `a turn can be skipped and brought back, but putting food in and taking it out can't be skipped`() {
        showCook()
        waitFor("Then at 17:15")
        tap("Skip Potatoes: turn")
        waitFor("Skipped")
        assertTrue(runBlocking { planner.data.first() }.meals.single().isSkipped("potatoes-s0"))
        tap("Undo skipping Potatoes: turn")
        screen.waitUntil(5_000) { screen.onAllNodesWithText("Skipped").fetchSemanticsNodes().isEmpty() }

        val data = runBlocking { planner.data.first() }
        val plan = planMeal(data.meals.single(), data.foods.associateBy { it.id }, data.settings)
        assertEquals(listOf("Potatoes: turn"), plan.jobs.filter { it.canSkip }.map { it.title })
    }
}
