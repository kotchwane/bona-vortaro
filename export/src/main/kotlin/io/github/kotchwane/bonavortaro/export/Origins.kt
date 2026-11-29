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

import io.github.kotchwane.bonavortaro.Assets
import java.net.URLEncoder
import java.text.Normalizer
import java.util.Locale

/**
 * Where the words come from, as the app shows it (its Deveno.kt, the same
 * rules): from András Rajki's "Etimologia Vortaro de Esperanto" (2006,
 * CC0) and from the Esperanto Wiktionary's "Deveno" (CC BY-SA 4.0), which
 * scripts/deveno.py wrote in assets/deveno/, the words of other languages
 * between ⟨ and ⟩.
 */
class Origins(assets: Assets) {
    /* A line of either source; for a word that heads several articles, the
     * file of the one it is about */
    private class Line(val text: String, val file: String?)

    private class Found(val rajki: List<String>, val vikivortaro: String?, val vikiWord: String?)

    private val rajki = read(assets, "deveno/rajki.tsv")
    private val vikivortaro = read(assets, "deveno/vikivortaro.tsv")

    private fun read(assets: Assets, file: String): Map<String, List<Line>> =
        assets.openText(file).useLines { lines ->
            lines.filter { !it.startsWith("#") && it.isNotBlank() }
                .map { it.split('\t') }.filter { it.size >= 2 }
                .toList()
        }.groupBy({ it[0] }, { Line(it[1], it.getOrNull(2)?.takeIf { file -> file.isNotEmpty() }) })

    private fun of(word: String, file: String?): Found? {
        val rajki = rajki[word].orEmpty().filter { it.file == null || it.file == file }.map { it.text }
        val viki = vikivortaro[word].orEmpty().firstOrNull { it.file == null || it.file == file }?.text
        return if (rajki.isEmpty() && viki == null) null else Found(rajki, viki, word)
    }

    /**
     * The origins of the words of an article ([words]: their section and
     * title, "hundo"), by section, as HTML lines: "jida ⟨hunt⟩ — Rajki". The
     * root's card has those of its other forms too ("laboro" beside
     * "labori"), which have none of their own; the other words keep theirs.
     */
    fun notes(words: List<Pair<Int, String>>, file: String?): Map<Int, String> {
        val root = words.firstOrNull() ?: return emptyMap()
        fun headwords(title: String) = title.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        val found = words.map { word -> word to headwords(word.second).firstNotNullOfOrNull { of(it, file) } }
        val rootWord = headwords(root.second).firstOrNull().orEmpty()
        val stem = rootWord.takeIf { it.length > 1 && it.last() in ENDINGS }?.dropLast(1)
        fun isForm(word: Pair<Int, String>) = word !== root && stem != null && headwords(word.second).let {
            it.size == 1 && it[0].length == rootWord.length && it[0].startsWith(stem) && it[0].last() in ENDINGS
        }
        val notes = LinkedHashMap<Int, String>()
        val group = found.filter { (word, _) -> word === root || isForm(word) }.mapNotNull { it.second }
        if (group.isNotEmpty()) {
            val rajki = group.firstOrNull { it.rajki.isNotEmpty() }
            val viki = group.firstOrNull { it.vikivortaro != null }
            shown(Found(rajki?.rajki.orEmpty(), viki?.vikivortaro, viki?.vikiWord))?.let { notes[root.first] = html(it) }
        }
        for ((word, origins) in found)
            if (word !== root && !isForm(word) && origins != null)
                shown(origins)?.let { notes[word.first] = html(it) }
        return notes
    }

    /* Vikivortaro's text only if it gives a word of another language that
     * Rajki doesn't */
    private fun shown(found: Found): Found? {
        val rajkiWords = found.rajki.flatMap { foreignWords(it) }.toSet()
        val vikiWords = found.vikivortaro?.let { foreignWords(it) }.orEmpty()
        val keepViki = found.vikivortaro != null && (found.rajki.isEmpty() || vikiWords.isEmpty() || !rajkiWords.containsAll(vikiWords))
        return Found(found.rajki, found.vikivortaro.takeIf { keepViki }, found.vikiWord)
            .takeIf { it.rajki.isNotEmpty() || it.vikivortaro != null }
    }

    private fun foreignWords(text: String): List<String> =
        Regex("⟨([^⟩]*)⟩").findAll(text).map { m ->
            Normalizer.normalize(m.groupValues[1], Normalizer.Form.NFD).replace(MARKS, "").lowercase(Locale.ROOT)
        }.toList()

    /* A line for each source, the words of other languages in italics; the
     * name of Vikivortaro a link to the word's page, to correct it */
    private fun html(found: Found): String {
        val lines = found.rajki.map { foreign(it) + " <span class=\"fonto\">— Rajki</span>" } +
            listOfNotNull(found.vikivortaro?.let { text ->
                val page = VIKI_PAGE + URLEncoder.encode(found.vikiWord.orEmpty().replace(' ', '_'), "UTF-8").replace("+", "%20")
                foreign(text) + " <a class=\"fonto\" href=\"${escapeHtml(page)}\" rel=\"nofollow\">— Vikivortaro</a>"
            })
        return lines.joinToString("<br>")
    }

    private fun foreign(text: String): String =
        escapeHtml(text).replace(Regex("⟨([^⟩]*)⟩")) { "<i>${it.groupValues[1]}</i>" }

    private companion object {
        const val ENDINGS = "oaie"
        const val VIKI_PAGE = "https://eo.wiktionary.org/wiki/"
        val MARKS = Regex("\\p{Mn}+")
    }
}
