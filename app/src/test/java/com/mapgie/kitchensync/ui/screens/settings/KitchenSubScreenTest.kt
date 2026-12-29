package com.mapgie.kitchensync.ui.screens.settings

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.mapgie.kitchensync.data.model.Kitchen
import com.mapgie.kitchensync.data.model.Oven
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

    private fun open(vararg ovens: Oven) = screen.setContent {
        KitchenSyncTheme { KitchenSubScreen(PlannerSettings(kitchen = Kitchen(ovens = ovens.toList())), { saved = it }, {}) }
    }

    @Test
    fun `a combination oven can be set up`() {
        open(Oven("Main oven"), Oven("Combination oven", trays = 1))
        screen.onAllNodesWithText("Use this oven last").onLast().performScrollTo().performClick()
        listOf("Grill", "Microwave").forEach { what ->
            screen.onNode(hasText(what) and hasClickAction()).performScrollTo().performClick()
            screen.onAllNodesWithText("Inside Combination oven").onLast().performClick()
        }
        screen.onNodeWithText("Save kitchen").performClick()

        val kitchen = checkNotNull(saved).kitchen
        assertEquals(listOf(false, true), kitchen.ovens.map { it.last })
        assertEquals(listOf(1, 1), listOf(kitchen.grillInOven, kitchen.microwaveInOven))
    }

    @Test
    fun `an only oven can't be used last`() {
        open(Oven("Oven"))
        screen.onAllNodesWithText("Use this oven last").assertCountEquals(0)
    }
}
