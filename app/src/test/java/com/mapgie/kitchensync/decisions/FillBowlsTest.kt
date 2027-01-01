package com.mapgie.kitchensync.decisions

import android.app.Application
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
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
import com.mapgie.kitchensync.data.model.PrepStep
import com.mapgie.kitchensync.data.planner.FakeDao
import com.mapgie.kitchensync.data.planner.PlannerRepository
import com.mapgie.kitchensync.ui.planner.PlannerViewModel
import com.mapgie.kitchensync.ui.planner.tidied
import com.mapgie.kitchensync.ui.screens.cook.CookScreen
import com.mapgie.kitchensync.ui.screens.foods.FoodEditScreen
import com.mapgie.kitchensync.ui.theme.KitchenSyncTheme
import java.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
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
import org.robolectric.annotation.Config

/** Runs the real Cook screen and food form, with two bowls of batter to fill. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w400dp-h800dp")
class FillBowlsTest {

    @get:Rule(order = 0) val decisions = ProtectsDecisions()

    @get:Rule(order = 1) val emptyActivity = EmptyActivity()
    @get:Rule(order = 2) val screen = createComposeRule()

    private val planner = PlannerRepository(FakeDao())
    private val viewModel = PlannerViewModel(planner)
    private val dry = PrepStep("", 2.0, bowl = listOf("200g flour", "Pinch of salt"), usedIn = 0)
    private val wet = PrepStep("", 2.0, bowl = listOf("300ml milk", "2 eggs"), usedIn = 0)
    private val pancakes = tidied(Food("pancakes", "Pancakes", prep = listOf(dry, wet), cook = listOf(CookStep("hob", 20.0))))

    @Before
    fun planDinner() = runBlocking {
        planner.saveSettings(PlannerSettings(methods = listOf(CookMethod("hob", "Hob", MethodKind.HOB))))
        planner.saveFood(pancakes)
        planner.addMeal(Meal("m", "Pancakes", serve = "18:00", items = listOf(MealItem("pancakes"))))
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

    private fun scrollTo(text: String) {
        screen.waitUntil(5_000) { screen.onAllNodes(hasScrollToNodeAction()).fetchSemanticsNodes().isNotEmpty() }
        screen.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text))
    }

    private fun ticked() = runBlocking { planner.data.first() }.meals.single().ticks.filterValues { it }.keys

    private fun tick(item: String) {
        scrollTo(item)
        val before = ticked()
        // The list may only have brought the top of the card into view
        screen.onAllNodesWithText(item).onFirst().performSemanticsAction(SemanticsActions.OnClick)
        screen.waitUntil(5_000) { screen.waitForIdle(); ticked() != before }
    }

    @Test
    @Decision("Cook says how many bowls to fill, and each thing that goes in a bowl has its own tick.")
    fun `a bowl is done once everything is in it, and empties when its step is unticked`() {
        showCook()
        scrollTo("Fill 2 bowls first")
        screen.onAllNodesWithText("Prep to do first").fetchSemanticsNodes().let { assertTrue(it.isEmpty()) }
        tick("200g flour")
        assertFalse("pancakes-p0" in ticked())
        tick("Pinch of salt")
        assertTrue("pancakes-p0" in ticked())
        runBlocking { planner.tick("m", listOf("pancakes-p0"), false) }
        assertEquals(emptySet<String>(), ticked())
    }

    @Test
    @Decision("The step that uses a bowl shows the amounts that are in it.")
    fun `the amounts are on the step that uses the bowls`() {
        showCook()
        scrollTo("200g flour, pinch of salt")
        scrollTo("300ml milk, 2 eggs")
    }

    @Test
    fun `a bowl is added on the food form`() {
        viewModel.editFood(pancakes)
        screen.setContent {
            KitchenSyncTheme { Surface { viewModel.data.collectAsState().value?.let { FoodEditScreen(it, viewModel, onClose = {}) } } }
        }
        waitFor("Add a bowl")
        screen.onNodeWithText("Add a bowl").performScrollTo().performClick()
        screen.onNodeWithText("What goes in, one on each line").performScrollTo().performTextInput("50g butter\n1 lemon")
        screen.onNodeWithText("No particular step").performScrollTo().performClick()
        screen.onAllNodesWithText("Step 1: Hob").onLast().performClick()
        screen.waitForIdle()
        assertEquals(PrepStep("Put 50g butter and 1 lemon in a bowl", 2.0, bowl = listOf("50g butter", "1 lemon"), usedIn = 0), tidied(viewModel.foodDraft!!).prep.last())
    }
}
