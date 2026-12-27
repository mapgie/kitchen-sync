package com.mapgie.kitchensync.ui.planner

import com.mapgie.kitchensync.data.model.Category
import com.mapgie.kitchensync.data.model.CookStep
import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.Kitchen
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.MethodKind
import com.mapgie.kitchensync.data.model.PlannerData
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.ui.theme.PlannerColors
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt

private val DAY = DateTimeFormatter.ofPattern("EEE d MMM", Locale.UK)

fun plural(n: Int, one: String, many: String) = "$n ${if (n == 1) one else many}"

fun Meal.day(): LocalDate? = runCatching { LocalDate.parse(date) }.getOrNull()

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

/** "For 4 people over 2 days, to Sun 4 Jan", or blank when the meal doesn't say. */
fun sizeText(meal: Meal, kitchen: Kitchen, today: LocalDate): String {
    val people = meal.people ?: kitchen.people
    val days = meal.days
    return listOfNotNull(
        people?.let { "For ${plural(it, "person", "people")}" },
        if (days > 1) {
            val until = meal.day()?.plusDays(days - 1L)?.let { ", to ${it.inSentence(today)}" }.orEmpty()
            "${if (people != null) "over" else "Over"} $days days$until"
        } else {
            null
        },
    ).joinToString(" ")
}

/** What's left over, for the meals list. */
fun extraText(meal: Meal, today: LocalDate): String {
    if (meal.extra == 0) return ""
    val until = meal.day()?.plusDays(2)?.let { ", eat by ${it.inSentence(today)}" }.orEmpty()
    return "Leftovers for ${plural(meal.extra, "more meal", "more meals")}$until"
}

/**
 * How to keep leftovers safely, or null when none are planned. UK Food Standards Agency
 * advice: chill within 1 to 2 hours, eat within 48 hours, reheat once.
 */
fun leftoversText(meal: Meal, today: LocalDate): String? {
    if (meal.days < 2 && meal.extra == 0) return null
    val keep = if (meal.days < 2) 2 else min(meal.days - 1, 2)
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

fun degrees(kitchen: Kitchen) = if (kitchen.fan) "°C fan" else "°C"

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

/** The meal to open Cook on: the next one coming up, or else the latest. [meals] are newest first. */
fun nextMeal(meals: List<Meal>, today: LocalDate): Meal? =
    meals.lastOrNull { meal -> meal.day()?.let { it >= today } == true } ?: meals.firstOrNull()
