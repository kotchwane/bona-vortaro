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

import java.text.Normalizer

/** The years of the Fundamento (index 0) and of the Oficialaj Aldonoj
 * (index n for the n-th), from the Akademio de Esperanto. */
val OFFICIAL_YEARS = listOf(
    "1905", "1909", "1919", "1921", "1929", "1934", "1935", "1958", "1974", "2007", "2023",
)

/** The level of an officiality mark of the dictionary: 0 for the
 * Fundamento ("*"), n for the n-th Oficiala Aldono, or null if the mark
 * is something else. */
fun officialLevel(official: String): Int? = when {
    official == "*" -> 0
    else -> official.toIntOrNull()?.takeIf { it in 1 until OFFICIAL_YEARS.size }
}

/** Whether a word's badge would only repeat its root's, so that its card
 * shows none: "kato" in "kat/o", both in the Fundamento, say the same and
 * open the same panel (user, 2026-12-21). Only the root's own word, with
 * one form, as its root, and the same marks: "templo" (Fundamento) in
 * "templ/o" (1st addition) and a derived word, "pesilo" in "pes/i", say
 * more than the root, and keep theirs. Forms as written ("kat/o", "kato"),
 * marks as in the data ("*", "9"). */
fun repeatsRootOfficiality(
    rootForms: List<String>,
    rootMarks: Collection<String>,
    wordForms: List<String>,
    wordMarks: Collection<String>,
): Boolean =
    rootForms.size == 1 && wordForms.size == 1 && wordMarks.isNotEmpty() &&
        wordForms[0].trim().equals(rootForms[0].replace("/", "").trim(), ignoreCase = true) &&
        wordMarks.toSet() == rootMarks.toSet()

/** A root or a word made official by the Fundamento (level 0) or an
 * Oficiala Aldono (level n), with where its article is. */
data class OfficialEntry(
    val level: Int,
    val isRoot: Boolean,
    val article: Int,
    val section: Int,
    /** eg. "komput/i" for a root, "komputilo" for a word */
    val text: String,
)

/** A line of the list of an addition: a root with the words that its
 * entry lists, or a word alone, whose root came from another list. */
class OfficialGroup(
    val root: OfficialEntry?,
    val words: List<OfficialEntry>,
    /** For a word alone: the root of its article, eg. "arb/o" for
     * "Nigra Arbaro" */
    val articleRoot: String?,
) {
    val title: String get() = root?.text ?: words.first().text
}

/** The lists of the Fundamento and of the Oficialaj Aldonoj, read from
 * assets/officiality.txt, which prevodb writes. */
object Officiality {
    /** The lines are "level, R or W, article, section, text", separated
     * by tabs. The levels are "*" (the Fundamento) and the numbers of the
     * additions; the others (a few years in the data) are left out. */
    fun parse(text: String): List<OfficialEntry> =
        text.lineSequence().mapNotNull { line ->
            val fields = line.split('\t')
            if (fields.size != 5) return@mapNotNull null
            val level = if (fields[0] == "*") 0 else fields[0].toIntOrNull() ?: return@mapNotNull null
            if (level !in OFFICIAL_YEARS.indices) return@mapNotNull null
            OfficialEntry(
                level = level,
                isRoot = fields[1] == "R",
                article = fields[2].toIntOrNull() ?: return@mapNotNull null,
                section = fields[3].toIntOrNull() ?: return@mapNotNull null,
                text = fields[4],
            )
        }.toList()

    /** The list of a level: each root with the words its entry lists,
     * and the words whose root is in another list, in alphabetical
     * order. The word that only repeats a root ("arbo" for "arb/o") is
     * left out. */
    fun groups(entries: List<OfficialEntry>, level: Int): List<OfficialGroup> {
        val atLevel = entries.filter { it.level == level }
        val roots = atLevel.filter { it.isRoot }
        val rootOf = entries.filter { it.isRoot }.associate { it.article to it.text }
        val words = atLevel.filter { !it.isRoot }.groupBy { it.article }

        val groups = roots.map { root ->
            val forms = mainForms(root.text)
            OfficialGroup(root, words[root.article].orEmpty().filter { it.text !in forms }, null)
        } + words.filterKeys { article -> roots.none { it.article == article } }
            .flatMap { (article, list) -> list.map { OfficialGroup(null, listOf(it), rootOf[article]) } }

        return groups.sortedBy { sortKey(it.title) }
    }

    /** The oldest officiality of the root of each article: 0 for the
     * Fundamento, n for the nth addition. The articles whose root isn't
     * official are left out. */
    fun articleLevels(entries: List<OfficialEntry>): Map<Int, Int> =
        entries.filter { it.isRoot }.groupBy { it.article }.mapValues { (_, roots) -> roots.minOf { it.level } }

    /** How many roots and words a level has, as shown in its list. */
    fun counts(groups: List<OfficialGroup>): Pair<Int, Int> =
        groups.count { it.root != null } to groups.sumOf { it.words.size }

    /** The words that a root writes, without its slash: "komputi" for
     * "komput/i", and each variant of "arĥaism/o, arkaism/o". */
    fun mainForms(root: String): Set<String> =
        root.split(",").map { it.trim().replace("/", "") }.toSet()

    /** A key to sort in the order of the Esperanto alphabet: c, ĉ, d…,
     * the letters with a circumflex or a breve after their plain letter,
     * capitals and other accents (é) ignored. */
    fun sortKey(text: String): String {
        val key = StringBuilder()
        for (c in text.lowercase()) {
            when (c) {
                'ĉ' -> key.append("c~")
                'ĝ' -> key.append("g~")
                'ĥ' -> key.append("h~")
                'ĵ' -> key.append("j~")
                'ŝ' -> key.append("s~")
                'ŭ' -> key.append("u~")
                '/', '-', ' ', '\'' -> {}
                else -> key.append(
                    Normalizer.normalize(c.toString(), Normalizer.Form.NFD).filter { it.isLetterOrDigit() }
                )
            }
        }
        return key.toString()
    }

    /** The letter of the alphabet a word is listed under: "ĉ" for
     * "ĉevalo", "c" for "cedro", "#" for a word without letters. */
    fun initial(text: String): String {
        val key = sortKey(text)
        if (key.isEmpty())
            return "#"
        /* The sort key writes "ĉ" as "c~", so that it comes after "c" */
        return if (key.getOrNull(1) == '~') HATS[key[0]] ?: key.take(1) else key.take(1)
    }

    private val HATS = mapOf('c' to "ĉ", 'g' to "ĝ", 'h' to "ĥ", 'j' to "ĵ", 's' to "ŝ", 'u' to "ŭ")
}
