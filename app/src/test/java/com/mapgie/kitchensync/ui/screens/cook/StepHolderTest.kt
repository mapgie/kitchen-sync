package com.mapgie.kitchensync.ui.screens.cook

import com.mapgie.kitchensync.engine.JobKind
import com.mapgie.kitchensync.engine.PlanJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StepHolderTest {

    private fun job(before: Int, vararg keys: String) = PlanJob(keys.toList(), before, keys.first(), "", JobKind.DO, null, false)

    private val seen = listOf(job(40, "rice"), job(30, "peas"), job(20, "beans"))

    @Test
    fun `the step kept still is the one that moves least`() {
        val jobs = listOf(job(25, "rice"), job(22, "peas"), job(20, "beans"))
        assertEquals(2, steadiest(seen, jobs, emptyMap(), emptyMap()))
    }

    @Test
    fun `a step just given a time is never the one kept still`() {
        val jobs = listOf(job(40, "rice"), job(28, "peas"), job(15, "beans"))
        assertEquals(1, steadiest(seen, jobs, emptyMap(), mapOf("rice" to 1040)))
        assertEquals(1, steadiest(seen, jobs, mapOf("rice" to 1040), emptyMap()))
    }

    @Test
    fun `steps done together are still found once they're apart`() {
        val jobs = listOf(job(40, "rice"), job(20, "beans"))
        assertEquals(0, steadiest(listOf(job(40, "beans", "rice")), jobs, emptyMap(), emptyMap()))
    }

    @Test
    fun `nothing is kept still when none of the steps are left`() {
        assertNull(steadiest(seen, listOf(job(10, "pasta")), emptyMap(), emptyMap()))
    }
}
