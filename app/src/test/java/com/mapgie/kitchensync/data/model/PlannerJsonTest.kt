package com.mapgie.kitchensync.data.model

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class PlannerJsonTest {

    private val export = """
        {"format": "meal-planner", "version": 1,
         "settings": {
           "categories": [{"id": "veg", "name": "Vegetables", "raw": false, "course": "side", "colour": "green"}],
           "methods": [{"id": "kettle", "name": "Kettle", "kind": "other"}],
           "preps": [{"id": "defrost", "name": "Defrost", "wait": true}],
           "tagIn": {"roast": "type"},
           "kitchen": {"ovens": [{"name": "Top oven", "trays": 1}], "rings": 5, "grill": "0", "fan": true, "people": ""}},
         "foods": [
           {"id": "leeks", "name": "Leeks", "weight": "", "lasts": 2, "feeds": "",
            "cook": [{"method": "grill", "temp": "medium", "min": 7.5}, {"method": "oven", "temp": 180, "min": 20}],
            "special": [{"text": "Turn", "at": 3, "from": "times"}]}],
         "meals": [
           {"id": "tea", "name": "Tea", "serve": "17:30", "prep": "alongside", "restIn": "",
            "items": [{"food": "leeks", "weight": "", "prep": "", "oven": "1"}],
            "ticks": {"serve": true, "leeks-c0": false}, "log": {"leeks-c0": 1010, "leeks-c1": null}}]}
    """

    @Test
    fun `reads foods, meals and settings`() {
        val data = PlannerJson.parseExport(export)

        val leeks = data.foods.single()
        assertEquals(listOf("medium", "180"), leeks.cook.map { it.temp })
        assertEquals(7.5, leeks.cook[0].minutes, 0.0)
        assertEquals(SpecialStep("Turn", 3, SpecialFrom.TIMES), leeks.special.single())
        assertEquals(2.0, leeks.lasts)

        val tea = data.meals.single()
        assertEquals(PrepWhen.ALONGSIDE, tea.prep)
        assertEquals(1, tea.items.single().oven)
        assertEquals(mapOf("serve" to true, "leeks-c0" to false), tea.ticks)

        assertEquals(0, data.settings.kitchen.grillInOven)
        assertEquals(mapOf("roast" to "type"), data.settings.tagIn)
    }

    @Test
    fun `blank and missing fields fall back to the planner's defaults`() {
        val data = PlannerJson.parseExport(export)

        val leeks = data.foods.single()
        assertNull(leeks.weight)
        assertNull(leeks.feeds)
        assertEquals(10, leeks.hold)

        val tea = data.meals.single()
        assertNull(tea.items.single().prep)
        assertNull(tea.restIn)
        assertEquals(1, tea.days)

        assertNull(data.settings.kitchen.people)
        assertEquals(20, data.settings.kitchen.preheat)
    }

    @Test
    fun `a time that was cleared is not treated as logged`() {
        assertEquals(mapOf("leeks-c0" to 1010), PlannerJson.parseExport(export).meals.single().log)
    }

    @Test
    fun `refuses files that aren't a planner export`() {
        listOf("", "not json", "[]", """{"format": "something-else"}""").forEach {
            assertThrows(PlannerJson.NotAPlannerFile::class.java) { PlannerJson.parseExport(it) }
        }
    }

    @Test
    fun `an export reads back the same`() {
        val data = PlannerJson.parseExport(export)
        assertEquals(data, PlannerJson.parseExport(PlannerJson.export(data)))
    }

    @Test
    fun `an instruction's cooking step is saved with it, and left out when it has none`() {
        val leeks = Food("leeks", "Leeks", special = listOf(SpecialStep("Turn", 3, step = 1), SpecialStep("Stir", 2)))
        val json = PlannerJson.toJson(leeks)
        assertEquals(listOf(true, false), json.getValue("special").jsonArray.map { "step" in it.jsonObject })
        assertEquals(leeks.special, PlannerJson.food(json).special)
    }

    @Test
    fun `a category's icon is saved with it, and left out until one is chosen`() {
        val settings = PlannerSettings(listOf(Category("veg", "Vegetables", icon = "peas"), Category("fish", "Fish")))
        val json = PlannerJson.toJson(settings)
        assertEquals(listOf(true, false), json.getValue("categories").jsonArray.map { "icon" in it.jsonObject })
        assertEquals(settings.categories, PlannerJson.settings(json).categories)
    }

    @Test
    fun `an icon this version doesn't know is kept for the phone that does`() {
        val settings = PlannerSettings(listOf(Category("veg", "Vegetables", icon = "from-a-newer-version")))
        assertEquals("from-a-newer-version", PlannerJson.settings(PlannerJson.toJson(settings)).categories.single().icon)
    }

    @Test
    fun `ticks from two phones are both kept`() {
        val meal = PlannerJson.toJson(Meal("tea", "Tea", ticks = mapOf("a" to true)))
        val patch = Json.parseToJsonElement("""{"ticks": {"b": true}}""").jsonObject
        assertEquals(mapOf("a" to true, "b" to true), PlannerJson.meal(PlannerJson.merge(meal, patch)).ticks)
    }

    @Test
    fun `editing a meal's plan leaves its ticks and times alone`() {
        val cooking = Meal("tea", "Tea", ticks = mapOf("a" to true), log = mapOf("a" to 1000), extra = 2)
        val patch = PlannerJson.planPatch(Meal("tea", "Late tea", serve = "19:00"))
        val after = PlannerJson.meal(PlannerJson.merge(PlannerJson.toJson(cooking), patch))
        assertEquals(cooking.copy(name = "Late tea", serve = "19:00"), after)
    }

    @Test
    fun `favourites are saved, and foods and meals from before there were any aren't favourites`() {
        val old = PlannerJson.parseExport(export)
        assertEquals(listOf(false, false), old.foods.map { it.favourite } + old.meals.map { it.favourite })

        val starred = old.copy(foods = old.foods.map { it.copy(favourite = true) }, meals = old.meals.map { it.copy(favourite = true) })
        assertEquals(starred, PlannerJson.parseExport(PlannerJson.export(starred)))
    }

    @Test
    fun `editing a meal's plan leaves it a favourite`() {
        val patch = PlannerJson.planPatch(Meal("tea", "Late tea"))
        assertEquals(true, PlannerJson.meal(PlannerJson.merge(PlannerJson.toJson(Meal("tea", "Tea", favourite = true)), patch)).favourite)
    }

    @Test
    fun `meal tags, their colours and the meals that have them read back the same`() {
        val settings = PlannerSettings(mealTags = listOf(MealTagGroup("c", "Cuisine", listOf(MealTag("i", "Italian", "green"))), MealTagGroup("s", "Season")))
        assertEquals(settings.mealTags, PlannerJson.settings(PlannerJson.toJson(settings)).mealTags)
        val meal = Meal("m", "Tea", tags = listOf("i"))
        assertEquals(meal, PlannerJson.meal(PlannerJson.toJson(meal)))
        assertEquals(null, PlannerJson.toJson(meal.copy(tags = emptyList()))["tags"])
        assertEquals(null, PlannerJson.toJson(PlannerSettings())["mealTags"])
    }

    @Test
    fun `taking the last tag off a meal is shared, and a phone that doesn't know about tags leaves them alone`() {
        val meal = Meal("m", "Tea", tags = listOf("i"))
        val saved = PlannerJson.toJson(meal)
        assertEquals(emptyList<String>(), PlannerJson.meal(PlannerJson.merge(saved, PlannerJson.planPatch(meal.copy(tags = emptyList())))).tags)
        val older = JsonObject(PlannerJson.planPatch(meal.copy(name = "Supper")) - "tags")
        assertEquals(meal.copy(name = "Supper"), PlannerJson.meal(PlannerJson.merge(saved, older)))
    }
}
