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
import io.github.kotchwane.bonavortaro.ReaderSettings
import io.github.kotchwane.bonavortaro.SearchResult
import io.github.kotchwane.bonavortaro.Trie
import io.github.kotchwane.bonavortaro.WordPreview
import java.util.IdentityHashMap
import java.util.Locale
import java.io.File
import java.io.Writer
import kotlin.system.exitProcess

/* How many entries an index can have: the Esperanto one, the largest,
 * has some hundred thousand */
private const val MOST_ENTRIES = 4_000_000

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

    val origins = Origins(assets)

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
            for (number in 0 until count) {
                val data = ArticleFiles.article(assets, number)
                val file = links.file(number) ?: error("No file for the article $number")
                val eo = data.sections.withIndex().filter { it.value.language == "eo" }
                words.add(eo.map { it.index }.toIntArray())
                for (section in data.sections)
                    if (section.language != "eo" && section.language !in languageNames)
                        languageNames[section.language] = section.header.text.trim()
                val notes = origins.notes(eo.map { it.index to plainTitle(it.value.header) }, file)
                File(pages, "$file.html").writeText(articlePage(data, number, links, languageNames, kept, notes))
                articleRows.add("$number, ${quote(file)}, ${quote(eo.firstOrNull()?.let { plainTitle(it.value.header) } ?: plainTitle(data.title))}")
                for ((index, section) in eo) {
                    val preview = WordPreview(plainTitle(section.header), definitionOf(section.content))
                    previews[key(number, index)] = preview
                    sectionRows.add("$number, $index, ${quote(preview.title)}, ${quote(preview.definition)}")
                }
            }
            Inserts(sql, "INSERT INTO artikoloj (numero, dosiero, titolo) VALUES ").use { inserts -> articleRows.forEach(inserts::add) }
            Inserts(sql, "INSERT INTO sekcioj (artikolo, sekcio, vorto, difino) VALUES ").use { inserts -> sectionRows.forEach(inserts::add) }
            println("$count articles")
            Inserts(sql, "INSERT INTO vortoj (lingvo, vorto, artikolo, sekcio, ekzemplo, rango) VALUES ").use { entries ->
                val results = arrayOfNulls<SearchResult>(MOST_ENTRIES)
                val indices = assets.list("indices").filter { it.startsWith("index-") && it.endsWith(".bin") }
                for (index in indices) {
                    val language = index.removePrefix("index-").removeSuffix(".bin")
                    if (!kept(language))
                        continue
                    val trie = assets.open("indices/$index").use { Trie(it) }
                    val found = trie.search("", results)
                    val ranks = if (language == "eo") IdentityHashMap() else ranks(results, found, language)
                    for (i in 0 until found) {
                        val result = results[i]!!
                        entries.add("${quote(language)}, ${quote(result.word)}, ${result.article}, ${wordSection(result)}, ${if (result.isExample) 1 else 0}, ${ranks[result] ?: 0}")
                    }
                    println("$language: $found")
                }
            }
        }
        writeLanguages()
        copyIcons()
        copyWeb()
        println("Written in $folder")
    }

    /** The place of each entry among the entries of the same word, as the
     * app orders them ("raison": kialo, then tialo): the app's own order,
     * by DictionarySearch.inSearchOrder, from the index's. The index
     * doesn't always give them next to each other: it files "donner raison
     * à" under "raison" too. Esperanto's words keep the index's order, as
     * in the app. */
    fun ranks(results: Array<SearchResult?>, found: Int, language: String): IdentityHashMap<SearchResult, Int> {
        val ranks = IdentityHashMap<SearchResult, Int>()
        val groups = LinkedHashMap<String, MutableList<SearchResult>>()
        for (i in 0 until found)
            groups.getOrPut(results[i]!!.word.lowercase(Locale.ROOT)) { ArrayList(1) }.add(results[i]!!)
        for (group in groups.values)
            if (group.size > 1)
                DictionarySearch.inSearchOrder(dictionary, group, language).forEachIndexed { rank, result -> ranks[result] = rank }
        return ranks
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

    fun copyIcons() {
        val target = File(folder, "fakoj")
        target.mkdirs()
        for ((code, file) in icons)
            file.copyTo(File(target, "${code.lowercase(Locale.ROOT)}.png"), overwrite = true)
    }

    /** The search page and the style, from web/; in index.php, the
     * addresses of the style and the script with their version */
    fun copyWeb() {
        val web = File("web")
        web.walkTopDown().filter { it.isFile && !it.name.startsWith(".") && it.name !in setOf("config.php", "config.example.php", "README.md") }.forEach {
            val target = File(folder, it.relativeTo(web).path)
            target.parentFile.mkdirs()
            if (it.name == "index.php")
                target.writeText(it.readText().replace("href=\"stilo.css\"", "href=\"stilo.css?v=$VERSION\"").replace("src=\"serco.js\"", "src=\"serco.js?v=$VERSION\""))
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

/* The tables: utf8mb4_unicode_520_ci compares without case and accents,
 * "hundo" finds "Hundo" and "cevalo" "ĉevalo" */
private const val SCHEMA = """-- The search index of Bona vortaro, written by its export (export/)
SET NAMES utf8mb4;
DROP TABLE IF EXISTS vortoj, sekcioj, artikoloj;

CREATE TABLE artikoloj (
  numero SMALLINT UNSIGNED NOT NULL PRIMARY KEY,
  dosiero VARCHAR(64) NOT NULL,
  titolo VARCHAR(255) NOT NULL
) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_520_ci;

CREATE TABLE sekcioj (
  artikolo SMALLINT UNSIGNED NOT NULL,
  sekcio SMALLINT UNSIGNED NOT NULL,
  vorto VARCHAR(255) NOT NULL,
  difino VARCHAR(400) NOT NULL,
  PRIMARY KEY (artikolo, sekcio)
) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_520_ci;

CREATE TABLE vortoj (
  lingvo VARCHAR(8) NOT NULL,
  vorto VARCHAR(1000) NOT NULL,
  artikolo SMALLINT UNSIGNED NOT NULL,
  sekcio SMALLINT UNSIGNED NOT NULL,
  ekzemplo TINYINT(1) NOT NULL,
  -- Among the entries of the same word, the place the app gives it
  rango SMALLINT UNSIGNED NOT NULL,
  KEY serco (lingvo, vorto(100))
) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_520_ci;

"""
