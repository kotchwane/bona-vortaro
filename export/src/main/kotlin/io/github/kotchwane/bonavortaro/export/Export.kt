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

import io.github.kotchwane.bonavortaro.ArticleFiles
import io.github.kotchwane.bonavortaro.ArticlePreviews
import io.github.kotchwane.bonavortaro.Assets
import io.github.kotchwane.bonavortaro.Dictionary
import io.github.kotchwane.bonavortaro.DictionarySearch
import io.github.kotchwane.bonavortaro.DirectoryAssets
import io.github.kotchwane.bonavortaro.IndexEntries
import io.github.kotchwane.bonavortaro.Officiality
import io.github.kotchwane.bonavortaro.ReaderSettings
import io.github.kotchwane.bonavortaro.SearchResult
import io.github.kotchwane.bonavortaro.BonaLingvo
import io.github.kotchwane.bonavortaro.BonaLingvoEntry
import io.github.kotchwane.bonavortaro.Trie
import io.github.kotchwane.bonavortaro.VikiLanguage
import io.github.kotchwane.bonavortaro.VikiResult
import io.github.kotchwane.bonavortaro.Vikivortaro
import io.github.kotchwane.bonavortaro.WordPreview
import io.github.kotchwane.bonavortaro.orderKey
import io.github.kotchwane.bonavortaro.sortKey
import java.util.IdentityHashMap
import java.util.Locale
import java.io.File
import java.io.Writer
import kotlin.system.exitProcess


/* The rows of one INSERT */
private const val ROWS_PER_INSERT = 500

private const val USAGE = """Usage: export [<folder>] [--lingvoj=fr,en,de]
  <folder>    where the site is written (export/build/retejo)
  --lingvoj   the languages of the translations kept (all by default)
The dictionary must be built first (scripts/generate-dictionary.sh)."""

/**
 * Writes the website into a folder: the page of each article
 * (vortoj/<ReVo file>.html), the search index as SQL for MariaDB
 * (vortaro.sql), the names of the languages (lingvoj.php), and the files
 * of web/ (the search page, the style).
 */
fun main(args: Array<String>) {
    var folder = File("export/build/retejo")
    var languages: Set<String>? = null
    for (arg in args)
        when {
            arg.startsWith("--lingvoj=") -> languages = arg.removePrefix("--lingvoj=").split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
            arg.startsWith("-") -> { System.err.println(USAGE); exitProcess(2) }
            else -> folder = File(arg)
        }
    val assets = DirectoryAssets(File("app/src/main/assets"))
    if (!File("app/src/main/assets/articles/files.txt").isFile) {
        System.err.println(USAGE)
        exitProcess(1)
    }
    val kept: (String) -> Boolean = { it == "eo" || languages == null || it in languages }
    Export(assets, folder, kept).run()
}

private class Export(val assets: Assets, val folder: File, val kept: (String) -> Boolean) {
    /* The icons of the fields, the app's: masks it tints in the colour of
     * the text (scripts/generate-field-icons.py), at its largest size but
     * one, 72 pixels high */
    val icons = File("app/src/main/res/drawable-xxhdpi").listFiles { file -> file.name.matches(Regex("fako_[a-z]+\\.png")) }
        .orEmpty().associateBy { it.name.removePrefix("fako_").removeSuffix(".png").uppercase(Locale.ROOT) }

    val links = Links(
        assets.openText("articles/files.txt").readLines(),
        assets.openText("sources.txt").readLines(),
        assets.openText("fields.txt").readLines(),
        icons.keys,
    )

    /* The Esperanto sections of each article, by their number */
    val words = ArrayList<IntArray>()

    /* The names of the languages, in Esperanto, as the articles' headers
     * of translations say them: "franca" */
    val languageNames = sortedMapOf("eo" to "Esperanto")

    /* The preview of each word, by article and section: what the app's
     * search orders a word's translations by */
    val previews = HashMap<Long, WordPreview>()

    /* The dictionary as the app's search reads it, with these previews */
    val dictionary = Dictionary(
        assets,
        object : ReaderSettings {
            override fun searchLanguages() = listOf("eo")
            override fun translationOrder() = emptyList<String>()
            override fun translationShown(language: String) = true
        },
        object : ArticlePreviews {
            override fun preview(result: SearchResult, language: String) =
                previews[key(result.article, wordSection(result))]

            override fun articleTitle(article: Int) = previews[key(article, words.getOrNull(article)?.firstOrNull() ?: 0)]?.title
        },
    )

    /* The Esperanto index, for the links of the list's words */
    val esperantoIndex: Trie by lazy { assets.open("indices/index-eo.bin").use { Trie(it) } }

    fun key(article: Int, section: Int) = (article.toLong() shl 16) or section.toLong()

    fun run() {
        VERSION = version()
        val pages = File(folder, "vortoj")
        pages.mkdirs()
        val count = ArticleFiles.count(assets)
        File(folder, "vortaro.sql").bufferedWriter().use { sql ->
            sql.write(SCHEMA)
            /* Kept until all are read: one INSERT can't wait for another */
            val articleRows = ArrayList<String>()
            val sectionRows = ArrayList<String>()
            /* Each root's title and the start of its definition, for the
             * neighbours of each page */
            val firstWords = IntArray(count)
            val summaries = (0 until count).map { number ->
                val data = ArticleFiles.article(assets, number)
                /* Its first word with a text of its own: not the "I." above it */
                val words = data.sections.withIndex().filter { it.value.language == "eo" }
                firstWords[number] = (words.firstOrNull { it.value.content.text.isNotBlank() } ?: words.firstOrNull())?.index ?: 0
                Neighbour(links.file(number) ?: "", rootTitle(data),
                    data.sections.firstOrNull { it.language == "eo" && it.content.text.isNotBlank() }?.let { definitionOf(it.content) }.orEmpty())
            }
            links.firstWords = firstWords
            for (number in 0 until count) {
                val data = ArticleFiles.article(assets, number)
                val file = links.file(number) ?: error("No file for the article $number")
                val eo = data.sections.withIndex().filter { it.value.language == "eo" }
                words.add(eo.map { it.index }.toIntArray())
                for (section in data.sections)
                    if (section.language != "eo" && section.language !in languageNames)
                        languageNames[section.language] = section.header.text.trim()
                val titles = eo.map { it.index to plainTitle(it.value.header) }
                val notes = originNotes(assets, titles, file)
                /* A card whose remarks already say what the list says */
                val advice = bonaLingvoNotes(dictionary, esperantoIndex, links, number, titles, file) { section ->
                    data.sections[section].content.let { content ->
                        content.spans.any { span ->
                            span.type == Span.NOTE && content.text.substring(span.start, (span.start + span.length).coerceAtMost(content.text.length))
                                .let { it.contains("bona lingvo", ignoreCase = true) || it.contains("BL:") }
                        }
                    }
                }
                sitemap.add("vortoj/$file.html")
                File(pages, "$file.html").writeText(articlePage(data, number, links, languageNames, kept, notes, advice, dictionary,
                    summaries.getOrNull(number - 1) to summaries.getOrNull(number + 1)))
                articleRows.add("$number, ${quote(file)}, ${quote(eo.firstOrNull()?.let { plainTitle(it.value.header) } ?: plainTitle(data.title))}, ${if ('/' in data.title.text) 1 else 0}, ${firstWords[number]}")
                for ((index, section) in eo) {
                    val preview = WordPreview(plainTitle(section.header), definitionOf(section.content))
                    previews[key(number, index)] = preview
                    /* Numbered senses: a translation from Wiktionary doesn't say
                     * which, so its row shows no definition, as in the app */
                    val several = section.content.text.split("\n\n").count { SENSE_PARAGRAPH.containsMatchIn(it) } > 1
                    sectionRows.add("$number, $index, ${quote(preview.title)}, ${quote(preview.definition)}, ${if (several) 1 else 0}")
                }
            }
            Inserts(sql, "INSERT INTO artikoloj_nova (numero, dosiero, titolo, radiko, unua) VALUES ").use { inserts -> articleRows.forEach(inserts::add) }
            Inserts(sql, "INSERT INTO sekcioj_nova (artikolo, sekcio, vorto, difino, pluraj) VALUES ").use { inserts -> sectionRows.forEach(inserts::add) }
            wordCount = sectionRows.size
            println("$count articles")
            /* The Esperanto words only Vikivortaro has: a page each */
            val vikiEsperanto = Vikivortaro.allEsperanto(dictionary)
            val vikiPages = File(folder, "vikivortaro")
            vikiPages.mkdirs()
            for (word in vikiEsperanto.keys) {
                val path = "vikivortaro/${pageNames.of(word)}.html"
                sitemap.add(path)
                File(folder, path).writeText(vikiPage(dictionary, esperantoIndex, links, word, languageNames, analysis, path))
            }
            println("${vikiEsperanto.size} pages of Vikivortaro")
            /* The words only "Vortoj de la bona lingvo" has: a page each */
            listOnly = BonaLingvo.allEntries(dictionary)
                .filter { Vikivortaro.revoEsperanto(esperantoIndex, it.word) == null && it.word !in vikiEsperanto }
                .associateBy { it.word }
            val listPages = File(folder, "bonalingvo")
            listPages.mkdirs()
            for (entry in listOnly.values) {
                val path = "bonalingvo/${pageNames.of(entry.word)}.html"
                sitemap.add(path)
                File(folder, path).writeText(listOnlyPage(entry, esperantoIndex, links, path))
            }
            println("${listOnly.size} pages of Vortoj de la bona lingvo")
            this.vikiEsperanto = vikiEsperanto
            val listRows = ArrayList<String>()
            val vikiRows = ArrayList<String>()
            val vikiEsperantoRows = ArrayList<String>()
            Inserts(sql, "INSERT INTO vortoj_nova (lingvo, sxlosilo, faldita, vorto, artikolo, sekcio, ekzemplo, ordo, rango) VALUES ").use { entries ->
                val indices = assets.list("indices").filter { it.startsWith("index-") && it.endsWith(".bin") }
                for (index in indices) {
                    val language = index.removePrefix("index-").removeSuffix(".bin")
                    if (!kept(language))
                        continue
                    val esperanto = language == "eo"
                    val trie = assets.open("indices/$index").use { Trie(it) }
                    val found = ArrayList<Pair<String, SearchResult>>()
                    trie.forEachEntry { key, result -> found.add(key to result) }
                    val ordered = searchOrder(found, language)
                    val ranks = if (esperanto) IdentityHashMap() else ranks(ordered, language)
                    val revoKeys = ordered.map { (key, result) -> orderKey(result.word, sortKey(key, esperanto), esperanto) }
                    /* Vikivortaro's words among them, as the app's mixed: each
                     * after Reta Vortaro's that come before it or with it */
                    val viki = vikiItems(language, vikiEsperanto, vikiRows, vikiEsperantoRows)
                    fun revo(i: Int, place: Int) {
                        val (key, result) = ordered[i]
                        /* The letters typed as two, as the app's search
                         * (Trie's LETTER_PAIRS): "oe" finds "œ", "Strasse"
                         * Straße, "Mueller" Müller */
                        var pairs = key
                        for ((letter, two) in LETTER_PAIRS)
                            pairs = pairs.replace(letter, two)
                        val folded = pairs.takeIf { it != key }?.let(::quote) ?: "NULL"
                        entries.add("${quote(language)}, ${quote(key)}, $folded, ${quote(result.word)}, ${result.article}, ${wordSection(result)}, ${if (result.isExample) 1 else 0}, $place, ${ranks[result] ?: 0}")
                    }
                    /* In Esperanto, then the list's own words among them all,
                     * as the app mixes them in too */
                    var all = mixedKeys(ordered.indices.map { i -> revoKeys[i] to { place: Int -> revo(i, place) } }, viki)
                    if (esperanto)
                        all = mixedKeys(all, listItems(listRows))
                    for ((place, item) in all.withIndex())
                        item.second(place)
                    println("$language: ${found.size}" + if (viki.isEmpty()) "" else " and ${viki.size} of Vikivortaro")
                }
            }
            Inserts(sql, "INSERT INTO vikivortoj_nova (lingvo, sxlosilo, faldita, vorto, eo, artikolo, sekcio, ekzemplo, pagxo, difino, konsilo, komputeko, ordo) VALUES ")
                .use { inserts -> vikiRows.forEach(inserts::add) }
            Inserts(sql, "INSERT INTO vikieo_nova (vorto, sxlosilo, vikio, difino, priskribo, fremdaj, konsilo, pagxo, komputeko, ordo) VALUES ")
                .use { inserts -> vikiEsperantoRows.forEach(inserts::add) }
            Inserts(sql, "INSERT INTO bonalingvo_nova (vorto, sxlosilo, malrekomendata, konsilo, pagxo, ordo) VALUES ")
                .use { inserts -> listRows.forEach(inserts::add) }
            Inserts(sql, "INSERT INTO proponoj_nova (sxlosilo, vorto, anstataux, partoj) VALUES ")
                .use { inserts -> proposalRows().forEach(inserts::add) }
            writeAnalysis(sql)
            sql.write(SWAP)
        }
        writeLanguages()
        /* The pages "Pri", from the app's texts */
        sitemap.addAll(InfoPages(strings, assets, links).write(folder))
        writeSitemap()
        copyIcons()
        copyWeb()
        println("Written in $folder")
    }

    /**
     * The entries of an index in the order the app's search gives them
     * (DictionarySearch.searchAs), so that the website, which only sorts by
     * this place, lists them as the app does: from the index's order, by
     * the app's orderKey, which puts an expression where the word it is
     * filed under is ("se comprendre" right after "comprendre", before
     * "comprendre à moitié"), computed for the key it is filed under. The
     * entries of the same word are then ordered as the app does (ranks).
     * Exact for a word typed in full; for a part of one, the app may place
     * an expression by an earlier word of it ("co" in "commencer à
     * comprendre").
     */
    fun searchOrder(entries: List<Pair<String, SearchResult>>, language: String): List<Pair<String, SearchResult>> {
        val esperanto = language == "eo"
        /* The order the app's search finds them in (Trie.searchIgnoringAccents):
         * the keys in alphabetical order, accents aside, the one without
         * accent first ("cote", "coté", "côte"); under each key, the word
         * itself, then the word with a clarification, then the expressions
         * ("livre", "livre (monnaie)", "dans le livre") */
        fun kind(key: String, word: String): Int {
            val lower = word.lowercase(Locale.ROOT)
            return if (lower == key) 0 else if (lower.startsWith("$key (")) 1 else 2
        }
        val found = entries.withIndex()
            .sortedWith(compareBy<IndexedValue<Pair<String, SearchResult>>> { sortKey(it.value.first, esperanto) }
                .thenBy { it.value.first }
                .thenBy { kind(it.value.first, it.value.second.word) }
                .thenBy { it.index })
            .map { it.value }
        /* Then by the app's orderKey, keeping that order where it is the same */
        val sorted = found.withIndex()
            .map { (at, entry) -> Triple(orderKey(entry.second.word, sortKey(entry.first, esperanto), esperanto), at, entry) }
            .sortedWith(compareBy<Triple<String, Int, Pair<String, SearchResult>>> { it.first }.thenBy { it.second })
            .map { it.third }
            .toMutableList()
        return sorted
    }

    /**
     * The place of each entry among the entries of the same word that
     * follow each other, in the app's order for them (inSearchOrder:
     * "raison", kialo then tialo). The app orders them so only among the
     * first results of a search, the ones seen; index.php does the same with
     * these places.
     */
    fun ranks(ordered: List<Pair<String, SearchResult>>, language: String): IdentityHashMap<SearchResult, Int> {
        val ranks = IdentityHashMap<SearchResult, Int>()
        var start = 0
        while (start < ordered.size) {
            val word = ordered[start].second.word.lowercase(Locale.ROOT)
            var end = start + 1
            while (end < ordered.size && ordered[end].second.word.lowercase(Locale.ROOT) == word)
                end++
            /* In the order the app gives them to it: written as typed first
             * (inTypedCase), for a word typed in small letters, the usual */
            if (end - start > 1)
                DictionarySearch.inSearchOrder(dictionary, ordered.subList(start, end).map { it.second }
                    .sortedBy { if (it.word.firstOrNull()?.isUpperCase() == true) 1 else 0 }, language)
                    .forEachIndexed { rank, result -> ranks[result] = rank }
            start = end
        }
        return ranks
    }

    val pageNames = PageNames()

    /* The Esperanto words only Vikivortaro has, and those only the list has */
    var vikiEsperanto: Map<String, Map<String, VikiResult>> = emptyMap()
    var listOnly: Map<String, BonaLingvoEntry> = emptyMap()

    /** The page of an Esperanto word Reta Vortaro doesn't have, from the
     * site's root, if it has one: Vikivortaro's, else the list's */
    fun pageOf(word: String): String? = when (word) {
        in vikiEsperanto -> "vikivortaro/${pageNames.of(word)}"
        in listOnly -> "bonalingvo/${pageNames.of(word)}"
        else -> null
    }

    /** The words only the list has, as its search gives them (BonaLingvo.search:
     * in the order of the search in Esperanto), each with its key among the
     * others and what writes its row */
    fun listItems(rows: MutableList<String>): List<Pair<String, (Int) -> Unit>> =
        listOnly.values.sortedBy { sortKey(it.word, esperanto = true) }.map { entry ->
            orderKey(entry.word, sortKey(entry.word, true), true) to { place: Int ->
                rows.add("${quote(entry.word)}, ${quote(entry.word.lowercase(Locale.ROOT))}, ${if (entry.discouragedEverywhere) 1 else 0}, " +
                    "${quote(preferredLineHtml(entry))}, ${quote(pageOf(entry.word)!!)}, $place")
            }
        }

    /** The words the list proposes that no dictionary has, typed in full:
     * "Vortoj de la bona lingvo proponas „uato“ anstataŭ ŭato", each word it
     * is proposed instead of a link, to its article or its page */
    fun proposalRows(): List<String> =
        BonaLingvo.allProposed(dictionary, esperantoIndex).map { (key, proposal) ->
            val (written, instead) = proposal
            val links = instead.joinToString(", ") { (entry, found) ->
                val href = found?.let { links.article(it.article, it.mark, -1)?.let { link -> "vortoj/$link" } }
                    ?: pageOf(entry.word)?.let { "$it.html" }
                    ?: ("?q=" + java.net.URLEncoder.encode(entry.word, "UTF-8"))
                "<a href=\"${escapeHtml(href)}\">${escapeHtml(entry.word)}</a>"
            }
            /* Its parts as the group cut it, which the page shows rather
             * than a guess, as the app (its listParts) */
            val parts = instead.flatMap { it.first.preferred }
                .firstOrNull { Vikivortaro.key(it.word) == Vikivortaro.key(key) && it.parts != null }?.parts
            "${quote(key)}, ${quote(written)}, ${quote(links)}, ${parts?.let(::quote) ?: "NULL"}"
        }

    /**
     * Vikivortaro's words of a language as its search gives them, each
     * with the key that puts it among Reta Vortaro's (orderKey) and what
     * writes its rows once its place is known: in another language, the
     * words its Wiktionary translates (Vikivortaro.allResults); in
     * Esperanto, the words only Vikivortaro has, one row for each
     * Wiktionary that has it, the website choosing by its reader's
     * languages.
     */
    fun vikiItems(
        language: String,
        vikiEsperanto: Map<String, Map<String, VikiResult>>,
        rows: MutableList<String>,
        esperantoRows: MutableList<String>,
    ): List<Pair<String, (Int) -> Unit>> {
        fun nullable(value: Int?) = value?.toString() ?: "NULL"
        if (language == "eo")
            return vikiEsperanto.keys.sortedBy { sortKey(it, esperanto = true) }.map { word ->
                orderKey(word, sortKey(word, true), true) to { place: Int ->
                    val advice = BonaLingvo.discouraged(dictionary, word)?.let(::preferredLineHtml).orEmpty()
                    for ((code, result) in vikiEsperanto.getValue(word))
                        esperantoRows.add("${quote(word)}, ${quote(word.lowercase(Locale.ROOT))}, ${quote(code)}, ${quote(result.definition.orEmpty())}, " +
                            "${quote(result.description.orEmpty())}, ${quote(result.foreignWords.joinToString(", "))}, ${quote(advice)}, ${quote("vikivortaro/" + pageNames.of(word))}, ${if (result.komputeko) 1 else 0}, $place")
                }
            }
        val viki = VikiLanguage.of(language) ?: return emptyList()
        return Vikivortaro.allResults(dictionary, viki).map { result ->
            orderKey(result.foreign, sortKey(result.foreign, false), false) to { place: Int ->
                val revo = result.revo
                val page = if (revo == null) pageOf(result.esperanto)?.let(::quote) ?: "NULL" else "NULL"
                val advice = BonaLingvo.discouraged(dictionary, result)?.let(::preferredLineHtml).orEmpty()
                /* In German, umlauts and ß spelled out, as its search finds
                 * them: "Strasse" Straße */
                val lower = result.foreign.lowercase(Locale.ROOT)
                val folded = if (viki == VikiLanguage.GERMAN) Vikivortaro.spelledOut(result.foreign).takeIf { it != lower }?.let(::quote) ?: "NULL"
                    else "NULL"
                rows.add("${quote(language)}, ${quote(lower)}, $folded, ${quote(result.foreign)}, ${quote(result.esperanto)}, " +
                    "${nullable(revo?.article)}, ${nullable(revo?.let(::wordSection))}, ${if (revo?.isExample == true) 1 else 0}, $page, " +
                    "${quote(result.definition.orEmpty())}, ${quote(advice)}, ${if (result.komputeko) 1 else 0}, $place")
            }
        }
    }

    /** [others] among [words], each after those whose key comes before
     * its own or is the same, in their order: the app's mixed */
    fun mixedKeys(words: List<Pair<String, (Int) -> Unit>>, others: List<Pair<String, (Int) -> Unit>>): List<Pair<String, (Int) -> Unit>> {
        val mixed = ArrayList<Pair<String, (Int) -> Unit>>(words.size + others.size)
        var next = 0
        for (other in others) {
            while (next < words.size && words[next].first <= other.first)
                mixed.add(words[next++])
            mixed.add(other)
        }
        mixed.addAll(words.subList(next, words.size))
        return mixed
    }

    /** The Esperanto section a result shows: a translation points to its
     * word, or to the translations of the article, then shown from its
     * first word, as the app does */
    fun wordSection(result: SearchResult): Int {
        val sections = words.getOrNull(result.article) ?: return 0
        return if (result.mark in sections) result.mark else sections.firstOrNull() ?: 0
    }

    /** The names of the languages that have an index, for the search
     * page: lingvoj.php returns them, by code */
    fun writeLanguages() {
        val indexed = assets.list("indices").map { it.removePrefix("index-").removeSuffix(".bin") }.filter(kept).toSet()
        File(folder, "lingvoj.php").bufferedWriter().use { out ->
            out.write("<?php\n/* Written by the export (export/): the languages of the search, by code */\nreturn [\n")
            for ((code, name) in languageNames.entries.filter { it.key in indexed }.sortedBy { if (it.key == "eo") "" else it.value })
                out.write("    '${phpString(code)}' => '${phpString(name)}',\n")
            out.write("];\n")
        }
        /* The same for the settings of the pages (serco.js) */
        File(folder, "lingvoj.json").writeText(
            languageNames.entries.filter { it.key in indexed && it.key != "eo" }.sortedBy { it.value }
                .joinToString(",\n", "{\n", "\n}\n") { (code, name) -> "  \"${jsonString(code)}\": \"${jsonString(name)}\"" },
        )
    }

    /** The analysis of the words in the browser (the module :analizo, core's
     * WordAnalysis compiled to JavaScript), and the forms of the index of
     * Esperanto it looks up, as IndexEntries does in the app: each in small
     * letters, "^" before one the index has only with a capital, as a name,
     * and after a tab the officiality of its root (0 the Fundamento), if
     * official, by which the analysis prefers "alta" to "alto"; the app's
     * texts around it (tekstoj.json). In the
     * table analizeroj, the entry the app opens for each form, with its
     * definition: the official one, in the same case, as IndexEntries
     * chooses it */
    /* The entries of the index as the analysis looks them up, the official
     * one of two first */
    val entries by lazy {
        val levels = Officiality.articleLevels(Officiality.parse(assets.openText("officiality.txt").readText()))
        IndexEntries(esperantoIndex) { levels[it] }
    }
    val strings by lazy { AppStrings(File("app/src/main/res/values/strings.xml")) }
    val analysis by lazy { AnalysisHtml(dictionary, entries, links, strings) }

    fun writeAnalysis(sql: Writer) {
        val target = File(folder, "analizo")
        target.mkdirs()
        val exact = HashMap<String, Boolean>()
        esperantoIndex.forEachEntry { _, result ->
            val lower = result.word.lowercase(Locale.ROOT)
            /* A piece of a word is letters, "-ej" a hyphen too: not "ne pli" */
            if (lower.all { it in ANALYSED_LETTERS })
                exact[lower] = (exact[lower] ?: false) || result.word == lower
        }
        target.resolve("formoj.txt").writeText(exact.keys.sorted().joinToString("\n", postfix = "\n") { form ->
            (if (exact.getValue(form)) form else "^$form") + (entries.level(form)?.let { "\t$it" } ?: "")
        })
        Inserts(sql, "INSERT INTO analizeroj_nova (formo, artikolo, sekcio) VALUES ").use { inserts ->
            for (form in exact.keys.sorted())
                entries.result(form)?.let { inserts.add("${quote(form)}, ${it.article}, ${wordSection(it)}") }
        }
        /* What the app says around it, in its words */
        target.resolve("tekstoj.json").writeText(
            listOf("analysis_maybe", "analysis_parts", "analysis_or", "analysis_note", "analysis_more",
                "ending_as", "ending_is", "ending_os", "ending_us", "ending_u")
                .joinToString(",\n", "{\n", "\n}\n") { "  \"$it\": \"${jsonString(strings[it])}\"" },
        )
        val compiled = File("analizo/build/compileSync/js/main/productionLibrary/kotlin")
        val modules = compiled.listFiles { file -> file.name.endsWith(".mjs") }.orEmpty()
        if (modules.isEmpty())
            error("No analysis in JavaScript: ./gradlew :analizo:jsProductionLibraryCompileSync")
        for (module in modules)
            module.copyTo(File(target, module.name), overwrite = true)
    }

    /* The pages search engines may list, from the site's root: robots.txt
     * (web/) points to the sitemap made of them */
    val sitemap = ArrayList<String>()

    /** sitemap.xml: the home page, then every page of a word and the pages
     * "Pri" (the file names are plain ASCII, nothing to escape) */
    fun writeSitemap() {
        check(sitemap.size < 50_000) { "A sitemap holds 50,000 addresses at most: split it" }
        File(folder, "sitemap.xml").bufferedWriter().use { out ->
            out.write("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<urlset xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\">\n")
            for (path in listOf("") + sitemap)
                out.write("<url><loc>$SITE$path</loc></url>\n")
            out.write("</urlset>\n")
        }
        println("${sitemap.size + 1} pages in sitemap.xml")
    }

    fun copyIcons() {
        val target = File(folder, "fakoj")
        target.mkdirs()
        for ((code, file) in icons)
            file.copyTo(File(target, "${code.lowercase(Locale.ROOT)}.png"), overwrite = true)
    }

    /** The search page and the style, from web/; in index.php, the
     * addresses of the style and the script with their version */
    /* The words of Reta Vortaro's cards, for the home page */
    var wordCount = 0

    fun copyWeb() {
        val web = File("web")
        web.walkTopDown().filter { it.isFile && (!it.name.startsWith(".") || it.name == ".htaccess") && it.name !in setOf("config.php", "config.example.php", "README.md") }.forEach {
            val target = File(folder, it.relativeTo(web).path)
            target.parentFile.mkdirs()
            if (it.name == "index.php")
                target.writeText(it.readText().replace("href=\"stilo.css\"", "href=\"stilo.css?v=$VERSION\"").replace("src=\"serco.js\"", "src=\"serco.js?v=$VERSION\"")
                    /* The inline script, the same as the static pages' (komuna.php
                     * sends the policy) */
                    .replace("{{KAPA_SKRIPTO}}", HEAD_SCRIPT)
                    /* What the home page says of the dictionary, counted */
                    .replace("{{VORTOJ}}", "%,d".format(Locale.ROOT, wordCount).replace(",", "\u202f"))
                    .replace("{{LINGVOJ}}", languageNames.keys.count { it != "eo" && kept(it) }.toString())
                    .replace("{{SITE}}", SITE))
            else if (it.name == "robots.txt")
                target.writeText(it.readText().replace("{{SITE}}", SITE))
            else if (it.name == "komuna.php")
                target.writeText(it.readText().replace("{{CSP}}", CONTENT_SECURITY_POLICY))
            else
                it.copyTo(target, overwrite = true)
        }
    }

    /** A short digest of the style and the script */
    fun version(): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        for (name in listOf("stilo.css", "serco.js"))
            digest.update(File("web", name).readBytes())
        return digest.digest().take(4).joinToString("") { "%02x".format(it) }
    }
}

private fun jsonString(text: String) = text.replace("\\", "\\\\").replace("\"", "\\\"")

/* The letters of the forms the analysis looks up */
private val ANALYSED_LETTERS = ("abcĉdefgĝhĥijĵklmnoprsŝtuŭvz-").toSet()

/* As Trie's LETTER_PAIRS */
private val LETTER_PAIRS = mapOf("œ" to "oe", "æ" to "ae", "ü" to "ue", "ä" to "ae", "ö" to "oe", "ß" to "ss")

private val SENSE_PARAGRAPH = Regex("""^\s*\d+\.(\s|$)""")

private fun phpString(text: String) = text.replace("\\", "\\\\").replace("'", "\\'")

/** A string for MariaDB's SQL: in quotes, its quotes and backslashes
 * escaped */
private fun quote(text: String): String = buildString(text.length + 2) {
    append('\'')
    for (c in text)
        when (c) {
            '\'' -> append("''")
            '\\' -> append("\\\\")
            '\u0000' -> append("\\0")
            else -> append(c)
        }
    append('\'')
}

/** Rows written as INSERTs of many rows each: faster to import */
private class Inserts(val out: Writer, val start: String) : AutoCloseable {
    private var rows = 0

    fun add(row: String) {
        out.write(if (rows == 0) start else ",")
        out.write("\n($row)")
        if (++rows == ROWS_PER_INSERT)
            close()
    }

    override fun close() {
        if (rows > 0)
            out.write(";\n")
        rows = 0
    }
}

/* The new tables in the place of the old ones, all at once: RENAME TABLE
 * is atomic, so a search reads either the old index or the new one, never
 * half of each nor none (security review, 2026-12-01). The first time,
 * empty old tables stand in for the missing ones */
private val SWAP = buildString {
    val tables = listOf("vortoj", "vikivortoj", "vikieo", "bonalingvo", "proponoj", "analizeroj", "sekcioj", "artikoloj")
    append("\n")
    for (table in tables)
        append("CREATE TABLE IF NOT EXISTS $table LIKE ${table}_nova;\n")
    append("DROP TABLE IF EXISTS ${tables.joinToString(", ") { "${it}_malnova" }};\n")
    append("RENAME TABLE ${tables.joinToString(", ") { "$it TO ${it}_malnova, ${it}_nova TO $it" }};\n")
    append("DROP TABLE ${tables.joinToString(", ") { "${it}_malnova" }};\n")
}

/* The tables: utf8mb4_unicode_520_ci compares without case and accents,
 * "hundo" finds "Hundo" and "cevalo" "ĉevalo" */
private const val SCHEMA = """-- The search index of Bona vortaro, written by its export (export/)
SET NAMES utf8mb4;
-- Filled as new tables, *_nova, which the end of the file puts in the
-- place of the old ones at once (SWAP): the search never stops
DROP TABLE IF EXISTS vortoj_nova, vikivortoj_nova, vikieo_nova, bonalingvo_nova, proponoj_nova, analizeroj_nova, sekcioj_nova, artikoloj_nova;

CREATE TABLE artikoloj_nova (
  numero SMALLINT UNSIGNED NOT NULL PRIMARY KEY,
  dosiero VARCHAR(64) NOT NULL,
  titolo VARCHAR(255) NOT NULL,
  -- Whether the article is of a root and its endings, "am/i", rather than
  -- of a word of its own, "pro" (the app's hasRoot)
  radiko TINYINT(1) NOT NULL,
  -- Its first word: a link to it opens the article at its top
  unua SMALLINT UNSIGNED NOT NULL
) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_520_ci;

CREATE TABLE sekcioj_nova (
  artikolo SMALLINT UNSIGNED NOT NULL,
  sekcio SMALLINT UNSIGNED NOT NULL,
  vorto VARCHAR(255) NOT NULL,
  difino VARCHAR(400) NOT NULL,
  -- Whether the word has numbered senses
  pluraj TINYINT(1) NOT NULL,
  PRIMARY KEY (artikolo, sekcio)
) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_520_ci;

CREATE TABLE vortoj_nova (
  lingvo VARCHAR(8) NOT NULL,
  -- The key the index files the entry under: "comprendre" for "commencer
  -- à comprendre", which a search for "compr" finds
  sxlosilo VARCHAR(1000) NOT NULL,
  -- The key with its ligatures, umlauts and ß as two letters ("oe" for
  -- "œ", "ss" for "ß"), as the app's search finds them, if it has any
  faldita VARCHAR(1000) NULL,
  vorto VARCHAR(1000) NOT NULL,
  artikolo SMALLINT UNSIGNED NOT NULL,
  sekcio SMALLINT UNSIGNED NOT NULL,
  ekzemplo TINYINT(1) NOT NULL,
  -- The place the app's search gives it in its language
  ordo INT UNSIGNED NOT NULL,
  -- Among the entries of the same word next to it, its place in the app's
  -- order for them, which the app applies to its first results only
  rango SMALLINT UNSIGNED NOT NULL,
  KEY serco (lingvo, sxlosilo(100)),
  KEY faldita (lingvo, faldita(100))
) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_520_ci;

-- The words a Wiktionary (French, English, German) translates into
-- Esperanto that Reta Vortaro doesn't give: their article if Reta Vortaro
-- has the Esperanto word, else the page of the word in vikivortaro/
CREATE TABLE vikivortoj_nova (
  lingvo VARCHAR(8) NOT NULL,
  sxlosilo VARCHAR(1000) NOT NULL,
  -- In German, its umlauts and ß spelled out ("strasse"), if it has any
  faldita VARCHAR(1000) NULL,
  vorto VARCHAR(1000) NOT NULL,
  eo VARCHAR(1000) NOT NULL,
  artikolo SMALLINT UNSIGNED NULL,
  sekcio SMALLINT UNSIGNED NULL,
  ekzemplo TINYINT(1) NOT NULL,
  pagxo VARCHAR(255) NULL,
  -- The first sense in the Esperanto Wiktionary, for a word Reta Vortaro lacks
  difino VARCHAR(2000) NOT NULL,
  -- What "Vortoj de la bona lingvo" says to say instead, if it advises against it (HTML)
  konsilo VARCHAR(2000) NOT NULL,
  -- Whether the Esperanto word comes from Komputeko, not from Wiktionary
  komputeko TINYINT(1) NOT NULL,
  -- Its place among Reta Vortaro's entries of its language (vortoj.ordo)
  ordo INT UNSIGNED NOT NULL,
  KEY serco (lingvo, sxlosilo(100)),
  KEY faldita (lingvo, faldita(100))
) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_520_ci;

-- The words only "Vortoj de la bona lingvo" has, with what to say instead
CREATE TABLE bonalingvo_nova (
  vorto VARCHAR(255) NOT NULL,
  sxlosilo VARCHAR(255) NOT NULL,
  -- Advised against in all its senses
  malrekomendata TINYINT(1) NOT NULL,
  -- "prefere …" or "ankaŭ eblas diri …" (HTML)
  konsilo VARCHAR(2000) NOT NULL,
  pagxo VARCHAR(255) NOT NULL,
  ordo INT UNSIGNED NOT NULL,
  KEY serco (sxlosilo(100))
) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_520_ci;

-- The words the list proposes that no dictionary has, by their key
-- (accents and case aside), with the words they are proposed instead of
CREATE TABLE proponoj_nova (
  sxlosilo VARCHAR(255) NOT NULL PRIMARY KEY,
  vorto VARCHAR(255) NOT NULL,
  -- The words it is proposed instead of, links (HTML)
  anstataux VARCHAR(2000) NOT NULL,
  -- Its parts as the group cut it, "urin·kanal·inflam·o", if given
  partoj VARCHAR(255) NULL
) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_520_ci;

-- The entry of each form the analysis of a word looks up ("kafejo",
-- "-ej", "mal-"), in small letters, as the app chooses it: written so
-- exactly (accents and hyphens count), the official one first
CREATE TABLE analizeroj_nova (
  formo VARCHAR(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL PRIMARY KEY,
  artikolo SMALLINT UNSIGNED NOT NULL,
  sekcio SMALLINT UNSIGNED NOT NULL
) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_520_ci;

-- The Esperanto words only Vikivortaro has, once for each Wiktionary
-- (vikio) that has them, with what it says of them
CREATE TABLE vikieo_nova (
  vorto VARCHAR(1000) NOT NULL,
  sxlosilo VARCHAR(1000) NOT NULL,
  vikio VARCHAR(8) NOT NULL,
  difino VARCHAR(2000) NOT NULL,
  priskribo VARCHAR(4000) NOT NULL,
  fremdaj VARCHAR(4000) NOT NULL,
  konsilo VARCHAR(2000) NOT NULL,
  pagxo VARCHAR(255) NOT NULL,
  -- Whether the word comes from Komputeko, not from Wiktionary
  komputeko TINYINT(1) NOT NULL,
  ordo INT UNSIGNED NOT NULL,
  KEY serco (sxlosilo(100))
) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_520_ci;

"""
