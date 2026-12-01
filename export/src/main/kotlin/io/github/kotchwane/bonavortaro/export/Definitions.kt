/*
 * Bona vortaro - an Esperanto dictionary for Android, based on PReVo
 * Copyright (C) 2026  kotchwane
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; version 2 of the License.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package io.github.kotchwane.bonavortaro.export

import io.github.kotchwane.bonavortaro.STYLE_LABEL
import io.github.kotchwane.bonavortaro.TextData

private val SENSE_NUMBER = Regex("""^(\d+\.|[a-z]\))\s*""")
private const val DIGITS = "0123456789"
private const val SUPERSCRIPT_DIGITS = "⁰¹²³⁴⁵⁶⁷⁸⁹"

/* The length a definition is cut at, in the list of results */
private const val LONGEST = 160

/**
 * The start of a word's definition, for the list of results: its first
 * paragraph that says something, without its labels (field, grammar,
 * abbreviation), examples, remarks and links. Close to the app's preview
 * (ArticleLayout's previewOf), read from the spans rather than from
 * Android's text.
 */
fun definitionOf(content: TextData): String {
    val text = content.text
    val removed = BooleanArray(text.length)
    var cut = text.length
    val replaced = HashMap<Int, Char>()
    for (span in content.spans) {
        val end = (span.start + span.length).coerceAtMost(text.length)
        if (span.start < 0 || span.start >= end)
            continue
        when (span.type) {
            Span.FIELD, Span.GRAMMAR, Span.ABBREVIATION, Span.NOTE, Span.SOURCE ->
                for (i in span.start until end) removed[i] = true
            /* The definition ends where the examples or the links start */
            Span.EXAMPLE, Span.LINK_TYPE -> if (span.start > 0) cut = minOf(cut, span.start)
            /* "hundo2" is "hundo²"; a superscript of letters is left out */
            Span.SUPERSCRIPT ->
                if ((span.start until end).all { text[it] in DIGITS })
                    for (i in span.start until end) replaced[i] = SUPERSCRIPT_DIGITS[text[i] - '0']
                else
                    for (i in span.start until end) removed[i] = true
        }
    }
    fun keep(to: Int) = buildString {
        for (i in 0 until to)
            if (!removed[i]) append(replaced[i] ?: text[i])
    }
    fun firstParagraph(kept: String) = kept.split("\n\n")
        .map { it.replace(SENSE_NUMBER, "").replace(Regex("""\s+"""), " ").trim() }
        .firstOrNull { it.length > 3 && !(it.startsWith("(") && it.endsWith(")")) }

    val definition = (firstParagraph(keep(cut)) ?: firstParagraph(keep(text.length)) ?: "")
        .trimEnd(':', ';', ' ', ',', '—')
        .let { if (it.endsWith(".") && '.' !in it.substringAfterLast(' ').dropLast(1)) it.dropLast(1) else it }
        .let { withWordStyles(keep(text.length), it) }
    return if (definition.length <= LONGEST) definition
    else definition.take(LONGEST).substringBeforeLast(' ') + "…"
}

private val NUMBERED = Regex("""^\s*\d+\.(\s|$)""")

/* The definition after the styles of the whole word, "(malofte)", in
 * paragraphs of their own before its senses, as the app's preview does
 * (ArticleLayout's withWordStyles): the search puts the rare, archaic and
 * avoided words last by them */
private fun withWordStyles(text: String, definition: String): String {
    val styles = text.split("\n\n").map { it.trim() }
        .takeWhile { it.startsWith("(") && it.endsWith(")") && !NUMBERED.containsMatchIn(it) }
        .flatMap { paragraph -> STYLE_LABEL.findAll(paragraph).map { it.value } }
        .filter { !definition.startsWith(it) }
        .distinct()
    return if (styles.isEmpty() || definition.isEmpty()) definition else styles.joinToString(" ") + " " + definition
}
