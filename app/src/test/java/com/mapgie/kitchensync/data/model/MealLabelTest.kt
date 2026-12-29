package com.mapgie.kitchensync.data.model

import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Test

class MealLabelTest {

    private val new = Meal("", "", serve = "18:00", label = "dinner")

    @Test
    fun `morning suggests breakfast, midday lunch and evening dinner`() {
        val expected = mapOf(
            "05:00" to "breakfast", "10:59" to "breakfast", "11:00" to "lunch", "14:59" to "lunch",
            "15:30" to null, "16:00" to "dinner", "21:59" to "dinner", "23:30" to null, "" to null,
        )
        assertEquals(expected, expected.mapValues { MealLabel.suggestedFor(it.key)?.id })
    }

    @Test
    fun `a new meal's suggested label follows its serving time`() {
        assertEquals("lunch", new.servedAt("12:30").label)
        assertEquals("a time that suggests nothing leaves it alone", "dinner", new.servedAt("15:30").label)
    }

    @Test
    fun `a label that was chosen or taken off stays that way when the time changes`() {
        assertEquals("lunch", new.copy(label = "lunch").servedAt("08:00").label)
        assertEquals("", new.copy(label = "").servedAt("12:30").label)
    }

    @Test
    fun `changing the time of a saved meal leaves its label alone`() {
        assertEquals("dinner", new.copy(id = "tea").servedAt("12:30").label)
    }

    @Test
    fun `labels are saved, and a meal from before there were any has none`() {
        val meal = new.copy(id = "tea")
        assertEquals(meal, PlannerJson.meal(PlannerJson.toJson(meal)))
        assertEquals("", PlannerJson.meal(JsonObject(PlannerJson.toJson(meal) - "label")).label)
    }

    @Test
    fun `taking a label off a saved meal is saved too`() {
        val saved = PlannerJson.toJson(new.copy(id = "tea"))
        val patch = PlannerJson.planPatch(new.copy(id = "tea", label = ""))
        assertEquals("", PlannerJson.meal(PlannerJson.merge(saved, patch)).label)
    }

    @Test
    fun `a meal edited on a phone with an older version keeps its label`() {
        val saved = PlannerJson.toJson(new.copy(id = "tea"))
        // An older version doesn't know about labels, so it doesn't send one
        val older = JsonObject(PlannerJson.planPatch(Meal("tea", "Late tea")) - "label")
        val meal = PlannerJson.meal(PlannerJson.merge(saved, older))
        assertEquals("Late tea" to "dinner", meal.name to meal.label)
    }
}
