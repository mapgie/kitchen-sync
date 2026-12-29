package com.mapgie.kitchensync.engine

import com.mapgie.kitchensync.data.model.Appliance
import com.mapgie.kitchensync.data.model.CookMethod
import com.mapgie.kitchensync.data.model.CookStep
import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.Kitchen
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.MealItem
import com.mapgie.kitchensync.data.model.MethodKind
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.data.model.PrepStep
import com.mapgie.kitchensync.data.model.PrepWhen
import com.mapgie.kitchensync.decisions.Decision
import com.mapgie.kitchensync.decisions.ProtectsDecisions
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Where each bar goes on the cooking chart. */
class ChartBoxesTest {

    @get:Rule
    val decisions = ProtectsDecisions()

    private val settings = PlannerSettings(
        methods = listOf(CookMethod("oven", "Oven", MethodKind.OVEN), CookMethod("hob", "Hob", MethodKind.HOB)),
        kitchen = Kitchen(appliances = listOf(Appliance("Oven"))),
    )
    private val chop = PrepStep("Chop", 5.0)

    private fun boxes(vararg foods: Food, prep: PrepWhen = PrepWhen.ALONGSIDE) = planMeal(
        Meal("m", "Dinner", serve = "18:00", items = foods.map { MealItem(it.id) }, prep = prep),
        foods.associateBy { it.id },
        settings,
    ).chartBoxes()

    private fun List<ChartBox>.kinds(group: BarGroup, row: String) =
        single { it.group == group }.rows.single { it.name == row }.bars.map { it.kind }

    @Test
    @Decision("Prep done alongside cooking sits in the oven or hob box, on the same row as its food.")
    fun `prep alongside leads into the cooking on the same line`() {
        val boxes = boxes(
            Food("chips", "Chips", prep = listOf(chop), cook = listOf(CookStep("oven", 25.0, temp = "220"))),
            Food("peas", "Peas", prep = listOf(chop), cook = listOf(CookStep("hob", 5.0))),
        )
        assertEquals(listOf(BarGroup.OVEN, BarGroup.TOP), boxes.map { it.group })
        assertEquals(listOf(BarKind.PREP, BarKind.OVEN), boxes.kinds(BarGroup.OVEN, "Chips"))
        assertEquals(listOf(BarKind.PREP, BarKind.HOB), boxes.kinds(BarGroup.TOP, "Peas"))
    }

    @Test
    fun `food cooked in two places has its prep where it cooks first`() {
        val steak = Food(
            "steak", "Steak", prep = listOf(chop),
            cook = listOf(CookStep("hob", 4.0, label = "Sear"), CookStep("oven", 10.0, temp = "180", label = "Cook")),
        )
        val boxes = boxes(steak)
        assertEquals(listOf(BarKind.PREP, BarKind.HOB), boxes.kinds(BarGroup.TOP, "Steak: sear"))
        assertEquals(listOf(BarKind.OVEN), boxes.kinds(BarGroup.OVEN, "Steak: cook"))
    }

    @Test
    fun `prep comes just before taking food out of the fridge`() {
        val steak = Food(
            "steak", "Steak", prep = listOf(chop, PrepStep("Out of the fridge", 20.0, wait = true)),
            cook = listOf(CookStep("hob", 4.0, label = "Sear"), CookStep("oven", 10.0, temp = "180", label = "Cook")),
        )
        assertEquals(listOf(BarKind.PREP, BarKind.WAIT, BarKind.OVEN), boxes(steak).kinds(BarGroup.OVEN, "Steak: cook"))
    }

    @Test
    fun `food that isn't cooked keeps its prep in a box of its own`() {
        val boxes = boxes(Food("salad", "Salad", prep = listOf(chop)))
        assertEquals(listOf(BarKind.PREP), boxes.kinds(BarGroup.PREP, "Salad"))
    }

    @Test
    fun `foods with the same name don't take each other's prep`() {
        val boxes = boxes(
            Food("raw", "Carrots", prep = listOf(chop)),
            Food("boiled", "Carrots", cook = listOf(CookStep("hob", 8.0))),
        )
        assertEquals(listOf(BarKind.PREP), boxes.kinds(BarGroup.PREP, "Carrots"))
        assertEquals(listOf(BarKind.HOB), boxes.kinds(BarGroup.TOP, "Carrots"))
    }

    @Test
    fun `prep done before cooking isn't on the chart`() {
        val peas = Food("peas", "Peas", prep = listOf(chop), cook = listOf(CookStep("hob", 5.0)))
        assertEquals(listOf(BarKind.HOB), boxes(peas, prep = PrepWhen.BEFORE).kinds(BarGroup.TOP, "Peas"))
    }

    @Test
    fun `preheating is the first line of its oven`() {
        val chips = Food("chips", "Chips", prep = listOf(PrepStep("Chop", 40.0)), cook = listOf(CookStep("oven", 25.0, temp = "220")))
        assertEquals(listOf("Preheat", "Chips"), boxes(chips).single().rows.map { it.name })
    }

    private fun bar(kind: BarKind, from: Int, to: Int) = PlanBar(BarGroup.TOP, null, "Peas", from, to, kind, "Peas")

    /** The chart here starts 100 minutes before serving, and a minute is one unit wide. */
    private fun drawn(vararg bars: PlanBar) =
        drawnSpans(bars.toList(), shortest = 10f) { BarSpan(100f - it.from, 100f - it.to) }

    @Test
    fun `a very short prep job is widened without covering the cooking after it`() {
        assertEquals(
            listOf(BarSpan(41f, 51f), BarSpan(51f, 60f)),
            drawn(bar(BarKind.PREP, 50, 49), bar(BarKind.HOB, 49, 40)),
        )
    }

    @Test
    fun `short prep jobs in a row sit side by side`() {
        assertEquals(
            listOf(BarSpan(32f, 42f), BarSpan(42f, 52f)),
            drawn(bar(BarKind.PREP, 50, 49), bar(BarKind.PREP, 49, 48)),
        )
    }

    @Test
    fun `short prep at the very start stays on the chart`() {
        assertEquals(listOf(BarSpan(0f, 10f), BarSpan(10f, 20f)), drawn(bar(BarKind.PREP, 100, 99), bar(BarKind.PREP, 99, 98)))
    }

    @Test
    fun `longer prep and short cooking keep their true width`() {
        assertEquals(
            listOf(BarSpan(20f, 40f), BarSpan(40f, 41f)),
            drawn(bar(BarKind.PREP, 80, 60), bar(BarKind.HOB, 60, 59)),
        )
    }
}
