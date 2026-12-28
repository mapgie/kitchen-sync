package com.mapgie.kitchensync.decisions

import android.app.Application
import android.os.Looper
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.mapgie.kitchensync.data.model.Category
import com.mapgie.kitchensync.data.planner.DEFAULT_SETTINGS
import com.mapgie.kitchensync.data.planner.FakeDao
import com.mapgie.kitchensync.data.planner.PlannerRepository
import com.mapgie.kitchensync.ui.planner.PlannerViewModel
import com.mapgie.kitchensync.ui.screens.settings.CategoriesSubScreen
import com.mapgie.kitchensync.ui.theme.KitchenSyncTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

private const val LIKE_CHOREDASH =
    "Food categories work as they do in choreDash: drag one to reorder it, or tap it to change its name, icon or colour."

/** Runs the real page, on the categories a new kitchen starts with: Meat, Chicken, Fish and three more. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w400dp-h800dp")
class FoodCategoriesTest {

    @get:Rule(order = 0) val decisions = ProtectsDecisions()

    @get:Rule(order = 1) val emptyActivity = EmptyActivity()
    @get:Rule(order = 2) val screen = createComposeRule()

    private val planner = PlannerRepository(FakeDao())
    private val viewModel = PlannerViewModel(planner)

    @Before
    fun openThePage() {
        runBlocking { planner.saveSettings(DEFAULT_SETTINGS) }
        screen.setContent {
            KitchenSyncTheme { Surface { viewModel.data.collectAsState().value?.let { CategoriesSubScreen(it, viewModel, onBack = {}) } } }
        }
        screen.waitUntil(5_000) { screen.onAllNodes(hasText("Fish")).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun waitForSave(done: (List<Category>) -> Boolean) = screen.waitUntil(5_000) {
        screen.waitForIdle()
        shadowOf(Looper.getMainLooper()).idle()
        done(runBlocking { planner.data.first().settings.categories })
    }

    @Test
    @Decision(LIKE_CHOREDASH)
    fun `dragging a category by its handle moves it, and it stays there`() {
        screen.onNodeWithText("Meat").performTouchInput {
            down(Offset(24.dp.toPx(), centerY))
            repeat(17) { moveBy(Offset(0f, 10.dp.toPx())) }
            up()
        }
        waitForSave { all -> all.take(3).map { it.name } == listOf("Chicken", "Fish", "Meat") }
    }

    @Test
    @Decision(LIKE_CHOREDASH)
    fun `tapping a category changes its icon, colour and name where it is`() {
        screen.onNodeWithText("Fish").performClick()
        screen.onNodeWithContentDescription("Prawn").performScrollTo().performClick()
        waitForSave { it[2].icon == "prawn" }
        screen.onNodeWithContentDescription("teal").performScrollTo().performClick()
        waitForSave { it[2].colour == "teal" }
        screen.onNode(hasSetTextAction()).performScrollTo().performTextReplacement("Seafood")
        screen.onNodeWithText("Done").performScrollTo().performClick()
        waitForSave { it[2].name == "Seafood" && it[2].icon == "prawn" && it[2].colour == "teal" }
    }
}
