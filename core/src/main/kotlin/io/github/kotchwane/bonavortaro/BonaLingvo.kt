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
import java.util.Locale

/** A word to say instead of another: [word], in its [context] ("(en la
 * faka lingvo)"), "" if none; whether the other is advised against
 * ("malrekomendo", →) or only has this simpler alternative ("alternativo",
 * ~). Only those the working group has checked are in the app. */
class Simplification(
    val word: String,
    val context: String,
    val discouraged: Boolean,
    /** For a word that heads several articles of Reta Vortaro ("vato", the
     * wadding and the watt), the file of the one it is about, "-" for none;
     * null for any */
    val article: String? = null,
    /** The parts of the word as the group cut it, "urin·kanal·inflam·o";
     * null if it isn't one word, or they weren't given */
    val parts: String? = null,
)

/** A word of "Vortoj de la bona lingvo", in its [context] ("(en gramatiko)"),
 * "" if none, with the words to say instead, in the group's order. */
class BonaLingvoEntry(val word: String, val context: String, val simplifications: List<Simplification>) {
    /** Advised against, rather than given simpler alternatives */
    val discouraged: Boolean get() = simplifications.any { it.discouraged }

    /** The words to say instead: those of the advice against it, if any */
    val preferred: List<Simplification> get() = simplifications.filter { it.discouraged == discouraged }

    /** The advice is for some senses or uses only: the word has a context
     * ("afero (en la senco de konkreta aĵo)"), or every word to say has one
     * ("brava": "obeema (en la senco de obeema, trankvila)", "brile (al
     * artistoj)"), which doesn't say "laŭ la kunteksto". Such a word isn't
     * marked "malrekomendata" in the search: "courageux → brava" is right;
     * its article says in which senses. A word whose senses all have their
     * word ("agendo": "tagordo (se temas pri listo…)", "taglibro (…)") is so
     * too, its article saying what to say. */
    val limited: Boolean
        get() = (context.isNotEmpty() && context !in GENERAL) || preferred.all { it.context.isNotEmpty() && it.context !in GENERAL }

    /** Advised against in all its senses */
    val discouragedEverywhere: Boolean get() = discouraged && !limited

    /** The words to say, those with the same context together, in order:
     * "obeema, trankvila, bonkonduta" "(en la senco de obeema, trankvila)",
     * "brile, lerte" "(al artistoj)" */
    val groups: List<Pair<List<String>, String>>
        get() = preferred.fold(mutableListOf<Pair<MutableList<String>, String>>()) { groups, it ->
            groups.apply {
                if (isNotEmpty() && last().second == it.context) last().first.add(it.word)
                else add(mutableListOf(it.word) to it.context)
            }
        }

    private companion object {
        /* Contexts that don't limit the advice */
        val GENERAL = setOf("(laŭ la kunteksto)", "(laŭ la senco)", "(laŭ la signifo)", "(ĝenerale)", "(generale)")
    }
}

/** What the list says of the words of an article's card, which neither
 * Reta Vortaro's own remarks say: a line for each headword, or for each
 * group of headwords whose advice is nearly the same ([several]: the card
 * has more than one headword, each line then names its own) */
class BonaLingvoRemark(val several: Boolean, val lines: List<Line>) {
    /** [headwords] the line is about, the [entry] (only what is about the
     * article), and [extras], the words to say for one headword only:
     * "por „dezajno“ ankaŭ modelo" */
    class Line(val headwords: List<String>, val entry: BonaLingvoEntry, val extras: List<Pair<String, List<String>>>)
}

/**
 * "Vortoj de la bona lingvo" (labonalingvo.org), by Renato Corsetti, Noam
 * Mohr and the working group of La Bona Lingvo: neologisms, and the
 * Esperanto words to say instead, in Claude Piron's spirit; only what the
 * group has checked. Under CC BY-SA 4.0. In assets/bonalingvo/bl.tsv, written by
 * scripts/bona-lingvo.py from data/bona-lingvo.csv.
 */
object BonaLingvo {
    private const val TAG = "bonalingvo"
    const val SITE = "https://labonalingvo.org/"

    private const val MAX_RESULTS = 64
    private const val MAX_LOOKED_AT = 400

    /** The entries by their word (and in small letters), and in the order
     * of their keys, for the search */
    private class Data(val byWord: Map<String, BonaLingvoEntry>, val keys: List<String>, val sorted: List<BonaLingvoEntry>) {
        /** The entries by the key of each of their words to say */
        val byPreferred: Map<String, List<BonaLingvoEntry>> by lazy {
            sorted.flatMap { entry -> entry.preferred.map { Vikivortaro.key(withoutBrackets(it.word)) to entry } }
                .groupBy({ it.first }, { it.second }).mapValues { (_, entries) -> entries.distinct() }
        }
    }

    @Volatile private var data: Data? = null

    /** Reads the list ahead of the first search. Disk access: not on the
     * main thread. */
    fun preload(dictionary: Dictionary) {
        data(dictionary)
    }

    @Synchronized
    private fun data(dictionary: Dictionary): Data = data ?: load(dictionary).let { byWord ->
        /* Each key made once, not at each comparison of the sort */
        val keyed = byWord.values.distinct().map { Vikivortaro.key(it.word) to it }.sortedBy { it.first }
        Data(byWord, keyed.map { it.first }, keyed.map { it.second })
    }.also { data = it }

    private fun entries(dictionary: Dictionary): Map<String, BonaLingvoEntry> = data(dictionary).byWord

    private fun load(dictionary: Dictionary): Map<String, BonaLingvoEntry> {
        val lines = try {
            dictionary.openText("bonalingvo/bl.tsv").useLines { lines ->
                lines.filter { !it.startsWith("#") && it.isNotBlank() }.map { it.split('\t') }.filter { it.size >= 5 }.toList()
            }
        } catch (e: IOException) {
            warn(TAG, "Failed to read the list")
            return emptyMap()
        }
        /* The lines of a word follow each other, in the group's order */
        val found = LinkedHashMap<String, BonaLingvoEntry>()
        for ((word, lines) in lines.groupBy { it[0] }) {
            val entry = BonaLingvoEntry(
                word,
                lines[0][1],
                lines.map {
                    Simplification(
                        it[3], it[4], it[2] == "→",
                        article = it.getOrNull(5)?.takeIf { article -> article.isNotEmpty() },
                        parts = it.getOrNull(6)?.takeIf { parts -> parts.isNotEmpty() },
                    )
                },
            )
            found[word] = entry
            /* Also without the case of its first letter, as typed */
            /* Not putIfAbsent: Android 6 lacks it */
            val small = word.lowercase(Locale.ROOT)
            if (small !in found)
                found[small] = entry
        }
        return found
    }

    /** The entry of a word as written, without trying it in small
     * letters: "Xyz" the name isn't the list's "xyz". Disk access: not on
     * the main thread. */
    fun exactEntry(dictionary: Dictionary, word: String): BonaLingvoEntry? = entries(dictionary)[word]

    /** The entry of a word: as written, else in small letters ("Alta
     * Adiĝo"). Disk access: not on the main thread. */
    fun entry(dictionary: Dictionary, word: String): BonaLingvoEntry? {
        val all = entries(dictionary)
        return all[word] ?: all[word.lowercase(Locale.ROOT)]
    }

    /* A proposed word without what the list says of it in brackets:
     * "(kristana) monaĥestro" → "monaĥestro" */
    fun withoutBrackets(word: String) = word.replace(BRACKETS, " ").replace(SPACES, " ").trim()
    private val BRACKETS = Regex("\\([^)]*\\)")
    private val SPACES = Regex("\\s+")

    /** The words of the list starting with the query that neither Reta
     * Vortaro nor Vikivortaro has (their rows say what the list says of
     * theirs), in the order of the search in Esperanto. Disk access: not on
     * the main thread. */
    fun search(dictionary: Dictionary, query: String, index: Trie, stopped: () -> Boolean = { false }): List<BonaLingvoEntry> {
        val data = data(dictionary)
        val typed = query.lowercase(Locale.ROOT).trim()
        val prefix = Vikivortaro.key(typed)
        if (prefix.isEmpty())
            return emptyList()
        var i = data.keys.binarySearch(prefix).let { if (it < 0) -it - 1 else it }
        while (i > 0 && data.keys[i - 1].startsWith(prefix)) i--
        val results = mutableListOf<BonaLingvoEntry>()
        var looked = 0
        while (i < data.keys.size && data.keys[i].startsWith(prefix) && looked < MAX_LOOKED_AT &&
            (looked % 16 != 0 || !stopped())) {
            val entry = data.sorted[i++]
            if (!Vikivortaro.matches(typed, entry.word))
                continue
            looked++
            if (Vikivortaro.revoEsperanto(index, entry.word) == null)
                results.add(entry)
        }
        return results.sortedBy { sortKey(it.word, esperanto = true) }.take(MAX_RESULTS)
    }

    /** A word the list proposes, "uato", that no dictionary has nor the
     * list as its own word: the words it is proposed instead of, each with
     * its entry in Reta Vortaro if it has one; empty for any other word.
     * Disk access: not on the main thread. */
    fun proposing(dictionary: Dictionary, word: String, index: Trie): List<Pair<BonaLingvoEntry, SearchResult?>> {
        /* "de (": not a word, though the list proposes "de" */
        if ('(' in word || ')' in word)
            return emptyList()
        val by = data(dictionary).byPreferred[Vikivortaro.key(word)] ?: return emptyList()
        /* As the list writes it: "ambau" typed is its "ambaŭ", which Reta
         * Vortaro has; not a word only the list proposes */
        val written = proposedWord(by, word)
        if (entry(dictionary, written) != null || Vikivortaro.revoEsperanto(index, written) != null ||
            Vikivortaro.esperantoResult(dictionary, written) != null || Vikivortaro.anyForeignOf(dictionary, written))
            return emptyList()
        return by.map { it to Vikivortaro.revoEsperanto(index, it.word) }
    }

    /** Every entry of the list, in the order of their keys: for the tools
     * that export the dictionary (the website). Disk access. */
    fun allEntries(dictionary: Dictionary): List<BonaLingvoEntry> = data(dictionary).sorted

    /** Every word the list proposes that no dictionary has nor the list as
     * its own word ([proposing]), by its key, with the word as the list
     * writes it and the words it is proposed instead of: for the tools that
     * export the dictionary. Disk access. */
    fun allProposed(dictionary: Dictionary, index: Trie): Map<String, Pair<String, List<Pair<BonaLingvoEntry, SearchResult?>>>> =
        data(dictionary).byPreferred.mapNotNull { (key, entries) ->
            val written = proposedWord(entries, key)
            val instead = proposing(dictionary, written, index)
            if (instead.isEmpty()) null else key to (written to instead)
        }.toMap()

    /** The word that [entries] propose as the list writes it, for a word
     * typed without its accents: "ambau" is "ambaŭ" */
    fun proposedWord(entries: List<BonaLingvoEntry>, typed: String): String =
        entries.flatMap { it.preferred }.map { withoutBrackets(it.word) }
            .firstOrNull { Vikivortaro.key(it) == Vikivortaro.key(typed) } ?: typed

    /**
     * For the words of an article's cards ([words]: their section and
     * title, "faraĉi, fuŝfari"), in the article [file], what the list says
     * of them, by section; not for a card whose remarks of Reta Vortaro
     * already do ([hasOwnRemark], about 1,750 words: "Laŭ BL…"). A headword
     * as written: "Xyz" the name isn't the list's "xyz". The app and the
     * website show it each in its own way. Disk access: not on the main
     * thread.
     */
    fun remarks(
        dictionary: Dictionary,
        words: List<Pair<Int, String>>,
        file: String?,
        hasOwnRemark: (section: Int) -> Boolean,
    ): Map<Int, BonaLingvoRemark> = words.mapNotNull { (section, title) ->
        if (hasOwnRemark(section))
            return@mapNotNull null
        val headwords = title.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        val found = headwords.mapNotNull { headword ->
            exactEntry(dictionary, headword)?.takeIf { it.word == headword }?.let { entry ->
                /* Of a word that heads several articles, what is about this one */
                val here = entry.simplifications.filter { it.article == null || it.article == file }
                if (here.isEmpty()) null else headword to BonaLingvoEntry(entry.word, entry.context, here)
            }
        }
        when {
            found.isEmpty() -> null
            headwords.size > 1 -> section to BonaLingvoRemark(true, merged(found))
            else -> section to BonaLingvoRemark(false, listOf(BonaLingvoRemark.Line(listOf(found[0].first), found[0].second, emptyList())))
        }
    }.toMap()

    /* The headwords of a card whose advice is nearly the same, as for the
     * spellings of a word, on one line: their shared words to say once, then
     * those of each one alone. "dizajno", "dezajno": "fasono, aspekto…; por
     * „dezajno“ ankaŭ modelo". Only advice without contexts, which then says
     * nothing more than the separate lines did; any other on its own line */
    private fun merged(found: List<Pair<String, BonaLingvoEntry>>): List<BonaLingvoRemark.Line> {
        val lines = mutableListOf<MutableList<Pair<String, BonaLingvoEntry>>>()
        val plain = { entry: BonaLingvoEntry -> entry.context.isEmpty() && entry.preferred.all { it.context.isEmpty() } }
        val words = { entry: BonaLingvoEntry -> entry.preferred.map { it.word } }
        for (headword in found) {
            val (_, entry) = headword
            val line = if (!plain(entry)) null else lines.firstOrNull { line ->
                val first = line[0].second
                plain(first) && first.discouraged == entry.discouraged &&
                    (words(first).toSet() intersect words(entry).toSet()).size * 2 >= (words(first) + words(entry)).toSet().size
            }
            if (line != null) line.add(headword) else lines.add(mutableListOf(headword))
        }
        return lines.map { line ->
            if (line.size == 1)
                return@map BonaLingvoRemark.Line(listOf(line[0].first), line[0].second, emptyList())
            val shared = line.map { words(it.second).toSet() }.reduce { a, b -> a intersect b }
            val first = line[0].second
            val entry = BonaLingvoEntry(first.word, first.context, first.simplifications.filter {
                it.discouraged != first.discouraged || it.word in shared
            })
            val extras = line.map { (headword, entry) -> headword to words(entry).filter { it !in shared } }
                .filter { it.second.isNotEmpty() }
            BonaLingvoRemark.Line(line.map { it.first }, entry, extras)
        }
    }

    /** The entry of a word, if the group advises against it. Disk access:
     * not on the main thread. */
    fun discouraged(dictionary: Dictionary, word: String): BonaLingvoEntry? = entry(dictionary, word)?.takeIf { it.discouragedEverywhere }

    /** The same for a translation from Wiktionary: also when the group
     * advises against the word in some senses only, if the translation is
     * of one of them ([VikiResult.advised]): "glitch → cimo" */
    fun discouraged(dictionary: Dictionary, result: VikiResult): BonaLingvoEntry? =
        /* As written: "Haŭso", a Hausa, isn't haŭso, a boom (test round 10) */
        entries(dictionary)[result.esperanto]?.takeIf { it.discouragedEverywhere || (it.discouraged && result.advised) }
}
