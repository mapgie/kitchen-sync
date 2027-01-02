package com.mapgie.kitchensync.engine

import com.mapgie.kitchensync.data.model.Appliance
import com.mapgie.kitchensync.data.model.ApplianceJob
import com.mapgie.kitchensync.data.model.CookStep
import com.mapgie.kitchensync.data.model.FAN_DIFFERENCE
import com.mapgie.kitchensync.data.model.FinishStep
import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.MealItem
import com.mapgie.kitchensync.data.model.MethodKind
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.data.model.PrepStep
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
 *
 * Foods that share an oven but want different temperatures get the one saved in [Meal.ovenTemps], or else
 * the hottest, and new times to suit. The web planner only warns, so MealPlannerParityTest sets [adjustToOven] to false.
 *
 * A meal cooked over two days is planned as the part that [meal] has. See Postpone.kt.
 *
 * Food in [Meal.moves] is taken out of the finished plan and put back at its own time, so nothing else moves for it.
 */
fun planMeal(
    meal: Meal,
    foods: Map<String, Food>,
    settings: PlannerSettings,
    settleTurns: Boolean = true,
    oneJobAtATime: Boolean = true,
    adjustToOven: Boolean = true,
): MealPlan {
    fun plan(part: Meal, its: Map<String, Food>) = planMeal(part, its, settings, settleTurns, oneJobAtATime, adjustToOven)
    meal.finishedIn?.let { return plan(meal.copy(finishedIn = null), foods).without(it.steps) }
    meal.startedIn?.let { return planLeft(meal, it.steps, foods, settings, ::plan) }
    val serve = minuteOfDay(meal.serve)
    // One-off steps go on top of the finished plan, so their times say nothing about the rest of it
    val log = meal.log.filterKeys { !isOneOff(it) }
    val news = mutableMapOf<String, Int>()
    var settled = emptyMap<String, Int>()
    while (true) {
        val plan = MealPlanner(meal.copy(log = news), foods, settings, settled, oneJobAtATime, adjustToOven).plan()
        val planned = plan.jobs.flatMap { job -> job.keys.map { it to job.before } }.toMap()
        val differing = log.filter { (key, time) -> key !in news && planned[key] != nearest(serve - time) }
        val earliest = differing.values.maxOfOrNull { nearest(serve - it) }
            ?: return plan.copy(jobs = plan.jobs.map { job -> job.copy(logged = job.keys.all { it in log }) }).withOneOffs(meal, settings.kitchen)
        val latest = differing.filterValues { nearest(serve - it) == earliest }
        news += latest
        if (settleTurns) settled = plan.turnsWhileCooking(log.keys, moved = latest.keys)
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
        val oven = job.oven ?: job.inside ?: return@flatMap emptyList()
        if (job.kind == JobKind.HEAT) {
            jobs.filter { it.oven == oven }.flatMap { it.keys }
                .mapNotNull { OVEN_JOB.matchEntire(it)?.groupValues?.get(1) }
                .filterNot(::isOneOff).map { food -> "$food-heat$oven" to oven }
        } else {
            job.keys.filter { it in keys }.map { it to oven }
        }
    }.toMap()

/** What each oven that [keys] heat or fill is set to, for [Meal.ovenTemps], so it can't change once it's hot. */
fun MealPlan.ovenTempsOf(keys: List<String>): Map<String, Double> = jobs
    .filter { job -> job.kind in setOf(JobKind.HEAT, JobKind.IN) && job.keys.any { it in keys } }
    .mapNotNull { job -> job.oven?.let(ovens::get) }
    .mapNotNull { oven -> oven.foodTemp?.let { ovenKey(oven.foods) to it } }.toMap()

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

    /** Must cook through, or is big enough to rest, so a hotter oven is no reason to give it less time. */
    val careful get() = raw || rest > 0 || cookThrough
    val cookThrough get() = (food.tags + food.category).any { it in COOK_THROUGH }
}

private class Stage(val step: CookStep, val kind: MethodKind, val minutes: Int, val fit: Fit = Fit.OWN) {
    var start = 0
    var end = 0
    var logged = false

    /** The grill or microwave it uses, by its place in the kitchen, or null when there isn't one. */
    var place: Int? = null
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
    /** What it was laid out with: when it's ready, and any minutes added to its cooking. */
    val ready: Int,
    val extra: Int,
) {
    /** When it goes in, which is what [Meal.moves] says. For food that isn't cooked, when it's ready. */
    val goesIn get() = stages.firstOrNull()?.start ?: cooked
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
    val inside: Int? = null,
) {
    var logged = false
}

/** A stage using something only one food, or one kind of cooking, can have at a time. [oven] is the one it happens in. */
private class Use(val kind: MethodKind, val oven: Int?, val span: Span, val dish: Dish)

private class Draft(val layouts: Map<String, Layout>, val placed: List<Job>)

private class MealPlanner(
    private val meal: Meal,
    foods: Map<String, Food>,
    private val settings: PlannerSettings,
    /** Turns that have their time already, whatever else moves. */
    private val settled: Map<String, Int>,
    private val oneJobAtATime: Boolean,
    private val adjustToOven: Boolean,
) {
    private val kitchen = settings.kitchen
    private val appliances = kitchen.appliances
    private val plate = kitchen.plate
    private val serve = minuteOfDay(meal.serve)
    private val everything = meal.log.mapValues { nearest(serve - it.value) }

    /** What has happened, except to food with a time of its own until that has been put in place: the rest is planned as if it hadn't moved. */
    private var log = everything.filterKeys { key -> FOOD_JOB.matchEntire(key)?.groupValues?.get(1) !in meal.moves }

    /** Heating and prep that stays where it is although other food has moved. */
    private var kept = emptyMap<String, Int>()
    private val bakers = appliances.indices.filter { isUsed(it) && appliances[it].bakes }
    private val manyOvens = appliances.count { it.bakes } > 1
    private val grills = places(ApplianceJob.GRILL)
    private val microwaves = places(ApplianceJob.MICROWAVE)
    private val hobs = places(ApplianceJob.HOB)
    private val warnings = mutableListOf<String>()
    private val dishes = meal.items.mapNotNull { item -> foods[item.food]?.let { dish(it, item) } }
    private val byId = dishes.associateBy { it.id }

    /** The oven each food has been baking in. */
    private val startedIn = ovensDone { key, dish ->
        val step = STAGE_KEY.matchEntire(key)?.groupValues?.get(2)?.toInt()?.let(dish.cook::getOrNull)
        !HEAT_KEY.matches(key) && (step == null || kindOf(step) == MethodKind.OVEN)
    }

    /** The oven that has been heated for each food. */
    private val heatedIn = ovensDone { key, _ -> HEAT_KEY.matches(key) }
    /** Foods that can't go in the oven chosen for them, and that oven. */
    private val moved = mutableListOf<Pair<Dish, Int>>()
    private val trayOf = mutableMapOf<String, Tray>()
    private val trays = groupTrays()
    private val bestTemps = chooseOvens(trays, appliances, bakers, insideUses(), kitchen.preheat)
    private val shared = appliances.indices.map { if (adjustToOven) sharedOven(it) else null }
    private val temps = bestTemps.mapIndexed { n, best -> shared.getOrNull(n)?.using?.temp ?: best?.let { heldTemp(n) ?: it } }

    fun plan(): MealPlan {
        if (dishes.isEmpty()) {
            val ovens = appliances.take(appliances.indexOfLast { it.bakes } + 1).map { PlannedOven(it.name, it.trays, temp = null, it.fan) }
            return MealPlan(emptyList(), emptyList(), ovens, emptyList(), 0, emptyList(), 0, 0, 0, warnings, serve)
        }
        if (trays.any { it.oven == null }) {
            warnings += if (appliances.none { it.bakes }) {
                "Add an oven under Kitchen to plan the oven dishes."
            } else {
                "This meal needs an oven, but none is in use for it."
            }
        }

        // The first pass finds out how late the logged times make us. The second
        // moves everything that hasn't started yet to match.
        var draft = arrange(0)
        val late = max(0, draft.layouts.values.filter { it.dish.id !in meal.moves }.maxOfOrNull(::lateness) ?: 0)
        if (late > 0) draft = arrange(-late)
        val end = -late
        var layouts = draft.layouts

        val jobs = draft.placed.filterTo(mutableListOf()) { it.kind != JobKind.SERVE }
        jobs.forEach { job -> log[job.key]?.let { job.before = it; job.logged = true } }
        bendTurns(jobs, draft)
        if (layouts.keys.any { it in meal.moves }) layouts = putMoved(jobs, layouts)

        val bars = mutableListOf<PlanBar>()
        addPreheating(jobs, bars, layouts)
        val before = addPrep(jobs, bars, layouts)
        addDishBars(jobs, bars, layouts)
        addWarnings(layouts, end)

        val joined = joinTrips(jobs)
        return MealPlan(
            jobs = joined,
            // The chart stops at serving, so food that has been moved past it can't go off the end
            bars = (if (meal.moves.isEmpty()) bars else bars.map { it.copy(to = max(it.to, end)) }).filter { it.from > it.to },
            ovens = appliances.take(appliances.indexOfLast { it.bakes } + 1)
                .mapIndexed { n, o -> PlannedOven(o.name, o.trays, temps[n]?.let { setting(it, n) }, o.fan, bakingIn(n).map { it.first.id }, temps[n], shared[n]) },
            before = before,
            beforeTotal = before.sumOf { it.minutes },
            portions = dishes.mapNotNull { d -> d.share?.let { FoodPortion(d.id, d.name, it) } },
            start = max(joined.maxOfOrNull { it.before } ?: (end + 1), end + 1),
            end = end,
            late = late,
            warnings = warnings.distinct(),
            serve = serve,
            countdowns = countdowns(jobs, layouts),
            times = layouts.mapValues { (id, layout) ->
                FoodTime(
                    layout.dish.name, layout.goesIn, layout.done,
                    was = if (id in meal.moves) draft.layouts.getValue(id).goesIn else null,
                    together = trayOf[id]?.foodIds?.toList() ?: listOf(id),
                )
            },
            bowls = bowls(layouts),
        )
    }

    /**
     * Puts the foods in [Meal.moves] at their own times, with every step of theirs keeping its distance from
     * the others. The rest of [jobs] stays as it is.
     */
    private fun putMoved(jobs: MutableList<Job>, planned: Map<String, Layout>): Map<String, Layout> {
        val still = jobs.toMutableList()
        addPreheating(still, mutableListOf(), planned)
        addPrep(still, mutableListOf(), planned)
        kept = still.filter { it.kind == JobKind.HEAT || it.kind == JobKind.PREP && it.dish?.id !in meal.moves }.associate { it.key to it.before }

        log = everything
        val layouts = planned.mapValues { (id, old) ->
            val time = meal.moves[id]?.let { nearest(serve - it) } ?: return@mapValues old
            lay(old.dish, old.ready - (old.goesIn - time), old.extra).also { new ->
                new.stages.zip(old.stages) { stage, was -> stage.place = was.place }
            }
        }
        layouts.values.filter { it.dish.id in meal.moves }.groupBy { trayOf[it.dish.id] ?: it.dish }.values
            .filter { group -> group.size > 1 && group.any { isLogged(it.dish) } }.forEach(::alignTray)

        val before = jobs.filter { it.dish?.id in meal.moves }.associateBy { it.key }
        jobs.removeAll(before.values.toSet())
        layouts.values.filter { it.dish.id in meal.moves }.flatMap(::jobsOf).forEach { job ->
            val stage = job.stage
            val was = before[job.key]
            val at = log[job.key] ?: settled[job.key]
            // A turn that was nudged to a free minute keeps that nudge, so the food's steps all move by the same amount
            if (at == null && stage != null && was?.stage != null) job.before = was.before - (was.stage.start - stage.start)
            at?.let { job.before = it }
            job.logged = job.key in log
            jobs += job
        }
        return layouts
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
            val chosen = dish.item.oven?.minus(1)?.takeIf { it in appliances.indices }
            val started = startedIn[dish.id]
            val possible = chosen?.takeIf { it in bakers || it == started }
            if (chosen != null && possible == null && appliances[chosen].bakes) moved += dish to chosen
            // Without a choice, food that's been in an oven, or had one heated for it, stays with that one
            (possible ?: tray.oven ?: started ?: heatedIn[dish.id]?.takeIf { it in bakers })?.let { tray.oven = it }
        }
        return trays
    }

    // What an oven is set to when its foods don't agree

    /** The foods that bake in oven [n], each with the step that decides how hot it should be. */
    private fun bakingIn(n: Int): List<Pair<Dish, CookStep>> =
        trays.filter { it.oven == n }.flatMap { tray -> tray.foodIds.mapIndexed { i, id -> byId.getValue(id) to tray.stages[i].step } }

    /** Null when there's nothing to choose, because one temperature is known to work for everything in oven [n]. */
    private fun sharedOven(n: Int): SharedOven? {
        val best = bestTemps[n] ?: return null
        val foods = bakingIn(n)
        val ids = foods.map { it.first.id }
        val going = ids.filter { startedIn[it] == n || heatedIn[it] == n }
        // Once it's hot it stays as it was, even if food has joined or left since
        val hot = heldTemp(n) ?: if (going.isEmpty()) null else meal.ovenTemps[ovenKey(ids)] ?: meal.ovenTemps.entries
            .map { (key, temp) -> key.split("|") to temp }
            .filter { (saved, _) -> ids.containsAll(saved) && saved.any(going::contains) }
            .maxByOrNull { (saved, _) -> saved.size }?.second ?: best
        fun suits(step: CookStep, temp: Double) = step.ovenTemp == temp || step.also.any { it.temp == temp }
        if (foods.all { (_, step) -> suits(step, hot ?: best) }) return null

        val options = foods.map { it.second.ovenTemp }.distinct().sortedDescending()
        val answer = meal.ovenTemps[ovenKey(ids)]?.takeIf { it in options }
        fun option(temp: Double) = SharedTemp(
            temp = temp,
            text = "${setting(temp, n).tidy()}°C${if (appliances[n].fan) " fan" else ""}",
            suits = foods.filter { (_, step) -> step.ovenTemp == temp }.map { it.first.name.lowerFirst() },
            changes = foods.mapNotNull { (dish, step) -> change(dish, step, temp, n) },
        )
        return SharedOven(
            key = ovenKey(ids),
            oven = if (manyOvens) appliances[n].name.lowerFirst() else "the oven",
            foods = foods.mapIndexed { i, (dish, _) -> if (i == 0) dish.name else dish.name.lowerFirst() },
            options = options.map(::option),
            using = option(hot ?: answer ?: options.first()),
            confirmed = answer != null,
            started = hot != null,
        )
    }

    /**
     * What oven [n] has to stay at because a one-off step is in it, or it has been heated for one, as foods have it.
     * The temperature saved as that step was ticked, or the step's own if it was alone in there.
     */
    private fun heldTemp(n: Int): Double? {
        val step = meal.oneOffs.find { it.job == ApplianceJob.BAKE && it.appliance == n && meal.hasHeated(it) }?.takeIf { adjustToOven } ?: return null
        val ids = bakingIn(n).map { it.first.id }
        return meal.ovenTemps[ovenKey(ids)]
            ?: meal.ovenTemps.filterKeys { ids.containsAll(it.split("|")) }.maxByOrNull { (key, _) -> key.split("|").size }?.value
            ?: step.temp?.let { 2 * it - setting(it, n) }
    }

    /** What baking at [temp] in oven [n] does to [dish], or null when that's its own temperature. */
    private fun change(dish: Dish, step: CookStep, temp: Double, n: Int): String? {
        val time = ovenTime(step, dish.weight, temp, dish.careful)
        val usual = stageMinutes(step, dish.weight)
        return "${dish.name}: " + when (time.fit) {
            Fit.OWN -> return null
            Fit.SAVED -> "${minutesText(time.minutes)}, the time saved for ${setting(temp, n).tidy()}°C."
            Fit.ESTIMATE -> (if (time.minutes == usual) "still about ${minutesText(usual)}." else "about ${minutesText(time.minutes)} instead of $usual.") +
                if (temp > step.ovenTemp) " Check early." else ""
            Fit.KEPT -> "still ${minutesText(usual)}, so the middle cooks through. Watch it doesn’t burn."
            Fit.FAR -> "still ${minutesText(usual)}. ${setting(step.ovenTemp, n).tidy()}°C is too different to work out a new time, so watch it."
        }
    }

    /** How long [dish]'s step [i] takes in its oven, and how that was worked out. */
    private fun timeInOven(dish: Dish, i: Int): OvenTime {
        val step = dish.cook[i]
        val temp = trayOf[dish.id]?.oven?.let { temps[it] }
        // Only the last step in the oven decides its temperature, so only that one is made to suit it
        val decides = i == dish.cook.indexOfLast { kindOf(it) == MethodKind.OVEN }
        return if (adjustToOven && decides && temp != null) ovenTime(step, dish.weight, temp, dish.careful) else OvenTime(stageMinutes(step, dish.weight, temp), Fit.OWN)
    }

    // What each appliance is used for

    private fun isUsed(n: Int) = !appliances[n].off && n !in meal.leaveOut

    /** The oven saved for each food, from the keys of the jobs that [counts] accepts. */
    private fun ovensDone(counts: (String, Dish) -> Boolean): Map<String, Int> = meal.ovens.mapNotNull { (key, oven) ->
        val dish = OVEN_JOB.matchEntire(key)?.let { byId[it.groupValues[1]] }
        if (dish != null && oven in appliances.indices && counts(key, dish)) dish.id to oven else null
    }.toMap()

    /** What to set oven [n] to for food that wants [temp], which may have been written for the other kind of oven. */
    private fun setting(temp: Double, n: Int): Double = when {
        temp == 0.0 || appliances[n].fan == kitchen.fan -> temp
        appliances[n].fan -> temp - FAN_DIFFERENCE
        else -> temp + FAN_DIFFERENCE
    }

    /** The appliances this meal can use for [job], best first: ones that would never be needed as an oven, then ones to use last. */
    private fun places(job: ApplianceJob): List<Int> = appliances.indices
        .filter { isUsed(it) && job in appliances[it].does }
        .sortedWith(compareBy<Int> { appliances[it].bakes }.thenBy { appliances[it].last })

    private fun jobFor(kind: MethodKind): ApplianceJob? = when (kind) {
        MethodKind.HOB -> ApplianceJob.HOB
        MethodKind.GRILL -> ApplianceJob.GRILL
        MethodKind.MICROWAVE -> ApplianceJob.MICROWAVE
        else -> null
    }

    private fun placesFor(kind: MethodKind): List<Int>? = when (kind) {
        MethodKind.HOB -> hobs
        MethodKind.GRILL -> grills
        MethodKind.MICROWAVE -> microwaves
        else -> null
    }

    /** Whether food has to be told which one. Any ring on any hob will do. */
    private fun hasChoice(kind: MethodKind) = kind != MethodKind.HOB && (placesFor(kind)?.size ?: 0) > 1

    private fun appliance(stage: Stage): String {
        val name = if (stage.kind == MethodKind.GRILL) "grill" else "microwave"
        return appliance(name, stage.place.takeIf { hasChoice(stage.kind) })
    }

    /** "the grill", or which one when there are more: "the grill in oven 3", or "the small grill" by its own name. */
    private fun appliance(name: String, place: Int?): String {
        val one = place?.let(appliances::get) ?: return "the $name"
        return if (one.bakes || one.does.size > 1) "the $name in ${one.name.lowerFirst()}" else "the ${one.name.lowerFirst()}"
    }

    /** Roughly when a grill or microwave that can only be inside an oven will be used, before anything is placed. */
    private fun insideUses(): List<InsideUse> = if (!oneJobAtATime) emptyList() else dishes.flatMap { dish ->
        val canMove = dish.rest == 0 && dish.cook.none { kindOf(it) == MethodKind.OVEN }
        val slack = if (canMove) max(0, dish.hold - plate) else 0
        var end = plate + dish.rest
        dish.cook.asReversed().mapNotNull { step ->
            val span = Span(end + stageMinutes(step, dish.weight), end)
            end = span.from + 1
            val places = if (kindOf(step) == MethodKind.HOB) emptyList() else placesFor(kindOf(step)).orEmpty()
            if (places.isEmpty() || places.any { !appliances[it].bakes }) null else InsideUse(places, span, slack)
        }
    }

    /** Roughly when food that isn't in [placed] yet will be baking. */
    private fun bakingLater(base: Int, placed: Set<String>): List<Use> = trays.flatMap { tray ->
        val oven = tray.oven ?: return@flatMap emptyList()
        tray.stages.mapIndexedNotNull { i, s ->
            val dish = byId.getValue(tray.foodIds[i])
            val span = Span(base + s.after + timeInOven(dish, dish.cook.indexOfLast { kindOf(it) == MethodKind.OVEN }).minutes, base + s.after)
            if (dish.id in placed) null else Use(MethodKind.OVEN, oven, span, dish)
        }
    }

    /** Picks a grill or microwave for every stage that needs one. Food that has gone in stays where it is. */
    private fun choosePlaces(layouts: List<Layout>, others: List<Use>) {
        val uses = (others + layouts.flatMap(::usesOf).filter { it.kind == MethodKind.OVEN }).toMutableList()
        layouts.forEach { layout ->
            layout.stages.forEachIndexed { i, stage ->
                val places = placesFor(stage.kind)?.takeIf { stage.kind != MethodKind.HOB } ?: return@forEachIndexed
                val done = meal.ovens["${layout.dish.id}-c$i"]
                stage.place = done?.takeIf { it in appliances.indices }
                    ?: places.minByOrNull { trouble(Use(stage.kind, it, Span(stage.start, stage.end), layout.dish), uses) }
                uses += Use(stage.kind, stage.place, Span(stage.start, stage.end), layout.dish)
            }
        }
    }

    /** How bad it would be to add [use] to [others]. Two foods can share a grill if they fit, but nothing else. */
    private fun trouble(use: Use, others: List<Use>): Int {
        val here = others.filter { it.oven == use.oven && it.span.overlaps(use.span) }
        val sameKind = here.count { it.kind == use.kind } * if (use.kind == MethodKind.GRILL) 1 else 10
        val n = use.oven ?: return sameKind
        val isHot = hotSpan(others, n)?.overlaps(use.span) == true
        return sameKind + 10 * here.count { it.kind != use.kind && it.kind != MethodKind.OVEN } + if (isHot) 10 else 0
    }

    private fun usesOf(layout: Layout) = layout.stages.map {
        Use(it.kind, ovenOf(layout.dish, it) ?: it.place, Span(it.start, it.end), layout.dish)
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

    /** The uses of [kind] that share the same one with another food at the same time. */
    private fun sharing(kind: MethodKind, uses: List<Use>): List<Use> {
        val all = uses.filter { it.kind == kind }
        return all.filter { a -> all.any { it !== a && it.oven == a.oven && it.span.overlaps(a.span) } }
    }

    /** How many times two foods need the same thing at once. */
    private fun clashes(uses: List<Use>): Int {
        val microwave = uses.filter { it.kind == MethodKind.MICROWAVE }
        val together = microwave.indices.sumOf { i ->
            microwave.drop(i + 1).count { it.oven == microwave[i].oven && it.span.overlaps(microwave[i].span) }
        }
        if (!oneJobAtATime) return together
        return together + appliances.indices.sumOf { n ->
            bakesDuring(MethodKind.GRILL, uses, n) + bakesDuring(MethodKind.MICROWAVE, uses, n) + grillsWhileMicrowaving(uses, n)
        }
    }

    // Placing the dishes

    private fun ovenOf(dish: Dish, stage: Stage?): Int? =
        if (stage?.kind == MethodKind.OVEN) trayOf[dish.id]?.oven else null

    /** One dish's times when its cooking, or its rest, ends at [ready]. Logged times win. */
    private fun lay(dish: Dish, ready: Int, extra: Int = 0): Layout {
        val stages = dish.cook.mapIndexed { i, step ->
            val kind = kindOf(step)
            val time = if (kind == MethodKind.OVEN) timeInOven(dish, i) else OvenTime(stageMinutes(step, dish.weight), Fit.OWN)
            Stage(step, kind, time.minutes, time.fit)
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
        return Layout(dish, stages, waits, cooked, cooked - dish.rest, begin, ready, extra)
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
                    val others = uses + bakingLater(base, layouts.keys + tried.map { it.dish.id })
                    choosePlaces(tried, others)
                    val jobs = tried.flatMap(::jobsOf)
                    val cost = clashCost(jobs, placed) + offset * .25 + extra * .7 + 25 * clashes(others + tried.flatMap(::usesOf))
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
            if (manyOvens && oven != null) " into ${appliances[oven].name.lowerFirst()}" else " into the oven"
        }
        MethodKind.HOB -> " onto the hob"
        MethodKind.GRILL -> " under ${appliance(stage)}"
        MethodKind.MICROWAVE -> " into ${appliance(stage)}"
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
                inside = if (hasChoice(stage.kind)) stage.place else null,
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
            hasChoice(stage.kind) -> "${into(dish, stage).trim().upperFirst()}."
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
            fitDetail(dish, stage),
            if (first && dish.share != null) "Use ${dish.share.text}." else "",
            step.note,
        )
    }

    /** Says when a time isn't the food's own, because of what else is in the oven. */
    private fun fitDetail(dish: Dish, stage: Stage): String {
        val oven = ovenOf(dish, stage) ?: return ""
        val temp = temps[oven] ?: return ""
        return when (stage.fit) {
            Fit.OWN, Fit.SAVED -> ""
            Fit.ESTIMATE -> "That’s an estimate for ${setting(temp, oven).tidy()}°C, so " + if (temp > stage.step.ovenTemp) "check it early." else "check it’s done."
            Fit.KEPT -> "The oven is hotter than it needs, so watch it doesn’t burn."
            Fit.FAR -> "It’s meant to cook at ${setting(stage.step.ovenTemp, oven).tidy()}°C, so watch it."
        }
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
        dish.cookThrough -> "Check it’s piping hot, with no pink and clear juices."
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
        appliances.forEachIndexed { n, oven ->
            val first = trays.filter { it.oven == n }
                .flatMap { it.foodIds }
                .flatMap { layouts.getValue(it).stages }
                .filter { it.kind == MethodKind.OVEN }
                .maxOfOrNull { it.start } ?: return@forEachIndexed
            val which = if (manyOvens) oven.name.lowerFirst() else "the oven"
            val job = Job(
                key = "heat$n",
                before = first + kitchen.preheat,
                title = "Preheat $which to ${temps[n]?.let { setting(it, n).tidy() }}°C${if (oven.fan) " fan" else ""}",
                detail = (if (shared[n]?.run { confirmed || started } == false) "Check the temperature first, as foods share it. " else "") +
                    "Allow about ${kitchen.preheat} minutes. Put in any trays that need to be hot.",
                kind = JobKind.HEAT,
                oven = n,
            )
            val actual = log[job.key]
            if (actual != null) {
                job.before = actual
                job.logged = true
            } else {
                val inside = layouts.values.flatMap(::usesOf).filter { it.kind != MethodKind.OVEN && it.oven == n && oneJobAtATime }
                job.before = kept[job.key]?.takeIf { it - job.before in 0..6 } ?: job.before + (0..6).minBy { d ->
                    jobs.sumOf { clash(job, it, job.before + d) } + d * .3 + 25 * inside.count { it.span.overlaps(Span(job.before + d, first)) }
                }
            }
            jobs += job
            bars += PlanBar(
                BarGroup.OVEN, n, "Preheat", job.before, min(first, job.before), BarKind.HEAT,
                "${if (manyOvens) oven.name else "Oven"}, preheating",
            )
        }
    }

    /** Fits "alongside" prep into the latest gap before each dish needs it. Returns the prep to do first. */
    private fun addPrep(jobs: MutableList<Job>, bars: MutableList<PlanBar>, layouts: Map<String, Layout>): List<PrepJob> {
        val (alongside, before) = dishes.flatMap { dish ->
            val layout = layouts.getValue(dish.id)
            handsOn(dish).map { (key, p) ->
                val job = PrepJob(key, dish.name, p.what, wholeMinutes(p.minutes), dish.raw, dish.id)
                Triple(dish, job, usedIn(layout, p)?.takeIf { p.later }?.start ?: layout.begin.takeIf { dish.prepWhen == PrepWhen.ALONGSIDE })
            }
        }.partition { (_, _, by) -> by != null }

        alongside
            .map { (dish, prep, by) -> Triple(dish, prep, by ?: 0) }
            .sortedWith(compareBy<Triple<Dish, PrepJob, Int>> { it.third }.thenByDescending { it.second.key })
            .forEach { (dish, prep, by) ->
                val minutes = max(1, prep.minutes)
                val actual = log[prep.key]
                val at = actual ?: kept[prep.key] ?: freeSlot(jobs, by + minutes, minutes, limit = by + 400)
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

    /** The prep that isn't just waiting, by its key. */
    private fun handsOn(dish: Dish) = dish.food.prep.filter { !it.wait }.mapIndexed { n, prep -> "${dish.id}-p$n" to prep }

    /** The stage that uses a bowl. */
    private fun usedIn(layout: Layout, prep: PrepStep): Stage? =
        prep.usedIn?.let(layout.dish.food.cook::getOrNull)?.let { step -> layout.stages.find { it.step === step } }

    private fun bowls(layouts: Map<String, Layout>): List<PlannedBowl> = dishes.flatMap { dish ->
        val layout = layouts.getValue(dish.id)
        handsOn(dish).mapNotNull { (key, prep) ->
            val stage = usedIn(layout, prep)
            prep.bowl?.takeIf { it.isNotEmpty() }?.let { contents ->
                PlannedBowl(
                    0, key, dish.id, dish.name, contents,
                    usedKey = stage?.let { "${dish.id}-c${layout.stages.indexOf(it)}" },
                    intoPan = stage?.kind == MethodKind.HOB,
                    later = prep.later && stage != null,
                    raw = dish.raw,
                )
            }
        }
    }.sortedWith(compareBy({ it.later }, { it.raw })).mapIndexed { i, bowl -> bowl.copy(number = i + 1) }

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
            MethodKind.OVEN -> "in ${if (manyOvens && oven != null) appliances[oven].name.lowerFirst() else "the oven"}"
            MethodKind.HOB -> "on the hob"
            MethodKind.GRILL -> "under ${appliance(stage)}"
            MethodKind.MICROWAVE -> "in ${appliance(stage)}"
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
            val oven = heat.oven?.takeIf { manyOvens }?.let { appliances[it].name } ?: "Oven"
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

        // With times to suit, the shared oven says all this itself
        if (!adjustToOven) trays.forEach { tray ->
            val oven = tray.oven ?: return@forEach
            val temp = temps[oven] ?: return@forEach
            tray.stages.forEachIndexed { i, s ->
                if (s.step.ovenTemp != temp && s.step.also.none { it.temp == temp }) {
                    warnings += "${byId.getValue(tray.foodIds[i]).name} wants ${setting(s.step.ovenTemp, oven).tidy()}°C, but ${appliances[oven].name.lowerFirst()} " +
                        "is at ${setting(temp, oven).tidy()}°C. Its time isn’t adjusted, so watch it."
                }
            }
        }
        appliances.forEachIndexed { n, oven ->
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
        val have = hobs.sumOf { appliances[it].rings }
        if (hobs.isNotEmpty() && rings > have) {
            warnings += "You’d need $rings hob rings at once, and you’ve said you have $have."
        }
        val uses = layouts.values.flatMap(::usesOf)
        val microwaving = uses.filter { it.kind == MethodKind.MICROWAVE }.groupBy({ it.oven }) { it.span }
        if (microwaving.values.any { mostAtOnce(it) > 1 }) warnings += "Two foods want the microwave at the same time."
        appliances.forEachIndexed { n, oven ->
            val name = oven.name.lowerFirst()
            if (bakesDuring(MethodKind.GRILL, uses, n) > 0) warnings += "The grill is inside $name, which is busy when you need to grill."
            if (bakesDuring(MethodKind.MICROWAVE, uses, n) > 0) {
                warnings += "The microwave is inside $name, which is busy when you need to microwave."
            }
            if (grillsWhileMicrowaving(uses, n) > 0) {
                warnings += "The grill and the microwave are both inside $name, and you need them at the same time."
            }
        }
        if (hasChoice(MethodKind.GRILL)) {
            sharing(MethodKind.GRILL, uses).groupBy { it.oven }.forEach { (n, together) ->
                val names = together.map { it.dish.name }.distinct()
                if (names.size > 1) warnings += "${listText(names.mapIndexed { i, s -> if (i > 0) s.lowerFirst() else s })} share ${appliance("grill", n)}. Check they fit."
            }
        }
        listOf(MethodKind.HOB to "hob", MethodKind.GRILL to "grill", MethodKind.MICROWAVE to "microwave").forEach { (kind, name) ->
            // Food that has gone in has found one
            val without = dishes.filter { dish -> dish.cook.indices.any { kindOf(dish.cook[it]) == kind && "${dish.id}-c$it" !in log } }
            if (placesFor(kind).isNullOrEmpty() && without.isNotEmpty()) {
                val names = listText(without.mapIndexed { i, it -> if (i > 0) it.name.lowerFirst() else it.name })
                warnings += "$names ${if (without.size == 1) "needs" else "need"} a $name, " +
                    if (appliances.none { jobFor(kind) in it.does }) "but your kitchen doesn’t have one." else "but none is in use for this meal."
            }
        }
        moved.forEach { (dish, chosen) ->
            val now = trayOf[dish.id]?.oven?.let { " It’s in ${appliances[it].name.lowerFirst()} instead." }.orEmpty()
            warnings += "${dish.name} was set for ${appliances[chosen].name.lowerFirst()}, which isn’t in use for this meal.$now"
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
            val foods = listOfNotNull(first.dish?.id).toMutableList()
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
            job.dish?.id?.takeIf { it !in trip.foods }?.let { trip.foods += it }
            val name = job.dish?.name.orEmpty()
            if (name !in trip.names) trip.names += name
            trip.title = if (job.kind == JobKind.OUT) {
                "${listText(trip.names.mapIndexed { i, n -> if (i > 0) n.lowerFirst() else n }).upperFirst()} out"
            } else {
                "${job.text.upperFirst()}: ${listText(trip.names.map { it.lowerFirst() })}"
            }
            if (job.detail.isNotEmpty() && job.detail !in trip.detail) trip.detail = "${trip.detail} ${job.detail}".trim()
        }
        return trips.map { PlanJob(it.keys, it.first.before, it.title, it.detail, it.first.kind, it.first.oven, it.first.logged, it.first.inside, it.foods) }
    }

    private companion object {
        val COOKING_KEY = Regex("c\\d+|out")
        val STARTED_KEY = Regex("c\\d+|out|w\\d+")
        val STAGE_KEY = Regex("(.+)-c(\\d+)")
        val HEAT_KEY = Regex(".+-heat\\d+")

        /** Everything from putting food in onwards, but not getting it ready. */
        val FOOD_JOB = Regex("(.+)-(?:c\\d+|out|s\\d+(?:-\\d+)?|f\\d+)")
        val HOT_BOXES = setOf(MethodKind.OVEN, MethodKind.GRILL, MethodKind.MICROWAVE)
        const val LONG_WAIT = 5

        /** For cooking that leads straight on to more, such as searing before the oven. */
        const val LONG_STAGE = 10

        /** Jobs that leave the food to get on with it. */
        val TIMED = setOf(JobKind.WAIT, JobKind.IN, JobKind.TURN)
        val OVEN_TRIPS = setOf(JobKind.OUT, JobKind.TURN)
    }
}

/** Tags and categories that must never be served pink. */
private val COOK_THROUGH = setOf("chicken", "turkey", "duck", "pork", "mince", "burger", "burgers", "sausage", "sausages")

internal fun String.lowerFirst() = replaceFirstChar { it.lowercaseChar() }
internal fun String.upperFirst() = replaceFirstChar { it.uppercaseChar() }
private fun minutesText(n: Int) = "$n ${if (n == 1) "minute" else "minutes"}"
private fun sentences(vararg parts: String) = parts.filter { it.isNotEmpty() }.joinToString(" ")
internal fun listText(items: List<String>) =
    if (items.size < 2) items.joinToString("") else "${items.dropLast(1).joinToString(", ")} and ${items.last()}"
