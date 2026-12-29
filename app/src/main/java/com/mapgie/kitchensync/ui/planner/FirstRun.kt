package com.mapgie.kitchensync.ui.planner

import com.mapgie.kitchensync.data.model.Appliance
import com.mapgie.kitchensync.data.model.ApplianceJob
import com.mapgie.kitchensync.data.model.Kitchen
import com.mapgie.kitchensync.data.model.People
import com.mapgie.kitchensync.data.model.PlannerData
import com.mapgie.kitchensync.data.sharing.SharingState

/** Whether to welcome someone. Null while it isn't known yet whether this phone shares a kitchen. */
fun shouldWelcome(data: PlannerData, welcomed: Boolean, sharing: SharingState): Boolean? = when {
    welcomed || !data.nothingSaved || sharing is SharingState.SignedIn -> false
    sharing == SharingState.Loading -> null
    else -> true
}

/** Whether this phone has joined a shared kitchen that hasn't arrived yet. */
fun isFetching(data: PlannerData, sharing: SharingState) =
    data.nothingSaved && sharing is SharingState.SignedIn && sharing.lastShared == null && sharing.problem == null

/** Whether anyone has said what's in the kitchen, rather than leaving it as the app starts it. */
val Kitchen.isSetUp get() = this != Kitchen()

/** What setting up a kitchen opens on: what's there, or an oven and a hob to add to. */
fun Kitchen.toSetUp() = if (isSetUp) this else copy(
    appliances = listOf(Appliance("Oven"), Appliance("Hob", setOf(ApplianceJob.HOB))),
    people = People(adults = 2),
)

/** Takes a new cook's temperatures to be for the kind of oven they have. [Kitchen.fan] stays as it is once there are foods. */
fun Kitchen.withTemperaturesFor(data: PlannerData) =
    if (data.foods.isEmpty()) copy(fan = appliances.firstOrNull { it.bakes }?.fan ?: fan) else this

/** "Oven, Hob. Cooking for 2." */
fun kitchenText(kitchen: Kitchen): String = listOfNotNull(
    kitchen.appliances.joinToString { it.name }.ifEmpty { "No appliances" },
    kitchen.people?.total?.takeIf { it > 0 }?.let { "Cooking for $it" },
).joinToString(". ", postfix = ".")

enum class FirstStep { KITCHEN, FOODS, MEAL }

/** What's left to do before cooking a first meal, in order. */
fun stepsLeft(data: PlannerData): List<FirstStep> = FirstStep.entries.filterNot {
    when (it) {
        FirstStep.KITCHEN -> data.settings.kitchen.isSetUp
        FirstStep.FOODS -> data.foods.isNotEmpty()
        FirstStep.MEAL -> data.meals.isNotEmpty()
    }
}
