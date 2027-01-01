package com.mapgie.kitchensync.ui

import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.MealItem
import com.mapgie.kitchensync.data.model.MealTag
import com.mapgie.kitchensync.data.model.MealTagGroup
import com.mapgie.kitchensync.data.model.PlannerData
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.decisions.Decision
import com.mapgie.kitchensync.decisions.ProtectsDecisions
import com.mapgie.kitchensync.ui.planner.MealSearch
import com.mapgie.kitchensync.ui.planner.foodsToChoose
import com.mapgie.kitchensync.ui.planner.searchHint
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class MealSearchTest {

    @get:Rule val decisions = ProtectsDecisions()

    private val roast = Meal("r", "Sunday roast", label = "lunch", items = listOf(MealItem("c"), MealItem("p")), tags = listOf("b"))
    private val curry = Meal("k", "Katsu curry", label = "dinner", items = listOf(MealItem("c")), tags = listOf("j", "deleted"))
    private val soup = Meal("s", "Soup", items = listOf(MealItem("deleted")))
    private val data = PlannerData(
        PlannerSettings(mealTags = listOf(MealTagGroup("g", "Cuisine", listOf(MealTag("b", "British"), MealTag("j", "Japanese"))))),
        listOf(Food("c", "Breaded chicken"), Food("p", "Peas")),
        listOf(roast, curry, soup),
    )

    private fun search(query: String, mealtimes: Boolean = true) = data.meals.filter { MealSearch(query, mealtimes).finds(it, data) }

    @Test
    @Decision("Searching meals looks at the name, foods, tags and mealtime.")
    fun `a meal is found by part of its name, a food in it, its tag or its mealtime`() {
        assertEquals(listOf(roast), search("ROAS"))
        assertEquals(listOf(roast, curry), search("chick"))
        assertEquals(listOf(curry), search("japan"))
        assertEquals(listOf(roast), search("lunch"))
        assertEquals(emptyList<Meal>(), search("pizza"))
    }

    @Test
    fun `every word has to be in the meal, but not in the same place or order`() {
        assertEquals(listOf(curry), search(" dinner  chicken "))
        assertEquals(emptyList<Meal>(), search("peas curry"))
    }

    @Test
    fun `nothing typed finds every meal`() {
        assertEquals(data.meals, search(""))
        assertEquals(data.meals, search("  "))
    }

    @Test
    fun `mealtimes aren't searched on a phone that doesn't show them`() {
        assertEquals(emptyList<Meal>(), search("lunch", mealtimes = false))
    }

    @Test
    fun `a mealtime is found from its start, so a few letters don't find every dinner`() {
        assertEquals(listOf(curry), search("din"))
        assertEquals(emptyList<Meal>(), search("nner"))
    }

    @Test
    fun `what was typed is marked wherever it is, whatever its case, and symbols are only symbols`() {
        assertEquals(listOf(0..1, 4..5), MealSearch("pe", true).foundIn("Pea pesto"))
        assertEquals(listOf(3..3), MealSearch(".", true).foundIn("Pie."))
        assertEquals(emptyList<IntRange>(), MealSearch("", true).foundIn("Pie"))
    }

    @Test
    @Decision("Searching ignores accents: crepe and crêpe find the same things.")
    fun `foods and meals are found with or without accents, whichever way they were saved`() {
        val foods = listOf(Food("1", "Crêpes"), Food("2", "Crepe cake"), Food("3", "Pão", tags = listOf("pequeno-almoço")))
        val brunch = Meal("m", "Brunch", items = listOf(MealItem("1")))
        val kitchen = PlannerData(PlannerSettings(), foods, listOf(brunch, soup))
        fun foods(query: String) = foodsToChoose(kitchen, query).values.flatten().map { it.name }

        for (query in listOf("crepe", "crêpe", "CRÊPE", "cre\u0302pe")) {
            assertEquals(query, listOf("Crêpes", "Crepe cake"), foods(query))
            assertEquals(query, listOf(brunch), kitchen.meals.filter { MealSearch(query, true).finds(it, kitchen) })
        }
        assertEquals(listOf("Pão"), foods("pao"))
        assertEquals(listOf("Pão"), foods("almoco"))
    }

    @Test
    fun `what was typed is marked with its accents, however they were saved`() {
        assertEquals(listOf(4..8), MealSearch("crepe", true).foundIn("Two crêpes"))
        assertEquals(listOf(0..5), MealSearch("crêpe", true).foundIn("Cre\u0302pes"))
        assertEquals(listOf(0..3), MealSearch("cre", true).foundIn("Cre\u0302pes"))
    }

    @Test
    fun `foods that were searched for come first, and the rest keep their order`() {
        assertEquals(listOf("Peas", "Pie", "Mash"), MealSearch("pea", true).foundFirst(listOf("Pie", "Mash", "Peas")))
    }

    @Test
    fun `the hint only offers what this phone can search`() {
        assertEquals("Name, food, tag or mealtime", searchHint(data, mealtimes = true))
        assertEquals("Name, food or tag", searchHint(data, mealtimes = false))
        assertEquals("Name or food", searchHint(data.copy(settings = PlannerSettings()), mealtimes = false))
    }
}
