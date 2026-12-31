package com.mapgie.kitchensync.ui.planner

import com.mapgie.kitchensync.decisions.Decision
import com.mapgie.kitchensync.decisions.ProtectsDecisions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File

/** Keeps Help true to the app. When this fails because a button was renamed, change the words in Help.kt to match. */
class HelpTest {

    @get:Rule val decisions = ProtectsDecisions()

    /** The words in the app itself, without Help's own. */
    private val app = File("src/main/java").walk().filter { it.extension == "kt" && it.name != "Help.kt" && "screens/help" !in it.invariantSeparatorsPath }
        .flatMap { file -> Regex("\"((?:[^\"\\\\]|\\\\.)*)\"").findAll(file.readText()).map { it.groupValues[1] } }.toSet()

    /** Every sentence Help and the first pages say, with the title it's under. */
    private val said = HelpTopic.entries.flatMap { topic -> topic.points.map { it.title to it.text } + listOf(topic.title to topic.about) + listOfNotNull(topic.important?.let { topic.title to it }) } +
        HelpFix.entries.flatMap { fix -> fix.lines.map { fix.title to it } } +
        FirstLook.entries.flatMap { page -> page.points.map { it.title to it.text } + listOf(page.title to page.intro) + listOfNotNull(page.end?.let { page.title to it }) } +
        TimelineNumber.entries.flatMap { listOf(it.name to it.text, it.name to it.spoken) }

    @Test
    fun `every button and title Help names is one the app really has`() {
        val missing = said.flatMap { (title, text) -> Regex("""\*\*(.+?)\*\*""").findAll(text).map { title to it.groupValues[1] } }
            .filterNot { (_, name) -> name in app }
        assertEquals("Help names these, but nothing in the app says them", emptyList<Pair<String, String>>(), missing)
    }

    @Test
    fun `the timer length Help tells people to choose starts with the same words on its button`() {
        assertTrue(said.any { (_, text) -> "“Time remaining”" in text })
        assertTrue(app.any { it.startsWith("Time remaining: ") })
    }

    @Test
    fun `every page in Settings that Help sends someone to is there`() {
        val sent = said.flatMap { (_, text) -> Regex("""Settings, ([A-Z][a-z]+(?: (?:and )?[a-z]+)*)""").findAll(text).map { it.groupValues[1] } }.toSet()
        assertTrue(sent.isNotEmpty())
        assertEquals(emptyList<String>(), sent.filterNot { said -> app.any { said == it } })
    }

    @Test
    fun `everything in Help has something under it, a title of its own, and marks its words in pairs`() {
        val titles = HelpTopic.entries.map { it.title } + HelpFix.entries.map { it.title }
        assertEquals(titles.size, titles.toSet().size)
        HelpTopic.entries.forEach { assertTrue(it.title, it.points.isNotEmpty()) }
        HelpFix.entries.forEach { assertTrue(it.title, it.lines.isNotEmpty()) }
        said.forEach { (title, text) -> assertEquals(title, 0, text.split("**").size.minus(1) % 2) }
    }

    @Test
    fun `Help has no long dashes`() {
        assertEquals(emptyList<String>(), said.map { (title, text) -> title + text }.filter { '–' in it || '—' in it })
    }

    @Test
    @Decision(NO_TOME)
    fun `Help stays short`() {
        val words = said.sumOf { (_, text) -> text.split(' ').size }
        assertTrue("Help is $words words long. Leave out what the screens already say", words <= 700)
        HelpTopic.entries.forEach { assertTrue(it.title, it.points.size <= 4) }
        assertTrue(HelpTopic.entries.size <= 6)
    }

    private companion object {
        const val NO_TOME = "Help mustn't look like a massive tome."
    }
}
