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

@file:OptIn(ExperimentalJsExport::class)

package io.github.kotchwane.bonavortaro.analizo

import io.github.kotchwane.bonavortaro.EntryLookup
import io.github.kotchwane.bonavortaro.WordAnalyser
import io.github.kotchwane.bonavortaro.WordAnalysis
import io.github.kotchwane.bonavortaro.WordPiece

/** The forms of the index of Esperanto, written by the export (one a
 * line, in small letters; "^" before one the index has only as a name;
 * after a tab the officiality of its root, if official): what the
 * analysis looks up, as IndexEntries does in the app */
private class Forms(text: String) : EntryLookup {
    private val known = HashSet<String>()
    private val namesOnly = HashSet<String>()
    private val levels = HashMap<String, Int>()

    init {
        for (line in text.split('\n')) {
            if (line.isEmpty())
                continue
            val tab = line.indexOf('\t')
            val named = line[0] == '^'
            val form = line.substring(if (named) 1 else 0, if (tab < 0) line.length else tab)
            known.add(form)
            if (named)
                namesOnly.add(form)
            if (tab >= 0)
                line.substring(tab + 1).toIntOrNull()?.let { levels[form] = it }
        }
    }

    override fun invoke(form: String): String? = form.takeIf { it in known }

    override fun isNameOnly(form: String): Boolean = form in namesOnly

    override fun level(form: String): Int? = levels[form]
}

private var forms: Forms? = null

/** Reads the forms of the index (analizo/formoj.txt), once */
@JsExport
fun prepari(text: String) {
    forms = Forms(text)
}

/** How a word missing from the dictionary may be built, as JSON: its
 * readings, the likeliest first, as the app's WordAnalyses.find, which
 * keeps the readings that have a root. Each: the word cut as shown
 * ("partoj": "kafej", "estro"), what couldn't be recognised, and the rows
 * of its pieces, as the app's shownPieces: a piece with an entry, by its
 * label ("ejo" for "ej"), to look up for its link and definition
 * ("enigo"); a verb ending, by itself ("finajxo"). [needsEnding]: a
 * whole word */
@JsExport
fun analizi(word: String, needsEnding: Boolean = false): String {
    val lookup = forms ?: return "[]"
    val readings = WordAnalyser.analyse(word, { lookup(it) }, needsEnding = needsEnding, nameOnly = { lookup.isNameOnly(it) })
        .filter { analysis -> analysis.pieces.any { it.kind == WordPiece.Kind.ROOT } }
    return readings.joinToString(",", "[", "]") { reading(it, lookup) }
}

/** A word as "Vortoj de la bona lingvo" cut it, "urin·kanal·inflam·o",
 * as the app's WordAnalyses.fromList: one reading, as JSON as [analizi] */
@JsExport
fun partoj(parts: String): String {
    val lookup = forms ?: return "[]"
    return "[" + reading(WordAnalyser.fromParts(parts, lookup), lookup) + "]"
}

private fun reading(analysis: WordAnalysis, lookup: Forms): String {
    val rows = analysis.pieces.mapNotNull { piece ->
        val entry = piece.entry
        when {
            entry != null -> {
                val label = WordAnalysis.SUFFIX_WORDS[piece.text]?.takeIf { lookup(it) != null } ?: entry
                "{\"etikedo\":${json(label)},\"enigo\":${json(entry)}}"
            }
            piece.kind == WordPiece.Kind.ENDING && piece.text in WordAnalysis.VERB_ENDINGS ->
                "{\"etikedo\":${json("-" + piece.text)},\"finajxo\":${json(piece.text)}}"
            else -> null
        }
    }
    return "{\"partoj\":${analysis.shownParts().joinToString(",", "[", "]") { json(it) }}," +
        "\"nerekonita\":${json(analysis.unrecognised)},\"vicoj\":${rows.joinToString(",", "[", "]")}}"
}

private fun json(text: String): String = buildString {
    append('"')
    for (c in text)
        when (c) {
            '"' -> append("\\\"")
            '\\' -> append("\\\\")
            '\n' -> append("\\n")
            else -> if (c < ' ') append("\\u" + c.code.toString(16).padStart(4, '0')) else append(c)
        }
    append('"')
}
