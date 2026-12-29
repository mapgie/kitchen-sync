package com.mapgie.kitchensync.engine

import com.mapgie.kitchensync.data.model.PlannerJson
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Holds the Kotlin engine to the web meal planner's answers.
 *
 * Each case in engine/cases.json is made-up food, a meal and settings, with the
 * plan the web planner's engine.js gave for them. A failure here means the app
 * would tell someone to cook at a different time from the web planner.
 */
class MealPlannerParityTest {

    @Test
    fun `every plan matches the web planner's`() {
        val text = checkNotNull(javaClass.getResource("/engine/cases.json")).readText()
        val cases = Json.parseToJsonElement(text).jsonArray
        assert(cases.isNotEmpty())
        cases.forEach { case ->
            val o = case.jsonObject
            assertEquals(o.getValue("name").jsonPrimitive.content, o.getValue("expected").tidied().withoutWaitLengths(), planFor(o).tidied().withoutWaitLengths())
        }
    }
}

/** Plans one case and describes the result the way engine.js does. */
internal fun planFor(case: JsonObject): JsonElement {
    val foods = case.getValue("foods").jsonArray.map { PlannerJson.food(it.jsonObject) }.associateBy { it.id }
    val plan = planMeal(
        PlannerJson.meal(case.getValue("meal").jsonObject),
        foods,
        PlannerJson.settings(case.getValue("settings").jsonObject),
        settleTurns = false,
        oneJobAtATime = false,
        adjustToOven = false,
    )
    return obj(
        "jobs" to JsonArray(plan.jobs.map { j ->
            obj(
                "keys" to JsonArray(j.keys.map(::JsonPrimitive)),
                "b" to JsonPrimitive(j.before),
                "title" to JsonPrimitive(j.title),
                "detail" to JsonPrimitive(j.detail),
                "kind" to JsonPrimitive(j.kind.name.lowercase()),
                "oven" to JsonPrimitive(j.oven),
                "logged" to JsonPrimitive(j.logged),
            )
        }),
        "bars" to JsonArray(plan.bars.map { b ->
            obj(
                "group" to JsonPrimitive(b.group.name.lowercase() + if (b.group == BarGroup.OVEN) b.oven else ""),
                "row" to JsonPrimitive(b.row),
                "from" to JsonPrimitive(b.from),
                "to" to JsonPrimitive(b.to),
                "kind" to JsonPrimitive(b.kind.name.lowercase()),
                "what" to JsonPrimitive(b.what),
                "marks" to JsonArray(b.marks.map { obj("b" to JsonPrimitive(it.before), "text" to JsonPrimitive(it.text)) }),
            )
        }),
        "temps" to JsonArray(plan.ovens.map { JsonPrimitive(it.temp) }),
        "before" to JsonArray(plan.before.map { JsonPrimitive("${it.key} ${it.minutes}") }),
        "beforeTotal" to JsonPrimitive(plan.beforeTotal),
        "portions" to JsonArray(plan.portions.map { JsonPrimitive("${it.food}: ${it.portion.text}") }),
        "start" to JsonPrimitive(plan.start),
        "end" to JsonPrimitive(plan.end),
        "late" to JsonPrimitive(plan.late),
        "warnings" to JsonArray(plan.warnings.map(::JsonPrimitive)),
        "serve" to JsonPrimitive(plan.serve),
    )
}

private fun obj(vararg pairs: Pair<String, JsonElement>) = JsonObject(pairs.toMap())

/**
 * For a wait whose time was changed, the web planner gives the gap until the next step, such as
 * "For -3 minutes." The app gives the food's own minutes, which CookTimersTest checks.
 */
private fun JsonElement.withoutWaitLengths(): JsonElement = JsonObject(jsonObject + ("jobs" to JsonArray(
    jsonObject.getValue("jobs").jsonArray.map { it.jsonObject }.map { job ->
        val isChangedWait = job["kind"]?.jsonPrimitive?.content == "wait" && job["logged"]?.jsonPrimitive?.content == "true"
        if (isChangedWait) JsonObject(job - "detail") else job
    },
)))

/** Makes 180 and 180.0 equal, since JavaScript only has one kind of number. */
internal fun JsonElement.tidied(): JsonElement = when (this) {
    is JsonObject -> JsonObject(mapValues { it.value.tidied() })
    is JsonArray -> JsonArray(map { it.tidied() })
    is JsonNull -> this
    is JsonPrimitive -> if (isString) this else content.toDoubleOrNull()?.let(::JsonPrimitive) ?: this
}
