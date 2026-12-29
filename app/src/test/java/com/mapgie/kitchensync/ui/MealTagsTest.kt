package com.mapgie.kitchensync.ui

import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.MealLook
import com.mapgie.kitchensync.data.model.MealTag
import com.mapgie.kitchensync.data.model.MealTagGroup
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.decisions.Decision
import com.mapgie.kitchensync.decisions.ProtectsDecisions
import com.mapgie.kitchensync.ui.planner.CookingTime
import com.mapgie.kitchensync.ui.planner.colourOf
import com.mapgie.kitchensync.ui.planner.groupIn
import com.mapgie.kitchensync.ui.planner.mealTagNames
import com.mapgie.kitchensync.ui.planner.moved
import com.mapgie.kitchensync.ui.planner.plus
import com.mapgie.kitchensync.ui.planner.tagNamed
import com.mapgie.kitchensync.ui.planner.tagOf
import com.mapgie.kitchensync.ui.planner.withTags
import com.mapgie.kitchensync.ui.theme.PlannerColors
import com.mapgie.kitchensync.ui.theme.TagPattern
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

class MealTagsTest {

    @get:Rule val decisions = ProtectsDecisions()

    private val british = MealTag("b", "British")
    private val italian = MealTag("i", "Italian")
    private val cuisine = MealTagGroup("c", "Cuisine", listOf(british, italian))
    private val season = MealTagGroup("s", "Season", listOf(MealTag("w", "Winter")))
    private val settings = PlannerSettings(mealTags = listOf(cuisine, season))
    private fun meal(vararg tags: String) = Meal("m", "Tea", tags = tags.toList())

    @Test
    @Decision("Cooking time has five steps: under 15 minutes, 30 minutes, an hour and 2 hours, and 2 hours or more.")
    fun `a meal's length goes in one of five steps, and one with nothing to time in none`() {
        val steps = listOf(1, 14, 15, 29, 30, 59, 60, 119, 120, 600).map { CookingTime.of(it) }
        assertEquals(CookingTime.entries.flatMap { listOf(it, it) }, steps)
        assertNull(CookingTime.of(0))
        assertNull(CookingTime.of(null))
    }

    @Test
    @Decision("A meal with several tags in a category is coloured by the one highest in the list.")
    fun `the tag highest in the list gives the colour, whichever was added first`() {
        assertEquals(british, cuisine.tagOf(meal("i", "b")))
        assertEquals(italian, cuisine.withTags { it.moved(1, 0) }.tagOf(meal("b", "i"))?.copy(colour = ""))
        assertNull(cuisine.tagOf(meal("w")))
    }

    @Test
    @Decision("Each phone picks which tag category colours its meals.")
    fun `meals are coloured by the category picked, or the first if that has gone, and by none when it's off`() {
        assertEquals(season, MealLook(colourByTag = true, group = "s").groupIn(settings))
        assertEquals(cuisine, MealLook(colourByTag = true, group = "deleted").groupIn(settings))
        assertNull(MealLook(colourByTag = false, group = "s").groupIn(settings))
        assertNull(MealLook(colourByTag = true).groupIn(PlannerSettings()))
    }

    @Test
    fun `new tags all get different colours and patterns until they run out`() {
        var group = MealTagGroup("c", "Cuisine")
        repeat(PlannerColors.categories.size) { group = group.plus(group.tagNamed("Tag $it")) }
        val colours = group.tags.map { group.colourOf(it) }
        assertEquals(PlannerColors.categories.keys, colours.toSet())
        assertEquals(TagPattern.entries.toSet(), colours.map(TagPattern::of).toSet())
        assertEquals(colours.first(), group.tagNamed("One more").colour)
    }

    @Test
    fun `putting tags in a new order leaves their colours alone`() {
        val before = cuisine.tags.associate { it.id to cuisine.colourOf(it) }
        val after = cuisine.withTags { it.moved(0, 1) }
        assertEquals(listOf("i", "b"), after.tags.map { it.id })
        assertEquals(before, after.tags.associate { it.id to after.colourOf(it) })
    }

    @Test
    fun `adding a tag that's already there finds it instead`() {
        assertEquals(italian, cuisine.tagNamed("italian"))
        assertEquals(cuisine, cuisine.plus(italian))
    }

    @Test
    fun `a meal's tags are listed by category, without any that have been deleted`() {
        assertEquals(listOf("Italian", "Winter"), mealTagNames(meal("w", "gone", "i"), settings))
    }
}
