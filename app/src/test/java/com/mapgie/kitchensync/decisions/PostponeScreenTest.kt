package com.mapgie.kitchensync.decisions

import android.app.Application
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.mapgie.kitchensync.data.model.CookMethod
import com.mapgie.kitchensync.data.model.CookStep
import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.MealItem
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.data.planner.FakeDao
import com.mapgie.kitchensync.data.planner.PlannerRepository
import com.mapgie.kitchensync.ui.planner.PlannerViewModel
import com.mapgie.kitchensync.ui.screens.cook.CookScreen
import com.mapgie.kitchensync.ui.screens.cook.PostponeScreen
import com.mapgie.kitchensync.ui.theme.KitchenSyncTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/** Runs the real Cook and Postpone screens. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w400dp-h2400dp")
class PostponeScreenTest {
    @get:Rule(order = 0) val decisions = ProtectsDecisions()
    @get:Rule(order = 1) val emptyActivity = EmptyActivity()
    @get:Rule(order = 2) val screen = createComposeRule()

    private val planner = PlannerRepository(FakeDao())
    private val viewModel = PlannerViewModel(planner)

    private fun cook(postpone: Boolean) {
        val dough = listOf(CookStep("hand", 20.0, "Mix", stay = true), CookStep("hand", 30.0, "Shape", stay = true))
        runBlocking {
            planner.saveSettings(PlannerSettings(methods = listOf(CookMethod("hand", "By hand"))))
            planner.saveFood(Food("buns", "Buns", cook = dough))
            planner.addMeal(Meal("m", "Buns", "${LocalDate.now()}", "18:00", items = listOf(MealItem("buns")), postpone = postpone, ticks = mapOf("buns-c0" to true), log = mapOf("buns-c0" to 1000)))
        }
        var postponing by mutableStateOf(false)
        screen.setContent {
            KitchenSyncTheme {
                Surface {
                    viewModel.data.collectAsState().value?.let { data ->
                        if (postponing) {
                            PostponeScreen(data, data.meals.first(), emptyList(), { day, serve -> viewModel.postpone(data.meals.single(), day, serve) }, { postponing = false })
                        } else {
                            CookScreen(data, viewModel, emptyList(), {}, {}, {}, {}, onPostpone = { postponing = true })
                        }
                    }
                }
            }
        }
        screen.waitUntil(5_000) { screen.onAllNodesWithText("Add a step").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    @Decision("Cook only has a Postpone button for meals with that turned on.")
    fun `there's no Postpone button unless the meal has it turned on`() {
        cook(postpone = false)
        screen.onAllNodesWithText("Postpone").fetchSemanticsNodes().let { assertEquals(0, it.size) }
    }

    @Test
    fun `postponing shows the new times first, then opens Cook on what's left, with a way back to what's done`() {
        cook(postpone = true)
        screen.onNodeWithText("Postpone").performClick()
        screen.onNodeWithText("Shape the buns").assertIsDisplayed()
        screen.onNodeWithText("1 step stays on today").assertIsDisplayed()
        screen.onNodeWithText("Move to tomorrow").performClick()
        screen.waitUntil(5_000) { screen.onAllNodesWithText("The rest of today’s meal.").fetchSemanticsNodes().isNotEmpty() }
        assertEquals(0, screen.onAllNodesWithText("Mix the buns").fetchSemanticsNodes().size)
        screen.onNodeWithText("See what’s done").performClick()
        screen.onNodeWithText("Mix the buns").assertIsDisplayed()
        listOf("Shape the buns", "Serve up", "Postpone", "Start again").forEach { assertEquals(it, 0, screen.onAllNodesWithText(it).fetchSemanticsNodes().size) }
    }
}
