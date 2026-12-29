package com.mapgie.kitchensync.ui.screens.settings

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import com.mapgie.kitchensync.data.model.Appliance
import com.mapgie.kitchensync.data.model.ApplianceJob
import com.mapgie.kitchensync.data.model.Kitchen
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.decisions.EmptyActivity
import com.mapgie.kitchensync.ui.theme.KitchenSyncTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xhdpi")
class KitchenSubScreenTest {
    @get:Rule(order = 0) val emptyActivity = EmptyActivity()
    @get:Rule(order = 1) val screen = createAndroidComposeRule<ComponentActivity>()

    private var saved: PlannerSettings? = null
    private var was = emptyList<Int?>()

    private fun open(vararg appliances: Appliance) = screen.setContent {
        KitchenSyncTheme { KitchenSubScreen(PlannerSettings(kitchen = Kitchen(appliances.toList())), { new, places -> saved = new; was = places }, {}) }
    }

    private fun tap(text: String) = screen.onNode(hasText(text) and hasClickAction()).performScrollTo().performClick()

    @Test
    fun `a combination oven can be added and set up`() {
        open(Appliance("Oven"), Appliance("Hob", setOf(ApplianceJob.HOB)))
        tap("Add an appliance")
        screen.onNodeWithText("Combination oven").performClick()
        screen.onNodeWithContentDescription("Trays").performScrollTo().performTextReplacement("1")
        tap("Use last")
        tap("Fan oven")
        screen.onNodeWithText("Save kitchen").performClick()

        val box = Appliance("Combination oven", ApplianceJob.entries.toSet() - ApplianceJob.HOB, trays = 1, fan = false, last = true)
        assertEquals(listOf(Appliance("Oven"), box, Appliance("Hob", setOf(ApplianceJob.HOB))), checkNotNull(saved).kitchen.appliances)
        assertEquals(listOf(0, null, 1), was)
    }

    @Test
    fun `an appliance can be taken away, and an only oven can't be used last`() {
        open(Appliance("Oven"), Appliance("Microwave", setOf(ApplianceJob.MICROWAVE)))
        tap("Oven")
        screen.onAllNodesWithText("Use last").assertCountEquals(0)
        screen.onNodeWithText("Bakes. 2 trays, fan.").performClick()
        tap("Microwave")
        tap("Remove")
        screen.onNodeWithText("Save kitchen").performClick()
        assertEquals(listOf("Oven"), checkNotNull(saved).kitchen.appliances.map { it.name })
        assertEquals(listOf<Int?>(0), was)
    }
}
