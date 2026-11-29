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

import java.io.IOException
import java.text.Normalizer
import java.util.Locale

/**
 * Where the words come from: from András Rajki's "Etimologia Vortaro de
 * Esperanto" (2006, CC0), the words a root corresponds to in the languages
 * it comes from ("itala acqua, latina aqua"), and from the Esperanto
 * Wiktionary (CC BY-SA), its section "Deveno". Written by scripts/deveno.py
 * in assets/deveno/, the words of other languages between ⟨ and ⟩. The app
 * (Deveno) and the website (the export) show what this finds, each in its
 * own way.
 */
object Origins {
    const val RAJKI_SITE = "https://archive.org/details/EsperantoEtymologicalDictionary"
    const val VIKI_PAGE = "https://eo.wiktionary.org/wiki/"

    /** The origins of a word: Rajki's lines (two for "mino", the mine dug
     * and the mine laid), and Vikivortaro's text, if any, from the page of
     * [vikiWord] */
    class Found(val rajki: List<String>, val vikivortaro: String?, val vikiWord: String?)

    /** A line of either source; for a word that heads several articles of
     * Reta Vortaro, the file of the one it is about ("-" for none), else
     * null */
    private class Line(val text: String, val file: String?)

    private class Data(val rajki: Map<String, List<Line>>, val vikivortaro: Map<String, List<Line>>)

    @Volatile private var data: Data? = null

    @Synchronized
    private fun data(assets: Assets): Data = data ?: Data(
        lines(read(assets, "deveno/rajki.tsv")),
        lines(read(assets, "deveno/vikivortaro.tsv")),
    ).also { data = it }

    private fun lines(rows: List<List<String>>): Map<String, List<Line>> =
        rows.groupBy({ it[0] }, { Line(it[1], it.getOrNull(2)?.takeIf { file -> file.isNotEmpty() }) })

    private fun read(assets: Assets, file: String): List<List<String>> =
        try {
            assets.openText(file).useLines { lines ->
                lines.filter { !it.startsWith("#") && it.isNotBlank() }
                    .map { it.split('\t') }.filter { it.size >= 2 }
                    .toList()
            }
        } catch (e: IOException) {
            warn("bonadeveno", "Failed to read $file")
            emptyList()
        }

    /** The origins of a word as written, in the article of Reta Vortaro
     * [file], if either source has them: of a word that heads several
     * articles ("radio", "talio"), only what is about that article. Disk
     * access, the first time. */
    fun of(assets: Assets, word: String, file: String?): Found? {
        val data = data(assets)
        val rajki = data.rajki[word].orEmpty().filter { it.file == null || it.file == file }.map { it.text }
        val viki = data.vikivortaro[word].orEmpty().firstOrNull { it.file == null || it.file == file }?.text
        return if (rajki.isEmpty() && viki == null) null else Found(rajki, viki, word)
    }

    /**
     * For the words of the article [file] that have origins, by their
     * section: [words] are the article's words, their section and title
     * ("hundo", "radio, radi"), its root first. The root's card has those
     * of the root's other forms too ("laboro" beside "labori"), which have
     * none of their own; the other words keep theirs (calques: "senpeka",
     * from Russian). Vikivortaro's text only where it adds to Rajki's.
     * Disk access, the first time.
     */
    fun notes(assets: Assets, words: List<Pair<Int, String>>, file: String?): Map<Int, Found> {
        val root = words.firstOrNull() ?: return emptyMap()
        val found = words.map { word -> word to headwords(word.second).firstNotNullOfOrNull { of(assets, it, file) } }
        /* The other forms of the root: one headword, the root with another ending */
        val rootWord = headwords(root.second).firstOrNull().orEmpty()
        val stem = rootWord.takeIf { it.length > 1 && it.last() in ENDINGS }?.dropLast(1)
        fun isForm(word: Pair<Int, String>) = word !== root && stem != null && headwords(word.second).let {
            it.size == 1 && it[0].length == rootWord.length && it[0].startsWith(stem) && it[0].last() in ENDINGS
        }
        val notes = LinkedHashMap<Int, Found>()
        /* For each source, the root's own, else the first of its other forms
         * that has one: Rajki's "kosti" and "kosto" say nearly the same */
        val group = found.filter { (word, _) -> word === root || isForm(word) }.mapNotNull { it.second }
        if (group.isNotEmpty()) {
            val rajki = group.firstOrNull { it.rajki.isNotEmpty() }
            val viki = group.firstOrNull { it.vikivortaro != null }
            shown(Found(rajki?.rajki.orEmpty(), viki?.vikivortaro, viki?.vikiWord))?.let { notes[root.first] = it }
        }
        for ((word, origins) in found)
            if (word !== root && !isForm(word) && origins != null)
                shown(origins)?.let { notes[word.first] = it }
        return notes
    }

    private fun headwords(title: String) = title.split(",").map { it.trim() }.filter { it.isNotEmpty() }

    private const val ENDINGS = "oaie"

    /* Vikivortaro's text only if it gives a word of another language that
     * Rajki doesn't: else it says again what his line says ("el la angla
     * have", "angla have") */
    private fun shown(found: Found): Found? {
        val rajki = found.rajki.flatMap { foreignWords(it) }.toSet()
        val viki = found.vikivortaro?.let { foreignWords(it) }.orEmpty()
        val keepViki = found.vikivortaro != null && (found.rajki.isEmpty() || viki.isEmpty() || !rajki.containsAll(viki))
        return Found(found.rajki, found.vikivortaro.takeIf { keepViki }, found.vikiWord)
            .takeIf { it.rajki.isNotEmpty() || it.vikivortaro != null }
    }

    /* The words between ⟨⟩, without their accents and case: "dēns" as "dens" */
    private fun foreignWords(text: String): List<String> =
        Regex("⟨([^⟩]*)⟩").findAll(text).map { m ->
            Normalizer.normalize(m.groupValues[1], Normalizer.Form.NFD).replace(MARKS, "").lowercase(Locale.ROOT)
        }.toList()

    private val MARKS = Regex("\\p{Mn}+")
}
