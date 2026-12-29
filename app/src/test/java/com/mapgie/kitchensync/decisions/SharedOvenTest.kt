package com.mapgie.kitchensync.decisions

import android.app.Application
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.mapgie.kitchensync.data.model.AltTemp
import com.mapgie.kitchensync.data.model.Appliance
import com.mapgie.kitchensync.data.model.Category
import com.mapgie.kitchensync.data.model.CookMethod
import com.mapgie.kitchensync.data.model.CookStep
import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.Kitchen
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.MealItem
import com.mapgie.kitchensync.data.model.MethodKind
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.data.planner.FakeDao
import com.mapgie.kitchensync.data.planner.PlannerRepository
import com.mapgie.kitchensync.engine.MealPlan
import com.mapgie.kitchensync.engine.planMeal
import com.mapgie.kitchensync.ui.planner.PlannerViewModel
import com.mapgie.kitchensync.ui.screens.cook.CookScreen
import com.mapgie.kitchensync.ui.theme.KitchenSyncTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Foods that have to share the only oven, but want different temperatures. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w400dp-h1600dp")
class SharedOvenTest {

    @get:Rule(order = 0) val decisions = ProtectsDecisions()
    @get:Rule(order = 1) val emptyActivity = EmptyActivity()
    @get:Rule(order = 2) val screen = createComposeRule()

    private val potatoes = baked("potatoes", 50.0, "200")
    private val parsnips = baked("parsnips", 30.0, "180")
    private val sausages = baked("sausages", 25.0, "180").copy(tags = listOf("sausage"))
    private val meringue = baked("meringue", 60.0, "120")
    private val foods = listOf(potatoes, parsnips, sausages, meringue)
    private val settings = PlannerSettings(
        categories = listOf(Category("meat", "Meat", raw = true)),
        methods = listOf(CookMethod("oven", "Oven", MethodKind.OVEN)),
        kitchen = Kitchen(listOf(Appliance("Oven"))),
    )

    private val planner = PlannerRepository(FakeDao())
    private val viewModel = PlannerViewModel(planner)

    private fun baked(id: String, minutes: Double, temp: String) =
        Food(id, id.replaceFirstChar { it.uppercase() }, cook = listOf(CookStep("oven", minutes, temp = temp)))

    private fun plan(vararg foods: Food, settings: PlannerSettings = this.settings, change: (Meal) -> Meal = { it }) =
        planMeal(change(Meal("m", "Dinner", serve = "18:00", items = foods.map { MealItem(it.id) })), foods.associateBy { it.id }, settings)

    private fun MealPlan.minutes(food: Food) = bars.first { it.food == food.id }.let { it.from - it.to }
    private fun MealPlan.shared() = checkNotNull(ovens.single().shared)

    @Before
    fun planDinner() = runBlocking {
        planner.saveSettings(settings)
        foods.forEach { planner.saveFood(it) }
        planner.addMeal(Meal("m", "Dinner", serve = "18:00", items = listOf(MealItem("parsnips"), MealItem("potatoes"))))
    }

    private fun saved() = runBlocking { planner.data.first() }.let { d -> planMeal(d.meals.single(), d.foods.associateBy { it.id }, d.settings) }
    private fun tick(key: String, done: Boolean = true) = runBlocking { planner.tick("m", listOf(key), done) }

    @Test
    @Decision("When foods in an oven want different temperatures, the plan suggests the hottest and asks before you start.")
    fun `the hottest temperature is suggested whichever food is listed first, and it isn't settled until someone says so`() {
        listOf(plan(parsnips, potatoes), plan(potatoes, parsnips), plan(parsnips, sausages, potatoes)).forEach {
            assertEquals(200.0, it.ovens.single().temp)
            assertEquals(listOf(200.0, 180.0), it.shared().options.map { option -> option.temp })
            assertEquals(false, it.shared().confirmed)
        }
    }

    @Test
    @Decision("When foods in an oven want different temperatures, the plan suggests the hottest and asks before you start.")
    fun `Cook asks how hot a shared oven should be, and keeps the answer`() {
        screen.setContent {
            KitchenSyncTheme {
                Surface {
                    viewModel.data.collectAsState().value?.let {
                        CookScreen(it, viewModel, emptyList(), {}, onEditMeal = {}, onNewFood = {}, onKitchen = {})
                    }
                }
            }
        }
        fun waitFor(text: String) = screen.waitUntil(5_000) { screen.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        waitFor("Use 200°C fan")
        screen.onNode(hasText("180°C fan")).performClick()
        waitFor("Use 180°C fan")
        assertEquals("Picking one isn't choosing it", false, saved().shared().confirmed)
        screen.onNodeWithText("Use 180°C fan").performClick()
        waitFor("The oven is shared, at 180°C fan")
        assertEquals(180.0, saved().ovens.single().temp)
        assertEquals(true, saved().shared().confirmed)
    }

    @Test
    fun `nothing is asked when one temperature is known to work for everything in the oven`() {
        assertNull(plan(parsnips, sausages).ovens.single().shared)
        val easy = potatoes.copy(cook = listOf(CookStep("oven", 50.0, temp = "200", also = listOf(AltTemp(180.0, 65.0)))))
        val plan = plan(parsnips, easy)
        assertNull(plan.ovens.single().shared)
        assertEquals(180.0, plan.ovens.single().temp)
        assertEquals(65, plan.minutes(easy))
    }

    @Test
    fun `food gets less time in a hotter oven and more in a cooler one`() {
        val hot = plan(parsnips, potatoes)
        assertEquals(50, hot.minutes(potatoes))
        assertEquals(26, hot.minutes(parsnips))
        assertEquals(listOf("Parsnips: about 26 minutes instead of 30. Check early."), hot.shared().using.changes)

        val cool = plan(parsnips, potatoes) { it.copy(ovenTemps = mapOf("parsnips|potatoes" to 180.0)) }
        assertEquals(180.0, cool.ovens.single().temp)
        assertEquals(30, cool.minutes(parsnips))
        assertEquals(58, cool.minutes(potatoes))
    }

    @Test
    fun `a time saved for the oven's temperature is used instead of an estimate`() {
        val known = parsnips.copy(cook = listOf(CookStep("oven", 30.0, temp = "180", also = listOf(AltTemp(200.0, 22.0)))))
        val plan = plan(known, potatoes, sausages)
        assertEquals(200.0, plan.ovens.single().temp)
        assertEquals(22, plan.minutes(known))
    }

    @Test
    fun `meat, and food that rests, never gets less time on an estimate`() {
        assertEquals(25, plan(sausages, potatoes).minutes(sausages))
        assertEquals(30, plan(parsnips.copy(category = "meat"), potatoes).minutes(parsnips))
    }

    @Test
    fun `no new time is made up when the temperatures are more than 20 degrees apart`() {
        val plan = plan(meringue, potatoes)
        assertEquals(60, plan.minutes(meringue))
        assertTrue(plan.shared().using.changes.single().contains("too different"))
    }

    @Test
    fun `the temperatures to choose from are for the oven they're in`() {
        val still = settings.copy(kitchen = Kitchen(listOf(Appliance("Oven", fan = false))))
        val plan = plan(parsnips, potatoes, settings = still)
        assertEquals(listOf("220°C", "200°C"), plan.shared().options.map { it.text })
        assertEquals(26, plan.minutes(parsnips))
    }

    @Test
    @Decision("Ticking a step sets it in stone. It never moves, whatever is logged or changed later.")
    fun `an oven that's been heated keeps its temperature, even when hotter food joins it`() {
        tick("heat0")
        assertEquals(true, saved().shared().started)
        runBlocking {
            planner.saveFood(baked("tart", 20.0, "220"))
            val meal = planner.data.first().meals.single()
            planner.updateMealPlan(meal.copy(items = meal.items + MealItem("tart")))
        }
        assertEquals(200.0, saved().ovens.single().temp)
        assertEquals(true, saved().shared().started)
    }

    @Test
    fun `an oven that's hot for one food stays that way when another joins it`() {
        runBlocking { planner.updateMealPlan(planner.data.first().meals.single().copy(items = listOf(MealItem("parsnips")))) }
        tick("parsnips-c0")
        runBlocking { planner.updateMealPlan(planner.data.first().meals.single().copy(items = listOf(MealItem("parsnips"), MealItem("potatoes")))) }
        assertEquals(180.0, saved().ovens.single().temp)
    }

    @Test
    fun `unticking the preheat lets the temperature be chosen again`() {
        tick("heat0")
        tick("heat0", done = false)
        assertEquals(false, saved().shared().started)
    }

    @Test
    fun `a different mix of foods, or cooking the meal again, is asked about afresh`() {
        val chosen = mapOf("parsnips|potatoes" to 180.0)
        assertEquals(false, plan(parsnips, potatoes, sausages) { it.copy(ovenTemps = chosen) }.shared().confirmed)
        assertEquals(false, plan(parsnips, potatoes) { it.copy(ovenTemps = chosen).uncooked() }.shared().confirmed)
        assertNotNull(plan(parsnips, potatoes) { it.copy(ovenTemps = chosen) }.shared().takeIf { it.confirmed })
    }
}
