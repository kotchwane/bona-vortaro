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
import io.github.kotchwane.bonavortaro.repeatsRootOfficiality
import io.github.kotchwane.bonavortaro.SectionData
import io.github.kotchwane.bonavortaro.TextData
import io.github.kotchwane.bonavortaro.Dictionary
import io.github.kotchwane.bonavortaro.VikiLanguage
import io.github.kotchwane.bonavortaro.Vikivortaro
import java.util.Locale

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
    /** The fields that have an icon (the app's), in fakoj/<code>.png */
    private val icons: Set<String> = emptySet(),
) {
    fun file(article: Int): String? = files.getOrNull(article)

    /** The first word of each article, by number: a link to it opens the
     * article at its top, with its title and its list of words (Export
     * sets them) */
    var firstWords: IntArray = IntArray(0)

    fun article(article: Int, section: Int, from: Int): String? =
        if (article == from) "#s$section"
        else file(article)?.let { if (firstWords.getOrNull(article) == section) "$it.html" else "$it.html#s$section" }

    /** Only a web address: a "javascript:" one in the data would run on
     * the page (security review, 2026-12-01) */
    fun source(number: Int): String? = sources.getOrNull(number - 1)?.takeIf { isWebAddress(it) }

    fun field(number: Int): String? = fields.getOrNull(number - 1)

    fun hasIcon(code: String): Boolean = code in icons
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
fun textHtml(
    data: TextData,
    links: Links,
    article: Int,
    /** The way to the site's root, for the icons of the fields */
    root: String = "../",
): String {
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
            Span.FIELD -> {
                val code = links.field(span.data1)
                /* Its icon, a mask in the colour of the text, as in the app */
                val icon = code?.takeIf { links.hasIcon(it) }?.let {
                    val url = escapeHtml("${root}fakoj/${it.lowercase(Locale.ROOT)}.png")
                    "<span class=\"fako-ikono\" style=\"-webkit-mask-image:url($url);mask-image:url($url)\" aria-hidden=\"true\"></span>"
                }.orEmpty()
                tag("<span class=\"fako\"${code?.let { " data-fako=\"${escapeHtml(it)}\"" }.orEmpty()}>$icon", "</span>")
            }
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
        /* A new paragraph, "\n\n", is a gap of its own size: blank lines
         * would add up with the examples, which are blocks; a line break,
         * "\n", is one */
        if (text[i] == '\n') {
            var end = i
            while (end < text.length && text[end] == '\n')
                end++
            out.append(if (end - i > 1) "<span class=\"alineo\"></span>" else "<br>")
            i = end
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

/** The officiality marks of a title, as written: "*", "9" */
private fun markTexts(data: TextData) = officialMarks(data).map { data.text.substring(it.start, it.start + it.length).trim() }

/** The forms of a title without their marks: "arĥaism/o", "arkaism/o" */
private fun titleForms(data: TextData) = withoutMarks(data).split(',').map { it.trim() }.filter { it.isNotEmpty() }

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
    val marks = markTexts(data).distinct()
    val oldest = marks.minByOrNull { if (it == "*") 0 else it.toInt() } ?: return ""
    val label = if (oldest == "*") "Fundamento" else "${oldest}a Oficiala Aldono"
    /* As in the app, it tells what it means: the page about officiality */
    val level = if (oldest == "*") 0 else oldest.toInt()
    return " <a class=\"oficiala\" href=\"../pri/oficialeco.html#aldono-$level\" title=\"Oficiala vorto: ${escapeHtml(label)}\">${escapeHtml(label)}</a>"
}

/** The labels a word's text starts with, its field and its kind
 * ("zoologio", "transitiva"), which the app shows next to the word, and
 * the rest of the text; null labels if it doesn't start with one */
private fun leadingLabels(content: TextData): Pair<TextData?, TextData> {
    var at = 0
    while (true) {
        val label = content.spans.firstOrNull { it.start == at && it.type in setOf(Span.FIELD, Span.GRAMMAR) && it.length > 0 }
            ?: break
        at = label.start + label.length
        /* The labels' own spans, "zoologio" in two parts, end there too */
        while (at < content.text.length && content.text[at] == ' ' &&
            content.spans.any { it.start == at + 1 && it.type in setOf(Span.FIELD, Span.GRAMMAR) })
            at++
    }
    if (at == 0)
        return null to content
    var rest = at
    while (rest < content.text.length && content.text[rest].isWhitespace())
        rest++
    /* No span may cross the cut */
    if (content.spans.any { it.start < at && it.start + it.length > at })
        return null to content
    return content.part(0, at) to content.part(rest, content.text.length)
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
private class Translations(
    val byWord: Map<Int, List<WordTranslation>>,
    /** What isn't a word's, by section of translations */
    val others: Map<Int, TextData>,
)

private fun translationsByWord(data: ArticleData, number: Int): Translations {
    val byWord = LinkedHashMap<Int, MutableList<WordTranslation>>()
    val others = LinkedHashMap<Int, TextData>()
    for ((index, section) in data.sections.withIndex()) {
        if (section.language == "eo")
            continue
        val content = section.content
        val starts = content.spans
            .filter { it.type == Span.REFERENCE && it.data1 == number && it.start >= 0 && it.start + it.length <= content.text.length }
            .sortedBy { it.start }
        /* Before the first word's translations */
        var before = starts.firstOrNull()?.start ?: content.text.length
        while (before > 0 && (content.text[before - 1] == ';' || content.text[before - 1].isWhitespace()))
            before--
        if (content.text.substring(0, before).isNotBlank())
            others[index] = content.part(0, before)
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
    return Translations(byWord, others)
}

/* What the Wiktionaries add to a card's translations (core's
 * Vikivortaro.addedWords and addedExamples, as the app): Reta Vortaro's
 * translations of the word and of its examples given as text, which they
 * don't repeat */
private fun wiktionaryAdds(
    dictionary: Dictionary,
    title: String,
    translations: List<WordTranslation>,
    shown: (String) -> Boolean,
): Pair<Map<String, List<String>>, List<Triple<String, String, List<String>>>> {
    val languages = VikiLanguage.ALL.filter { shown(it.code) }
    /* An example's part: its Esperanto, then its translation */
    fun exampleOf(part: WordTranslation) = part.text.spans.firstOrNull { it.type == Span.EXAMPLE }
        ?.let { part.text.text.substring(it.start, it.start + it.length).trim() }
    fun translationOf(part: WordTranslation) = part.text.spans.firstOrNull { it.type == Span.EXAMPLE }
        ?.let { (part.text.text.substring(0, it.start) + part.text.text.substring(it.start + it.length)).trim() }
        ?: part.text.text
    val revo = { code: String ->
        translations.filter { it.language == code }.joinToString(", ") { translationOf(it) }
    }
    val words = Vikivortaro.addedWords(dictionary, title, revo, languages)
    val examples = Vikivortaro.addedExamples(
        dictionary,
        translations.filter { it.example }.mapNotNull(::exampleOf),
        { code -> translations.filter { it.language == code && it.example }.mapNotNull(::exampleOf).toSet() },
        { code -> revo(code).takeIf { translations.any { it.language == code } } },
        languages,
    )
    return words to examples
}

/** The box of a word's translations, one line by language: the script of
 * the site shows the reader's language only, with a button for the others */
private fun translationBox(
    translations: List<WordTranslation>,
    links: Links,
    number: Int,
    languageNames: Map<String, String>,
    /** What the Wiktionaries add, dotted under: words by language, and the
     * words they give for examples (language, example, words) */
    vikiWords: Map<String, List<String>> = emptyMap(),
    vikiExamples: List<Triple<String, String, List<String>>> = emptyList(),
): String = buildString {
    append("<div class=\"tradukoj\"><p class=\"tradukoj-titolo\">Tradukoj</p>")
    val byLanguage = translations.groupBy { it.language }
    val languages = (byLanguage.keys + vikiWords.keys + vikiExamples.map { it.first }).distinct()
    for (language in languages.sortedBy { languageNames[it] ?: it }) {
        val inLanguage = byLanguage[language].orEmpty()
        append("<p class=\"traduko\" data-lingvo=\"${escapeHtml(language)}\"><span class=\"lingvo\">")
        append(escapeHtml(languageNames[language] ?: language))
        append("</span> <span class=\"teksto\" lang=\"${escapeHtml(language)}\">")
        /* The word's translations, then those of its examples */
        val (examples, words) = inLanguage.partition { it.example }
        append(words.joinToString("; ") { translation ->
            (if (translation.sense.isEmpty()) "" else "<span class=\"senco\">${escapeHtml(translation.sense)}</span> ") +
                textHtml(translation.text, links, number)
        })
        /* Then the Wiktionary's, dotted under, as in the app */
        vikiWords[language]?.let { added ->
            if (words.isNotEmpty())
                append(", ")
            append(added.joinToString(", ") { "<span class=\"viki\">${escapeHtml(it)}</span>" })
        }
        /* Each example on its own line: the example, then its translation */
        for (example in examples)
            append("<span class=\"ekz-traduko\">${textHtml(example.text, links, number)}</span>")
        for ((_, phrase, added) in vikiExamples.filter { it.first == language })
            append("<span class=\"ekz-traduko\"><span class=\"ekz\" lang=\"eo\">${escapeHtml(phrase)}</span>" +
                added.joinToString(", ") { "<span class=\"viki\">${escapeHtml(it)}</span>" } + "</span>")
        append("</span></p>")
    }
    append("</div>")
}

/* The words of a long article listed at its top before "+ N" */
private const val SHOWN_WORDS = 12

/** The roots of an article's title: "senc" for "senc/o", both of
 * "arĥaism/o, arkaism/o"; none for a word of its own, "pro" */
internal fun articleRoots(title: String): List<String> =
    title.split(',').mapNotNull { part -> part.trim().substringBefore('/', "").takeIf { it.length >= 2 } }

private fun startsWithRoot(word: String, roots: List<String>) =
    roots.any { word.startsWith(it, ignoreCase = true) }

/** A word with the root of its article bold, wherever it is in it:
 * "du<b>senc</b>a", "kun<b>senc</b>o, krom<b>senc</b>o"; escaped */
internal fun rootMarked(word: String, roots: List<String>): String = buildString {
    var at = 0
    while (at < word.length) {
        val root = roots.firstOrNull { word.regionMatches(at, it, 0, it.length, ignoreCase = true) }
        if (root != null) {
            append("<b class=\"rad\">${escapeHtml(word.substring(at, at + root.length))}</b>")
            at += root.length
        } else {
            append(escapeHtml(word[at].toString()))
            at++
        }
    }
}.replace("</b><b class=\"rad\">", "")

/** The page of an article, as the app's cards: its title, a card for each
 * word with its translations, then all the translations by language */
fun articlePage(
    data: ArticleData,
    number: Int,
    links: Links,
    languageNames: Map<String, String>,
    /** The languages whose translations the page has */
    shown: (String) -> Boolean = { true },
    /** Where the words come from, by section, as HTML (Origins) */
    origins: Map<Int, String> = emptyMap(),
    /** What "Vortoj de la bona lingvo" says of them, by section, as HTML */
    advice: Map<Int, String> = emptyMap(),
    /** The dictionary, for what the Wiktionaries add to the translations;
     * none without it */
    dictionary: Dictionary? = null,
    /** The roots before and after it, to read on from one to the next */
    neighbours: Pair<Neighbour?, Neighbour?> = null to null,
): String {
    val words = data.sections.withIndex().filter { it.value.language == "eo" }
    val found = translationsByWord(data, number)
    val byWord = found.byWord
    /* The translations that aren't a word's: the cards have the others */
    val others = found.others.entries.filter { shown(data.sections[it.key].language) }
        .sortedBy { languageNames[data.sections[it.key].language] ?: data.sections[it.key].language }
    /* The article's title: "kial", not the "I." of its first part */
    val title = plainTitle(data.title)

    return buildString {
        val description = words.firstOrNull()?.let { definitionOf(it.value.content) }.orEmpty()
        append(pageStart(escapeHtml(title), "../", description = description, path = "vortoj/${links.file(number)}.html"))
        append("<article>\n<div class=\"artikolo-titolo\"><h1>${escapeHtml(withoutMarks(data.title))}</h1>${officialBadge(data.title)}")
        /* Where it comes from, at once, as the pages of Vikivortaro say
         * theirs: Reta Vortaro, put forward (user, 2026-12-06); on the
         * title's line, at its end (user, 2026-12-21) */
        links.file(number)?.let {
            append("<p class=\"fonto-linio\">el <a class=\"ekstera\" href=\"https://reta-vortaro.de/revo/art/${escapeHtml(it)}.html\">Reta Vortaro</a></p>")
        }
        append("</div>\n")
        val rootForms = titleForms(data.title)
        val rootMarks = markTexts(data.title)
        /* The words of a long article, to go to one: the cards are many */
        val cards = words.filter { it.value.content.text.isNotBlank() }
        /* In the margin from 2 words, so that every article has it (user,
         * 2026-12-01); above the cards, on a narrower screen, from 4: a
         * shorter list would only repeat the cards just under it */
        if (cards.size >= 2) {
            /* Shown at once, to go to a word in one tap; past the first
             * ones, the script folds the others behind "+ N" */
            /* On a wide screen, in the left margin, staying in view */
            /* Each word with the root of the article marked, du·senc·a
             * (user's choice, 2026-11-30); in a long article, the root
             * with its endings and suffixes first, then the words where
             * it comes after a prefix or another root */
            val heading = withoutMarks(data.title)
            val roots = articleRoots(heading)
            val (own, others) = cards.partition { card -> startsWithRoot(plainTitle(card.value.header), roots) }
            val grouped = cards.size > SHOWN_WORDS && own.isNotEmpty() && others.isNotEmpty()
            val shown = if (grouped) own + others else cards
            append("<nav class=\"vortlisto${if (cards.size < 4) " mallonga" else ""}\" aria-label=\"Vortoj de la artikolo\"><div class=\"vortlisto-ena\">")
            append("<p class=\"vortlisto-titolo\">${escapeHtml(heading)} <span>· ${cards.size} vortoj</span></p>")
            shown.forEachIndexed { at, card ->
                if (grouped && at == 0)
                    append("<p class=\"vortlisto-grupo\">La radiko kaj ĝiaj sufiksoj</p>")
                if (grouped && at == own.size)
                    append("<p class=\"vortlisto-grupo\">Kun prefiksoj kaj aliaj radikoj</p>")
                append("<a href=\"#s${card.index}\"${if (at >= SHOWN_WORDS) " class=\"pli\"" else ""}>${rootMarked(plainTitle(card.value.header), roots)}</a> ")
            }
            append("</div></nav>\n")
        }
        for ((index, section) in words) {
            /* A part of the article, "I.", "II.", without text of its own:
             * a heading over its words, not a card, as in the app */
            if (section.content.text.isBlank() && byWord[index].isNullOrEmpty() && index !in origins && index !in advice) {
                append("<h2 class=\"subartikolo\" id=\"s$index\">${escapeHtml(withoutMarks(section.header))}</h2>\n")
                continue
            }
            /* As in the app, the word, its badge and its labels on one
             * line; the badge after the heading, which is the word alone */
            val (labels, content) = leadingLabels(section.content)
            append("<section class=\"vorto\" id=\"s$index\"><div class=\"vorto-kapo\"><h2>${escapeHtml(withoutMarks(section.header))}</h2>${
                /* No badge that only repeats the root's, as in the app */
                if (repeatsRootOfficiality(rootForms, rootMarks, titleForms(section.header), markTexts(section.header))) ""
                else officialBadge(section.header)}")
            labels?.let { append(" ${textHtml(it, links, number)}") }
            append("</div>")
            origins[index]?.let { append("<p class=\"deveno\"><span class=\"deveno-etikedo\">deveno</span> $it</p>") }
            append("<div class=\"enhavo\">${textHtml(content, links, number)}</div>")
            /* After the card's own remarks, as in the app */
            advice[index]?.let { append("<p class=\"rim bl\">$it</p>") }
            val translations = byWord[index]?.filter { shown(it.language) }.orEmpty()
            val (vikiWords, vikiExamples) = dictionary?.let { wiktionaryAdds(it, plainTitle(section.header), translations, shown) }
                ?: (emptyMap<String, List<String>>() to emptyList())
            if (translations.isNotEmpty() || vikiWords.isNotEmpty() || vikiExamples.isNotEmpty())
                append(translationBox(translations, links, number, languageNames, vikiWords, vikiExamples))
            append("</section>\n")
        }
        if (others.isNotEmpty()) {
            append("<details class=\"aliaj-tradukoj\"><summary>Aliaj tradukoj</summary>\n")
            for ((index, text) in others) {
                val translation = data.sections[index]
                append("<section id=\"s$index\" data-lingvo=\"${escapeHtml(translation.language)}\"><h3>")
                append(textHtml(translation.header, links, number))
                append("</h3><div class=\"enhavo\" lang=\"${escapeHtml(translation.language)}\">")
                append(textHtml(text, links, number))
                append("</div></section>\n")
            }
            append("</details>\n")
        }
        /* No line of sources here: the foot of the page says them all,
         * and the line under the title links the article in Reta Vortaro
         * (user, 2026-12-07: the same text twice, around "Foliumi") */
        append("</article>\n")
        append(neighboursHtml(neighbours))
        append(pageEnd())
    }
}

/** A root next to an article's, in the order of the dictionary: its page,
 * its title ("hund/o") and the start of its definition */
class Neighbour(val file: String, val root: String, val definition: String)

/** The title of an article with the slash of its root, without its marks:
 * "hund/o" */
fun rootTitle(data: ArticleData): String = withoutMarks(data.title)

/* As the app's NeighbourRoots: "Foliumi la vortaron", the previous root, a
 * root at random (hazarda.php), the next root */
private fun neighboursHtml(neighbours: Pair<Neighbour?, Neighbour?>): String = buildString {
    append("<nav class=\"najbaroj\" aria-labelledby=\"najbaroj-titolo\"><p class=\"najbaroj-titolo\" id=\"najbaroj-titolo\">Foliumi la vortaron</p><div class=\"najbaroj-kartoj\">")
    fun card(neighbour: Neighbour?, label: String, side: String) {
        if (neighbour == null) {
            append("<span class=\"najbaro malplena\"></span>")
            return
        }
        append("<a class=\"najbaro $side\" href=\"${escapeHtml(neighbour.file)}.html\"><span class=\"najbaro-etikedo\">$label</span>")
        append("<span class=\"najbaro-radiko\">${escapeHtml(neighbour.root)}</span><span class=\"najbaro-difino\">${escapeHtml(neighbour.definition)}</span></a>")
    }
    card(neighbours.first, "‹ antaŭa radiko", "antaua")
    append("<a class=\"hazarda\" href=\"../hazarda.php\" title=\"Hazarda radiko\" aria-label=\"Hazarda radiko\">$DICE<span>hazarda radiko</span></a>")
    card(neighbours.second, "sekva radiko ›", "sekva")
    append("</div></nav>\n")
}

/** A die showing five, as the app's: a root at random */
const val DICE = """<svg class="kubo" viewBox="0 0 24 24" aria-hidden="true"><rect x="2" y="2" width="20" height="20" rx="5" fill="none" stroke="currentColor" stroke-width="2"/><circle cx="7.5" cy="7.5" r="1.9"/><circle cx="16.5" cy="7.5" r="1.9"/><circle cx="12" cy="12" r="1.9"/><circle cx="7.5" cy="16.5" r="1.9"/><circle cx="16.5" cy="16.5" r="1.9"/></svg>"""

/** The version of the style and the script, in their addresses: a
 * browser that kept an older one fetches the new one (Export sets it) */
var VERSION = "0"

/** Whether an address is a web page's, http or https */
fun isWebAddress(address: String) = address.startsWith("https://", ignoreCase = true) || address.startsWith("http://", ignoreCase = true)

/* Before the page is drawn: the reader's choices of what to show, kept in
 * the browser (serco.js), so that nothing appears then disappears */
const val HEAD_SCRIPT = """<script>(function(){var r=document.documentElement,c=r.classList;c.add('js');try{var a=JSON.parse(localStorage.getItem('bonavortaro-agordoj')||'{}');if(a.deveno===false)c.add('sen-deveno');if(a.fontoj===false)c.add('sen-fontoj');if(a.etoso==='hela'||a.etoso==='malhela')r.setAttribute('data-etoso',a.etoso);if(a.grandeco&&a.grandeco!==5)r.style.fontSize=100*Math.pow(1.2,a.grandeco-5)+'%'}catch(e){}})()</script>"""

/** The digest of HEAD_SCRIPT's code, by which the policy allows it, the
 * only script written in the pages */
val HEAD_SCRIPT_HASH: String = "sha256-" + java.util.Base64.getEncoder().encodeToString(
    java.security.MessageDigest.getInstance("SHA-256")
        .digest(HEAD_SCRIPT.removePrefix("<script>").removeSuffix("</script>").toByteArray(Charsets.UTF_8)),
)

/**
 * What the pages may load (security review, 2026-12-01): only the site's
 * own files, and its one inline script by its digest; styles written in
 * the pages too (the icons of the fields are masks given in "style"); the
 * icon of the site is a data: image. The static pages give it in a meta
 * tag, the PHP pages as a header (komuna.php, where the export writes it),
 * with frame-ancestors, which only a header can give.
 */
val CONTENT_SECURITY_POLICY = "default-src 'self'; script-src 'self' '$HEAD_SCRIPT_HASH'; style-src 'self' 'unsafe-inline'; " +
    "img-src 'self' data:; font-src 'self'; connect-src 'self'; object-src 'none'; base-uri 'none'; form-action 'self'"

/* In every page's head, before any script: the policy, and the address of
 * a page not sent to the sites it links to, only the site's name */
val SECURITY_META = "<meta http-equiv=\"Content-Security-Policy\" content=\"$CONTENT_SECURITY_POLICY\">\n" +
    "<meta name=\"referrer\" content=\"strict-origin-when-cross-origin\">"

/* The shortcut of the theme: a moon by day, a sun by night (stilo.css
 * shows the one that fits); serco.js switches between them */
const val THEME_BUTTON = """<button type="button" class="etoso-butono" aria-label="Ŝanĝi la etoson" title="Hela aŭ malhela etoso" hidden><svg class="luno" viewBox="0 0 24 24" aria-hidden="true"><path d="M12 3a9 9 0 1 0 9 9c0-.46-.04-.92-.1-1.36a5.39 5.39 0 0 1-4.4 2.26 5.4 5.4 0 0 1-3.14-9.8c-.44-.06-.9-.1-1.36-.1z"/></svg><svg class="suno" viewBox="0 0 24 24" aria-hidden="true"><path d="M12 7a5 5 0 1 0 0 10 5 5 0 0 0 0-10zM2 13h2a1 1 0 0 0 0-2H2a1 1 0 0 0 0 2zm18 0h2a1 1 0 0 0 0-2h-2a1 1 0 0 0 0 2zM11 2v2a1 1 0 0 0 2 0V2a1 1 0 0 0-2 0zm0 18v2a1 1 0 0 0 2 0v-2a1 1 0 0 0-2 0zM5.99 4.58a1 1 0 0 0-1.41 1.41l1.06 1.06a1 1 0 0 0 1.41-1.41L5.99 4.58zm12.37 12.37a1 1 0 0 0-1.41 1.41l1.06 1.06a1 1 0 0 0 1.41-1.41l-1.06-1.06zm1.06-10.96a1 1 0 0 0-1.41-1.41l-1.06 1.06a1 1 0 0 0 1.41 1.41l1.06-1.06zM7.05 18.36a1 1 0 0 0-1.41-1.41l-1.06 1.06a1 1 0 0 0 1.41 1.41l1.06-1.06z"/></svg></button>"""

/* The button of the settings, a gear as in the app; serco.js opens them */
const val SETTINGS_BUTTON = """<button type="button" class="agordoj-butono" aria-label="Agordoj" title="Agordoj" hidden><svg viewBox="0 0 24 24" aria-hidden="true"><path d="M19.14 12.94c.04-.3.06-.61.06-.94s-.02-.64-.07-.94l2.03-1.58a.49.49 0 0 0 .12-.61l-1.92-3.32a.49.49 0 0 0-.59-.22l-2.39.96c-.5-.38-1.03-.7-1.62-.94l-.36-2.54a.48.48 0 0 0-.48-.41h-3.84c-.24 0-.43.17-.47.41l-.36 2.54c-.59.24-1.13.57-1.62.94l-2.39-.96a.48.48 0 0 0-.59.22L2.74 8.87a.47.47 0 0 0 .12.61l2.03 1.58c-.05.3-.09.63-.09.94s.02.64.07.94l-2.03 1.58a.49.49 0 0 0-.12.61l1.92 3.32c.12.22.37.29.59.22l2.39-.96c.5.38 1.03.7 1.62.94l.36 2.54c.05.24.24.41.48.41h3.84c.24 0 .44-.17.47-.41l.36-2.54c.59-.24 1.13-.56 1.62-.94l2.39.96c.22.08.47 0 .59-.22l1.92-3.32a.47.47 0 0 0-.12-.61l-2.01-1.58zM12 15.6A3.6 3.6 0 1 1 12 8.4a3.6 3.6 0 0 1 0 7.2z"/></svg></button>"""

/** The way home in the bar, the star of the name (user, 2026-12-01):
 * shown by serco.js once the name, at the top, has scrolled away */
fun homeButton(root: String) =
    "<a class=\"hejmo-butono\" href=\"$root\" aria-label=\"Hejmo\" title=\"Hejmo: Bona vortaro\" tabindex=\"-1\"><span aria-hidden=\"true\">★</span></a>" +
        /* On a wide screen, the name and "laŭ Reta Vortaro" themselves, in
         * the margins of the bar (user, 2026-12-02) */
        "<a class=\"supro-nomo\" href=\"$root\" tabindex=\"-1\" aria-hidden=\"true\">Bona vortaro<span class=\"stelo\">★</span></a>" +
        "<a class=\"supro-lau\" href=\"https://reta-vortaro.de/\" tabindex=\"-1\" aria-hidden=\"true\">laŭ Reta Vortaro</a>"

/* The magnifying glass of the search field */
private const val MAGNIFIER = """<svg class="lupeo" viewBox="0 0 24 24" aria-hidden="true"><path d="M15.5 14h-.79l-.28-.27A6.47 6.47 0 0 0 16 9.5 6.5 6.5 0 1 0 9.5 16c1.61 0 3.09-.59 4.23-1.57l.27.28v.79l5 4.99L20.49 19l-4.99-5zm-6 0C7.01 14 5 11.99 5 9.5S7.01 5 9.5 5 14 7.01 14 9.5 11.99 14 9.5 14z"/></svg>"""

/** The site's address, for the canonical links and the sitemap */
const val SITE = "https://bona-vortaro.org/"

/** The start of a page: the name of the site and the search field, as the
 * app's search screen; [root]: the way to the site's root from the page,
 * "../" from an article. index.php has the same, with its tabs. */
fun pageStart(title: String, root: String, query: String = "", description: String = "", path: String = ""): String = """<!doctype html>
<html lang="eo">
<head>
<meta charset="utf-8">
$SECURITY_META
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>$title – Bona vortaro</title>
${if (description.isEmpty()) "" else "<meta name=\"description\" content=\"${escapeHtml(description)}\">\n<meta property=\"og:description\" content=\"${escapeHtml(description)}\">\n"}<meta property="og:title" content="$title – Bona vortaro">
<meta property="og:site_name" content="Bona vortaro">
${if (path.isEmpty()) "" else "<link rel=\"canonical\" href=\"$SITE$path\">\n"}$ICON
<link rel="preload" href="${root}tiparoj/noto-serif-latin-normal.woff2" as="font" type="font/woff2" crossorigin>
<link rel="stylesheet" href="${root}stilo.css?v=$VERSION">
$HEAD_SCRIPT
<script src="${root}serco.js?v=$VERSION" defer></script>
</head>
<body>
<p class="marko"><a class="nomo" href="${root}">Bona vortaro<span class="stelo" aria-hidden="true">★</span></a><a class="lau" href="https://reta-vortaro.de/">laŭ Reta Vortaro</a></p>
<header class="supro">
<div class="serco-linio">${homeButton(root)}<form class="serco" id="serco" action="${root}" method="get" role="search">$MAGNIFIER<input type="search" name="q" value="$query" placeholder="Serĉi vorton…" aria-label="Serĉi vorton" autocomplete="off" autocapitalize="none" autocorrect="off" spellcheck="false"><button type="button" class="vakigi" aria-label="Vakigi" hidden>×</button></form>$THEME_BUTTON$SETTINGS_BUTTON</div>
</header>
<main>
"""

fun pageEnd(root: String = "../"): String = "</main>\n${footer(root)}</body>\n</html>\n"

/** The foot of every page: what the site is, and where its parts come
 * from. index.php has the same. */
fun footer(root: String): String = """<footer class="piedo">
<p class="pri-ligiloj"><a href="${root}pri/apo.html">Pri Bona vortaro</a> · <a href="${root}pri/gvidilo.html">Kiel uzi Bonan vortaron</a> · <a href="${root}pri/nomo.html">Kial „Bona vortaro“?</a> · <a href="${root}pri/kontribui.html">Plibonigi la vortaron</a> · <a href="${root}pri/oficialeco.html">Oficialeco de la vortoj</a> · <a href="${root}pri/privateco.html">Privateco</a></p>
<p>Preskaŭ ĉiuj artikoloj venas el <a href="https://reta-vortaro.de/">Reta Vortaro</a> (GPL 2), verkita de ĝiaj volontulaj redaktantoj. <a href="$root">Bona vortaro</a> estas ankaŭ Android-apo. La punktite substrekitaj vortoj kaj tradukoj venas el <a href="https://eo.wiktionary.org/">Vikivortaro</a> kaj <a href="https://komputeko.net/">Komputeko</a> (<a href="https://creativecommons.org/licenses/by-sa/4.0/deed.eo">CC BY-SA 4.0</a>), elektitaj kaj adaptitaj por Bona vortaro. La devenoj de la vortoj: <a href="https://archive.org/details/EsperantoEtymologicalDictionary">Rajki</a> (CC0) kaj Vikivortaro. $BONA_LINGVO_CREDIT <a href="https://github.com/kotchwane/bona-vortaro">Fontkodo kaj la apo</a>.</p>
</footer>
"""

/** The attribution of "Vortoj de la bona lingvo", in the words its authors
 * agreed to (CC BY-SA 4.0), as the app's "Pri" */
const val BONA_LINGVO_CREDIT = "La rimarkoj de <a href=\"https://labonalingvo.org/\"><i>Vortoj de la bona lingvo</i></a> " +
    "estas publikigitaj laŭ la permesilo <a href=\"https://creativecommons.org/licenses/by-sa/4.0/deed.eo\">CC BY-SA 4.0</a>. " +
    "Atribuo: Renato Corsetti, Noam Mohr, kaj la laborgrupo de la Bona Lingvo, labonalingvo.org. " +
    "La listo estas adaptita por Bona vortaro, kiu montras nur tion, kion la laborgrupo jam kontrolis."

/* The icon of the site: the star of the app's name */
const val ICON = """<link rel="icon" href="data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 24 24'%3E%3Cpath fill='%230f7a35' d='M12 1.5l3.1 7.1 7.7.7-5.8 5.1 1.7 7.6L12 18l-6.7 4 1.7-7.6-5.8-5.1 7.7-.7z'/%3E%3C/svg%3E">"""
