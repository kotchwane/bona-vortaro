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

import io.github.kotchwane.bonavortaro.ArticleData
import io.github.kotchwane.bonavortaro.SectionData
import io.github.kotchwane.bonavortaro.TextData

/* The types of the spans, as prevodb writes them (ArticleLoader's SPAN_*) */
internal object Span {
    const val REFERENCE = 0
    const val SUPERSCRIPT = 1
    const val ITALIC = 2
    const val NOTE = 3
    const val BOLD = 4
    const val GRAMMAR = 5
    const val FIELD = 6
    const val EXAMPLE = 7
    const val LINK_TYPE = 8
    const val ABBREVIATION = 9
    const val SUBSCRIPT = 10
    const val STRIKETHROUGH = 11
    const val MISUSE = 12
    const val SOURCE = 13
    const val LINK = 14
    const val SENSE = 15
}

fun escapeHtml(text: String): String = buildString(text.length) {
    for (c in text)
        when (c) {
            '<' -> append("&lt;")
            '>' -> append("&gt;")
            '&' -> append("&amp;")
            '"' -> append("&quot;")
            else -> append(c)
        }
}

/** What the pages link to: the page of an article, the address of a
 * source, the code of a field */
class Links(
    /** The ReVo file of each article, "hund": its page is "hund.html" */
    private val files: List<String>,
    /** The addresses of assets/sources.txt, from 1 */
    private val sources: List<String>,
    /** The codes of assets/fields.txt, from 1 */
    private val fields: List<String>,
) {
    fun file(article: Int): String? = files.getOrNull(article)

    fun article(article: Int, section: Int, from: Int): String? =
        if (article == from) "#s$section" else file(article)?.let { "$it.html#s$section" }

    fun source(number: Int): String? = sources.getOrNull(number - 1)

    fun field(number: Int): String? = fields.getOrNull(number - 1)
}

/**
 * A text of an article as HTML: its spans as elements. The spans of the
 * articles nest, as ReVo's XML does; if two crossed, the inner one would
 * be closed and opened again around the end of the outer one.
 */
fun textHtml(data: TextData, links: Links, article: Int): String {
    class Tag(val start: Int, val end: Int, val open: String, val close: String)

    val tags = data.spans.mapNotNull { span ->
        val end = span.start + span.length
        if (span.start < 0 || span.length <= 0 || end > data.text.length)
            return@mapNotNull null
        fun tag(open: String, close: String) = Tag(span.start, end, open, close)
        when (span.type) {
            Span.REFERENCE -> links.article(span.data1, span.data2, article)
                ?.let { tag("<a href=\"${escapeHtml(it)}\">", "</a>") }
            Span.SUPERSCRIPT -> tag("<sup>", "</sup>")
            Span.SUBSCRIPT -> tag("<sub>", "</sub>")
            Span.ITALIC -> tag("<i>", "</i>")
            Span.BOLD -> tag("<b>", "</b>")
            Span.NOTE -> tag("<span class=\"rim\">", "</span>")
            Span.GRAMMAR -> tag("<span class=\"gram\">", "</span>")
            Span.FIELD -> tag("<span class=\"fako\"${links.field(span.data1)?.let { " data-fako=\"${escapeHtml(it)}\"" }.orEmpty()}>", "</span>")
            Span.EXAMPLE -> tag("<span class=\"ekz\">", "</span>")
            Span.LINK_TYPE -> tag("<span class=\"ref-tipo\">", "</span>")
            Span.ABBREVIATION -> tag("<abbr>", "</abbr>")
            Span.STRIKETHROUGH -> tag("<s>", "</s>")
            Span.MISUSE -> tag("<em class=\"mis\">", "</em>")
            Span.SOURCE -> links.source(span.data1)
                ?.let { tag("<a class=\"fonto\" href=\"${escapeHtml(it)}\" rel=\"nofollow\">", "</a>") }
                ?: tag("<span class=\"fonto\">", "</span>")
            Span.LINK -> links.source(span.data1)
                ?.let { tag("<a class=\"ekstera\" href=\"${escapeHtml(it)}\" rel=\"nofollow\">", "</a>") }
            /* The sense a reference points to: the pages have no anchor
             * for the senses yet */
            Span.SENSE -> null
            else -> null
        }
    }
    /* The outer ones first: they start first, or are longer */
    val starting = tags.sortedWith(compareBy<Tag> { it.start }.thenByDescending { it.end })

    val out = StringBuilder()
    val open = ArrayList<Tag>()
    var next = 0
    fun closeAt(position: Int) {
        while (open.any { it.end <= position }) {
            /* Closes down to the innermost one that ends, then opens again
             * those that go on */
            val reopen = ArrayList<Tag>()
            while (true) {
                val top = open.removeAt(open.lastIndex)
                out.append(top.close)
                if (top.end <= position)
                    break
                reopen.add(top)
            }
            for (tag in reopen.asReversed()) {
                out.append(tag.open)
                open.add(tag)
            }
        }
    }
    for (i in 0..data.text.length) {
        closeAt(i)
        while (next < starting.size && starting[next].start == i) {
            out.append(starting[next].open)
            open.add(starting[next])
            next++
        }
        if (i < data.text.length)
            when (val c = data.text[i]) {
                '<' -> out.append("&lt;")
                '>' -> out.append("&gt;")
                '&' -> out.append("&amp;")
                else -> out.append(c)
            }
    }
    return out.toString()
}

/** A title without its officiality marks nor the slash of its root:
 * "* hund/o" → "hundo" */
fun plainTitle(data: TextData): String {
    val marks = data.spans.filter { it.type == Span.SUPERSCRIPT }
        .filter { span ->
            val text = data.text.substring(span.start, (span.start + span.length).coerceAtMost(data.text.length)).trim()
            text == "*" || (text.isNotEmpty() && text.all { it.isDigit() } &&
                (span.start == 0 || !data.text[span.start - 1].isLetter()))
        }
    val text = StringBuilder(data.text)
    for (span in marks.sortedByDescending { it.start })
        text.delete(span.start, (span.start + span.length).coerceAtMost(text.length))
    return text.toString().replace("/", "").replace(Regex("\\s+"), " ").trim()
}

/** The languages whose translations are open on the pages; the others
 * are closed, the reader opens them */
private val OPEN_LANGUAGES = setOf("fr", "en")

/** The page of an article: its words, then their translations by
 * language */
fun articlePage(
    data: ArticleData,
    number: Int,
    links: Links,
    languageNames: Map<String, String>,
    /** The languages whose translations the page has */
    shown: (String) -> Boolean = { true },
): String {
    val words = data.sections.withIndex().filter { it.value.language == "eo" }
    val translations = data.sections.withIndex().filter { it.value.language != "eo" && shown(it.value.language) }
        .sortedBy { languageNames[it.value.language] ?: it.value.language }
    val title = words.firstOrNull()?.let { plainTitle(it.value.header) } ?: plainTitle(data.title)
    fun section(section: IndexedValue<SectionData>) =
        """<section id="s${section.index}"><h2>${textHtml(section.value.header, links, number)}</h2>""" +
            """<div class="enhavo">${textHtml(section.value.content, links, number)}</div></section>"""

    return buildString {
        append(pageStart(escapeHtml(title), "../"))
        append("<article>\n<h1>${textHtml(data.title, links, number)}</h1>\n")
        for (word in words)
            append(section(word)).append('\n')
        if (translations.isNotEmpty()) {
            append("<section class=\"tradukoj\"><h2>Tradukoj</h2>\n")
            for (translation in translations) {
                val code = translation.value.language
                val open = if (code in OPEN_LANGUAGES) " open" else ""
                append("<details id=\"s${translation.index}\" lang=\"${escapeHtml(code)}\"$open><summary>")
                append(textHtml(translation.value.header, links, number))
                append("</summary><div class=\"enhavo\">")
                append(textHtml(translation.value.content, links, number))
                append("</div></details>\n")
            }
            append("</section>\n")
        }
        links.file(number)?.let {
            append("<p class=\"deveno\">El <a href=\"https://reta-vortaro.de/revo/art/${escapeHtml(it)}.html\">Reta Vortaro</a>, ")
            append("<a href=\"https://www.gnu.org/licenses/old-licenses/gpl-2.0.html\">GPL 2</a>.</p>\n")
        }
        append("</article>\n")
        append(pageEnd())
    }
}

/** The start of a page, with the search form; [root]: the way to the
 * site's root from the page, "../" from an article */
fun pageStart(title: String, root: String, query: String = ""): String = """<!doctype html>
<html lang="eo">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>$title – Bona vortaro</title>
<link rel="stylesheet" href="${root}stilo.css">
</head>
<body>
<header><a class="nomo" href="${root}">Bona vortaro</a>
<form action="${root}" method="get" role="search"><input type="search" name="q" value="$query" placeholder="Serĉi vorton…" aria-label="Serĉi vorton"><button>Serĉi</button></form>
</header>
<main>
"""

fun pageEnd(): String = "</main>\n</body>\n</html>\n"
