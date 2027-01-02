package com.mapgie.kitchensync.ui.planner

import com.mapgie.kitchensync.data.model.Appliance
import com.mapgie.kitchensync.data.model.ApplianceJob
import com.mapgie.kitchensync.data.model.Category
import com.mapgie.kitchensync.data.model.CategoryIcon
import com.mapgie.kitchensync.data.model.CookStep
import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.Kitchen
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.MealLabel
import com.mapgie.kitchensync.data.model.MethodKind
import com.mapgie.kitchensync.data.model.OtherPart
import com.mapgie.kitchensync.data.model.People
import com.mapgie.kitchensync.data.model.PlannerData
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.engine.StartNow
import com.mapgie.kitchensync.engine.peopleFor
import com.mapgie.kitchensync.ui.theme.PlannerColors
import com.mapgie.kitchensync.engine.MealPlan
import com.mapgie.kitchensync.engine.begins
import com.mapgie.kitchensync.engine.clockTime
import java.time.format.TextStyle
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt

private val DAY = DateTimeFormatter.ofPattern("EEE d MMM", Locale.UK)

fun plural(n: Int, one: String, many: String) = "$n ${if (n == 1) one else many}"

fun Meal.day(): LocalDate? = runCatching { LocalDate.parse(date) }.getOrNull()

/** Its day is over. One with no date is still to come. */
fun Meal.isPast(today: LocalDate): Boolean = day()?.let { it < today } == true

/** "Today", "Sat 3 Jan" or "No date". */
fun dayText(day: LocalDate?, today: LocalDate): String = when (day) {
    null -> "No date"
    today -> "Today"
    else -> day.format(DAY)
}

private fun LocalDate.inSentence(today: LocalDate) = dayText(this, today).replace("Today", "today")

/** "7 min 30" for seven and a half minutes. */
fun minutesText(n: Double): String {
    val whole = floor(n).toInt()
    val seconds = ((n - whole) * 60).roundToInt()
    return if (seconds > 0) "$whole min $seconds" else "$whole min"
}

fun numberText(n: Double?): String = when {
    n == null -> ""
    n % 1.0 == 0.0 -> n.toLong().toString()
    else -> n.toString()
}

/** "18:00, dinner", or only the time for a meal without a label. */
fun serveText(meal: Meal): String = listOfNotNull(meal.serve, MealLabel.of(meal)?.title?.lowercase()).joinToString(", ")

/** "Over 2 days, to Sun 4 Jan", or blank for a meal eaten in one. */
fun daysText(meal: Meal, today: LocalDate): String {
    if (meal.days <= 1) return ""
    val until = meal.day()?.plusDays(meal.days - 1L)?.let { ", to ${it.inSentence(today)}" }.orEmpty()
    return "Over ${meal.days} days$until"
}

/** "The rest of Fri 1 Jan" or "The rest is on Sat 2 Jan", for a meal cooked over two days. Blank for any other. */
fun otherPartText(meal: Meal, meals: List<Meal>, today: LocalDate): String {
    // Its day may have changed since
    fun day(part: OtherPart) = (meals.find { it.id == part.meal }?.date ?: part.day).let { runCatching { LocalDate.parse(it) }.getOrNull() }
    fun said(day: LocalDate?) = day?.inSentence(today) ?: "another day"
    return listOfNotNull(
        meal.startedIn?.let { "The rest of ${day(it).let { day -> if (day == today) "today’s meal" else said(day) }}" },
        meal.finishedIn?.let { "The rest is ${day(it).let { day -> if (day == today) "today" else "on ${said(day)}" }}" },
    ).joinToString(". ")
}

/** What a meal's card says about when it is, how long that takes, and both [spoken] for a screen reader. */
data class TimesText(val text: String, val spoken: String, val length: String? = null)

/**
 * "17:00 → 19:19" and "2h19": the first step, as Cook has it at the top, to serving. One that starts on an earlier
 * day than it's served names that day, and one with nothing to time only says when it's served.
 */
fun timesText(meal: Meal, plan: MealPlan, today: LocalDate): TimesText {
    val isToday = meal.day() == today
    if (meal.finishedIn != null) return stoppedText(meal, plan, isToday)
    val length = plan.begins(meal)?.takeIf { it > 0 }
        ?: return "${if (isToday) "Today, serve" else "Serve"} at ${meal.serve}".let { TimesText(it, it) }
    val start = clockTime(plan.serve, length)
    val (hours, minutes) = length / 60 to length % 60
    val short = shortLength(length)
    val long = listOfNotNull(plural(hours, "hour", "hours").takeIf { hours > 0 }, plural(minutes, "minute", "minutes").takeIf { minutes > 0 }).joinToString(" ")

    val daysBefore = -Math.floorDiv(plan.serve - length, 24 * 60)
    if (daysBefore > 0) {
        val day = meal.day()?.minusDays(daysBefore.toLong())?.dayOfWeek
        val brief = day?.getDisplayName(TextStyle.SHORT, Locale.UK) ?: "Day before,"
        val full = day?.getDisplayName(TextStyle.FULL, Locale.UK) ?: "the day before"
        return TimesText("$brief $start → ${meal.serve}", "Start $full $start, serve ${meal.serve}, $long", short)
    }
    val lead = if (isToday) "Today, " else ""
    return TimesText("$lead$start → ${meal.serve}", "${if (isToday) "Today, start" else "Start"} $start, serve ${meal.serve}, $long", short)
}

/** "2h19", or "45 min". */
private fun shortLength(minutes: Int) =
    if (minutes < 60) "$minutes min" else "${minutes / 60}h" + if (minutes % 60 == 0) "" else "%02d".format(Locale.ROOT, minutes % 60)

/** When the first part of a meal began and was left. It wasn't served. */
private fun stoppedText(meal: Meal, plan: MealPlan, isToday: Boolean): TimesText {
    val begins = plan.begins(meal) ?: return TimesText("Prep done", "Prep done")
    val (start, stop) = clockTime(plan.serve, begins) to clockTime(plan.serve, plan.end)
    val length = (begins - plan.end).takeIf { it > 0 }
    return TimesText("${if (isToday) "Today, " else ""}$start → $stop", "${if (isToday) "Today, started" else "Started"} $start, stopped $stop", length?.let(::shortLength))
}

/** "3 adults, 2 children", leaving out whichever there are none of. */
fun peopleText(people: People): String = listOfNotNull(
    plural(people.adults, "adult", "adults").takeIf { people.adults > 0 },
    plural(people.children, "child", "children").takeIf { people.children > 0 },
).joinToString(", ")

/** The line on the meal form that opens to change who it's for and how many days it lasts. */
fun servingText(meal: Meal, kitchen: Kitchen): String = listOfNotNull(
    peopleFor(meal, kitchen)?.let(::peopleText),
    plural(meal.days, "day", "days").takeIf { meal.days > 1 },
).joinToString(", ").ifEmpty { "How many people and days" }

/** "For 3 adults, 2 children over 2 days, to Sun 4 Jan", or blank when the meal doesn't say. */
fun sizeText(meal: Meal, kitchen: Kitchen, today: LocalDate): String {
    val people = peopleFor(meal, kitchen)
    val days = daysText(meal, today)
    return if (people == null) days else "For ${peopleText(people)} ${days.replaceFirst("Over", "over")}".trim()
}

private val TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)

/** What starting now would mean, said before it's done. */
fun startNowText(start: StartNow, today: LocalDate): String = listOfNotNull(
    if (start.prep > 0) {
        "About ${plural(start.prep, "minute", "minutes")} of prep first, then the first step at ${start.firstStep.format(TIME)}."
    } else {
        "The first step will be now, at ${start.firstStep.format(TIME)}."
    },
    "Ready to serve at ${start.serve.format(TIME)}${if (start.serve.toLocalDate() == today) "" else " tomorrow"}.",
    "The last time you cooked this stays in your meals.".takeIf { start.again },
).joinToString(" ")

/** Said once a meal to make again is in the list. */
fun addedText(day: LocalDate, serve: String, today: LocalDate): String = "Added for ${day.inSentence(today)} at $serve."

/** "Peas, Chips and 3 more": as many of [names] as [fits] allows, or all of them if they do. */
fun shortList(names: List<String>, fits: (String) -> Boolean): String {
    val all = names.joinToString(", ")
    if (names.size < 2 || fits(all)) return all
    return (names.size - 1 downTo 1).map { "${names.take(it).joinToString(", ")} and ${names.size - it} more" }.let { it.find(fits) ?: it.last() }
}

/**
 * How to keep leftovers safely, or null when it isn't cooked to last more than a day. UK Food Standards Agency
 * advice: chill within 1 to 2 hours, eat within 48 hours, reheat once.
 */
fun leftoversText(meal: Meal, today: LocalDate): String? {
    if (meal.days < 2) return null
    val keep = min(meal.days - 1, 2)
    val last = meal.day()?.plusDays(keep.toLong())?.inSentence(today) ?: "two days later"
    val freeze = if (meal.days > 3) ", and freeze what you’re keeping for later than that" else ""
    return "Cool, cover and get them into the fridge within 1 to 2 hours. Eat by $last$freeze. " +
        "Eat rice within 24 hours. Reheat once only, until steaming hot."
}

/** One stage of a food in a few words, such as "Sear, hob 4 min". */
data class StageLine(val kind: MethodKind?, val text: String)

fun stageLines(food: Food, settings: PlannerSettings): List<StageLine> {
    val cooking = food.cook.mapNotNull { step ->
        val method = settings.methods.find { it.id == step.method }
        val kind = method?.kind ?: MethodKind.OTHER
        if (kind == MethodKind.NONE) return@mapNotNull null
        val name = method?.name ?: "No method"
        val title = if (step.label.isNotEmpty() && kind != MethodKind.OTHER) "${step.label}, ${name.lowercase()}" else name
        val heat = if (kind == MethodKind.OVEN && step.temp.isNotEmpty()) " ${step.temp}${degrees(settings.kitchen)}" else ""
        StageLine(kind, "$title$heat ${minutesText(step.minutes)}${if (step.per100) " per 100g" else ""}")
    }
    val resting = food.finish.filter { it.minutes > 0 }.map { StageLine(null, "${it.what} ${minutesText(it.minutes)}") }
    return (cooking + resting).ifEmpty { listOf(StageLine(MethodKind.NONE, "No cooking")) }
}

/** The cooking steps an instruction can belong to, by place: "Step 1: Microwave", "Step 2: Sear, hob". */
fun stepChoices(food: Food, settings: PlannerSettings): List<Pair<Int, String>> =
    food.cook.withIndex().filter { (_, step) -> step.method.isNotEmpty() && step.kind(settings) != MethodKind.NONE }
        .map { (i, step) ->
            val method = settings.methods.find { it.id == step.method }?.name ?: "No method"
            i to "Step ${i + 1}: " + if (step.label.isNotEmpty()) "${step.label}, ${method.lowercase()}" else method
        }

fun degrees(kitchen: Kitchen) = degrees(kitchen.fan)

fun degrees(fan: Boolean) = if (fan) "°C fan" else "°C"

/** What an appliance does and how it's set up, on one line: "Bakes, grills and microwaves. 1 tray, fan. Used last." */
fun applianceText(appliance: Appliance): String {
    if (appliance.off) return "Out of use. Its setup is kept."
    val jobs = ApplianceJob.entries.filter { it in appliance.does }.mapNotNull {
        when (it) {
            ApplianceJob.BAKE -> "bakes"
            ApplianceJob.GRILL -> "grills"
            ApplianceJob.MICROWAVE -> "microwaves"
            ApplianceJob.HOB -> null // Its rings say it
        }
    }
    val details = buildList {
        if (appliance.bakes) add(if (appliance.trays == 1) "1 tray" else "${appliance.trays} trays")
        if (appliance.bakes) add(if (appliance.fan) "fan" else "no fan")
        if (ApplianceJob.HOB in appliance.does) add(if (appliance.rings == 1) "1 ring" else "${appliance.rings} rings")
    }
    return listOf(
        if (appliance.does.isEmpty()) "Not used for anything yet" else jobs.joinToString(", ").replaceFirstChar { it.uppercaseChar() },
        details.joinToString(", ").replaceFirstChar { it.uppercaseChar() },
        if (appliance.last && appliance.bakes) "Used last" else "",
    ).filter { it.isNotEmpty() }.joinToString(". ", postfix = ".")
}

fun CookStep.kind(settings: PlannerSettings) =
    settings.methods.find { it.id == method }?.kind ?: MethodKind.OTHER

enum class Course(val id: String, val title: String) {
    MAIN("main", "Mains"),
    SIDE("side", "Sides"),
    EXTRA("extra", "Sauces and extras"),
    DESSERT("dessert", "Desserts"),
}

private val MAIN = Regex("pie|pastry|main", RegexOption.IGNORE_CASE)
private val EXTRA = Regex("sauce|grav|dip", RegexOption.IGNORE_CASE)
private val DESSERT = Regex("dessert|pudding|fruit|cake", RegexOption.IGNORE_CASE)

/** The part of the meal a category belongs to. Older categories don't say, so it's worked out from the name. */
fun courseOf(category: Category?): Course = when {
    category == null -> Course.SIDE
    category.course.isNotEmpty() -> Course.entries.find { it.id == category.course } ?: Course.SIDE
    category.raw || MAIN in category.name -> Course.MAIN
    EXTRA in category.name -> Course.EXTRA
    DESSERT in category.name -> Course.DESSERT
    else -> Course.SIDE
}

/** The colour name saved with a category, or one from its place in the list. */
fun colourOf(category: Category, settings: PlannerSettings): String {
    val names = PlannerColors.categories.keys.toList()
    return category.colour.takeIf { it in names }
        ?: names[settings.categories.indexOfFirst { it.id == category.id }.coerceAtLeast(0) % names.size]
}

/** A colour no category has yet, or blank when they're all taken. */
fun PlannerSettings.unusedColour(): String =
    (PlannerColors.categories.keys - categories.map { colourOf(it, this) }.toSet()).firstOrNull().orEmpty()

/**
 * These settings with the categories changed. Each one's colour is saved first, because
 * a colour that comes from its place in the list would change when that place does.
 */
fun PlannerSettings.withCategories(change: (List<Category>) -> List<Category>): PlannerSettings =
    copy(categories = change(categories.map { it.copy(colour = colourOf(it, this)) }))

/** This list with one item in a new place. Nothing moves if either place isn't in the list. */
fun <T> List<T>.moved(from: Int, to: Int): List<T> =
    if (from !in indices || to !in indices) this else toMutableList().apply { add(to, removeAt(from)) }

/** The icon saved with a category, or else one that suits its name. */
fun iconOf(category: Category): CategoryIcon =
    CategoryIcon.entries.find { it.id == category.icon }
        ?: NAMED_ICONS.firstOrNull { (words, _) -> words in category.name }?.second
        ?: CategoryIcon.PLATE

/** The start of a word in a category's name, so "egg" isn't found in "veggies". The first match wins, so a chicken pie is a pie. */
private val NAMED_ICONS = listOf(
    "pies?\\b|pastry|pastries|quiche|tart" to CategoryIcon.PIE,
    "pizza" to CategoryIcon.PIZZA,
    "sauce|grav(y|ies)|dips?\\b|dressing|condiment" to CategoryIcon.JUG,
    "soup|stew|casserole|curr(y|ies)|slow cook" to CategoryIcon.POT,
    "sausage|hot dog|frankfurter" to CategoryIcon.SAUSAGE,
    "cupcake|cakes?\\b|bak(ing|es)\\b|biscuit|cookie|muffin" to CategoryIcon.CUPCAKE,
    "dessert|pudding|sweets?\\b|treat|ice cream" to CategoryIcon.PUDDING,
    "chicken|poultry|turkey|duck|goose" to CategoryIcon.DRUMSTICK,
    "prawn|shrimp|shellfish|seafood" to CategoryIcon.PRAWN,
    "fish|salmon|cod\\b|tuna" to CategoryIcon.FISH,
    "meat|beef|steak|pork|lamb|ham\\b|gammon|bacon|roast|joint" to CategoryIcon.STEAK,
    "potato|chips?\\b|fries|wedges" to CategoryIcon.POTATO,
    "mushroom" to CategoryIcon.MUSHROOM,
    "salad|lettuce|greens?\\b|herb" to CategoryIcon.LEAF,
    "peas?\\b|beans?\\b|pulses|lentil" to CategoryIcon.PEAS,
    "veg|carrot" to CategoryIcon.CARROT,
    "berr(y|ies)|cherr(y|ies)" to CategoryIcon.CHERRIES,
    "fruit|apple" to CategoryIcon.APPLE,
    "eggs?\\b|breakfast" to CategoryIcon.EGG,
    "cheese|dairy" to CategoryIcon.CHEESE,
    "bread|toast|sandwich|rolls?\\b" to CategoryIcon.BREAD,
    "pasta|noodle|spaghetti" to CategoryIcon.NOODLES,
    "seasoning|spice|salt" to CategoryIcon.SHAKER,
    "sides?\\b|stuffing|rice|grain|couscous" to CategoryIcon.BOWL,
).map { (words, icon) -> Regex("\\b($words)", RegexOption.IGNORE_CASE) to icon }

private operator fun Regex.contains(text: String) = containsMatchIn(text)

/** Every tag with how many foods have it, most used first. */
fun tagCounts(data: PlannerData): List<Pair<String, Int>> {
    val counts = data.foods.flatMap { it.tags }.groupingBy { it }.eachCount()
    return (counts.keys + data.settings.tagIn.keys).map { it to (counts[it] ?: 0) }
        .sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first })
}

/** Tidies what someone typed into a tag. */
fun tagFrom(text: String): String =
    text.lowercase().replace(Regex("[#,]"), " ").replace(Regex("\\s+"), " ").trim().take(30)

fun Food.matches(query: String, settings: PlannerSettings): Boolean {
    val q = query.lowercase().trim()
    return q.isEmpty() || q in name.lowercase() || tags.any { q in it } ||
        settings.categories.find { it.id == category }?.name?.lowercase()?.contains(q) == true
}

/** The foods to offer when planning a meal, by the part of the meal they're for, with favourites first in each. */
fun foodsToChoose(data: PlannerData, query: String): Map<Course, List<Food>> =
    data.foods.filter { it.matches(query, data.settings) }
        .sortedByDescending { it.favourite }
        .groupBy { food -> courseOf(data.settings.categories.find { it.id == food.category }) }

/** The meal to open Cook on: the next one coming up, or else the latest. [meals] are newest first. */
fun nextMeal(meals: List<Meal>, today: LocalDate): Meal? =
    // Not one that's been left for another day, unless it's the only one
    meals.lastOrNull { meal -> meal.finishedIn == null && meal.day()?.let { it >= today } == true }
        ?: meals.firstOrNull { it.finishedIn == null } ?: meals.firstOrNull()

/** The Meals screen's sections. Today's meals and [upcoming] are soonest first, and [past] is newest first. */
data class MealSections(val today: List<Meal>, val upcoming: List<Meal>, val past: List<Meal>)

/**
 * A meal is today's until the day is over, even once it's been served. One with no date
 * is still to come, after those that have one. [meals] are newest first.
 */
fun mealSections(meals: List<Meal>, today: LocalDate): MealSections {
    val (past, current) = meals.partition { it.isPast(today) }
    val (now, later) = current.sortedWith(compareBy({ it.day() ?: LocalDate.MAX }, { it.serve })).partition { it.day() == today }
    return MealSections(now, later, past)
}
