package com.mapgie.kitchensync.ui.planner

import com.mapgie.kitchensync.data.model.Appliance
import com.mapgie.kitchensync.data.model.ApplianceJob
import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.Kitchen
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.People
import com.mapgie.kitchensync.data.model.PlannerData
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.data.sharing.SharingState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

class FirstRunTest {

    private val empty = PlannerData(PlannerSettings(), emptyList(), emptyList(), nothingSaved = true)
    private val food = Food("peas", "Peas")
    private fun with(kitchen: Kitchen = Kitchen(), foods: List<Food> = emptyList(), meals: List<Meal> = emptyList()) =
        PlannerData(PlannerSettings(kitchen = kitchen), foods, meals)

    @Test
    fun `only a phone with nothing saved, that hasn't skipped it, is welcomed`() {
        assertEquals(true, shouldWelcome(empty, welcomed = false, SharingState.SignedOut))
        assertEquals(false, shouldWelcome(empty, welcomed = true, SharingState.SignedOut))
        assertEquals(false, shouldWelcome(with(), welcomed = false, SharingState.SignedOut))
    }

    @Test
    fun `a phone that shares a kitchen isn't asked to set one up`() {
        assertEquals(false, shouldWelcome(empty, welcomed = false, SharingState.SignedIn("")))
        assertNull(shouldWelcome(empty, welcomed = false, SharingState.Loading))
    }

    @Test
    fun `a shared kitchen is on its way until it has been shared once, or can't be`() {
        assertTrue(isFetching(empty, SharingState.SignedIn("")))
        assertFalse(isFetching(empty, SharingState.SignedIn("", lastShared = LocalTime.NOON)))
        assertFalse(isFetching(empty, SharingState.SignedIn("", problem = "No connection.")))
        assertFalse(isFetching(with(foods = listOf(food)), SharingState.SignedIn("")))
        assertFalse(isFetching(empty, SharingState.SignedOut))
    }

    @Test
    fun `setting up starts with an oven and a hob, or the kitchen that's there`() {
        assertEquals(listOf("Oven", "Hob"), Kitchen().toSetUp().appliances.map { it.name })
        assertTrue("Saving it unchanged finishes the step", Kitchen().toSetUp().isSetUp)
        val mine = Kitchen(listOf(Appliance("Aga")))
        assertEquals(mine, mine.toSetUp())
    }

    @Test
    fun `a new cook's temperatures are for the oven they have, and saved foods' never change`() {
        val noFan = Kitchen(listOf(Appliance("Hob", setOf(ApplianceJob.HOB)), Appliance("Oven", fan = false)))
        assertFalse(noFan.withTemperaturesFor(empty).fan)
        assertTrue(noFan.withTemperaturesFor(with(foods = listOf(food))).fan)
        assertTrue(Kitchen(emptyList()).withTemperaturesFor(empty).fan)
    }

    @Test
    fun `the steps to a first meal are ticked off as they're done, in any order`() {
        assertEquals(FirstStep.entries, stepsLeft(empty))
        assertEquals(listOf(FirstStep.KITCHEN, FirstStep.MEAL), stepsLeft(with(foods = listOf(food))))
        assertEquals(listOf(FirstStep.FOODS, FirstStep.MEAL), stepsLeft(with(Kitchen().toSetUp())))
        assertEquals(emptyList<FirstStep>(), stepsLeft(with(Kitchen().toSetUp(), listOf(food), listOf(Meal("tea", "Tea")))))
    }

    @Test
    fun `a kitchen is summed up by its appliances and who it's for`() {
        assertEquals("Oven, Hob. Cooking for 2.", kitchenText(Kitchen().toSetUp()))
        assertEquals("No appliances.", kitchenText(Kitchen(emptyList(), people = People())))
    }
}
