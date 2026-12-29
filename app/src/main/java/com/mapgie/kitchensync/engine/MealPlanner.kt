package com.mapgie.kitchensync.engine

import com.mapgie.kitchensync.data.model.CookStep
import com.mapgie.kitchensync.data.model.FinishStep
import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.MealItem
import com.mapgie.kitchensync.data.model.MethodKind
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.data.model.PrepWhen
import com.mapgie.kitchensync.data.model.RestIn
import com.mapgie.kitchensync.data.model.SpecialFrom
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Works out the timed plan for [meal].
 *
 * Pure: no screen code, no storage and no clock. This is a port of the web meal
 * planner's engine.js, and MealPlannerParityTest holds it to the same answers.
 *
 * Times inside are minutes before serving, so a bigger number is earlier.
 *
 * A step in [Meal.log] has happened and never moves. The plan is only worked out again
 * around the ones that differ from it, earliest first, so a step done on time changes nothing.
 *
 * Once food is cooking, its turns stay where they are when another food's step is done.
 * The web planner moves them, so MealPlannerParityTest sets [settleTurns] to false.
 *
 * An oven with the grill or microwave inside does one job at a time. The web planner only warns
 * about the grill, so MealPlannerParityTest sets [oneJobAtATime] to false.
 */
fun planMeal(
    meal: Meal,
    foods: Map<String, Food>,
    settings: PlannerSettings,
    settleTurns: Boolean = true,
    oneJobAtATime: Boolean = true,
): MealPlan {
    val serve = minuteOfDay(meal.serve)
    val news = mutableMapOf<String, Int>()
    var settled = emptyMap<String, Int>()
    while (true) {
        val plan = MealPlanner(meal.copy(log = news), foods, settings, settled, oneJobAtATime).plan()
        val planned = plan.jobs.flatMap { job -> job.keys.map { it to job.before } }.toMap()
        val differing = meal.log.filter { (key, time) -> key !in news && planned[key] != nearest(serve - time) }
        val earliest = differing.values.maxOfOrNull { nearest(serve - it) }
            ?: return plan.copy(jobs = plan.jobs.map { job -> job.copy(logged = job.keys.all { it in meal.log }) })
        val latest = differing.filterValues { nearest(serve - it) == earliest }
        news += latest
        if (settleTurns) settled = plan.turnsWhileCooking(meal.log.keys, moved = latest.keys)
    }
}

private val COOKING_JOB = Regex("(.+)-(?:c\\d+|out)")

/** Turns of the foods whose cooking has all been started, leaving out any whose cooking has just [moved]. */
private fun MealPlan.turnsWhileCooking(done: Set<String>, moved: Set<String>): Map<String, Int> {
    fun foodOf(key: String) = COOKING_JOB.matchEntire(key)?.groupValues?.get(1)
    val started = jobs.filter { it.kind == JobKind.IN }.flatMap { it.keys }.groupBy(::foodOf)
        .filterValues(done::containsAll).keys - moved.map(::foodOf).toSet()
    return jobs.filter { it.kind == JobKind.TURN }
        .flatMap { job -> job.keys.map { it to job.before } }
        .filter { (key, _) -> OVEN_JOB.matchEntire(key)?.groupValues?.get(1) in started }.toMap()
}

/** A job done in an oven, for one food: put in, turned, taken out, or preheated for. */
private val OVEN_JOB = Regex("(.+)-(?:c\\d+|out|s\\d+(?:-\\d+)?|heat\\d+)")

/**
 * Which oven each of [keys] uses, for [Meal.ovens]. Preheating is saved for every food going
 * into that oven, as "pie-heat0", because the oven is hot for them.
 */
fun MealPlan.ovensOf(keys: List<String>): Map<String, Int> = jobs.filter { job -> job.keys.any { it in keys } }
    .flatMap { job ->
        val oven = job.oven ?: return@flatMap emptyList()
        if (job.kind == JobKind.HEAT) {
            jobs.filter { it.oven == oven }.flatMap { it.keys }
                .mapNotNull { OVEN_JOB.matchEntire(it)?.groupValues?.get(1) }
                .map { food -> "$food-heat$oven" to oven }
        } else {
            job.keys.filter { it in keys }.map { it to oven }
        }
    }.toMap()

/** A food in this meal, with everything about it that doesn't depend on timing. */
private class Dish(
    val food: Food,
    val item: MealItem,
    val weight: Double,
    val share: Portion?,
    val cook: List<CookStep>,
    val rest: Int,
    val restName: String,
    val raw: Boolean,
    /** Quick jobs as it comes out. */
    val onOut: List<FinishStep>,
    /** Quick jobs once it has rested. */
    val afterRest: List<FinishStep>,
    val prepWhen: PrepWhen,
) {
    val id get() = food.id
    val name get() = food.name
    val hold get() = food.hold
}

private class Stage(val step: CookStep, val kind: MethodKind, val minutes: Int) {
    var start = 0
    var end = 0
    var logged = false
}

/** [end] is when the next step is planned. [enough] is when the food has waited as long as it asks for. */
private class Wait(val key: String, val what: String, val start: Int, val end: Int, val enough: Int)

/** Where one dish sits in time. */
private class Layout(
    val dish: Dish,
    val stages: List<Stage>,
    val waits: List<Wait>,
    /** When cooking finishes. */
    var cooked: Int,
    /** When it has rested and can be served. */
    var done: Int,
    /** When the first thing happens to it, not counting hands-on prep. */
    val begin: Int,
) {
    val last get() = stages.lastOrNull()
    /** The longest stage, for special instructions that don't belong to one. */
    val main get() = stages.maxBy { it.start - it.end }
}

private class Job(
    val key: String,
    var before: Int,
    val title: String,
    var detail: String = "",
    val minutes: Int = 1,
    val kind: JobKind = JobKind.DO,
    val dish: Dish? = null,
    val oven: Int? = null,
    /** How far either way it can move to find a free minute. */
    val bends: Int = 0,
    val text: String = "",
    val rests: Boolean = false,
    /** The stage a special instruction is done in. */
    val stage: Stage? = null,
) {
    var logged = false
}

/** A stage using something only one food, or one kind of cooking, can have at a time. [oven] is the one it happens in. */
private class Use(val kind: MethodKind, val oven: Int?, val span: Span)

private class Draft(val layouts: Map<String, Layout>, val placed: List<Job>)

private class MealPlanner(
    private val meal: Meal,
    foods: Map<String, Food>,
    private val settings: PlannerSettings,
    /** Turns that have their time already, whatever else moves. */
    private val settled: Map<String, Int>,
    private val oneJobAtATime: Boolean,
) {
    private val kitchen = settings.kitchen
    private val ovens = kitchen.ovens
    private val plate = kitchen.plate
    private val serve = minuteOfDay(meal.serve)
    private val log = meal.log.mapValues { nearest(serve - it.value) }
    private val doneIn = meal.ovens.filterValues { it in ovens.indices }
        .mapNotNull { (key, oven) -> OVEN_JOB.matchEntire(key)?.let { it.groupValues[1] to oven } }.toMap()
    private val warnings = mutableListOf<String>()
    private val dishes = meal.items.mapNotNull { item -> foods[item.food]?.let { dish(it, item) } }
    private val byId = dishes.associateBy { it.id }
    private val trayOf = mutableMapOf<String, Tray>()
    private val trays = groupTrays()
    private val temps = chooseOvens(trays, ovens, insideUses(), kitchen.preheat)

    fun plan(): MealPlan {
        if (dishes.isEmpty()) {
            return MealPlan(emptyList(), emptyList(), emptyList(), emptyList(), 0, emptyList(), 0, 0, 0, warnings, serve)
        }
        if (trays.isNotEmpty() && ovens.isEmpty()) warnings += "Add an oven under Kitchen to plan the oven dishes."

        // The first pass finds out how late the logged times make us. The second
        // moves everything that hasn't started yet to match.
        var draft = arrange(0)
        val late = max(0, draft.layouts.values.maxOf(::lateness))
        if (late > 0) draft = arrange(-late)
        val end = -late
        val layouts = draft.layouts

        val jobs = draft.placed.filterTo(mutableListOf()) { it.kind != JobKind.SERVE }
        jobs.forEach { job -> log[job.key]?.let { job.before = it; job.logged = true } }
        bendTurns(jobs, draft)

        val bars = mutableListOf<PlanBar>()
        addPreheating(jobs, bars, layouts)
        val before = addPrep(jobs, bars, layouts)
        addDishBars(jobs, bars, layouts)
        addWarnings(layouts, end)

        val joined = joinTrips(jobs)
        return MealPlan(
            jobs = joined,
            bars = bars.filter { it.from > it.to },
            ovens = ovens.mapIndexed { n, o -> PlannedOven(o.name, o.trays, temps[n]) },
            before = before,
            beforeTotal = before.sumOf { it.minutes },
            portions = dishes.mapNotNull { d -> d.share?.let { FoodPortion(d.id, d.name, it) } },
            start = max(joined.maxOfOrNull { it.before } ?: (end + 1), end + 1),
            end = end,
            late = late,
            warnings = warnings.distinct(),
            serve = serve,
            countdowns = countdowns(jobs, layouts),
        )
    }

    // Reading the meal

    private fun kindOf(step: CookStep) = settings.methods.find { it.id == step.method }?.kind ?: MethodKind.OTHER
    private fun methodName(step: CookStep) = settings.methods.find { it.id == step.method }?.name.orEmpty()

    private fun dish(food: Food, item: MealItem): Dish {
        val weight = item.weight ?: food.weight ?: 0.0
        val cook = food.cook.filter { it.method.isNotEmpty() && kindOf(it) != MethodKind.NONE }
        val rest = food.finish.indexOfFirst { it.minutes > 0 }
        if (cook.any { it.per100 } && weight == 0.0) {
            warnings += "${food.name} is timed by weight. Add its weight to get the right time."
        }
        return Dish(
            food = food,
            item = item,
            weight = weight,
            share = portion(food, meal, kitchen),
            cook = cook,
            rest = if (rest < 0) 0 else wholeMinutes(food.finish.sumOf { it.minutes }),
            restName = food.finish.getOrNull(rest)?.what.orEmpty(),
            raw = settings.categories.find { it.id == food.category }?.raw == true,
            onOut = food.finish.filterIndexed { i, f -> f.minutes <= 0 && (rest < 0 || i < rest) },
            afterRest = food.finish.filterIndexed { i, f -> f.minutes <= 0 && rest in 0..<i },
            prepWhen = item.prep ?: meal.prep,
        )
    }

    /** Foods that share a tray go in the same oven and come out together. */
    private fun groupTrays(): List<Tray> {
        val trays = mutableListOf<Tray>()
        dishes.forEach { dish ->
            val n = dish.cook.indexOfLast { kindOf(it) == MethodKind.OVEN }
            if (n < 0) return@forEach

            // Follow "shares with" for up to two steps: the partner, then the partner's own partner.
            val partner = byId[dish.food.sharesWith]?.takeIf { p -> p.cook.any { kindOf(it) == MethodKind.OVEN } }
            val lead = partner ?: dish
            val root = byId[lead.food.sharesWith]?.takeIf { it.id != dish.id }?.id ?: lead.id

            val key = trayOf[root]?.key ?: root
            val tray = trays.find { it.key == key } ?: Tray(key).also { trays += it }
            trayOf[dish.id] = tray
            trayOf.getOrPut(root) { tray }
            tray.foodIds += dish.id
            if (dish.rest > 0) tray.joint = true
            val later = dish.cook.drop(n + 1).sumOf { stageMinutes(it, dish.weight) + 1 }
            tray.stages += TrayStage(dish.cook[n], dish.weight, plate + dish.rest + later)
            val chosen = dish.item.oven?.minus(1)?.takeIf { it in ovens.indices }
            // Without a choice, food that's been in an oven, or had one heated for it, stays with that one
            (chosen ?: tray.oven ?: doneIn[dish.id])?.let { tray.oven = it }
        }
        return trays
    }

    // An oven that's also the grill or microwave

    /** The oven that [kind] happens inside, or null when it has a place of its own. */
    private fun insideOven(kind: MethodKind): Int? = when (kind) {
        MethodKind.GRILL -> kitchen.grillInOven
        MethodKind.MICROWAVE -> kitchen.microwaveInOven
        else -> null
    }?.takeIf { it in ovens.indices }

    /** Roughly when the grill and microwave will be used, if they're inside ovens, before anything is placed. */
    private fun insideUses(): List<InsideUse> = if (!oneJobAtATime) emptyList() else dishes.flatMap { dish ->
        val canMove = dish.rest == 0 && dish.cook.none { kindOf(it) == MethodKind.OVEN }
        val slack = if (canMove) max(0, dish.hold - plate) else 0
        var end = plate + dish.rest
        dish.cook.asReversed().mapNotNull { step ->
            val span = Span(end + stageMinutes(step, dish.weight), end)
            end = span.from + 1
            insideOven(kindOf(step))?.let { InsideUse(it, span, slack) }
        }
    }

    private fun usesOf(layout: Layout) = layout.stages.map {
        Use(it.kind, ovenOf(layout.dish, it) ?: insideOven(it.kind), Span(it.start, it.end))
    }

    /** From the start of preheating until the last food is out. */
    private fun hotSpan(uses: List<Use>, oven: Int): Span? {
        val baking = uses.filter { it.kind == MethodKind.OVEN && it.oven == oven }.ifEmpty { return null }
        return Span(baking.maxOf { it.span.from } + if (oneJobAtATime) kitchen.preheat else 0, baking.minOf { it.span.to })
    }

    /** How many times [kind] is needed inside oven [n] while it's baking or heating up. */
    private fun bakesDuring(kind: MethodKind, uses: List<Use>, n: Int): Int {
        val hot = hotSpan(uses, n) ?: return 0
        return uses.count { it.kind == kind && it.oven == n && hot.overlaps(it.span) }
    }

    private fun grillsWhileMicrowaving(uses: List<Use>, n: Int): Int {
        val inside = uses.filter { it.oven == n }
        return inside.filter { it.kind == MethodKind.GRILL }
            .sumOf { grill -> inside.count { it.kind == MethodKind.MICROWAVE && it.span.overlaps(grill.span) } }
    }

    /** How many times two foods need the same thing at once. */
    private fun clashes(uses: List<Use>): Int {
        val microwave = uses.filter { it.kind == MethodKind.MICROWAVE }
        val together = microwave.indices.sumOf { i -> microwave.drop(i + 1).count { it.span.overlaps(microwave[i].span) } }
        if (!oneJobAtATime) return together
        return together + setOfNotNull(insideOven(MethodKind.GRILL), insideOven(MethodKind.MICROWAVE)).sumOf { n ->
            bakesDuring(MethodKind.GRILL, uses, n) + bakesDuring(MethodKind.MICROWAVE, uses, n) + grillsWhileMicrowaving(uses, n)
        }
    }

    // Placing the dishes

    private fun ovenOf(dish: Dish, stage: Stage?): Int? =
        if (stage?.kind == MethodKind.OVEN) trayOf[dish.id]?.oven else null

    /** One dish's times when its cooking, or its rest, ends at [ready]. Logged times win. */
    private fun lay(dish: Dish, ready: Int, extra: Int = 0): Layout {
        val stages = dish.cook.map { step ->
            val kind = kindOf(step)
            val temp = if (kind == MethodKind.OVEN) trayOf[dish.id]?.oven?.let { temps[it] } else null
            Stage(step, kind, stageMinutes(step, dish.weight, temp))
        }
        var end = ready + dish.rest
        for (i in stages.indices.reversed()) {
            val s = stages[i]
            s.end = end
            s.start = end + s.minutes + if (i == 0) extra else 0
            end = s.start + 1
        }

        // Push logged starts and finishes through the stages after them
        var shifted = false
        stages.forEachIndexed { i, s ->
            val actual = log["${dish.id}-c$i"]
            if (actual != null) {
                s.start = actual
                s.end = actual - s.minutes
                s.logged = true
                shifted = true
            } else if (i > 0 && shifted) {
                val planned = s.start
                s.start = min(s.start, stages[i - 1].end - 1)
                if (planned != s.start) s.end = s.start - s.minutes
            }
        }
        val last = stages.lastOrNull()
        val out = log["${dish.id}-out"]
        if (last != null && out != null) {
            last.end = out
            last.logged = true
        }

        val cooked = last?.end ?: (ready + dish.rest)
        var begin = stages.firstOrNull()?.start ?: (ready + dish.rest)
        val waits = mutableListOf<Wait>()
        dish.food.prep.filter { it.wait && it.minutes > 0 }.withIndex().reversed().forEach { (i, prep) ->
            val key = "${dish.id}-w$i"
            val minutes = wholeMinutes(prep.minutes)
            val start = log[key] ?: (begin + minutes)
            waits.add(0, Wait(key, prep.what, start, begin, enough = start - minutes))
            begin = start
        }
        return Layout(dish, stages, waits, cooked, cooked - dish.rest, begin)
    }

    private fun hasLog(dish: Dish, pattern: Regex) =
        log.keys.any { it.startsWith("${dish.id}-") && pattern.matches(it.substring(dish.id.length + 1)) }

    private fun isLogged(dish: Dish) = hasLog(dish, COOKING_KEY)

    private fun lateness(layout: Layout): Int {
        val dish = layout.dish
        return if (hasLog(dish, STARTED_KEY)) max(0, min(plate, dish.hold) - layout.done) else 0
    }

    /** Places every dish to be ready for serving at [base], keeping jobs out of each other's way. */
    private fun arrange(base: Int): Draft {
        val placed = mutableListOf(Job("serve", base, "", kind = JobKind.SERVE))
        val layouts = mutableMapOf<String, Layout>()
        val uses = mutableListOf<Use>()
        fun target(dish: Dish) = base + min(plate, dish.hold)

        // What has already happened comes first, then the least flexible dishes
        val order = dishes.sortedWith(
            compareByDescending<Dish> { isLogged(it) }
                .thenByDescending { it.rest > 0 }
                .thenBy { it.hold }
                .thenByDescending { it.cook.size },
        )
        for (dish in order) {
            if (dish.id in layouts) continue
            val tray = trayOf[dish.id]?.takeIf { dish.cook.lastOrNull()?.let(::kindOf) == MethodKind.OVEN }
            val group = (tray?.foodIds?.map(byId::getValue) ?: listOf(dish)).filter { it.id !in layouts }
            val logged = group.any(::isLogged)
            val slack = if (dish.rest > 0) 0 else max(0, group.minOf { it.hold } - (target(dish) - base))
            val from = group.minOf(::target)

            var bestCost = Double.POSITIVE_INFINITY
            var best: Pair<List<Layout>, List<Job>>? = null
            for (offset in 0..if (logged && group.size == 1) 0 else slack) {
                for (extra in 0..2) {
                    val tried = group.map { lay(it, from + offset, if (canStretch(it)) extra else 0) }
                    if (group.size > 1 && logged) alignTray(tried)
                    val jobs = tried.flatMap(::jobsOf)
                    val cost = clashCost(jobs, placed) + offset * .25 + extra * .7 + 25 * clashes(uses + tried.flatMap(::usesOf))
                    if (best == null || cost < bestCost - EPSILON) {
                        bestCost = cost
                        best = tried to jobs
                    }
                    if (group.all { it.rest > 0 }) break
                }
            }
            val (chosen, jobs) = checkNotNull(best)
            chosen.forEach { layout ->
                layouts[layout.dish.id] = layout
                uses += usesOf(layout)
            }
            placed += jobs
        }
        return Draft(layouts, placed)
    }

    /** A long, simple oven dish can have a minute or two more without harm. */
    private fun canStretch(dish: Dish): Boolean {
        val step = dish.cook.singleOrNull() ?: return false
        return kindOf(step) == MethodKind.OVEN && !step.per100 && dish.rest == 0 && !dish.raw && step.minutes >= 30
    }

    /** A shared tray stays in until the slowest food on it is done. */
    private fun alignTray(layouts: List<Layout>) {
        val end = layouts.minOf { it.cooked }
        layouts.forEach { layout ->
            val last = layout.last ?: return@forEach
            if (last.end == end || "${layout.dish.id}-out" in log) return@forEach
            if (!last.logged) last.start = end + last.minutes
            last.end = end
            layout.cooked = end
            layout.done = end - layout.dish.rest
        }
    }

    // Turning a layout into jobs

    private fun into(dish: Dish, stage: Stage): String = when (stage.kind) {
        MethodKind.OVEN -> {
            val oven = trayOf[dish.id]?.oven
            if (ovens.size > 1 && oven != null) " into ${ovens[oven].name.lowerFirst()}" else " into the oven"
        }
        MethodKind.HOB -> " onto the hob"
        MethodKind.GRILL -> " under the grill"
        MethodKind.MICROWAVE -> " into the microwave"
        else -> ": ${methodName(stage.step).lowercase()}"
    }

    private fun jobsOf(layout: Layout): List<Job> {
        val dish = layout.dish
        val id = dish.id
        val name = dish.name
        val jobs = mutableListOf<Job>()

        layout.waits.forEach {
            jobs += Job(it.key, it.start, "$name: ${it.what.lowerFirst()}", "For ${minutesText(it.start - it.enough)}.", kind = JobKind.WAIT, dish = dish)
        }
        layout.stages.forEachIndexed { i, stage ->
            val step = stage.step
            jobs += Job(
                key = "$id-c$i",
                before = stage.start,
                title = if (step.label.isNotEmpty()) "${step.label} the ${name.lowerFirst()}" else name + into(dish, stage),
                detail = stageDetail(dish, stage, first = i == 0),
                minutes = if (step.stay) max(1, stage.minutes) else 1,
                kind = JobKind.IN,
                dish = dish,
                oven = ovenOf(dish, stage),
            )
        }
        layout.last?.let { last ->
            addFinish(jobs, layout, last)
            addSpecials(jobs, layout, last)
        }
        dish.afterRest.forEachIndexed { n, finish ->
            jobs += Job("$id-f$n", layout.done - 1 - n, "$name: ${finish.what.lowerFirst()}", minutes = 2, dish = dish)
        }
        if (layout.last == null && layout.waits.isEmpty() && dish.food.prep.isEmpty()) {
            jobs += Job("$id-c0", layout.done, "$name ready to serve", dish = dish)
        }
        return jobs
    }

    private fun stageDetail(dish: Dish, stage: Stage, first: Boolean): String {
        val step = stage.step
        val where = when {
            step.label.isEmpty() -> ""
            stage.kind == MethodKind.OVEN -> "${into(dish, stage).trim().upperFirst()}."
            else -> "Using: ${methodName(step).lowercase()}."
        }
        val heat = when {
            stage.kind == MethodKind.OVEN || step.temp.isEmpty() -> ""
            step.temp.all { it in '0'..'9' } -> " at ${step.temp}°C"
            else -> " at ${step.temp}"
        }
        return sentences(
            where,
            "For ${minutesText(stage.start - stage.end)}$heat.",
            if (first && dish.share != null) "Use ${dish.share.text}." else "",
            step.note,
        )
    }

    /** The job of taking it off the heat, unless you're already standing over it. */
    private fun addFinish(jobs: MutableList<Job>, layout: Layout, last: Stage) {
        val dish = layout.dish
        val name = dish.name
        val tail = dish.onOut.joinToString(". ") { it.what.upperFirst() }
        fun out(title: String, detail: String, rests: Boolean = false) {
            jobs += Job("${dish.id}-out", last.end, title, detail, kind = JobKind.OUT, dish = dish, oven = ovenOf(dish, last), rests = rests)
        }
        when {
            last.kind == MethodKind.HOB && dish.rest == 0 && last.step.stay ->
                if (tail.isNotEmpty()) jobs.last().detail += " Then: ${tail.lowerFirst()}."

            last.kind == MethodKind.OTHER && dish.onOut.isNotEmpty() ->
                out(
                    "$name: ${dish.onOut.first().what.lowerFirst()}",
                    dish.onOut.drop(1).joinToString(". ") { it.what.upperFirst() },
                )

            last.kind == MethodKind.HOB && dish.rest == 0 ->
                out("$name done", (if (tail.isNotEmpty()) "$tail. " else "") + "Keep warm with a lid on.")

            else -> {
                val verb = if (last.kind in HOT_BOXES) " out" else " done"
                val rest = when {
                    dish.rest == 0 -> ""
                    dish.restName.startsWith("rest", ignoreCase = true) -> " to rest"
                    else -> " to ${dish.restName.lowerFirst()}"
                }
                out(name + verb + rest, sentences(if (tail.isNotEmpty()) "$tail." else "", safetyCheck(dish)), rests = dish.rest > 0)
            }
        }
    }

    private fun safetyCheck(dish: Dish): String = when {
        dish.onOut.any { it.what.contains("check", ignoreCase = true) } -> ""
        (dish.food.tags + dish.food.category).any { it in COOK_THROUGH } -> "Check it’s piping hot, with no pink and clear juices."
        dish.raw -> "Check it’s cooked the way you want first."
        else -> ""
    }

    private fun addSpecials(jobs: MutableList<Job>, layout: Layout, last: Stage) {
        val dish = layout.dish
        dish.food.special.forEachIndexed { n, special ->
            val step = special.step?.let(dish.food.cook::getOrNull)
            val own = layout.stages.find { it.step === step }
            val stage = own ?: layout.main
            val length = stage.start - stage.end
            val spread = special.from == SpecialFrom.HALF || special.from == SpecialFrom.TIMES
            val bends = when {
                spread -> min(4, Math.floorDiv(length, 8))
                !dish.raw && special.at > 2 -> 2
                else -> 0
            }
            fun add(before: Int, suffix: String = "") {
                jobs += Job(
                    "${dish.id}-s$n$suffix", before, "${dish.name}: ${special.text.lowerFirst()}",
                    detail = if (own != null && layout.stages.size > 1) "During the ${stepName(own.step)} step." else "",
                    kind = JobKind.TURN, dish = dish, oven = ovenOf(dish, stage), bends = bends, text = special.text, stage = stage,
                )
            }
            when (special.from) {
                SpecialFrom.START -> add(if (own != null) max(own.start - special.at, own.end) else max(layout.stages.first().start - special.at, layout.done))
                SpecialFrom.HALF -> add(stage.end + roundHalfUp(length / 2.0))
                SpecialFrom.END -> add(if (own != null) min(own.end + special.at, own.start) else last.end + special.at)
                SpecialFrom.TIMES -> for (i in 1..min(12, special.at)) {
                    add(stage.start - roundHalfUp(length * i / (special.at + 1.0)), "-$i")
                }
            }
        }
    }

    private fun stepName(step: CookStep) = step.label.ifEmpty { methodName(step) }.lowercase()

    // Keeping jobs apart

    /** [a], done at [at], and [b] are quick jobs at the same oven at the same moment, so the door only opens once. */
    private fun together(a: Job, b: Job, at: Int = a.before) =
        at == b.before && a.oven != null && a.oven == b.oven && a.kind in OVEN_TRIPS && b.kind in OVEN_TRIPS

    /** How badly [a], done at [at], gets in the way of [b]. */
    private fun clash(a: Job, b: Job, at: Int = a.before): Double {
        if (together(a, b, at)) return if (a.kind == b.kind) -.5 else 0.0
        val gap = abs(at - b.before)
        val firstMinutes = if (at >= b.before) a.minutes else b.minutes
        return when {
            gap == 0 -> 12.0
            gap < firstMinutes -> 6.0
            gap == firstMinutes && firstMinutes == 1 -> 1.5
            else -> 0.0
        }
    }

    private fun clashCost(jobs: List<Job>, placed: List<Job>): Double =
        jobs.sumOf { job -> placed.sumOf { clash(job, it) } }

    /** Turning and stirring can move a little to find a free minute. */
    private fun bendTurns(jobs: List<Job>, draft: Draft) {
        jobs.forEach { job -> if (!job.logged) settled[job.key]?.let { job.before = it } }
        jobs.filter { it.bends > 0 && !it.logged && it.key !in settled }.forEach { job ->
            val stage = checkNotNull(job.stage)
            val others = draft.placed.filter { it !== job }
            (-job.bends..job.bends)
                .map { job.before + it }
                .filter { it < stage.start - 3 && it > stage.end + 2 }
                .minByOrNull { at -> others.sumOf { clash(job, it, at) } + abs(at - job.before) * .2 }
                ?.let { job.before = it }
        }
    }

    // The rest of the plan

    private fun addPreheating(jobs: MutableList<Job>, bars: MutableList<PlanBar>, layouts: Map<String, Layout>) {
        ovens.forEachIndexed { n, oven ->
            val first = trays.filter { it.oven == n }
                .flatMap { it.foodIds }
                .flatMap { layouts.getValue(it).stages }
                .filter { it.kind == MethodKind.OVEN }
                .maxOfOrNull { it.start } ?: return@forEachIndexed
            val which = if (ovens.size > 1) oven.name.lowerFirst() else "the oven"
            val job = Job(
                key = "heat$n",
                before = first + kitchen.preheat,
                title = "Preheat $which to ${temps[n]?.tidy()}°C${if (kitchen.fan) " fan" else ""}",
                detail = "Allow about ${kitchen.preheat} minutes. Put in any trays that need to be hot.",
                kind = JobKind.HEAT,
                oven = n,
            )
            val actual = log[job.key]
            if (actual != null) {
                job.before = actual
                job.logged = true
            } else {
                val inside = layouts.values.flatMap(::usesOf).filter { it.kind != MethodKind.OVEN && it.oven == n && oneJobAtATime }
                job.before += (0..6).minBy { d ->
                    jobs.sumOf { clash(job, it, job.before + d) } + d * .3 + 25 * inside.count { it.span.overlaps(Span(job.before + d, first)) }
                }
            }
            jobs += job
            bars += PlanBar(
                BarGroup.OVEN, n, "Preheat", job.before, min(first, job.before), BarKind.HEAT,
                "${if (ovens.size > 1) oven.name else "Oven"}, preheating",
            )
        }
    }

    /** Fits "alongside" prep into the latest gap before each dish needs it. Returns the prep to do first. */
    private fun addPrep(jobs: MutableList<Job>, bars: MutableList<PlanBar>, layouts: Map<String, Layout>): List<PrepJob> {
        val (alongside, before) = dishes.flatMap { dish ->
            dish.food.prep.filter { !it.wait }.mapIndexed { n, p ->
                dish to PrepJob("${dish.id}-p$n", dish.name, p.what, wholeMinutes(p.minutes), dish.raw, dish.id)
            }
        }.partition { (dish, _) -> dish.prepWhen == PrepWhen.ALONGSIDE }

        alongside
            .map { (dish, prep) -> Triple(dish, prep, layouts.getValue(dish.id).begin) }
            .sortedWith(compareBy<Triple<Dish, PrepJob, Int>> { it.third }.thenByDescending { it.second.key })
            .forEach { (dish, prep, by) ->
                val minutes = max(1, prep.minutes)
                val actual = log[prep.key]
                val at = actual ?: freeSlot(jobs, by + minutes, minutes, limit = by + 400)
                jobs += Job(
                    prep.key, at, "${prep.name}: ${prep.what.lowerFirst()}", "Prep, about ${minutesText(minutes)}.",
                    minutes = minutes, kind = JobKind.PREP, dish = dish,
                ).also { it.logged = actual != null }
                bars += PlanBar(
                    BarGroup.PREP, null, prep.name, at, at - minutes, BarKind.PREP,
                    "${prep.name}, ${prep.what.lowerFirst()}", food = dish.id,
                )
            }
        // Raw meat and fish last, so nothing is prepped after them
        return before.map { it.second }.sortedBy { it.raw }
    }

    private fun freeSlot(jobs: List<Job>, from: Int, minutes: Int, limit: Int): Int {
        fun busy(t: Int) = jobs.any {
            it.before in (t - minutes + 1)..t || it.before >= t && it.before - it.minutes < t
        }
        var at = from
        while (busy(at) && at < limit) at++
        return at
    }

    private fun addDishBars(jobs: List<Job>, bars: MutableList<PlanBar>, layouts: Map<String, Layout>) {
        val besideOven = (meal.restIn ?: kitchen.restIn) == RestIn.OVEN
        dishes.forEach { dish ->
            val layout = layouts.getValue(dish.id)
            val inOven = layout.stages.lastOrNull { it.kind == MethodKind.OVEN }
            // Waiting and resting sit on the dish's own oven row, or in a box of their own
            fun side(row: String, from: Int, to: Int, kind: BarKind, what: String) {
                bars += if (besideOven && inOven != null) {
                    PlanBar(BarGroup.OVEN, trayOf[dish.id]?.oven, rowName(dish, inOven), from, to, kind, what, food = dish.id)
                } else {
                    PlanBar(BarGroup.SIDE, null, row, from, to, kind, what, food = dish.id)
                }
            }
            layout.waits.forEach { w ->
                val what = w.what.lowerFirst()
                side("${dish.name}: $what", jobs.first { it.key == w.key }.before, w.end, BarKind.WAIT, "${dish.name}, $what")
            }
            layout.stages.forEach { bars += stageBar(dish, it, jobs) }
            if (dish.rest > 0) {
                side("${dish.name}: rest", layout.cooked, layout.done, BarKind.REST, "${dish.name}, resting")
            }
        }
    }

    private fun rowName(dish: Dish, stage: Stage) =
        dish.name + if (stage.step.label.isNotEmpty()) ": ${stage.step.label.lowerFirst()}" else ""

    private fun stageBar(dish: Dish, stage: Stage, jobs: List<Job>): PlanBar {
        val isOven = stage.kind == MethodKind.OVEN
        val oven = ovenOf(dish, stage)
        val label = stage.step.label.lowerFirst().let { if (it.isEmpty()) "" else "$it " }
        val where = when (stage.kind) {
            MethodKind.OVEN -> "in ${if (ovens.size > 1 && oven != null) ovens[oven].name.lowerFirst() else "the oven"}"
            MethodKind.HOB -> "on the hob"
            MethodKind.GRILL -> "under the grill"
            MethodKind.MICROWAVE -> "in the microwave"
            else -> methodName(stage.step).lowercase()
        }
        return PlanBar(
            group = if (isOven) BarGroup.OVEN else BarGroup.TOP,
            oven = oven,
            row = rowName(dish, stage),
            from = stage.start,
            to = stage.end,
            kind = when (stage.kind) {
                MethodKind.OVEN -> BarKind.OVEN
                MethodKind.HOB -> BarKind.HOB
                MethodKind.GRILL -> BarKind.GRILL
                MethodKind.MICROWAVE -> BarKind.MICROWAVE
                else -> BarKind.OTHER
            },
            what = "${dish.name}, $label$where",
            marks = jobs.filter {
                it.dish === dish && it.kind == JobKind.TURN && (it.oven != null) == isOven &&
                    it.before < stage.start && it.before >= stage.end
            }.map { BarMark(it.before, it.text) },
            food = dish.id,
        )
    }

    // Waits worth a timer

    /** Only for food that's left alone for a while. Steps you stand over, or that lead straight on, need no timer. */
    private fun countdowns(jobs: List<Job>, layouts: Map<String, Layout>): List<Countdown> {
        val cooking = dishes.flatMap { dish ->
            val own = jobs.filter { it.dish === dish && it.kind != JobKind.PREP && !meal.isSkipped(it.key) }
            own.filter { it.kind in TIMED || it.rests }.flatMap { job ->
                val later = own.filter { it.before < job.before }
                val next = later.maxOfOrNull { it.before }
                val layout = layouts.getValue(dish.id)
                val wait = layout.waits.find { it.key == job.key }
                // Started early, so it's done before there's anything to do with it
                val early = wait != null && next != null && wait.enough > next
                val step = Countdown(
                    from = job.key,
                    to = later.filter { it.before == next }.map { it.key },
                    starts = job.before,
                    // A wait lasts as long as the food asks for, however far off the next step is
                    ends = wait?.enough ?: max(next ?: Int.MIN_VALUE, if (job.rests) layout.done else layout.endOf(job)),
                    food = dish.name,
                    overWhen = later.map { it.key },
                    title = if (early) "${job.title} for ${minutesText(job.before - wait.enough)}" else null,
                    detail = if (early) "Next: ${later.first { it.before == next }.title}." else "",
                )
                val isInterrupted = job.kind == JobKind.IN && later.any { it.before == next && it.kind == JobKind.TURN }
                listOfNotNull(step, if (isInterrupted) wholeCook(job, later, layout) else null)
            }
        }
        val heating = jobs.filter { it.kind == JobKind.HEAT }.mapNotNull { heat ->
            // Heated late, food can be due in already. It still waits for the oven.
            val going = jobs.filter {
                it.kind == JobKind.IN && it.oven == heat.oven && (it.before < heat.before || heat.logged && !it.logged)
            }
            val first = going.maxOfOrNull { it.before } ?: return@mapNotNull null
            val keys = going.filter { it.before == first }.map { it.key }
            val oven = heat.oven?.takeIf { ovens.size > 1 }?.let { ovens[it].name } ?: "Oven"
            val names = going.filter { it.key in keys }.mapNotNull { it.dish?.name }.distinct()
            Countdown(
                heat.key, keys, heat.before, heat.before - kitchen.preheat, oven,
                overWhen = going.map { it.key },
                // Not the food going in, because the food may need something else doing first
                title = "$oven hot",
                detail = "For ${listText(names.map { it.lowerFirst() })}.",
            )
        }
        val intoNextStage = jobs.filter { it.kind == JobKind.IN }.mapTo(HashSet()) { it.key }
        return (heating + cooking).filter {
            val followsOn = it.title == null && it.to.any(intoNextStage::contains) && it.from in intoNextStage
            it.starts - it.ends >= if (followsOn) LONG_STAGE else LONG_WAIT
        }
    }

    /** From putting food in to the end of that cooking, whatever is done to it on the way. */
    private fun wholeCook(job: Job, later: List<Job>, layout: Layout): Countdown {
        val after = later.filter { it.kind != JobKind.TURN }
        val next = after.maxOfOrNull { it.before }
        return Countdown(
            from = job.key,
            to = after.filter { it.before == next }.map { it.key },
            starts = job.before,
            ends = max(next ?: Int.MIN_VALUE, layout.endOf(job)),
            food = layout.dish.name,
            overWhen = after.map { it.key },
        )
    }

    /** The plan can leave a minute to move food on, but it's ready to move before that. */
    private fun Layout.endOf(job: Job): Int =
        stages.find { job.before <= it.start && job.before > it.end }?.end
            ?: cooked

    // Things worth knowing before you start

    private fun addWarnings(layouts: Map<String, Layout>, end: Int) {
        fun spans(kind: MethodKind) = dishes.flatMap { d ->
            layouts.getValue(d.id).stages.filter { it.kind == kind }.map { Span(it.start, it.end) }
        }

        trays.forEach { tray ->
            val oven = tray.oven ?: return@forEach
            val temp = temps[oven] ?: return@forEach
            tray.stages.forEachIndexed { i, s ->
                if (s.step.ovenTemp != temp && s.step.also.none { it.temp == temp }) {
                    warnings += "${byId.getValue(tray.foodIds[i]).name} wants ${s.step.temp}°C, but ${ovens[oven].name.lowerFirst()} " +
                        "is at ${temp.tidy()}°C. Its time isn’t adjusted, so watch it."
                }
            }
        }
        ovens.forEachIndexed { n, oven ->
            val spans = trays.filter { it.oven == n }.map { tray ->
                val stages = tray.foodIds.flatMap { layouts.getValue(it).stages }.filter { it.kind == MethodKind.OVEN }
                Span(stages.maxOf { it.start }, stages.minOf { it.end })
            }
            val over = overfullMinutes(spans, oven.trays)
            if (over > 0) {
                warnings += "${oven.name} is over-full for $over ${if (over == 1) "minute" else "minutes"}. " +
                    "You’ve said it holds ${oven.trays} ${if (oven.trays == 1) "tray" else "trays"}."
            }
        }
        val rings = mostAtOnce(spans(MethodKind.HOB))
        if (rings > kitchen.rings) {
            warnings += "You’d need $rings hob rings at once, and you’ve said you have ${kitchen.rings}."
        }
        if (mostAtOnce(spans(MethodKind.MICROWAVE)) > 1) warnings += "Two foods want the microwave at the same time."
        val uses = layouts.values.flatMap(::usesOf)
        val grill = insideOven(MethodKind.GRILL)
        val microwave = insideOven(MethodKind.MICROWAVE)
        if (grill != null && bakesDuring(MethodKind.GRILL, uses, grill) > 0) {
            warnings += "The grill is inside ${ovens[grill].name.lowerFirst()}, which is busy when you need to grill."
        }
        if (microwave != null && bakesDuring(MethodKind.MICROWAVE, uses, microwave) > 0) {
            warnings += "The microwave is inside ${ovens[microwave].name.lowerFirst()}, which is busy when you need to microwave."
        }
        if (microwave != null && grillsWhileMicrowaving(uses, microwave) > 0) {
            warnings += "The grill and the microwave are both inside ${ovens[microwave].name.lowerFirst()}, and you need them at the same time."
        }
        dishes.forEach { dish ->
            val wait = layouts.getValue(dish.id).done - end
            if (dish.cook.isNotEmpty() && dish.rest == 0 && wait > dish.hold + 1) {
                warnings += "${dish.name} will be ready $wait minutes before serving. Keep it warm."
            }
        }
        dishes.forEach { dish ->
            if (dish.share != null && dish.share.share > 1.02) {
                warnings += "${dish.name}: one pack isn’t enough for this meal. You need ${dish.share.text}."
            }
        }
    }

    private fun mostAtOnce(spans: List<Span>): Int =
        spans.maxOfOrNull { s -> spans.count { it.from >= s.from && it.to < s.from } } ?: 0

    /** One trip to the same oven becomes one job. */
    private fun joinTrips(jobs: List<Job>): List<PlanJob> {
        class Trip(val first: Job) {
            val keys = mutableListOf(first.key)
            val names = mutableListOf(first.dish?.name.orEmpty())
            var title = first.title
            var detail = first.detail
        }

        val trips = mutableListOf<Trip>()
        jobs.sortedWith(compareByDescending<Job> { it.before }.thenBy { it.kind == JobKind.OUT }).forEach { job ->
            val trip = if (job.logged || job.rests) null else trips.find { t ->
                val first = t.first
                !first.logged && !first.rests && first.kind == job.kind && together(first, job) &&
                    (job.kind == JobKind.OUT || first.text == job.text)
            }
            if (trip == null) {
                trips += Trip(job)
                return@forEach
            }
            trip.keys += job.key
            val name = job.dish?.name.orEmpty()
            if (name !in trip.names) trip.names += name
            trip.title = if (job.kind == JobKind.OUT) {
                "${listText(trip.names.mapIndexed { i, n -> if (i > 0) n.lowerFirst() else n }).upperFirst()} out"
            } else {
                "${job.text.upperFirst()}: ${listText(trip.names.map { it.lowerFirst() })}"
            }
            if (job.detail.isNotEmpty() && job.detail !in trip.detail) trip.detail = "${trip.detail} ${job.detail}".trim()
        }
        return trips.map { PlanJob(it.keys, it.first.before, it.title, it.detail, it.first.kind, it.first.oven, it.first.logged) }
    }

    private companion object {
        val COOKING_KEY = Regex("c\\d+|out")
        val STARTED_KEY = Regex("c\\d+|out|w\\d+")
        val HOT_BOXES = setOf(MethodKind.OVEN, MethodKind.GRILL, MethodKind.MICROWAVE)
        const val LONG_WAIT = 5

        /** For cooking that leads straight on to more, such as searing before the oven. */
        const val LONG_STAGE = 10

        /** Jobs that leave the food to get on with it. */
        val TIMED = setOf(JobKind.WAIT, JobKind.IN, JobKind.TURN)
        val OVEN_TRIPS = setOf(JobKind.OUT, JobKind.TURN)

        /** Tags and categories that must never be served pink. */
        val COOK_THROUGH = setOf("chicken", "turkey", "duck", "pork", "mince", "burger", "burgers", "sausage", "sausages")
    }
}

private fun String.lowerFirst() = replaceFirstChar { it.lowercaseChar() }
private fun String.upperFirst() = replaceFirstChar { it.uppercaseChar() }
private fun minutesText(n: Int) = "$n ${if (n == 1) "minute" else "minutes"}"
private fun sentences(vararg parts: String) = parts.filter { it.isNotEmpty() }.joinToString(" ")
private fun listText(items: List<String>) =
    if (items.size < 2) items.joinToString("") else "${items.dropLast(1).joinToString(", ")} and ${items.last()}"
