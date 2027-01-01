package com.mapgie.kitchensync.ui.planner

import java.text.Normalizer

/** [text] as a search sees it: lower case and without accents, so "crepe" and "crêpe" are the same. Only for comparing, never for showing. */
class Searchable(text: String) {
    val plain: String

    /** Where each letter of [plain] came from in the text, then where the text ends. */
    private val from: List<Int>

    init {
        val letters = StringBuilder()
        val places = mutableListOf<Int>()
        text.forEachIndexed { i, char ->
            Normalizer.normalize(char.lowercase(), Normalizer.Form.NFD).filterNot { it in ACCENTS }.forEach {
                letters.append(it)
                places += i
            }
        }
        plain = letters.toString()
        from = places + text.length
    }

    operator fun contains(search: String) = search in plain

    /** Where [search], already plain, is in the text as it was written, with the accents on its letters. */
    fun placesOf(search: String): List<IntRange> = Regex.fromLiteral(search).findAll(plain).map {
        from[it.range.first]..maxOf(from[it.range.last], from[it.range.last + 1] - 1)
    }.toList()

    private companion object {
        /** The accents a letter can be split from. Marks in other scripts, such as Japanese, make a different letter, so they stay. */
        val ACCENTS = '\u0300'..'\u036F'
    }
}
