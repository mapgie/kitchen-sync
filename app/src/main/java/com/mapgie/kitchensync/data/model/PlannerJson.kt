package com.mapgie.kitchensync.data.model

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * Reads the JSON file the web meal planner exports ("Take your data with you").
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
            SpecialStep(it.str("text"), it.num("at")?.roundToInt() ?: 0, specialFrom(it.str("from")))
        },
        finish = o.objects("finish").map { FinishStep(it.str("what"), it.num("min") ?: 0.0) },
        // Rounded down so the plan never keeps food waiting longer than it can.
        hold = o.num("hold")?.let { floor(it).toInt() } ?: 10,
        lasts = o.positive("lasts"),
        feeds = o.positive("feeds"),
        sharesWith = o.str("sharesWith"),
        notes = o.str("notes"),
        basis = o.str("basis").ifEmpty { "pack" },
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
        log = o.obj("log").mapNotNull { (key, value) ->
            value.text()?.toDoubleOrNull()?.let { key to it.roundToInt() }
        }.toMap(),
        extra = o.num("extra")?.toInt() ?: 0,
    )

    fun settings(o: JsonObject): PlannerSettings {
        val kitchen = o.obj("kitchen")
        return PlannerSettings(
            categories = o.objects("categories").map {
                Category(it.str("id"), it.str("name"), it.flag("raw"), it.str("course"), it.str("colour"))
            },
            methods = o.objects("methods").map { CookMethod(it.str("id"), it.str("name"), methodKind(it.str("kind"))) },
            preps = named(o, "preps"),
            finishes = named(o, "finishes"),
            tagGroups = named(o, "tagGroups"),
            tagIn = o.obj("tagIn").mapValues { it.value.text().orEmpty() },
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
