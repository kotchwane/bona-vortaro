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


/* The types of links, by the number prevodb gives them (the app's
 * LinkType): what the symbol "↘" says, for one link and for several, and
 * its family, which gives its colour */
private class LinkKind(val one: String, val several: String, val family: String)

private val LINK_KINDS = listOf(
    LinkKind("vidu", "vidu", "alia"),
    LinkKind("homonimo", "homonimoj", "alia"),
    LinkKind("difino ĉe", "difino ĉe", "alia"),
    LinkKind("sinonimo", "sinonimoj", "egala"),
    LinkKind("antonimo", "antonimoj", "egala"),
    LinkKind("supernocio", "supernocioj", "hierarkio"),
    LinkKind("subnocio", "subnocioj", "hierarkio"),
    LinkKind("parto", "partoj", "hierarkio"),
    LinkKind("parto de", "parto de", "hierarkio"),
    LinkKind("ekzemplo", "ekzemploj", "alia"),
)

/**
 * A text of an article as HTML: its spans as elements. The spans of the
 * articles nest, as ReVo's XML does; if two crossed, the inner one would
 * be closed and opened again around the end of the outer one. As in the
 * app, the symbol of a type of link is shown as its word ("↘" partoj), and
 * the ";" after an example is left out: each example is a block.
 */
fun textHtml(data: TextData, links: Links, article: Int): String {
    class Tag(val start: Int, val end: Int, val open: String, val close: String)

    val text = data.text
    val valid = data.spans.filter { it.start >= 0 && it.length > 0 && it.start + it.length <= text.length }
    /* What replaces a range of the text: start → (end, HTML) */
    val replaced = HashMap<Int, Pair<Int, String>>()
    val skipped = HashSet<Int>()
    val tags = valid.mapNotNull { span ->
        val end = span.start + span.length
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
            Span.EXAMPLE -> {
                if (text[end - 1] == ';') skipped.add(end - 1)
                else if (end < text.length && text[end] == ';') skipped.add(end)
                tag("<span class=\"ekz\">", "</span>")
            }
            Span.LINK_TYPE -> {
                LINK_KINDS.getOrNull(span.data1)?.let { kind ->
                    /* The plural when several links follow, up to the end
                     * of the group */
                    var groupEnd = end
                    while (groupEnd < text.length && text[groupEnd] !in ";.\n")
                        groupEnd++
                    val count = valid.count { it.type == Span.REFERENCE && it.start in end until groupEnd }
                    val word = if (count > 1) kind.several else kind.one
                    replaced[span.start] = end to "<span class=\"ligtipo ${kind.family}\">${escapeHtml(word)}</span>"
                }
                null
            }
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
    var i = 0
    while (i <= text.length) {
        closeAt(i)
        while (next < starting.size && starting[next].start <= i) {
            out.append(starting[next].open)
            open.add(starting[next])
            next++
        }
        if (i == text.length)
            break
        val replacement = replaced[i]
        if (replacement != null) {
            out.append(replacement.second)
            i = replacement.first
            continue
        }
        if (i !in skipped)
            when (val c = text[i]) {
                '<' -> out.append("&lt;")
                '>' -> out.append("&gt;")
                '&' -> out.append("&amp;")
                else -> out.append(c)
            }
        i++
    }
    return out.toString()
}

/* The officiality marks of a title: superscripts of "*" or of a number
 * before a word, not right after one (a number of homonym) */
private fun officialMarks(data: TextData) = data.spans.filter { it.type == Span.SUPERSCRIPT }
    .filter { span ->
        val end = (span.start + span.length).coerceAtMost(data.text.length)
        val mark = data.text.substring(span.start, end).trim()
        mark == "*" || (mark.isNotEmpty() && mark.all { it.isDigit() } &&
            (span.start == 0 || !data.text[span.start - 1].isLetter()))
    }

/** A title without its officiality marks: "* hund/o" → "hund/o" */
private fun withoutMarks(data: TextData): String {
    val text = StringBuilder(data.text)
    for (span in officialMarks(data).sortedByDescending { it.start })
        text.delete(span.start, (span.start + span.length).coerceAtMost(text.length))
    return text.toString().replace(Regex("\\s+"), " ").trim()
}

/** A title without its officiality marks nor the slash of its root:
 * "* hund/o" → "hundo" */
fun plainTitle(data: TextData): String = withoutMarks(data).replace("/", "")

/** The badge of the oldest officiality mark of a title, as the app shows
 * it: "Fundamento" for "*", "9a Oficiala Aldono" for "9" */
private fun officialBadge(data: TextData): String {
    val marks = officialMarks(data).map { data.text.substring(it.start, it.start + it.length).trim() }.distinct()
    val oldest = marks.minByOrNull { if (it == "*") 0 else it.toInt() } ?: return ""
    val label = if (oldest == "*") "Fundamento" else "${oldest}a Oficiala Aldono"
    return " <span class=\"oficiala\" title=\"Oficiala vorto: ${escapeHtml(label)}\">${escapeHtml(label)}</span>"
}

/** A part of a text, its spans with it */
private fun TextData.part(from: Int, to: Int): TextData = TextData(
    text.substring(from, to),
    spans.filter { it.start >= from && it.start + it.length <= to }
        .map { it.copy(start = it.start - from) },
)

/** A translation of a word of the article: in what language, the sense it
 * translates ("2", or empty for the whole word), and its text */
private class WordTranslation(val language: String, val sense: String, val text: TextData, val example: Boolean)

/* "~o 2": the sense after the word */
private val SENSE = Regex("""\s(\d+)$""")

/**
 * The translations of an article by its words, as the app shows them in
 * each card: a section of translations is "~o 2: chien; ~a: canin", each
 * part starting with a link to the word it translates. What isn't after
 * such a link stays only in the list of all translations.
 */
private fun translationsByWord(data: ArticleData, number: Int): Map<Int, List<WordTranslation>> {
    val byWord = LinkedHashMap<Int, MutableList<WordTranslation>>()
    for (section in data.sections) {
        if (section.language == "eo")
            continue
        val content = section.content
        val starts = content.spans
            .filter { it.type == Span.REFERENCE && it.data1 == number && it.start >= 0 && it.start + it.length <= content.text.length }
            .sortedBy { it.start }
        for ((i, reference) in starts.withIndex()) {
            val to = starts.getOrNull(i + 1)?.start ?: content.text.length
            var from = reference.start + reference.length
            while (from < to && (content.text[from] == ':' || content.text[from].isWhitespace()))
                from++
            var end = to
            while (end > from && (content.text[end - 1] == ';' || content.text[end - 1].isWhitespace()))
                end--
            if (end <= from)
                continue
            val label = content.text.substring(reference.start, reference.start + reference.length)
            val part = content.part(from, end)
            byWord.getOrPut(reference.data2) { ArrayList() }.add(
                WordTranslation(section.language, SENSE.find(label)?.groupValues?.get(1).orEmpty(), part, part.spans.any { it.type == Span.EXAMPLE }),
            )
        }
    }
    return byWord
}

/** The box of a word's translations, one line by language: the script of
 * the site shows the reader's language only, with a button for the others */
private fun translationBox(
    translations: List<WordTranslation>,
    links: Links,
    number: Int,
    languageNames: Map<String, String>,
): String = buildString {
    append("<div class=\"tradukoj\"><p class=\"tradukoj-titolo\">Tradukoj</p>")
    for ((language, inLanguage) in translations.groupBy { it.language }.entries.sortedBy { languageNames[it.key] ?: it.key }) {
        append("<p class=\"traduko\" data-lingvo=\"${escapeHtml(language)}\"><span class=\"lingvo\">")
        append(escapeHtml(languageNames[language] ?: language))
        append("</span> <span class=\"teksto\" lang=\"${escapeHtml(language)}\">")
        /* The word's translations, then those of its examples */
        val (examples, words) = inLanguage.partition { it.example }
        append((words + examples).joinToString("; ") { translation ->
            (if (translation.sense.isEmpty()) "" else "<span class=\"senco\">${escapeHtml(translation.sense)}</span> ") +
                textHtml(translation.text, links, number)
        })
        append("</span></p>")
    }
    append("</div>")
}

/** The page of an article, as the app's cards: its title, a card for each
 * word with its translations, then all the translations by language */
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
    val byWord = translationsByWord(data, number)
    /* The article's title: "kial", not the "I." of its first part */
    val title = plainTitle(data.title)

    return buildString {
        append(pageStart(escapeHtml(title), "../"))
        append("<article>\n<header class=\"artikolo-titolo\"><h1>${escapeHtml(withoutMarks(data.title))}</h1>${officialBadge(data.title)}</header>\n")
        for ((index, section) in words) {
            /* A part of the article, "I.", "II.", without text of its own:
             * a heading over its words, not a card, as in the app */
            if (section.content.text.isBlank() && byWord[index].isNullOrEmpty()) {
                append("<h2 class=\"subartikolo\" id=\"s$index\">${escapeHtml(withoutMarks(section.header))}</h2>\n")
                continue
            }
            append("<section class=\"vorto\" id=\"s$index\"><h2><span class=\"kapvorto\">${escapeHtml(withoutMarks(section.header))}</span>${officialBadge(section.header)}</h2>")
            append("<div class=\"enhavo\">${textHtml(section.content, links, number)}</div>")
            byWord[index]?.filter { shown(it.language) }?.takeIf { it.isNotEmpty() }
                ?.let { append(translationBox(it, links, number, languageNames)) }
            append("</section>\n")
        }
        if (translations.isNotEmpty()) {
            append("<details class=\"ciuj-tradukoj\"><summary>Ĉiuj tradukoj laŭ lingvo</summary>\n")
            for ((index, translation) in translations) {
                append("<section id=\"s$index\" data-lingvo=\"${escapeHtml(translation.language)}\"><h3>")
                append(textHtml(translation.header, links, number))
                append("</h3><div class=\"enhavo\" lang=\"${escapeHtml(translation.language)}\">")
                append(textHtml(translation.content, links, number))
                append("</div></section>\n")
            }
            append("</details>\n")
        }
        links.file(number)?.let {
            append("<p class=\"deveno\">El <a href=\"https://reta-vortaro.de/revo/art/${escapeHtml(it)}.html\">Reta Vortaro</a>, ")
            append("<a href=\"https://www.gnu.org/licenses/old-licenses/gpl-2.0.html\">GPL 2</a>.</p>\n")
        }
        append("</article>\n")
        append(pageEnd())
    }
}

/* The magnifying glass of the search field */
private const val MAGNIFIER = """<svg class="lupeo" viewBox="0 0 24 24" aria-hidden="true"><path d="M15.5 14h-.79l-.28-.27A6.47 6.47 0 0 0 16 9.5 6.5 6.5 0 1 0 9.5 16c1.61 0 3.09-.59 4.23-1.57l.27.28v.79l5 4.99L20.49 19l-4.99-5zm-6 0C7.01 14 5 11.99 5 9.5S7.01 5 9.5 5 14 7.01 14 9.5 11.99 14 9.5 14z"/></svg>"""

/** The start of a page: the name of the site and the search field, as the
 * app's search screen; [root]: the way to the site's root from the page,
 * "../" from an article. index.php has the same, with its tabs. */
fun pageStart(title: String, root: String, query: String = ""): String = """<!doctype html>
<html lang="eo">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>$title – Bona vortaro</title>
<link rel="stylesheet" href="${root}stilo.css">
<script>document.documentElement.classList.add('js')</script>
<script src="${root}serco.js" defer></script>
</head>
<body>
<header class="supro">
<p class="marko"><a class="nomo" href="${root}">Bona vortaro<span class="stelo" aria-hidden="true">★</span></a><span class="lau">laŭ Reta Vortaro</span></p>
<form class="serco" id="serco" action="${root}" method="get" role="search">$MAGNIFIER<input type="search" name="q" value="$query" placeholder="Serĉi vorton…" aria-label="Serĉi vorton" autocomplete="off" spellcheck="false"><button type="button" class="vakigi" aria-label="Vakigi" hidden>×</button></form>
</header>
<main>
"""

fun pageEnd(): String = "</main>\n</body>\n</html>\n"
