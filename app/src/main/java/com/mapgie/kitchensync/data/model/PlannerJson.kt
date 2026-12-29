package com.mapgie.kitchensync.data.model

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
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
            put("meals", JsonArray(data.meals.map(::toJson)))
        },
    )

    fun food(o: JsonObject) = Food(
        id = o.str("id"),
        name = o.str("name"),
        category = o.str("category"),
        tags = o.list("tags").mapNotNull { it.text() },
        weight = o.positive("weight"),
        prep = o.objects("prep").map { PrepStep(it.str("what"), it.num("min") ?: 0.0, it.flag("wait")) },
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
        prep = prepWhen(o.str("prep")) ?: PrepWhen.BEFORE,
        restIn = restIn(o.str("restIn")),
        people = o.positive("people")?.toInt(),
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
        extra = o.num("extra")?.toInt() ?: 0,
        favourite = o.flag("favourite"),
        tags = o.list("tags").mapNotNull { it.text() },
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
                ovens = kitchen.objects("ovens").map { Oven(it.str("name"), it.positive("trays")?.toInt() ?: 2) },
                rings = kitchen.positive("rings")?.toInt() ?: 4,
                grillInOven = kitchen.str("grill").toIntOrNull(),
                plate = kitchen.positive("plate")?.roundToInt() ?: 5,
                preheat = kitchen.positive("preheat")?.roundToInt() ?: 20,
                fan = kitchen.flag("fan"),
                people = kitchen.positive("people")?.toInt(),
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
            buildJsonObject { put("what", it.what); put("min", number(it.minutes)); put("wait", it.wait) }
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
        put("prep", meal.prep.name.lowercase())
        put("restIn", meal.restIn?.name?.lowercase().orEmpty())
        put("people", numberOrBlank(meal.people))
        put("days", meal.days)
        put("items", itemsJson(meal.items))
        put("ticks", JsonObject(meal.ticks.mapValues { JsonPrimitive(it.value) }))
        if (meal.skips.isNotEmpty()) put("skips", JsonObject(meal.skips.mapValues { JsonPrimitive(it.value) }))
        put("log", JsonObject(meal.log.mapValues { JsonPrimitive(it.value) }))
        if (meal.ovens.isNotEmpty()) put("ovens", JsonObject(meal.ovens.mapValues { JsonPrimitive(it.value) }))
        put("extra", meal.extra)
        if (meal.favourite) put("favourite", true)
        if (meal.tags.isNotEmpty()) put("tags", strings(meal.tags))
    }

    /** The parts of a meal its form edits. What has been done, and whether it's a favourite, are left out so saving the form can't undo them. */
    fun planPatch(meal: Meal) = JsonObject(
        // Always with its tags, as a patch without them couldn't take the last one off
        toJson(meal) - listOf("id", "ticks", "skips", "log", "ovens", "extra", "favourite") + ("tags" to strings(meal.tags)),
    )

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
            put("ovens", JsonArray(k.ovens.map { buildJsonObject { put("name", it.name); put("trays", it.trays) } }))
            put("rings", k.rings)
            put("grill", k.grillInOven?.toString() ?: "own")
            put("plate", k.plate)
            put("preheat", k.preheat)
            put("fan", k.fan)
            put("people", numberOrBlank(k.people))
            put("restIn", k.restIn.name.lowercase())
        })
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
    private fun JsonObject.objects(key: String): List<JsonObject> = list(key).filterIsInstance<JsonObject>()
    private fun JsonObject.obj(key: String): JsonObject = this[key] as? JsonObject ?: JsonObject(emptyMap())
}
