package com.mapgie.kitchensync.decisions

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTouchWidthIsEqualTo
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.mapgie.kitchensync.alarm.DingSound
import com.mapgie.kitchensync.alarm.bellKeys
import com.mapgie.kitchensync.data.model.ApplianceJob
import com.mapgie.kitchensync.data.model.CookMethod
import com.mapgie.kitchensync.data.model.CookStep
import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.MealItem
import com.mapgie.kitchensync.data.model.MethodKind
import com.mapgie.kitchensync.data.model.OneOff
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.data.preferences.AppPreferences
import com.mapgie.kitchensync.engine.planMeal
import com.mapgie.kitchensync.ui.screens.cook.StepBell
import com.mapgie.kitchensync.ui.screens.settings.DingSection
import com.mapgie.kitchensync.ui.screens.settings.DingSoundSection
import com.mapgie.kitchensync.ui.theme.KitchenSyncTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Potatoes roast for 40 minutes and carrots for 20, with peas on the hob, for 18:00. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w400dp-h800dp")
class StepBellTest {

    @get:Rule(order = 0) val decisions = ProtectsDecisions()
    @get:Rule(order = 1) val emptyActivity = EmptyActivity()
    @get:Rule(order = 2) val screen = createComposeRule()

    private val today = LocalDate.of(2026, 6, 10)
    private val zone = ZoneId.systemDefault()
    private fun at(time: String): Instant = today.atTime(LocalTime.parse(time)).atZone(zone).toInstant()

    private val settings = PlannerSettings(methods = listOf(CookMethod("oven", "Oven", MethodKind.OVEN), CookMethod("hob", "Hob", MethodKind.HOB)))
    private val foods = listOf(
        Food("potatoes", "Potatoes", cook = listOf(CookStep("oven", 40.0, temp = "200"))),
        Food("carrots", "Carrots", cook = listOf(CookStep("oven", 20.0, temp = "200"))),
        Food("peas", "Peas", cook = listOf(CookStep("hob", 10.0))),
    ).associateBy { it.id }
    private val dinner = Meal("m", "Dinner", date = "$today", serve = "18:00", items = foods.keys.map { MealItem(it) })

    private fun bells(meal: Meal, time: String): Set<String> {
        val plan = planMeal(meal, foods, settings)
        return plan.jobs.flatMapTo(mutableSetOf()) { bellKeys(plan, meal, it, at(time), today, zone) }
    }

    @Test
    @Decision("Only steps with no step before them get a bell, because the others can have a timer.")
    fun `heating the oven and each food's first step have bells, and what follows them doesn't`() {
        // Heating the oven offers a timer for the potatoes, which go in as it gets hot
        assertEquals(setOf("heat0", "carrots-c0", "peas-c0"), bells(dinner, "12:00"))
    }

    @Test
    fun `an added step has a bell, unless its oven has to be heated for it first`() {
        val fillet = OneOff("f", "Fillet", 10, ApplianceJob.BAKE, 0, 200.0)
        assertTrue("oneoff-f-in" in bells(dinner.copy(oneOffs = listOf(fillet)), "12:00"))
        // Nothing else is in the oven, so heating it is the first step, and offers a timer for the fillet
        val peas = dinner.copy(items = listOf(MealItem("peas")), oneOffs = listOf(fillet))
        assertEquals(setOf("peas-c0", "oneoff-f-heat"), bells(peas, "12:00"))
    }

    @Test
    fun `a bell goes once its step is done, skipped or due`() {
        assertEquals(setOf("carrots-c0", "peas-c0"), bells(dinner.copy(ticks = mapOf("heat0" to true)), "12:00"))
        assertEquals(emptySet<String>(), bells(dinner, "18:00"))
    }

    @Test
    fun `a bell says whether it's on without needing colour, and is big enough to tap`() {
        var on by mutableStateOf(false)
        screen.setContent { KitchenSyncTheme { Surface { StepBell("Carrots into the oven", on) { on = it } } } }
        screen.onNodeWithContentDescription("Ding before Carrots into the oven")
            .assertTouchWidthIsEqualTo(48.dp).assertTouchHeightIsEqualTo(48.dp)
            .assertIsOff().performClick().assertIsOn()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "On"))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
    }

    @Test
    @Decision("How long before a step it dings is chosen in Settings.")
    fun `Settings offers several times, and one is chosen`() {
        var seconds by mutableStateOf(5)
        screen.setContent { KitchenSyncTheme { Surface { Column { DingSection(seconds) { seconds = it } } } } }
        screen.onNodeWithText("5 seconds").assertIsSelected()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
        screen.onNodeWithText("1 minute").performClick().assertIsSelected()
        screen.onNodeWithText("5 seconds").assertIsNotSelected()
        assertEquals(60, seconds)
    }

    @Test
    @Decision("The ding is chosen from a library of sounds in Settings, and starts as the ding-ding the owner picked.")
    fun `Settings offers every ding, and tapping one chooses and plays it, even the one already chosen`() {
        assertEquals(DingSound.DING_DING, AppPreferences().dingSound)
        var chosen by mutableStateOf(DingSound.USUAL)
        val played = mutableListOf<DingSound>()
        screen.setContent { KitchenSyncTheme { Surface { Column { DingSoundSection(chosen) { chosen = it; played += it } } } } }
        screen.onNodeWithText("Ding-ding").assertIsSelected()
        DingSound.entries.forEach { screen.onNodeWithText(it.title).performClick().assertIsSelected() }
        screen.onNodeWithText("Bike bell").performClick()
        screen.onNodeWithText("Ding-ding").assertIsNotSelected()
        assertEquals(DingSound.entries + DingSound.BIKE_BELL, played)
    }
}
