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
import io.github.kotchwane.bonavortaro.BonaLingvo
import io.github.kotchwane.bonavortaro.Frequency
import io.github.kotchwane.bonavortaro.Origins
import io.github.kotchwane.bonavortaro.sortKey
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

/**
 * The texts of the app (app/src/main/res/values/strings.xml), in Esperanto:
 * the pages "Pri" of the website are written from them, so that they say
 * what the app says, and follow it.
 */
class AppStrings(file: File) {
    private val strings = HashMap<String, String>()
    private val arrays = HashMap<String, List<String>>()

    init {
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val nodes = document.documentElement.childNodes
        for (i in 0 until nodes.length) {
            val node = nodes.item(i) as? Element ?: continue
            val name = node.getAttribute("name")
            when (node.tagName) {
                "string" -> strings[name] = unescape(node.textContent)
                "string-array" -> arrays[name] = node.getElementsByTagName("item").let { items ->
                    (0 until items.length).map { unescape(items.item(it).textContent) }
                }
            }
        }
    }

    operator fun get(name: String): String = strings[name] ?: error("No string $name in strings.xml")

    fun array(name: String): List<String> = arrays[name] ?: error("No array $name in strings.xml")

    /** A string with its arguments, Android's "%1$s", "%1$d" */
    fun format(name: String, vararg arguments: Any): String {
        var text = get(name)
        arguments.forEachIndexed { index, argument ->
            text = text.replace(Regex("%${index + 1}\\$[sd]"), Regex.escapeReplacement(argument.toString()))
        }
        return text.replace("%%", "%")
    }

    /* Android's escapes in strings.xml: " ", "\'", "\"", "\n" */
    private fun unescape(text: String): String =
        Regex("""\\u([0-9A-Fa-f]{4})|\\(.)""").replace(text.trim()) { match ->
            match.groupValues[1].takeIf { it.isNotEmpty() }?.toInt(16)?.toChar()?.toString()
                ?: when (val c = match.groupValues[2]) { "n" -> "\n"; "t" -> "\t"; else -> c }
        }
}

/** A text of the app as HTML: "*La bona lingvo*" in italics, as the app's
 * withItalics; [links]: words of it made links */
private fun appText(text: String, links: List<Pair<String, String>> = emptyList()): String {
    var html = escapeHtml(text).split('*').withIndex().joinToString("") { (i, part) -> if (i % 2 == 1) "<i>$part</i>" else part }
    for ((words, url) in links)
        html = html.replaceFirst(escapeHtml(words), "<a href=\"${escapeHtml(url)}\">${escapeHtml(words)}</a>")
    return html.replace("\n", "<br>")
}

private fun page(title: String, body: String): String =
    pageStart(escapeHtml(title), "../") + "<article class=\"pagxo\">\n<h1>${escapeHtml(title)}</h1>\n$body</article>\n" + pageEnd()

/* A part of a page: its title, its text, and a link after it */
private fun part(title: String, text: String, link: Pair<String, String>? = null): String =
    "<section><h2>${escapeHtml(title)}</h2><p>$text</p>" +
        (link?.let { (label, url) -> "<p><a class=\"ekstera\" href=\"${escapeHtml(url)}\">${escapeHtml(label)}</a></p>" } ?: "") +
        "</section>\n"

/** The years of the Fundamento and of the additions, as the app's */
private val OFFICIAL_YEARS = listOf("1905", "1909", "1919", "1921", "1929", "1934", "1935", "1958", "1974", "2007", "2023")

private const val CC_BY_SA = "https://creativecommons.org/licenses/by-sa/4.0/"

/**
 * The pages of the app's settings, "Pri", in pri/: as its AboutActivity,
 * GuideActivity, NameActivity, ContributeActivity and OfficialityActivity,
 * from its texts. What only the app has (working offline, its permissions,
 * the long press) is left out; its privacy is the website's.
 */
class InfoPages(private val strings: AppStrings, private val assets: Assets, private val links: Links) {
    fun write(folder: File) {
        val pages = File(folder, "pri")
        pages.mkdirs()
        File(pages, "apo.html").writeText(about())
        File(pages, "gvidilo.html").writeText(guide())
        File(pages, "nomo.html").writeText(name())
        File(pages, "kontribui.html").writeText(contribute())
        File(pages, "oficialeco.html").writeText(officiality())
    }

    private fun about(): String = page(strings["about_app"], buildString {
        append("<p class=\"enkonduko\">${appText(strings["about_intro"])} ${appText(strings["about_origin"], listOf("PReVo" to "https://github.com/bpeel/prevo"))}</p>\n")
        append(part(strings["about_free_title"], appText(strings["about_free"]), strings["about_source_link"] to "https://github.com/kotchwane/bona-vortaro"))
        append(part(strings["about_privacy_title"],
            "La retejo uzas neniujn kuketojn nek spurilojn: viaj agordoj kaj via historio restas nur en via retumilo. " +
                "La apo kolektas neniujn datumojn pri vi, kaj kunhavigas nenion.",
            strings["about_privacy_link"] to "https://kotchwane.github.io/bona-vortaro/privacy"))
        append(part(strings["about_data_title"], appText(strings["about_data"]), strings["about_data_link"] to "https://reta-vortaro.de/"))
        append(part(strings["about_viki_title"], appText(strings["about_viki"], listOf(
            "fr.wiktionary.org" to "https://fr.wiktionary.org/", "en.wiktionary.org" to "https://en.wiktionary.org/",
            "de.wiktionary.org" to "https://de.wiktionary.org/", "eo.wiktionary.org" to "https://eo.wiktionary.org/",
            "CC BY-SA 4.0" to CC_BY_SA,
        )), strings["about_viki_link"] to "https://fr.wiktionary.org/"))
        append(part(strings["about_bl_title"], appText(strings["about_bl"], listOf("CC BY-SA 4.0" to CC_BY_SA)),
            strings["about_bl_link"] to BonaLingvo.SITE))
        append(part(strings["about_rajki_title"], appText(strings["about_rajki"], listOf(
            "eo.wiktionary.org" to "https://eo.wiktionary.org/", "CC BY-SA 4.0" to CC_BY_SA,
        )), strings["about_rajki_link"] to Origins.RAJKI_SITE))
        append(part(strings["about_frequency_title"], appText(strings["about_frequency"], listOf("CC BY" to "https://wortschatz.uni-leipzig.de/en/usage")),
            strings["about_frequency_link"] to Frequency.SITE))
        append(part(strings["about_copyright_title"], appText(strings["about_copyright"])))
        append(part(strings["about_warranty_title"], appText(strings["about_warranty"]),
            strings["about_license_link"] to "https://www.gnu.org/licenses/old-licenses/gpl-2.0-standalone.html"))
    })

    private fun guide(): String = page(strings["guide_title"], buildString {
        append("<p class=\"enkonduko\">${appText(strings["guide_search"])}</p>\n")
        for (topic in listOf("languages", "typing", "wildcards", "guess", "history"))
            append(part(strings["guide_${topic}_title"], appText(strings["guide_$topic"])))
        append("<p class=\"enkonduko\">${appText(strings["guide_read"])}</p>\n")
        for (topic in listOf("links", "translations", "vikivortaro", "bl", "official", "neighbours"))
            append(part(strings["guide_${topic}_title"], appText(strings["guide_$topic"])))
    })

    private fun name(): String = page(strings["name_title"], buildString {
        append("<blockquote class=\"citajxo\"><p>${appText(strings["name_quote"])}</p><footer>${appText(strings["name_quote_source"])}</footer></blockquote>\n")
        for (paragraph in listOf("name_tribute", "name_aim", "name_examples"))
            append("<p>${appText(strings[paragraph])}</p>\n")
        append("<p><a class=\"ekstera\" href=\"http://claudepiron.free.fr/livres/bonalingvo.htm\">${appText(strings["name_read_book"])}</a><br>")
        append("<span class=\"konsilo\">${appText(strings["name_read_book_where"])}</span></p>\n")
    })

    private fun contribute(): String = page(strings["contribute_title"], buildString {
        append("<p class=\"enkonduko\">${appText(strings["contribute_intro"])}</p>\n")
        append("<p>${appText(strings["contribute_why"])}</p>\n")
        val parts = listOf(
            "revo" to listOf("contribute_revo_link" to "https://revuloj.github.io/temoj/redinfo"),
            "viki" to listOf(
                "contribute_viki_link" to "https://eo.wiktionary.org/wiki/Helpo:Kiel_redakti_pa%C4%9Don",
                "contribute_viki_fr_link" to "https://fr.wiktionary.org/wiki/Aide:Accueil",
                "contribute_viki_en_link" to "https://en.wiktionary.org/wiki/Help:Contents",
                "contribute_viki_de_link" to "https://de.wiktionary.org/wiki/Wiktionary:Hilfe",
            ),
            "bl" to listOf("contribute_bl_link" to BonaLingvo.SITE),
            "app" to listOf("contribute_app_link" to "https://github.com/kotchwane/bona-vortaro/issues"),
        )
        for ((topic, partLinks) in parts) {
            append("<section><h2>${escapeHtml(strings["contribute_${topic}_title"])}</h2><p>${appText(strings["contribute_$topic"])}</p><p class=\"ligiloj\">")
            append(partLinks.joinToString(" ") { (label, url) -> "<a class=\"ekstera\" href=\"${escapeHtml(url)}\">${escapeHtml(strings[label])}</a>" })
            append("</p></section>\n")
        }
    })

    /* An entry of assets/officiality.txt: its level (0 the Fundamento),
     * whether a root, its article and section, its text */
    private class Official(val level: Int, val root: Boolean, val article: Int, val section: Int, val text: String)

    private fun officiality(): String {
        val entries = assets.openText("officiality.txt").readLines().mapNotNull { line ->
            val fields = line.split('\t')
            if (fields.size != 5) return@mapNotNull null
            val level = if (fields[0] == "*") 0 else fields[0].toIntOrNull() ?: return@mapNotNull null
            if (level !in OFFICIAL_YEARS.indices) return@mapNotNull null
            Official(level, fields[1] == "R", fields[2].toIntOrNull() ?: return@mapNotNull null,
                fields[3].toIntOrNull() ?: return@mapNotNull null, fields[4])
        }
        val rootOf = entries.filter { it.root }.associate { it.article to it.text }
        fun link(entry: Official) = links.article(entry.article, entry.section, -1)
            ?.let { "<a href=\"../vortoj/${escapeHtml(it)}\">${escapeHtml(entry.text)}</a>" } ?: escapeHtml(entry.text)
        return page(strings["officiality_title"], buildString {
            append("<p class=\"enkonduko\">${appText(strings["officiality_intro"])}</p>\n")
            append(part(strings["officiality_fundamento_title"], appText(strings["officiality_fundamento_text"]),
                strings["officiality_wikipedia"] to "https://eo.wikipedia.org/wiki/Fundamento_de_Esperanto"))
            append("<p class=\"ligiloj\"><a class=\"ekstera\" href=\"https://www.steloj.de/esperanto/fundamento/index.html\">${escapeHtml(strings["fundamento_text"])}</a> ")
            append("<a class=\"ekstera\" href=\"https://archive.org/details/fundamentodeesp00zamegoog\">${escapeHtml(strings["fundamento_facsimile"])}</a></p>\n")
            append(part(strings["officiality_additions_title"], appText(strings["officiality_additions_text"]),
                strings["officiality_wikipedia"] to "https://eo.wikipedia.org/wiki/Oficialaj_aldonoj"))
            append("<h2>${escapeHtml(strings["official_timeline"])}</h2>\n")
            val about = strings.array("addition_about")
            val examples = strings.array("addition_example_words")
            for (level in OFFICIAL_YEARS.indices) {
                val atLevel = entries.filter { it.level == level }
                val roots = atLevel.filter { it.root }.sortedBy { sortKey(it.text, esperanto = true) }
                val words = atLevel.filter { !it.root }.groupBy { it.article }
                val name = if (level == 0) strings["official_fundamento"] else strings.format("official_addition", level)
                append("<section class=\"aldono\" id=\"aldono-$level\"><h3>${escapeHtml(name)} <span class=\"jaro\">${OFFICIAL_YEARS[level]}</span></h3>")
                about.getOrNull(level)?.let { append("<p>${appText(it)}</p>") }
                examples.getOrNull(level)?.let { append("<p class=\"konsilo\">${escapeHtml(strings.format("addition_examples", it))}</p>") }
                val alone = words.filterKeys { article -> roots.none { it.article == article } }.values.flatten()
                    .sortedBy { sortKey(it.text, esperanto = true) }
                val counts = listOfNotNull(
                    roots.size.takeIf { it > 0 }?.let { if (it == 1) strings["one_root"] else strings.format("roots", it) },
                    (words.values.sumOf { it.size }).takeIf { it > 0 }?.let { if (it == 1) strings["one_word"] else strings.format("words", it) },
                ).joinToString(", ")
                if (counts.isNotEmpty())
                    append("<p class=\"konsilo\">${escapeHtml(strings.format("addition_counts", counts))}</p>")
                /* The list: each root with the words its entry lists, then
                 * the words whose root is in another list */
                append("<details><summary>${escapeHtml(strings["addition_list"])}</summary><ul class=\"oficiala-listo\">")
                for (root in roots) {
                    val forms = root.text.split(",").map { it.trim().replace("/", "") }.toSet()
                    val its = words[root.article].orEmpty().filter { it.text !in forms }
                    append("<li>${link(root)}${if (its.isEmpty()) "" else " <span class=\"konsilo\">(" + its.joinToString(", ") { link(it) } + ")</span>"}</li>")
                }
                for (word in alone)
                    append("<li>${link(word)}${rootOf[word.article]?.let { " <span class=\"konsilo\">(${escapeHtml(strings.format("addition_from", it))})</span>" } ?: ""}</li>")
                append("</ul></details></section>\n")
            }
            append("<p class=\"konsilo\">${escapeHtml(strings["officiality_source"])}</p>\n")
        })
    }
}
