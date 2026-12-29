package com.mapgie.kitchensync.data.model

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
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
    fun `a meal or kitchen saved before children were counted has only adults`() {
        val saved = Json.parseToJsonElement("""{"people": 6, "kitchen": {"people": 5}}""").jsonObject
        assertEquals(People(adults = 6), PlannerJson.meal(saved).people)
        assertEquals(People(adults = 5), PlannerJson.settings(saved).kitchen.people)
    }

    @Test
    fun `adults and children are saved, along with everyone together for older versions of the app`() {
        listOf(People(4, 3), People(children = 3), People(adults = 6), null).forEach { people ->
            val meal = Meal("tea", "Tea", people = people)
            assertEquals(meal, PlannerJson.meal(PlannerJson.toJson(meal)))
            val settings = PlannerSettings(kitchen = Kitchen(people = people))
            assertEquals(settings, PlannerJson.settings(PlannerJson.toJson(settings)))
        }
        assertEquals("7", PlannerJson.toJson(Meal("tea", "Tea", people = People(4, 3))).getValue("people").jsonPrimitive.content)
    }

    @Test
    fun `an older phone changing the number of people keeps the children`() {
        val meal = PlannerJson.toJson(Meal("tea", "Tea", people = People(4, 3)))
        fun after(people: Int) = PlannerJson.meal(PlannerJson.merge(meal, Json.parseToJsonElement("""{"people": $people}""").jsonObject)).people
        assertEquals(People(6, 3), after(9))
        assertEquals(People(0, 2), after(2))
    }

    @Test
    fun `taking the children off a meal reaches the other phone`() {
        val meal = PlannerJson.toJson(Meal("tea", "Tea", people = People(4, 3)))
        val patch = PlannerJson.planPatch(Meal("tea", "Tea", people = People(adults = 4)))
        assertEquals(People(adults = 4), PlannerJson.meal(PlannerJson.merge(meal, patch)).people)
    }

    @Test
    fun `a kitchen saved before it was a list of appliances becomes one that plans the same`() {
        assertEquals(
            listOf(
                Appliance("Top oven", setOf(ApplianceJob.BAKE, ApplianceJob.GRILL), trays = 1),
                Appliance("Hob", setOf(ApplianceJob.HOB), rings = 5),
                Appliance("Microwave", setOf(ApplianceJob.MICROWAVE)),
            ),
            PlannerJson.parseExport(export).settings.kitchen.appliances,
        )
    }

    @Test
    fun `a saved kitchen with its microwave inside an oven carries over`() {
        val saved = """{"kitchen":{"fan":true,"rings":"4","grill":"own","microwave":"2","ovens":[{"name":"A","trays":"2"},{"name":"B","trays":"2"},{"name":"C","trays":"1"}]}}"""
        assertEquals(
            listOf(
                Appliance("A"), Appliance("B"),
                Appliance("C", setOf(ApplianceJob.BAKE, ApplianceJob.MICROWAVE), trays = 1),
                Appliance("Hob", setOf(ApplianceJob.HOB)), Appliance("Grill", setOf(ApplianceJob.GRILL)),
            ),
            PlannerJson.settings(Json.parseToJsonElement(saved).jsonObject).kitchen.appliances,
        )
    }

    @Test
    fun `everything about an appliance is saved, and older versions still get ovens, rings, a grill and a microwave`() {
        val kitchen = Kitchen(
            listOf(
                Appliance("Main", fan = false),
                Appliance("Box", setOf(ApplianceJob.BAKE, ApplianceJob.GRILL, ApplianceJob.MICROWAVE), trays = 1, last = true, off = true),
                Appliance("Hob", setOf(ApplianceJob.HOB), rings = 2),
                Appliance("Grill", setOf(ApplianceJob.GRILL)),
            ),
        )
        val json = PlannerJson.toJson(PlannerSettings(kitchen = kitchen))
        assertEquals(kitchen, PlannerJson.settings(json).kitchen)

        val saved = json.getValue("kitchen").jsonObject
        assertEquals(listOf("Main", "Box"), saved.getValue("ovens").jsonArray.map { it.jsonObject.getValue("name").jsonPrimitive.content })
        assertEquals(listOf("2", "own", "1"), listOf("rings", "grill", "microwave").map { saved.getValue(it).jsonPrimitive.content })
    }

    @Test
    fun `taking the last appliance back into a meal is shared`() {
        val without = PlannerJson.toJson(Meal("tea", "Tea", leaveOut = setOf(2)))
        assertEquals(setOf(2), PlannerJson.meal(without).leaveOut)
        assertEquals(emptySet<Int>(), PlannerJson.meal(PlannerJson.merge(without, PlannerJson.planPatch(Meal("tea", "Tea")))).leaveOut)
    }

    @Test
    fun `the temperature chosen for a shared oven is saved, and editing the meal's plan leaves it alone`() {
        val meal = Meal("tea", "Tea", ovenTemps = mapOf("pie|tart" to 180.0))
        assertEquals(meal, PlannerJson.meal(PlannerJson.toJson(meal)))
        assertEquals(meal.copy(name = "Supper"), PlannerJson.meal(PlannerJson.merge(PlannerJson.toJson(meal), PlannerJson.planPatch(Meal("tea", "Supper")))))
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

    @Test
    fun `one-off steps are in the export file`() {
        val meal = Meal("tea", "Tea", oneOffs = listOf(OneOff("f", "Fillet", 20, ApplianceJob.BAKE, 1, 200.0, ready = 1050), OneOff("g", "Gravy out of the fridge", 1)))
        assertEquals(meal, PlannerJson.meal(PlannerJson.toJson(meal)))
    }

    @Test
    fun `food that has been moved survives being shared`() {
        val meal = Meal("tea", "Tea", moves = mapOf("gravy" to 1070))
        assertEquals(meal, PlannerJson.meal(PlannerJson.toJson(meal)))
    }
}
