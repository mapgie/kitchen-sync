package com.mapgie.kitchensync.ui.planner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Keeps Help true to the app. When this fails because a button was renamed, change the words in Help.kt to match. */
class HelpTest {

    /** The words in the app itself, without Help's own. */
    private val app = File("src/main/java").walk().filter { it.extension == "kt" && it.name != "Help.kt" && it.name != "HelpScreen.kt" }
        .flatMap { file -> Regex("\"((?:[^\"\\\\]|\\\\.)*)\"").findAll(file.readText()).map { it.groupValues[1] } }.toSet()

    private val points = HelpPage.entries.flatMap { page -> page.points.map { page to it } }

    @Test
    fun `every button and title Help names is one the app really has`() {
        val missing = points.flatMap { (page, point) -> Regex("""\*\*(.+?)\*\*""").findAll(point.text).map { page.title to it.groupValues[1] } }
            .filterNot { (_, name) -> name in app }
        assertEquals("Help names these, but nothing in the app says them", emptyList<Pair<String, String>>(), missing)
    }

    @Test
    fun `every page in Settings that Help sends someone to is there`() {
        val sent = points.flatMap { (_, point) -> Regex("""Settings, ([A-Z][a-z]+(?: (?:and )?[a-z]+)*)""").findAll(point.text.replace(" now and then", "")).map { it.groupValues[1] } }.toSet()
        assertTrue(sent.isNotEmpty())
        assertEquals(emptyList<String>(), sent.filterNot { said -> app.any { said == it } })
    }

    @Test
    fun `every page has something on it, a title of its own, and marks its words in pairs`() {
        assertEquals(HelpPage.entries.size, HelpPage.entries.map { it.title }.toSet().size)
        HelpPage.entries.forEach { assertTrue(it.title, it.points.isNotEmpty()) }
        points.forEach { (_, point) -> assertEquals(point.title, 0, point.text.split("**").size.minus(1) % 2) }
    }

    @Test
    fun `Help has no long dashes`() {
        assertEquals(emptyList<String>(), points.map { (_, it) -> it.title + it.text }.filter { '–' in it || '—' in it })
    }
}
