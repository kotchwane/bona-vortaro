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

package io.github.kotchwane.bonavortaro

/** Which analyses of a word are shown, the app's and the website's */
object Analyses {
    /** How a word missing from the dictionary may be built: its readings
     * with a root, nothing being worth showing for a beginning without
     * its root */
    fun withRoot(word: String, index: IndexEntries, needsEnding: Boolean = false): List<WordAnalysis> =
        WordAnalyser.analyse(word, index, needsEnding = needsEnding)
            .filter { analysis -> analysis.pieces.any { it.kind == WordPiece.Kind.ROOT } }

    /** How a word only Wiktionary has is built, shown under its words
     * only when the cut can be trusted (user, 2026-11-10): not for a word
     * advised against, whose page says what to say instead; as the English
     * Wiktionary cuts it when it says ("mar·virin"), and not if it says
     * the word was borrowed whole ("oceloto"); else the app's own cut, but
     * not of a word that looks like one of its translations ([foreign]),
     * which the reader understands anyway and the cut gets wrong ("valino",
     * val·in·o for valine; "holdingo", hold·ing·o for holding company).
     * Null if none. Disk access. */
    fun forWiktionaryWord(
        dictionary: Dictionary,
        index: IndexEntries,
        word: String,
        foreign: List<String>,
        discouraged: Boolean,
    ): List<WordAnalysis>? {
        if (discouraged)
            return null
        val made = Vikivortaro.madeOf(dictionary, word)
        if (made == Vikivortaro.BORROWED)
            return null
        val readings = withRoot(word, index, needsEnding = true).ifEmpty { return null }
        if (made != null)
            return readings.firstOrNull { agrees(it, made.split('·')) }?.let { listOf(it) }
        val lookalike = foreign.any { words ->
            Frequency.looksLike(words, word) || words.split(' ', '-').any { it.length > 3 && Frequency.looksLike(it, word) }
        }
        return readings.takeUnless { lookalike }
    }

    /** Whether a cut of the app agrees with the stems Wiktionary gives,
     * as finely or less: "kaf·o·farist" with kaf·far·ist, not
     * "neregul·ar" with ne·regular */
    fun agrees(analysis: WordAnalysis, stems: List<String>): Boolean {
        val ours = analysis.pieces.filter { it.kind != WordPiece.Kind.ENDING && it.kind != WordPiece.Kind.LINK }
            .map { it.text.lowercase() }
        if (!analysis.complete || ours.joinToString("") != stems.joinToString(""))
            return false
        fun cuts(parts: List<String>) = parts.runningFold(0) { at, part -> at + part.length }.drop(1).dropLast(1).toSet()
        return cuts(stems).containsAll(cuts(ours))
    }
}
