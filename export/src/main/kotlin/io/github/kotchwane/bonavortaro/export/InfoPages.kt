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
import io.github.kotchwane.bonavortaro.Komputeko
import io.github.kotchwane.bonavortaro.OFFICIAL_YEARS
import io.github.kotchwane.bonavortaro.OfficialEntry
import io.github.kotchwane.bonavortaro.Officiality
import io.github.kotchwane.bonavortaro.Origins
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

    /** The website's version first, if the app's says what only the app does */
    operator fun get(name: String): String = SITE_TEXTS[name] ?: strings[name] ?: error("No string $name in strings.xml")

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
private fun appText(text: String, links: List<Pair<String, String>> = emptyList(), marker: Char = '*'): String {
    var html = escapeHtml(text).split(marker).withIndex().joinToString("") { (i, part) -> if (i % 2 == 1) "<i>$part</i>" else part }
    for ((words, url) in links)
        html = html.replaceFirst(escapeHtml(words), "<a href=\"${escapeHtml(url)}\">${escapeHtml(words)}</a>")
    return html.replace("\n", "<br>")
}

private fun page(title: String, body: String, path: String): String =
    pageStart(escapeHtml(title), "../", path = path) + "<article class=\"pagxo\">\n<h1>${escapeHtml(title)}</h1>\n$body</article>\n" + pageEnd()

/* A part of a page: its title, its text, and a link after it */
private fun part(title: String, text: String, link: Pair<String, String>? = null): String =
    "<section><h2>${escapeHtml(title)}</h2><p>$text</p>" +
        (link?.let { (label, url) -> "<p><a class=\"ekstera\" href=\"${escapeHtml(url)}\">${escapeHtml(label)}</a></p>" } ?: "") +
        "</section>\n"

private const val CC_BY_SA = "https://creativecommons.org/licenses/by-sa/4.0/"

/**
 * The pages of the app's settings, "Pri", in pri/: as its AboutActivity,
 * GuideActivity, NameActivity, ContributeActivity and OfficialityActivity,
 * from its texts. What only the app has (working offline, its permissions,
 * the long press) is left out. The privacy page, for both the website and
 * the app, is written here, in Esperanto then English (Google Play's
 * reviewers read English); the app's "Pri" links to it.
 */
class InfoPages(private val strings: AppStrings, private val assets: Assets, private val links: Links) {
    /** Writes the pages; returns their paths, for the sitemap */
    fun write(folder: File): List<String> {
        val pages = File(folder, "pri")
        pages.mkdirs()
        File(pages, "apo.html").writeText(about())
        File(pages, "gvidilo.html").writeText(guide())
        File(pages, "nomo.html").writeText(name())
        File(pages, "kontribui.html").writeText(contribute())
        File(pages, "oficialeco.html").writeText(officiality())
        File(pages, "privateco.html").writeText(page("Privateco", PRIVACY, "pri/privateco.html"))
        return listOf("apo", "gvidilo", "nomo", "kontribui", "oficialeco", "privateco").map { "pri/$it.html" }
    }

    private fun about(): String = page(strings["about_app"], buildString {
        append("<p class=\"enkonduko\">${appText(strings["about_intro"])} ${appText(strings["about_origin"], listOf("PReVo" to "https://github.com/bpeel/prevo"))}</p>\n")
        /* Reta Vortaro first, which nearly all of it is (user, 2026-12-06) */
        append(part(strings["about_data_title"], appText(strings["about_data"]), strings["about_data_link"] to "https://reta-vortaro.de/"))
        append(part(strings["about_free_title"], appText(strings["about_free"]), strings["about_source_link"] to "https://github.com/kotchwane/bona-vortaro"))
        append(part(strings["about_privacy_title"],
            "La retejo uzas neniujn kuketojn nek spurilojn: viaj agordoj kaj via historio restas nur en via retumilo. " +
                "La apo kolektas neniujn datumojn pri vi, kaj kunhavigas nenion.",
            strings["about_privacy_link"] to "privateco.html"))
        append(part(strings["about_viki_title"], appText(strings["about_viki"], listOf(
            "fr.wiktionary.org" to "https://fr.wiktionary.org/", "en.wiktionary.org" to "https://en.wiktionary.org/",
            "de.wiktionary.org" to "https://de.wiktionary.org/", "eo.wiktionary.org" to "https://eo.wiktionary.org/",
            "CC BY-SA 4.0" to CC_BY_SA,
        )), strings["about_viki_link"] to "https://fr.wiktionary.org/"))
        append(part(strings["about_komputeko_title"], appText(strings["about_komputeko"], listOf(
            "E@I" to "https://ikso.net/", "CC BY-SA 4.0" to CC_BY_SA,
        )), strings["about_komputeko_link"] to Komputeko.SITE))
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
    }, "pri/apo.html")

    private fun guide(): String = page(strings["guide_title"], buildString {
        append("<p class=\"enkonduko\">${appText(strings["guide_search"])}</p>\n")
        /* No wildcards: the website's search has none */
        for (topic in listOf("languages", "typing", "guess", "history"))
            append(part(strings["guide_${topic}_title"], appText(strings["guide_$topic"], marker = '_')))
        append("<p class=\"enkonduko\">${appText(strings["guide_read"])}</p>\n")
        /* The guide's italics are "_kuris_", as the app's GuideActivity: its
         * "*" is the wildcard */
        for (topic in listOf("links", "translations", "vikivortaro", "bl", "official", "neighbours"))
            append(part(strings["guide_${topic}_title"], appText(strings["guide_$topic"], marker = '_')))
    }, "pri/gvidilo.html")

    private fun name(): String = page(strings["name_title"], buildString {
        append("<blockquote class=\"citajxo\"><p>${appText(strings["name_quote"])}</p><footer>${appText(strings["name_quote_source"])}</footer></blockquote>\n")
        for (paragraph in listOf("name_tribute", "name_aim", "name_examples"))
            append("<p>${appText(strings[paragraph])}</p>\n")
        append("<p><a class=\"ekstera\" href=\"http://claudepiron.free.fr/livres/bonalingvo.htm\">${appText(strings["name_read_book"])}</a><br>")
        append("<span class=\"konsilo\">${appText(strings["name_read_book_where"])}</span></p>\n")
    }, "pri/nomo.html")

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
    }, "pri/kontribui.html")

    private fun officiality(): String {
        val entries = Officiality.parse(assets.openText("officiality.txt").readText())
        fun link(entry: OfficialEntry) = links.article(entry.article, entry.section, -1)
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
                /* As the app's list: each root with the words its entry
                 * lists, then the words whose root is in another list */
                val groups = Officiality.groups(entries, level)
                val (roots, words) = Officiality.counts(groups)
                val name = if (level == 0) strings["official_fundamento"] else strings.format("official_addition", level)
                append("<section class=\"aldono\" id=\"aldono-$level\"><h3>${escapeHtml(name)} <span class=\"jaro\">${OFFICIAL_YEARS[level]}</span></h3>")
                about.getOrNull(level)?.let { append("<p>${appText(it)}</p>") }
                examples.getOrNull(level)?.let { append("<p class=\"konsilo\">${escapeHtml(strings.format("addition_examples", it))}</p>") }
                val counts = listOfNotNull(
                    roots.takeIf { it > 0 }?.let { if (it == 1) strings["one_root"] else strings.format("roots", it) },
                    words.takeIf { it > 0 }?.let { if (it == 1) strings["one_word"] else strings.format("words", it) },
                ).joinToString(", ")
                if (counts.isNotEmpty())
                    append("<p class=\"konsilo\">${escapeHtml(strings.format("addition_counts", counts))}</p>")
                append("<details><summary>${escapeHtml(strings["addition_list"])}</summary><ul class=\"oficiala-listo\">")
                for (group in groups) {
                    val root = group.root
                    if (root != null)
                        append("<li>${link(root)}${if (group.words.isEmpty()) "" else " <span class=\"konsilo\">(" + group.words.joinToString(", ") { link(it) } + ")</span>"}</li>")
                    else
                        append("<li>${link(group.words.first())}${group.articleRoot?.let { " <span class=\"konsilo\">(${escapeHtml(strings.format("addition_from", it))})</span>" } ?: ""}</li>")
                }
                append("</ul></details></section>\n")
            }
            append("<p class=\"konsilo\">${escapeHtml(strings["officiality_source"])}</p>\n")
        }, "pri/oficialeco.html")
    }
}

private const val ISSUES = "https://github.com/kotchwane/bona-vortaro/issues"
private const val EMAIL = "bonavortaro@pm.me"

/* The privacy page, pri/privateco.html: for the website and the app (since
 * 2026-12, before on GitHub Pages, docs/privacy.md) */
private val PRIVACY = """
<p class="konsilo"><i>Valida ekde la 4-a de decembro 2026.</i> <a href="#english" hreflang="en" lang="en">English below</a></p>
<p class="enkonduko"><b>Mallonge: Bona vortaro nek spuras vin, nek montras reklamojn, nek vendas ion ajn. La apo sendas nenion ien. La retejo memoras viajn agordojn nur en via retumilo, sen kuketoj.</b></p>
<p>Ĉi tiu paĝo validas por la retejo bona-vortaro.org kaj por la apo Bona vortaro por Android, de kie ajn vi ricevis ĝin (Google Play, F-Droid, GitHub). Ambaŭ estas libera programaro laŭ la GNU General Public License, versio 2: ilia <a href="https://github.com/kotchwane/bona-vortaro">fontokodo</a> estas publika, kaj ĉiu povas kontroli, kion ili faras.</p>
<section><h2>La retejo</h2>
<h3>Kial neniu averto pri kuketoj?</h3>
<p>Ĉar la retejo uzas neniun kuketon. Por memori viajn agordojn kaj vian historion, ĝi uzas la lokan memoron de via retumilo (<i>localStorage</i>). La diferenco gravas: kuketo vojaĝas al la servilo kun ĉiu peto, dum la loka memoro restas hejme, en via retumilo, kaj la servilo neniam vidas ĝin. Ĝi servas nur al tio, kion vi mem petas: ke la retejo memoru viajn elektojn de unu vizito al la alia. Neniu spurado, do neniu averto.</p>
<p>Nur unu elekto vojaĝas kun viaj serĉoj: la lingvoj, en kiuj vi serĉas. Ili aperas en la adreso de la serĉo (ekzemple <i>?l=fr,en</i>), por ke la servilo sciu, kie serĉi.</p>
<h3>Kio restas en via retumilo</h3>
<ul>
<li>viaj <b>agordoj</b>: la lingvoj de serĉo kaj de tradukoj, hela aŭ malhela etoso, la grandeco de la teksto, kaj kion montri en la artikoloj;</li>
<li>via <b>historio</b>: la lastaj 50 vortoj, kiujn vi malfermis el serĉo. Vi povas forviŝi ĝin aŭ tute malŝalti ĝin en la agordoj.</li>
</ul>
<p>Ili restas en tiu retumilo de tiu aparato: alia aparato aŭ privata fenestro komencas malplena. Forviŝi la datumojn de la retejo en via retumilo forigas ambaŭ.</p>
</section>
<section><h2>La apo</h2>
<p>La apo ne rajtas aliri la interreton: ĝi povas sendi nenion ien. Ĝi havas nek konton, nek reklamojn, nek statistikojn, kaj petas neniun permeson.</p>
<p>Ĝi konservas viajn agordojn kaj vian historion nur en via telefono. Ili ne iras en la savkopiojn de Android en la nubo (translokigo de telefono al telefono, kiun vi mem faras, povas kunporti ilin), kaj malinstali la apon forviŝas ambaŭ.</p>
<p>Kelkaj agoj transdonas ion al aliaj apoj, nur kiam vi tuŝas ilin: <b>ligiloj</b> malfermiĝas en via retumilo, <b>kunhavigi</b> sendas la elektitan tekston al la apo, kiun vi elektas, kaj <b>kopii</b> metas vorton en la tondejon de via telefono.</p>
</section>
<section><h2>Kontakto</h2>
<p>Demandoj: skribu al <a href="mailto:$EMAIL">$EMAIL</a> aŭ malfermu „issue“ ĉe <a href="$ISSUES">GitHub</a>.</p>
</section>
<section id="english" lang="en"><h2>English</h2>
<p class="konsilo"><i>Effective 4 December 2026.</i></p>
<p class="enkonduko"><b>In short: Bona vortaro doesn't track you, show ads or sell anything. The app sends nothing anywhere. The website remembers your settings only in your browser, without cookies.</b></p>
<p>This page applies to the website bona-vortaro.org and to the Bona vortaro app for Android, wherever you got it (Google Play, F-Droid, GitHub). Both are free software under the GNU General Public License, version 2: their <a href="https://github.com/kotchwane/bona-vortaro">source code</a> is public, and anyone can check what they do.</p>
<h3>The website</h3>
<h4>Why no cookie banner?</h4>
<p>Because the website uses no cookies. To remember your settings and your history, it uses your browser's local storage (<i>localStorage</i>). The difference matters: a cookie travels to the server with every request, while local storage stays at home, in your browser, and the server never sees it. It only does what you ask for: that the website remembers your choices from one visit to the next. No tracking, so no banner.</p>
<p>Only one choice travels with your searches: the languages you search in. They appear in the search's address (for example <i>?l=fr,en</i>), so that the server knows where to look.</p>
<h4>What stays in your browser</h4>
<ul>
<li>your <b>settings</b>: the languages of the search and of the translations, light or dark theme, the text size, and what to show in the entries;</li>
<li>your <b>history</b>: the last 50 words you opened from a search. You can clear it, or switch it off entirely, in the settings.</li>
</ul>
<p>They stay in that browser on that device: another device or a private window starts empty. Clearing the website's data in your browser removes both.</p>
<h3>The app</h3>
<p>The app has no permission to access the Internet: it can't send anything anywhere. It has no account, no ads and no analytics, and asks for no permission.</p>
<p>It keeps your settings and your history only on your phone. They are left out of Android's cloud backups (a phone-to-phone transfer you start yourself may take them along), and uninstalling the app deletes both.</p>
<p>Some actions hand things over to other apps, only when you tap them: <b>links</b> open in your browser, <b>share</b> sends the text you chose to the app you pick, and <b>copy</b> puts a word on your phone's clipboard.</p>
<h3>Contact</h3>
<p>Questions: write to <a href="mailto:$EMAIL">$EMAIL</a> or open an issue on <a href="$ISSUES">GitHub</a>.</p>
</section>
"""
