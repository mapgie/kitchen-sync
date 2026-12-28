package com.mapgie.kitchensync.decisions

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import com.mapgie.kitchensync.data.model.CookMethod
import com.mapgie.kitchensync.data.model.CookStep
import com.mapgie.kitchensync.data.model.FinishStep
import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.MealItem
import com.mapgie.kitchensync.data.model.MethodKind
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.data.model.PrepStep
import com.mapgie.kitchensync.data.model.PrepWhen
import com.mapgie.kitchensync.engine.BarKind
import com.mapgie.kitchensync.engine.PlanBar
import com.mapgie.kitchensync.engine.planMeal
import com.mapgie.kitchensync.ui.screens.cook.PlanChart
import com.mapgie.kitchensync.ui.theme.ChartColors
import com.mapgie.kitchensync.ui.theme.KitchenSyncTheme
import com.mapgie.kitchensync.ui.theme.LocalChartColors
import com.mapgie.kitchensync.ui.theme.TimelineLook
import com.mapgie.kitchensync.ui.theme.TimelineSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.roundToInt

/** Draws the real Timeline and looks at its bars. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, qualifiers = "w600dp-h1200dp-xhdpi")
class TimelineBarsTest {

    @get:Rule(order = 0) val decisions = ProtectsDecisions()
    @get:Rule(order = 1) val emptyActivity = EmptyActivity()
    @get:Rule(order = 2) val screen = createComposeRule()

    private val foods = listOf(
        Food(
            "lamb", "Lamb",
            prep = listOf(PrepStep("Season", 15.0), PrepStep("Out of the fridge", 30.0, wait = true)),
            cook = listOf(CookStep("oven", 60.0, temp = "160")),
            finish = listOf(FinishStep("Rest", 20.0)),
        ),
        Food("peas", "Peas", prep = listOf(PrepStep("Shell", 20.0)), cook = listOf(CookStep("hob", 25.0))),
    )
    private val plan = planMeal(
        Meal("m", "Dinner", serve = "18:00", prep = PrepWhen.ALONGSIDE, items = foods.map { MealItem(it.id) }),
        foods.associateBy { it.id },
        PlannerSettings(methods = listOf(CookMethod("oven", "Oven", MethodKind.OVEN), CookMethod("hob", "Hob", MethodKind.HOB))),
    )

    private lateinit var view: View
    private lateinit var colours: ChartColors
    private var selected by mutableStateOf<PlanBar?>(null)
    private var accessible by mutableStateOf(false)

    private fun showTimeline(look: TimelineLook = TimelineLook()) = screen.setContent {
        KitchenSyncTheme(wcag = accessible, timeline = look) {
            view = LocalView.current
            colours = LocalChartColors.current
            PlanChart(plan, "°C", now = null, selected = selected, onSelect = {})
        }
    }

    @Test
    @Decision("Prep done alongside cooking is drawn at full height, like every other bar.")
    fun `every kind of bar is the same height`() {
        showTimeline()
        assertEquals(setOf(BarKind.HEAT, BarKind.PREP, BarKind.WAIT, BarKind.OVEN, BarKind.REST, BarKind.HOB), plan.bars.map { it.kind }.toSet())
        val picture = picture()
        val heights = plan.bars.associate { it.kind to edges(it, picture).let { (top, bottom) -> bottom - top } }
        assertTrue("$heights", heights.values.max() - heights.values.min() <= 2)
    }

    @Test
    @Decision("A Timeline bar has an outline only when it's selected.")
    fun `only the selected bar has an outline, with accessible colours on or off`() {
        showTimeline()
        listOf(false, true).forEach { on ->
            accessible = on
            (listOf(null) + plan.bars).forEach { chosen ->
                selected = chosen
                screen.waitForIdle()
                val picture = picture()
                val outlined = plan.bars.filter { bar -> isOutlined(bar, picture) }.map { it.what }
                assertEquals("accessible colours: $on", listOfNotNull(chosen?.what), outlined)
            }
        }
    }

    @Test
    @Decision("With \"WCAG accessible colours\" on, nothing is told apart by colour alone.")
    fun `every bar has its name above it with accessible colours on, even without its pattern`() {
        showTimeline()
        listOf(false, true).forEach { on ->
            accessible = on
            val picture = picture()
            plan.bars.forEach { bar -> assertEquals("${bar.what}, accessible colours: $on", on, hasNameAbove(bar, picture)) }
        }
    }

    @Test
    @Decision("Preheating's pattern is broad stripes of its oven's colour on a paler tint of it.")
    fun `preheating has broad stripes of its oven's colour, with a tint between them`() {
        showTimeline(TimelineLook(patterns = setOf(TimelineSlot.PREHEATING)))
        val picture = picture()
        val bar = plan.bars.first { it.kind == BarKind.HEAT }
        val (top, bottom) = edges(bar, picture)
        val along = columns(bar).let { it.first()..it.last() }.map { picture.getPixel(it, (top + bottom) / 2) }
        val oven = colours.oven(0)
        val tint = oven.copy(alpha = .35f).compositeOver(colours.panel)
        listOf("stripes" to oven, "tint" to tint).forEach { (name, colour) ->
            val share = along.count { it == colour.toArgb() } / along.size.toFloat()
            assertTrue("The $name cover only $share of it", share > .3f)
        }
    }

    /** Whether there's anything written between the top of the row and [bar]. */
    private fun hasNameAbove(bar: PlanBar, picture: Bitmap): Boolean {
        val ink = colours.onDeck.toArgb()
        val (top, _) = edges(bar, picture)
        val across = columns(bar).let { it.first()..it.last() }
        return (row(bar).boundsInRoot.top.toInt() until top).any { y -> across.any { picture.getPixel(it, y) == ink } }
    }

    private fun picture(): Bitmap {
        screen.waitForIdle()
        return Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also { bitmap ->
            screen.runOnIdle { view.draw(Canvas(bitmap)) }
        }
    }

    /** An outline is a line of the text's colour, or nearly, along the whole top and bottom of the bar. */
    private fun isOutlined(bar: PlanBar, picture: Bitmap): Boolean {
        val line = colours.onDeck.toArgb()
        return columns(bar).all { x ->
            val (top, bottom) = edges(bar, picture)
            (top..top + 4).any { picture.getPixel(x, it) == line } && (bottom - 4..bottom).any { picture.getPixel(x, it) == line }
        }
    }

    /** The first and last pixel of [bar], going up and down from its middle until there's only the background. */
    private fun edges(bar: PlanBar, picture: Bitmap): Pair<Int, Int> {
        val row = row(bar).boundsInRoot
        val ground = colours.panel.toArgb()
        val lines = (row.top.toInt() until row.bottom.toInt()).filter { y -> columns(bar).any { picture.getPixel(it, y) != ground } }
        assertTrue("${bar.what} isn't drawn", lines.isNotEmpty())
        // Its name can be above it, with a gap between
        val top = lines.last { it - 1 !in lines }
        return top to lines.last()
    }

    /** A few places along [bar], clear of its rounded ends. */
    private fun columns(bar: PlanBar): List<Int> {
        val row = row(bar).boundsInRoot
        val start = row.left + LABELS * screen.density.density
        fun across(before: Int) = start + (row.right - start) * (plan.start - before) / (plan.start - plan.end)
        val left = across(bar.from)
        val right = across(bar.to)
        return listOf(.3f, .45f, .6f, .7f).map { (left + (right - left) * it).roundToInt() }
    }

    private fun row(bar: PlanBar): SemanticsNode =
        screen.onNode(hasContentDescription("${bar.what}: ", substring = true)).fetchSemanticsNode()

    private companion object {
        /** The width of the names to the left of the bars, in dp. */
        const val LABELS = 108
    }
}
