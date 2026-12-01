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

/** A short preview of a word for the list of search results: its title
 * and the start of its definition. [severalSenses]: whether the word has
 * numbered senses, of which the definition is the first one's */
class WordPreview(val title: String, val definition: String, val severalSenses: Boolean = false)

/* The styles of Reta Vortaro, as prevodb writes them */
private const val STYLES = "komune|figure|arkaismo|evitinde|frazaĵo|vulgare|malofte|poezie|neologismo"

/** A style of Reta Vortaro as the articles write it: "(malofte)" */
val STYLE_LABEL = Regex("""\(($STYLES)\)""")
private val LEADING_STYLES = Regex("""^(\(($STYLES)\)\s*)+""")

/* The styles that make a word a lesser choice */
private val LESSER_STYLES = setOf("malofte", "arkaismo", "evitinde")

/** Whether a preview says its word is rare, archaic or to avoid, in the
 * styles before its definition: "(malofte) Vinberoj" */
val WordPreview.isLesserStyle: Boolean
    get() = LEADING_STYLES.find(definition)?.let { prefix ->
        STYLE_LABEL.findAll(prefix.value).any { it.groupValues[1] in LESSER_STYLES }
    } ?: false
