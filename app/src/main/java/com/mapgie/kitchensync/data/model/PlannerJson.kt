package com.mapgie.kitchensync.data.model

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * Reads and writes the JSON the web meal planner uses, both for its export file
 * ("Take your data with you") and for each saved food and meal.
 *
 * The web planner stores blank number fields as "" and leaves out fields older
 * versions didn't have, so every read here is lenient and falls back to the
 * same default the planner uses.
 */
object PlannerJson {

    class NotAPlannerFile(message: String) : Exception(message)

    fun parseExport(text: String): PlannerData {
        val root = runCatching { Json.parseToJsonElement(text) }.getOrNull() as? JsonObject
        if (root == null || root.str("format") != "meal-planner") {
            throw NotAPlannerFile("This isn't a meal planner export.")
        }
        return PlannerData(
            settings = settings(root.obj("settings")),
            foods = root.objects("foods").map(::food),
            meals = root.objects("meals").map(::meal),
        )
    }

    fun export(data: PlannerData): String = PRETTY.encodeToString(
        JsonObject.serializer(),
        buildJsonObject {
            put("format", "meal-planner")
            put("version", 1)
            put("settings", toJson(data.settings))
            put("foods", JsonArray(data.foods.map(::toJson)))
            put("meals", JsonArray(data.meals.map { toJson(it.copy(timers = emptyMap())) }))
        },
    )

    fun food(o: JsonObject) = Food(
        id = o.str("id"),
        name = o.str("name"),
        category = o.str("category"),
        tags = o.list("tags").mapNotNull { it.text() },
        weight = o.positive("weight"),
        prep = o.objects("prep").map { p ->
            PrepStep(
                p.str("what"), p.num("min") ?: 0.0, p.flag("wait"),
                bowl = p.list("bowl").mapNotNull { it.text() }.ifEmpty { null },
                usedIn = p.num("usedIn")?.toInt(),
                later = p.flag("later"),
            )
        },
        cook = o.objects("cook").map { c ->
            CookStep(
                method = c.str("method"),
                minutes = c.num("min") ?: 0.0,
                label = c.str("label"),
                temp = c.str("temp"),
                per100 = c.flag("per100"),
                stay = c.flag("stay"),
                note = c.str("note"),
                also = c.objects("also").map { AltTemp(it.num("temp") ?: 0.0, it.num("min") ?: 0.0) },
            )
        },
        special = o.objects("special").map {
            SpecialStep(it.str("text"), it.num("at")?.roundToInt() ?: 0, specialFrom(it.str("from")), it.num("step")?.toInt())
        },
        finish = o.objects("finish").map { FinishStep(it.str("what"), it.num("min") ?: 0.0) },
        // Rounded down so the plan never keeps food waiting longer than it can.
        hold = o.num("hold")?.let { floor(it).toInt() } ?: 10,
        lasts = o.positive("lasts"),
        feeds = o.positive("feeds"),
        sharesWith = o.str("sharesWith"),
        notes = o.str("notes"),
        basis = o.str("basis").ifEmpty { "pack" },
        favourite = o.flag("favourite"),
    )

    fun meal(o: JsonObject) = Meal(
        id = o.str("id"),
        name = o.str("name"),
        date = o.str("date"),
        serve = o.str("serve").ifEmpty { "16:00" },
        label = o.str("label"),
        prep = prepWhen(o.str("prep")) ?: PrepWhen.BEFORE,
        restIn = restIn(o.str("restIn")),
        people = people(o),
        days = o.positive("days")?.toInt() ?: 1,
        items = o.objects("items").map {
            MealItem(
                food = it.str("food"),
                weight = it.positive("weight"),
                prep = prepWhen(it.str("prep")),
                oven = it.positive("oven")?.toInt(),
            )
        },
        ticks = o.obj("ticks").mapValues { (it.value as? JsonPrimitive)?.content == "true" },
        skips = o.obj("skips").mapValues { (it.value as? JsonPrimitive)?.content == "true" },
        log = o.obj("log").mapNotNull { (key, value) ->
            value.text()?.toDoubleOrNull()?.let { key to it.roundToInt() }
        }.toMap(),
        ovens = o.obj("ovens").mapNotNull { (key, value) -> value.text()?.toIntOrNull()?.let { key to it } }.toMap(),
        leaveOut = o.indexes("leaveOut"),
        ovenTemps = o.obj("ovenTemps").mapNotNull { (key, value) -> value.text()?.toDoubleOrNull()?.let { key to it } }.toMap(),
        extra = o.num("extra")?.toInt() ?: 0,
        favourite = o.flag("favourite"),
        ringBoth = o.flag("ringBoth"),
        timers = o.obj("timers").mapNotNull { (id, timer) -> (timer as? JsonObject)?.let { id to it } }.toMap(),
        tags = o.list("tags").mapNotNull { it.text() },
        oneOffs = o.obj("oneOffs").mapNotNull { (id, value) -> (value as? JsonObject)?.let { oneOff(id, it) } },
        moves = o.obj("moves").mapNotNull { (key, value) -> value.text()?.toDoubleOrNull()?.let { key to it.roundToInt() } }.toMap(),
        postpone = o.flag("postpone"),
        startedIn = otherPart(o.obj("startedIn")),
        finishedIn = otherPart(o.obj("finishedIn")),
    )

    private fun otherPart(o: JsonObject) = o.str("meal").ifEmpty { null }?.let { OtherPart(it, o.str("day"), o.list("steps").mapNotNull { key -> key.text() }.toSet()) }

    private fun oneOff(id: String, o: JsonObject) = OneOff(
        id = id,
        name = o.str("name"),
        minutes = o.positive("min")?.roundToInt() ?: 1,
        job = ApplianceJob.entries.find { it.name.equals(o.str("job"), ignoreCase = true) },
        appliance = o.num("appliance")?.toInt(),
        temp = o.positive("temp"),
        start = o.num("start")?.toInt(),
        ready = o.num("ready")?.toInt(),
    )

    fun settings(o: JsonObject): PlannerSettings {
        val kitchen = o.obj("kitchen")
        return PlannerSettings(
            categories = o.objects("categories").map {
                Category(it.str("id"), it.str("name"), it.flag("raw"), it.str("course"), it.str("colour"), it.str("icon"))
            },
            methods = o.objects("methods").map { CookMethod(it.str("id"), it.str("name"), methodKind(it.str("kind"))) },
            preps = named(o, "preps"),
            finishes = named(o, "finishes"),
            tagGroups = named(o, "tagGroups"),
            tagIn = o.obj("tagIn").mapValues { it.value.text().orEmpty() },
            mealTags = o.objects("mealTags").map { group ->
                MealTagGroup(group.str("id"), group.str("name"), group.objects("tags").map { MealTag(it.str("id"), it.str("name"), it.str("colour")) })
            },
            kitchen = Kitchen(
                appliances = appliances(kitchen),
                plate = kitchen.positive("plate")?.roundToInt() ?: 5,
                preheat = kitchen.positive("preheat")?.roundToInt() ?: 20,
                fan = kitchen.flag("fan"),
                people = people(kitchen),
                restIn = restIn(kitchen.str("restIn")) ?: RestIn.OVEN,
            ),
        )
    }

    fun toJson(food: Food) = buildJsonObject {
        put("id", food.id)
        put("name", food.name)
        put("category", food.category)
        put("tags", strings(food.tags))
        put("weight", numberOrBlank(food.weight))
        put("prep", JsonArray(food.prep.map {
            buildJsonObject {
                put("what", it.what)
                put("min", number(it.minutes))
                put("wait", it.wait)
                it.bowl?.let { bowl -> put("bowl", strings(bowl)) }
                it.usedIn?.let { step -> put("usedIn", step) }
                if (it.later) put("later", true)
            }
        }))
        put("cook", JsonArray(food.cook.map { c ->
            buildJsonObject {
                put("method", c.method)
                put("label", c.label)
                // The web planner compares oven temperatures as numbers, so "180" must not stay text.
                put("temp", c.temp.toDoubleOrNull()?.let(::number) ?: JsonPrimitive(c.temp))
                put("min", number(c.minutes))
                put("per100", c.per100)
                put("stay", c.stay)
                put("note", c.note)
                put("also", JsonArray(c.also.map {
                    buildJsonObject { put("temp", number(it.temp)); put("min", number(it.minutes)) }
                }))
            }
        }))
        put("special", JsonArray(food.special.map {
            buildJsonObject {
                put("text", it.text)
                put("at", it.at)
                put("from", it.from.name.lowercase())
                it.step?.let { step -> put("step", step) }
            }
        }))
        put("finish", JsonArray(food.finish.map {
            buildJsonObject { put("what", it.what); put("min", number(it.minutes)) }
        }))
        put("hold", food.hold)
        put("lasts", numberOrBlank(food.lasts))
        put("feeds", numberOrBlank(food.feeds))
        put("sharesWith", food.sharesWith)
        put("notes", food.notes)
        put("basis", food.basis)
        if (food.favourite) put("favourite", true)
    }

    fun toJson(meal: Meal) = buildJsonObject {
        put("id", meal.id)
        put("name", meal.name)
        put("date", meal.date)
        put("serve", meal.serve)
        // Written even when blank, so taking the label off is saved too
        put("label", meal.label)
        put("prep", meal.prep.name.lowercase())
        put("restIn", meal.restIn?.name?.lowercase().orEmpty())
        putPeople(meal.people)
        put("days", meal.days)
        put("items", itemsJson(meal.items))
        put("ticks", JsonObject(meal.ticks.mapValues { JsonPrimitive(it.value) }))
        if (meal.skips.isNotEmpty()) put("skips", JsonObject(meal.skips.mapValues { JsonPrimitive(it.value) }))
        put("log", JsonObject(meal.log.mapValues { JsonPrimitive(it.value) }))
        if (meal.ovens.isNotEmpty()) put("ovens", JsonObject(meal.ovens.mapValues { JsonPrimitive(it.value) }))
        if (meal.leaveOut.isNotEmpty()) put("leaveOut", indexes(meal.leaveOut))
        if (meal.ovenTemps.isNotEmpty()) put("ovenTemps", numbers(meal.ovenTemps))
        put("extra", meal.extra)
        if (meal.favourite) put("favourite", true)
        if (meal.ringBoth) put("ringBoth", true)
        if (meal.timers.isNotEmpty()) put("timers", JsonObject(meal.timers))
        if (meal.tags.isNotEmpty()) put("tags", strings(meal.tags))
        if (meal.oneOffs.isNotEmpty()) put("oneOffs", oneOffsJson(meal.oneOffs))
        if (meal.moves.isNotEmpty()) put("moves", movesJson(meal.moves))
        if (meal.postpone) put("postpone", true)
        meal.startedIn?.let { put("startedIn", otherPartJson(it)) }
        meal.finishedIn?.let { put("finishedIn", otherPartJson(it)) }
    }

    fun otherPartJson(part: OtherPart) = buildJsonObject { put("meal", part.meal); put("day", part.day); put("steps", strings(part.steps.sorted())) }

    /** Null takes a food's own time away again. */
    fun movesJson(moves: Map<String, Int?>) = JsonObject(moves.mapValues { (_, time) -> time?.let(::JsonPrimitive) ?: JsonNull })

    /** Kept by id, not in a list, so that a step added on each phone at once leaves both. */
    fun oneOffsJson(steps: List<OneOff>) = JsonObject(steps.associate { it.id to toJson(it) })

    /** Blanks are written too, as this is merged with what was saved before. */
    private fun toJson(step: OneOff) = buildJsonObject {
        put("name", step.name)
        put("min", step.minutes)
        put("job", step.job?.name?.lowercase().orEmpty())
        put("appliance", numberOrBlank(step.appliance))
        put("temp", numberOrBlank(step.temp))
        put("start", numberOrBlank(step.start))
        put("ready", numberOrBlank(step.ready))
    }

    /** The parts of a meal its form edits. What has been done, and whether it's a favourite, are left out so saving the form can't undo them. */
    fun planPatch(meal: Meal) = JsonObject(
        // Always with these, as a patch without them couldn't take the last tag off, bring an appliance back go back to ringing on one phone, or turn Postpone off
        toJson(meal) - listOf("id", "ticks", "skips", "log", "ovens", "ovenTemps", "extra", "favourite", "oneOffs", "moves", "timers", "startedIn", "finishedIn") +
            mapOf("tags" to strings(meal.tags), "leaveOut" to indexes(meal.leaveOut), "ringBoth" to JsonPrimitive(meal.ringBoth), "postpone" to JsonPrimitive(meal.postpone)),
    )

    /** What changes in [before] when the kitchen's list does, given the meal [after] that. */
    fun appliancePatch(before: Meal, after: Meal) = buildJsonObject {
        put("items", itemsJson(after.items))
        put("leaveOut", indexes(after.leaveOut))
        put("ovens", JsonObject(before.ovens.mapValues { (key, _) -> after.ovens[key]?.let(::JsonPrimitive) ?: JsonNull }))
        if (after.oneOffs.isNotEmpty()) put("oneOffs", oneOffsJson(after.oneOffs))
    }

    /** A kitchen saved before it was a list of appliances has "ovens", "rings", and where the grill and microwave are. */
    private fun appliances(kitchen: JsonObject): List<Appliance> {
        val fan = kitchen.flag("fan")
        if ("appliances" in kitchen) {
            return kitchen.objects("appliances").map { a ->
                Appliance(
                    name = a.str("name"),
                    does = a.list("does").mapNotNull { job -> ApplianceJob.entries.find { it.name.equals(job.text(), ignoreCase = true) } }.toSet(),
                    trays = a.positive("trays")?.toInt() ?: 2,
                    rings = a.positive("rings")?.toInt() ?: 4,
                    fan = a.flag("fan"),
                    last = a.flag("last"),
                    off = a.flag("off"),
                )
            }
        }
        val inside = mapOf(ApplianceJob.GRILL to kitchen.str("grill").toIntOrNull(), ApplianceJob.MICROWAVE to kitchen.str("microwave").toIntOrNull())
        val ovens = kitchen.objects("ovens").mapIndexed { n, it ->
            Appliance(
                it.str("name"), setOf(ApplianceJob.BAKE) + inside.filterValues { oven -> oven == n }.keys,
                trays = it.positive("trays")?.toInt() ?: 2, fan = fan, last = it.flag("last"),
            )
        }
        val hob = Appliance("Hob", setOf(ApplianceJob.HOB), rings = kitchen.positive("rings")?.toInt() ?: 4)
        val separate = inside.filterValues { it !in ovens.indices }.keys.map { job ->
            Appliance(if (job == ApplianceJob.GRILL) "Grill" else "Microwave", setOf(job))
        }
        return ovens + hob + separate
    }

    /** Also writes the closest thing to it that versions from before the list can read, so they still have a plan. */
    private fun JsonObjectBuilder.putAppliances(appliances: List<Appliance>) {
        put("appliances", JsonArray(appliances.map { a ->
            buildJsonObject {
                put("name", a.name)
                put("does", strings(a.does.sorted().map { it.name.lowercase() }))
                put("trays", a.trays)
                put("rings", a.rings)
                put("fan", a.fan)
                if (a.last) put("last", true)
                if (a.off) put("off", true)
            }
        }))
        val ovens = appliances.take(appliances.indexOfLast { it.bakes } + 1)
        put("ovens", JsonArray(ovens.map { buildJsonObject { put("name", it.name); put("trays", it.trays); if (it.last) put("last", true) } }))
        put("rings", appliances.filter { ApplianceJob.HOB in it.does }.sumOf { it.rings }.takeIf { it > 0 } ?: 4)
        listOf(ApplianceJob.GRILL, ApplianceJob.MICROWAVE).forEach { job ->
            val separate = appliances.any { job in it.does && !it.bakes }
            put(job.name.lowercase(), ovens.indexOfFirst { job in it.does }.takeIf { it >= 0 && !separate }?.toString() ?: "own")
        }
    }

    fun numbers(map: Map<String, Double>) = JsonObject(map.mapValues { number(it.value) })

    private fun indexes(ovens: Collection<Int>) = JsonArray(ovens.sorted().map(::JsonPrimitive))

    /**
     * "people" is adults and children together, as it was before children were counted, so a phone
     * with an older version still makes the right amount.
     */
    private fun JsonObjectBuilder.putPeople(people: People?) {
        val someone = people?.takeIf { it.total > 0 }
        put("people", numberOrBlank(someone?.total))
        put("children", numberOrBlank(someone?.children))
    }

    /** Something saved before children were counted has only adults. */
    private fun people(o: JsonObject): People? = o.positive("people")?.toInt()?.takeIf { it > 0 }?.let { total ->
        val children = (o.num("children")?.toInt() ?: 0).coerceIn(0, total)
        People(total - children, children)
    }

    private fun itemsJson(items: List<MealItem>) = JsonArray(items.map {
        buildJsonObject {
            put("food", it.food)
            put("weight", numberOrBlank(it.weight))
            put("prep", it.prep?.name?.lowercase().orEmpty())
            put("oven", it.oven?.toString().orEmpty())
        }
    })

    fun toJson(settings: PlannerSettings) = buildJsonObject {
        put("categories", JsonArray(settings.categories.map {
            buildJsonObject {
                put("id", it.id)
                put("name", it.name)
                put("raw", it.raw)
                if (it.course.isNotEmpty()) put("course", it.course)
                if (it.colour.isNotEmpty()) put("colour", it.colour)
                if (it.icon.isNotEmpty()) put("icon", it.icon)
            }
        }))
        put("methods", JsonArray(settings.methods.map {
            buildJsonObject { put("id", it.id); put("name", it.name); put("kind", it.kind.name.lowercase()) }
        }))
        put("preps", namedJson(settings.preps))
        put("finishes", namedJson(settings.finishes))
        put("tagGroups", namedJson(settings.tagGroups))
        put("tagIn", JsonObject(settings.tagIn.mapValues { JsonPrimitive(it.value) }))
        if (settings.mealTags.isNotEmpty()) {
            put("mealTags", JsonArray(settings.mealTags.map { group ->
                buildJsonObject {
                    put("id", group.id)
                    put("name", group.name)
                    put("tags", JsonArray(group.tags.map { buildJsonObject { put("id", it.id); put("name", it.name); put("colour", it.colour) } }))
                }
            }))
        }
        put("kitchen", buildJsonObject {
            val k = settings.kitchen
            putAppliances(k.appliances)
            put("plate", k.plate)
            put("preheat", k.preheat)
            put("fan", k.fan)
            putPeople(k.people)
            put("restIn", k.restIn.name.lowercase())
        })
    }

    /**
     * [settings] as JSON, with whatever a newer version of the app put in [saved] that this one can't read.
     * Without it, saving here would wipe that setting on every phone.
     */
    fun toJson(settings: PlannerSettings, saved: JsonObject): JsonObject {
        val understood = toJson(settings(saved))
        val new = toJson(settings)
        fun withUnknown(saved: JsonObject, understood: JsonObject, new: JsonObject) = (saved - understood.keys) + new
        return JsonObject(
            withUnknown(saved, understood, new) +
                ("kitchen" to JsonObject(withUnknown(saved.obj("kitchen"), understood.obj("kitchen"), new.obj("kitchen")))),
        )
    }

    /** Lays [patch] over [base]. Objects merge key by key, so two people's ticks both survive; anything else is replaced. */
    fun merge(base: JsonObject, patch: JsonObject): JsonObject = JsonObject(
        base + patch.mapValues { (key, value) ->
            val old = base[key]
            if (old is JsonObject && value is JsonObject) merge(old, value) else value
        },
    )

    private val PRETTY = Json { prettyPrint = true }

    private fun strings(list: List<String>) = JsonArray(list.map(::JsonPrimitive))

    private fun namedJson(list: List<NamedItem>) = JsonArray(list.map {
        buildJsonObject { put("id", it.id); put("name", it.name); if (it.wait) put("wait", true) }
    })

    /** Whole numbers are written without ".0", as the web planner does. */
    private fun number(n: Double): JsonPrimitive = if (n % 1.0 == 0.0) JsonPrimitive(n.toLong()) else JsonPrimitive(n)

    private fun numberOrBlank(n: Number?): JsonPrimitive = n?.let { number(it.toDouble()) } ?: JsonPrimitive("")

    private fun named(o: JsonObject, key: String) =
        o.objects(key).map { NamedItem(it.str("id"), it.str("name"), it.flag("wait")) }

    private fun methodKind(s: String) =
        MethodKind.entries.find { it.name.equals(s, ignoreCase = true) } ?: MethodKind.OTHER

    private fun prepWhen(s: String) = PrepWhen.entries.find { it.name.equals(s, ignoreCase = true) }

    private fun restIn(s: String) = RestIn.entries.find { it.name.equals(s, ignoreCase = true) }

    private fun specialFrom(s: String) =
        SpecialFrom.entries.find { it.name.equals(s, ignoreCase = true) } ?: SpecialFrom.END

    private fun JsonElement.text(): String? = (this as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content
    private fun JsonObject.str(key: String): String = this[key]?.text().orEmpty()
    private fun JsonObject.num(key: String): Double? = str(key).toDoubleOrNull()
    private fun JsonObject.positive(key: String): Double? = num(key)?.takeIf { it > 0 }
    private fun JsonObject.flag(key: String): Boolean = str(key) == "true"
    private fun JsonObject.list(key: String): List<JsonElement> = (this[key] as? JsonArray).orEmpty()
    private fun JsonObject.indexes(key: String): Set<Int> = list(key).mapNotNull { it.text()?.toIntOrNull() }.toSet()
    private fun JsonObject.objects(key: String): List<JsonObject> = list(key).filterIsInstance<JsonObject>()
    private fun JsonObject.obj(key: String): JsonObject = this[key] as? JsonObject ?: JsonObject(emptyMap())
}
