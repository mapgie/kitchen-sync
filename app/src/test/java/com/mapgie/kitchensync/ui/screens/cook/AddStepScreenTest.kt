package com.mapgie.kitchensync.ui.screens.cook

import android.app.Application
import androidx.compose.material3.Surface
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.mapgie.kitchensync.data.model.Appliance
import com.mapgie.kitchensync.data.model.ApplianceJob
import com.mapgie.kitchensync.data.model.CookMethod
import com.mapgie.kitchensync.data.model.CookStep
import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.Kitchen
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.MealItem
import com.mapgie.kitchensync.data.model.MethodKind
import com.mapgie.kitchensync.data.model.OneOff
import com.mapgie.kitchensync.data.model.PlannerData
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.decisions.EmptyActivity
import com.mapgie.kitchensync.ui.theme.KitchenSyncTheme
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** It's 17:00 and dinner is at 18:00. Potatoes are in oven 1 at 200°C, and oven 2 is off. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w400dp-h1400dp")
class AddStepScreenTest {
    @get:Rule(order = 0) val emptyActivity = EmptyActivity()
    @get:Rule(order = 1) val screen = createComposeRule()

    private val dinner = Meal("m", "Dinner", "2026-03-03", "18:00", items = listOf(MealItem("potatoes")))
    private var saved: OneOff? = null

    private fun show(meal: Meal = dinner, changing: OneOff? = null) = screen.setContent {
        val data = PlannerData(
            PlannerSettings(methods = listOf(CookMethod("oven", "Oven", MethodKind.OVEN)), kitchen = Kitchen(listOf(Appliance("Oven 1"), Appliance("Oven 2")))),
            listOf(Food("potatoes", "Potatoes", cook = listOf(CookStep("oven", 60.0, temp = "200")))), listOf(meal),
        )
        KitchenSyncTheme { Surface { AddStepScreen(data, meal, changing, { saved = it }, {}, {}, LocalDateTime.of(2026, 3, 3, 17, 0)) } }
    }

    private fun tap(text: String) { screen.onNodeWithText(text).performClick(); screen.waitForIdle() }

    @Test
    fun `a name and a hot oven are enough, and it takes that oven's temperature`() {
        show()
        tap("Add to this meal")
        screen.onNodeWithText("Give it a name first.").assertIsDisplayed()
        screen.onNodeWithText("What is it?").performTextInput("Fillet")
        tap("Add to this meal")
        screen.onNodeWithText("Choose where it goes.").assertIsDisplayed()
        tap("Oven 1")
        screen.onNodeWithText("In at 17:35, out at 17:55", substring = true).assertExists()
        tap("Add to this meal")
        assertEquals(OneOff("", "Fillet", 20, ApplianceJob.BAKE, 0, 200.0), saved)
    }

    @Test
    fun `starting now in a cold oven waits for it to heat, and asks how hot`() {
        show()
        screen.onNodeWithText("What is it?").performTextInput("Fillet")
        tap("Start now")
        tap("Oven 2")
        screen.onNodeWithText("Preheat at 17:00", substring = true).assertExists()
        tap("Add to this meal")
        screen.onNodeWithText("Add a temperature for oven 2.").assertIsDisplayed()
        screen.onNodeWithText("Temperature, °C").performTextInput("180")
        tap("Add to this meal")
        assertEquals(OneOff("", "Fillet", 20, ApplianceJob.BAKE, 1, 180.0, start = 17 * 60 + 20), saved)
    }

    @Test
    fun `once it's in, only its name and how long can change`() {
        val step = OneOff("f", "Fillet", 20, ApplianceJob.BAKE, 0, 200.0)
        show(dinner.copy(oneOffs = listOf(step), ticks = mapOf("oneoff-f-in" to true)), step)
        screen.onNodeWithText("When?").assertDoesNotExist()
        tap("30 min")
        tap("Save")
        assertEquals(step.copy(minutes = 30), saved)
    }

    @Test
    fun `it says when it's too late to be ready to serve`() {
        show()
        tap("45 min")
        tap("Oven 2")
        screen.onNodeWithText("It’s too late for that. Start now instead.", substring = true).assertExists()
    }
}
