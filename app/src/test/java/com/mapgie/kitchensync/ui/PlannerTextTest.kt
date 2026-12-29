package com.mapgie.kitchensync.ui

import com.mapgie.kitchensync.data.model.AltTemp
import com.mapgie.kitchensync.data.model.Appliance
import com.mapgie.kitchensync.data.model.ApplianceJob
import com.mapgie.kitchensync.data.model.Category
import com.mapgie.kitchensync.data.model.CategoryIcon
import com.mapgie.kitchensync.data.model.CookMethod
import com.mapgie.kitchensync.data.model.CookStep
import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.Kitchen
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.MealItem
import com.mapgie.kitchensync.data.model.MethodKind
import com.mapgie.kitchensync.data.model.People
import com.mapgie.kitchensync.data.model.PlannerData
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.data.model.PrepStep
import com.mapgie.kitchensync.data.planner.DEFAULT_SETTINGS
import com.mapgie.kitchensync.decisions.Decision
import com.mapgie.kitchensync.decisions.ProtectsDecisions
import com.mapgie.kitchensync.engine.planMeal
import com.mapgie.kitchensync.ui.components.ApplianceDraft
import com.mapgie.kitchensync.ui.components.adding
import com.mapgie.kitchensync.ui.components.freeName
import com.mapgie.kitchensync.ui.planner.Course
import com.mapgie.kitchensync.ui.planner.TimesText
import com.mapgie.kitchensync.ui.planner.applianceText
import com.mapgie.kitchensync.ui.planner.colourOf
import com.mapgie.kitchensync.ui.planner.courseOf
import com.mapgie.kitchensync.ui.planner.foodProblem
import com.mapgie.kitchensync.ui.planner.foodsToChoose
import com.mapgie.kitchensync.ui.planner.iconOf
import com.mapgie.kitchensync.ui.planner.leftoversText
import com.mapgie.kitchensync.ui.planner.mealSections
import com.mapgie.kitchensync.ui.planner.minutesText
import com.mapgie.kitchensync.ui.planner.moved
import com.mapgie.kitchensync.ui.planner.nextMeal
import com.mapgie.kitchensync.ui.planner.peopleText
import com.mapgie.kitchensync.ui.planner.servingText
import com.mapgie.kitchensync.ui.planner.shortList
import com.mapgie.kitchensync.ui.planner.sizeText
import com.mapgie.kitchensync.ui.planner.stageLines
import com.mapgie.kitchensync.ui.planner.tagFrom
import com.mapgie.kitchensync.ui.planner.tidied
import com.mapgie.kitchensync.ui.planner.timesText
import com.mapgie.kitchensync.ui.planner.unusedColour
import com.mapgie.kitchensync.ui.planner.withCategories
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class PlannerTextTest {
    @get:Rule val decisions = ProtectsDecisions()

    private val today = LocalDate.of(2026, 1, 3)
    private val settings = PlannerSettings(
        methods = listOf(CookMethod("oven", "Oven", MethodKind.OVEN), CookMethod("hob", "Hob", MethodKind.HOB)),
    )
    private val pie = Food("pie", "Pie", cook = listOf(CookStep("oven", 30.0, temp = "180")))
    private val dinner = Meal("dinner", "Dinner", "2026-01-03", "18:00", items = listOf(MealItem("pie")))

    private fun meal(id: String, date: String) = Meal(id, id, date, "18:00")

    @Test
    fun `minutes and sizes read naturally`() {
        assertEquals("7 min 30", minutesText(7.5))
        assertEquals("20 min", minutesText(20.0))
        assertEquals("For 4 adults, 3 children over 2 days, to Sun 4 Jan", sizeText(dinner.copy(people = People(4, 3), days = 2), Kitchen(), today))
        assertEquals("Oven 180°C fan 30 min", stageLines(pie, settings).single().text)
    }

    /** What a meal of pie says, cooked for [minutes] and then put on plates for 5. */
    private fun times(minutes: Double, serve: String, date: String = "2026-01-05", foods: Boolean = true): TimesText {
        val meal = dinner.copy(date = date, serve = serve, items = if (foods) dinner.items else emptyList())
        return timesText(meal, planMeal(meal, mapOf("pie" to pie.copy(cook = listOf(CookStep("hob", minutes)))), settings), today)
    }

    @Test
    @Decision("A meal's card says when cooking starts, when it's served, and how long that is.")
    fun `a meal's times are its first step and serving, with how long that is`() {
        assertEquals(TimesText("17:00 → 19:19", "Start 17:00, serve 19:19, 2 hours 19 minutes", "2h19"), times(134.0, "19:19"))
        assertEquals(TimesText("17:00 → 18:05", "Start 17:00, serve 18:05, 1 hour 5 minutes", "1h05"), times(60.0, "18:05"))
        assertEquals(TimesText("Today, 16:00 → 18:00", "Today, start 16:00, serve 18:00, 2 hours", "2h"), times(115.0, "18:00", "2026-01-03"))
        assertEquals(TimesText("17:30 → 18:00", "Start 17:30, serve 18:00, 30 minutes", "30 min"), times(25.0, "18:00"))
    }

    @Test
    fun `cooking that starts the day before says which day`() {
        assertEquals(TimesText("Sun 22:45 → 00:45", "Start Sunday 22:45, serve 00:45, 2 hours", "2h"), times(115.0, "00:45"))
        assertEquals("00:00 → 02:00", times(115.0, "02:00").text)
    }

    @Test
    fun `a meal with nothing to time only says when it's served`() {
        assertEquals(TimesText("Serve at 13:00", "Serve at 13:00"), times(10.0, "13:00", foods = false))
        assertEquals(TimesText("Today, serve at 13:00", "Today, serve at 13:00"), times(10.0, "13:00", "2026-01-03", foods = false))
    }

    @Test
    fun `a long list of foods says how many more there are`() {
        val foods = listOf("Beef", "Potatoes", "Gravy", "Sprouts")
        assertEquals("Beef, Potatoes, Gravy, Sprouts", shortList(foods) { true })
        assertEquals("Beef, Potatoes and 2 more", shortList(foods) { it.length <= 25 })
        assertEquals("Beef and 3 more", shortList(foods) { false })
        assertEquals("Beef", shortList(listOf("Beef")) { false })
    }

    @Test
    fun `who a meal is for leaves out whichever there are none of`() {
        assertEquals("4 adults, 3 children", peopleText(People(4, 3)))
        assertEquals("1 adult, 1 child", peopleText(People(1, 1)))
        assertEquals("3 children", peopleText(People(children = 3)))
        assertEquals("4 adults", peopleText(People(adults = 4)))
    }

    @Test
    fun `the meal form's line shows the household until the meal has its own number`() {
        val kitchen = Kitchen(people = People(4, 3))
        assertEquals("4 adults, 3 children", servingText(dinner, kitchen))
        assertEquals("12 adults, 3 days", servingText(dinner.copy(people = People(adults = 12), days = 3), kitchen))
        assertEquals("How many people and days", servingText(dinner, Kitchen()))
    }

    @Test
    fun `leftovers advice is for meals planned to last more than a day`() {
        assertTrue(leftoversText(dinner.copy(days = 2), today)!!.contains("Eat by Sun 4 Jan."))
        assertNull(leftoversText(dinner.copy(extra = 2), today))
    }

    @Test
    fun `cook opens on the next meal, or the latest one`() {
        val newestFirst = listOf(meal("later", "2026-01-09"), meal("soon", "2026-01-04"), meal("past", "2026-01-01"))
        assertEquals("soon", nextMeal(newestFirst, today)?.id)
        assertEquals("past", nextMeal(newestFirst.takeLast(1), today)?.id)
        assertNull(nextMeal(emptyList(), today))
    }

    @Test
    fun `meals are split into today, upcoming and past`() {
        val lunch = meal("lunch", "2026-01-03").copy(serve = "12:00")
        val newestFirst = listOf(
            meal("later", "2026-01-09"), meal("soon", "2026-01-04"), meal("tea", "2026-01-03"), lunch,
            meal("yesterday", "2026-01-02"), meal("older", "2026-01-01"), meal("undated", ""),
        )
        val sections = mealSections(newestFirst, today)
        assertEquals(listOf("lunch", "tea"), sections.today.map { it.id })
        assertEquals(listOf("soon", "later", "undated"), sections.upcoming.map { it.id })
        assertEquals(listOf("yesterday", "older"), sections.past.map { it.id })
    }

    @Test
    fun `a food needs a name, minutes and an oven temperature`() {
        assertNull(foodProblem(pie, settings))
        assertEquals("Give it a name first.", foodProblem(pie.copy(name = " "), settings))
        assertEquals("Add the minutes for the oven step.", foodProblem(pie.copy(cook = listOf(CookStep("oven", 0.0, temp = "180"))), settings))
        assertEquals("Add a temperature for the oven step.", foodProblem(pie.copy(cook = listOf(CookStep("oven", 30.0))), settings))
    }

    @Test
    fun `rows left empty are dropped when a food is saved`() {
        val messy = pie.copy(
            name = " Pie ",
            prep = listOf(PrepStep("", 5.0)),
            cook = pie.cook.map { it.copy(also = listOf(AltTemp(0.0, 0.0), AltTemp(200.0, 25.0))) } + CookStep("", 0.0),
        )
        assertEquals(pie.copy(cook = pie.cook.map { it.copy(also = listOf(AltTemp(200.0, 25.0))) }), tidied(messy))
    }

    @Test
    fun `an appliance says what it does on one line`() {
        val box = Appliance("Box", setOf(ApplianceJob.MICROWAVE, ApplianceJob.BAKE), trays = 1, last = true)
        assertEquals("Bakes, microwaves. 1 tray, fan. Used last.", applianceText(box))
        assertEquals("5 rings.", applianceText(Appliance("Hob", setOf(ApplianceJob.HOB), rings = 5)))
        assertEquals("Grills.", applianceText(Appliance("Grill", setOf(ApplianceJob.GRILL))))
        assertEquals("Out of use. Its setup is kept.", applianceText(box.copy(off = true)))
    }

    @Test
    fun `a new oven goes in after the ovens, so the others keep their colours, and gets a name of its own`() {
        val drafts = Kitchen().appliances.mapIndexed { i, it -> ApplianceDraft(it, i) }
        assertEquals("Oven 2", drafts.freeName("Oven"))
        assertEquals(listOf("Oven", "Oven 2", "Hob", "Grill", "Microwave"), drafts.adding(Appliance("Oven 2")).map { it.appliance.name })
        assertEquals("Grill 2", drafts.adding(Appliance("Grill 2", setOf(ApplianceJob.GRILL))).last().appliance.name)
    }

    @Test
    fun `tags and older categories are tidied`() {
        assertEquals("quick tea", tagFrom("#Quick   Tea"))
        assertEquals(Course.MAIN, courseOf(Category("m", "Meat", raw = true)))
        assertEquals(Course.EXTRA, courseOf(Category("s", "Sauces and gravy")))
        assertEquals(Course.SIDE, courseOf(null))
    }

    @Test
    fun `a category keeps the icon chosen for it, whatever it's called`() {
        assertEquals(CategoryIcon.CHERRIES, iconOf(Category("a", "Fish", icon = "cherries")))
    }

    @Test
    fun `a category without an icon gets one that suits its name`() {
        mapOf(
            "Meat" to CategoryIcon.STEAK,
            "Chicken" to CategoryIcon.DRUMSTICK,
            "FISH" to CategoryIcon.FISH,
            "Pies and pastry" to CategoryIcon.PIE,
            "Chicken pies" to CategoryIcon.PIE,
            "Potatoes" to CategoryIcon.POTATO,
            "Vegetables" to CategoryIcon.CARROT,
            "Veggies" to CategoryIcon.CARROT,
            "Fruit" to CategoryIcon.APPLE,
            "Sides and stuffing" to CategoryIcon.BOWL,
            "Sauces and gravy" to CategoryIcon.JUG,
            "Desserts" to CategoryIcon.PUDDING,
        ).forEach { (name, icon) -> assertEquals(name, icon, iconOf(Category("a", name))) }
    }

    @Test
    fun `every category in a new kitchen starts with a different icon`() {
        val icons = DEFAULT_SETTINGS.categories.map(::iconOf)
        assertEquals(icons.distinct(), icons)
        assertFalse(CategoryIcon.PLATE in icons)
    }

    @Test
    fun `a category with an unfamiliar name or icon gets a plate`() {
        assertEquals(CategoryIcon.PLATE, iconOf(Category("a", "Tuesdays")))
        assertEquals(CategoryIcon.PLATE, iconOf(Category("a", "Tuesdays", icon = "from-a-newer-version")))
    }

    @Test
    fun `putting categories in a new order leaves their colours alone`() {
        val before = DEFAULT_SETTINGS
        val after = before.withCategories { it.moved(0, 3) }
        assertEquals(listOf("Chicken", "Fish", "Vegetables", "Meat", "Fruit", "Sides"), after.categories.map { it.name })
        before.categories.forEach { old -> assertEquals(old.name, colourOf(old, before), colourOf(after.categories.first { it.id == old.id }, after)) }
    }

    @Test
    fun `the first and last categories can't be moved past the ends`() {
        assertEquals(listOf(1, 2), listOf(1, 2).moved(0, -1))
        assertEquals(listOf(1, 2), listOf(1, 2).moved(1, 2))
    }

    @Test
    fun `a new category gets a colour no other has`() {
        assertFalse(DEFAULT_SETTINGS.unusedColour() in DEFAULT_SETTINGS.categories.map { colourOf(it, DEFAULT_SETTINGS) })
        val full = PlannerSettings(List(10) { Category("$it", "$it") })
        assertEquals("", full.unusedColour())
    }

    @Test
    fun `favourites come first in each part of the meal when planning one`() {
        val kitchen = PlannerSettings(categories = listOf(Category("pies", "Pies"), Category("veg", "Vegetables")))
        val foods = listOf(
            Food("beans", "Beans", "veg"), Food("cheese-pie", "Cheese pie", "pies"),
            Food("leeks", "Leeks", "veg", favourite = true), Food("peas", "Peas", "veg"), Food("pork-pie", "Pork pie", "pies", favourite = true),
        )
        val found = foodsToChoose(PlannerData(kitchen, foods, emptyList()), "")
        assertEquals(listOf("Pork pie", "Cheese pie"), found.getValue(Course.MAIN).map { it.name })
        assertEquals(listOf("Leeks", "Beans", "Peas"), found.getValue(Course.SIDE).map { it.name })
    }
}
