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

import io.github.kotchwane.bonavortaro.Analyses
import io.github.kotchwane.bonavortaro.Dictionary
import io.github.kotchwane.bonavortaro.IndexEntries
import io.github.kotchwane.bonavortaro.WordAnalysis
import io.github.kotchwane.bonavortaro.WordPiece

/**
 * How a word only Wiktionary has is built, on its page, as the app's
 * CompactAnalysis: the word cut, "mar·vir·in·o", then each part with the
 * start of its definition, one line each, the parts linked to their
 * article; written by the export, with the app's own choice of the cut
 * (Analyses.forWiktionaryWord). [strings]: the app's texts.
 */
class AnalysisHtml(
    private val dictionary: Dictionary,
    private val entries: IndexEntries,
    private val links: Links,
    private val strings: AppStrings,
) {
    /** Under the words of [word], from [root] ("../"); "" if the cut
     * can't be trusted */
    fun compact(word: String, foreign: List<String>, discouraged: Boolean, root: String): String {
        val reading = Analyses.forWiktionaryWord(dictionary, entries, word, foreign, discouraged)?.firstOrNull() ?: return ""
        return buildString {
            append("<div class=\"analizo-kompakta\"><p class=\"analizo-trancxo\">")
            append(escapeHtml(cut(reading)))
            append("</p>")
            for (piece in reading.pieces) {
                val entry = piece.entry
                if (entry != null) {
                    val result = entries.result(entry) ?: continue
                    /* A suffix by its word, like "ulo" */
                    val label = WordAnalysis.SUFFIX_WORDS[piece.text]?.takeIf { entries.result(it) != null } ?: entry
                    val gloss = dictionary.previews.preview(result, "eo")?.definition.orEmpty()
                    val href = links.article(result.article, result.mark, -1)
                    append("<p>")
                    append(if (href != null) "<a href=\"${root}vortoj/${escapeHtml(href)}\">${escapeHtml(label)}</a>" else escapeHtml(label))
                    if (gloss.isNotEmpty())
                        append(": ${escapeHtml(gloss)}")
                    append("</p>")
                } else if (piece.kind == WordPiece.Kind.ENDING && piece.text in WordAnalysis.VERB_ENDINGS)
                    append("<p>-${escapeHtml(piece.text)}: ${escapeHtml(strings["ending_${piece.text}"])}</p>")
            }
            append("<p class=\"analizo-noto\">${escapeHtml(strings["analysis_note"])}</p></div>")
        }
    }

    /** "mar·vir·in·o", as the app's, what couldn't be recognised after "…" */
    private fun cut(reading: WordAnalysis): String =
        reading.shownParts().joinToString("·") + if (reading.complete) "" else "·…" + reading.unrecognised
}
