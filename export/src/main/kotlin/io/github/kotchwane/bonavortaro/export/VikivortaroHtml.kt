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

import io.github.kotchwane.bonavortaro.BonaLingvo
import io.github.kotchwane.bonavortaro.BonaLingvoEntry
import io.github.kotchwane.bonavortaro.Dictionary
import io.github.kotchwane.bonavortaro.Trie
import io.github.kotchwane.bonavortaro.VikiLanguage
import io.github.kotchwane.bonavortaro.Komputeko
import io.github.kotchwane.bonavortaro.Vikivortaro
import java.net.URLEncoder
import java.text.Normalizer
import java.util.Locale

/** The address of a Wiktionary's page for a word */
fun wiktionaryPage(language: String, word: String): String =
    "https://$language.wiktionary.org/wiki/" + URLEncoder.encode(word.replace(' ', '_'), "UTF-8").replace("+", "%20")

/**
 * The names of the pages of the words that Reta Vortaro doesn't have, in
 * vikivortaro/: the word in small letters, in the x-system, its spaces as
 * "_", a capital marked by "~" ("~smurfo" for Smurfo, beside "smurfo"),
 * whatever else as its code between dots: readable, valid in an address
 * as it is, and the same at each export.
 */
class PageNames {
    private val names = HashMap<String, String>()

    fun of(word: String): String = names.getOrPut(word) {
        buildString {
            for (c in Normalizer.normalize(word, Normalizer.Form.NFC)) {
                val lower = c.lowercaseChar()
                if (c != lower)
                    append('~')
                when (lower) {
                    'ĉ' -> append("cx"); 'ĝ' -> append("gx"); 'ĥ' -> append("hx")
                    'ĵ' -> append("jx"); 'ŝ' -> append("sx"); 'ŭ' -> append("ux")
                    ' ' -> append('_')
                    in 'a'..'z', in '0'..'9', '-' -> append(lower)
                    else -> append('.').append(lower.code.toString(16)).append('.')
                }
            }
        }
    }
}

/** "prefere fasono, aspekto", the words to say instead of a word the list
 * advises against, bold, as the app's preferredLine; or "ankaŭ eblas diri…" */
fun preferredLineHtml(entry: BonaLingvoEntry): String = buildString {
    if (entry.limited && entry.context.isNotEmpty())
        append("${escapeHtml(entry.context)} ")
    append(if (entry.discouraged) "prefere " else "ankaŭ eblas diri ")
    append(entry.groups.joinToString("; ") { (words, context) ->
        words.joinToString(", ") { "<b>${escapeHtml(it)}</b>" } + if (context.isNotEmpty()) " ${escapeHtml(context)}" else ""
    })
}

/**
 * The page of an Esperanto word that only Vikivortaro has, as the app's
 * VikivortaroActivity: the word, marked if "Vortoj de la bona lingvo"
 * advises against it, with what to say instead; its definition in the
 * Esperanto Wiktionary; the words each Wiktionary gives for it, with the
 * senses of their tables, and its description; how it is made, as the
 * app's analysis; then where all of it comes from. [languageNames]: "franca".
 */
fun vikiPage(
    dictionary: Dictionary,
    index: Trie,
    links: Links,
    word: String,
    languageNames: Map<String, String>,
    analysis: AnalysisHtml,
    path: String,
): String {
    /* Not for a word of Komputeko, as the app: about another word
     * written the same, "subreto" the soubrette */
    val advice = BonaLingvo.entry(dictionary, word).takeUnless { Vikivortaro.fromKomputeko(dictionary, word) }
    val definition = Vikivortaro.definition(dictionary, word)
    val words = Vikivortaro.pageWords(dictionary, word)
    val descriptions = VikiLanguage.ALL.mapNotNull { language ->
        Vikivortaro.description(dictionary, language, word)?.let { language.code to it }
    }.toMap()
    val name = { code: String -> languageNames[code] ?: code }
    return buildString {
        append(pageStart(escapeHtml(word), "../", description = definition?.senses?.firstOrNull().orEmpty(), path = path))
        append("<article>\n<section class=\"vorto vikivortaro\">")
        append("<div class=\"vorto-kapo\"><h1 class=\"kapvorto-viki\">${escapeHtml(word)}</h1>")
        if (advice?.discouragedEverywhere == true)
            append(" <span class=\"malrekomendata\">malrekomendata</span>")
        append("</div>")
        /* Where it comes from, under the word as on an article of Reta
         * Vortaro: each Wiktionary's page linked, to correct it there; the
         * licences at the foot of the page (user, 2026-12-07) */
        val pages = (listOfNotNull(definition?.let { "eo" }) + VikiLanguage.ALL.map { it.code }.filter { it in words || it in descriptions }).distinct()
        val sources = pages.joinToString(" kaj ") { code ->
            "<a class=\"ekstera\" href=\"${escapeHtml(wiktionaryPage(code, word))}\">la ${if (code == "eo") "esperanta" else escapeHtml(name(code))} Vikivortaro</a>"
        }.ifEmpty { "Vikivortaro" }.let {
            /* Its English words Komputeko's, none Wiktionary's */
            if (Vikivortaro.fromKomputeko(dictionary, word)) "<a class=\"ekstera\" href=\"${escapeHtml(Komputeko.page(word))}\">Komputeko</a>" else it
        }
        append("<p class=\"fonto-linio\">el $sources${if (advice != null) " kaj <i>Vortoj de la bona lingvo</i>" else ""} · ne en Reta Vortaro</p>")
        if (advice != null)
            append("<p class=\"rim bl\">${bonaLingvoAdvice(advice, index, links)}</p>")
        if (definition != null) {
            append("<ol class=\"sencoj\">")
            for (sense in definition.senses)
                append("<li>${escapeHtml(sense)}</li>")
            append("</ol>")
        }
        if (words.isNotEmpty() || descriptions.isNotEmpty()) {
            append("<div class=\"tradukoj\"><p class=\"tradukoj-titolo\">Tradukoj</p>")
            for (language in VikiLanguage.ALL.map { it.code }.filter { it in words || it in descriptions }) {
                append("<p class=\"traduko\" data-lingvo=\"$language\"><span class=\"lingvo\">${escapeHtml(name(language))}</span> <span class=\"teksto\" lang=\"$language\">")
                append(words[language].orEmpty().joinToString(", ") { (foreign, sense) ->
                    "<span class=\"viki\">${escapeHtml(foreign)}</span>" + (sense?.let { " <span class=\"senco\">(${escapeHtml(it)})</span>" } ?: "")
                })
                descriptions[language]?.let { append("<span class=\"priskribo\">${escapeHtml(it)}</span>") }
                append("</span></p>")
            }
            append("</div>")
            /* Discreet under the words, when the cut can be trusted */
            append(analysis.compact(word, words.values.flatten().map { it.first }, advice?.discouraged == true, "../"))
        } else
            /* In full when it is all the page has, by the search page's
             * script, as the app's */
            append("<div class=\"analizo\" data-vorto=\"${escapeHtml(word.lowercase())}\" data-tuta hidden></div>")
        append("</section>\n")
        append("</article>\n")
        append(pageEnd())
    }
}

/* "Laŭ Vortoj de la bona lingvo, ĝi estas malrekomendata. Prefere diru …",
 * the words to say links, as in the articles */
private fun bonaLingvoAdvice(entry: BonaLingvoEntry, index: Trie, links: Links): String {
    val notes = bonaLingvoNotesFor(entry, index, links)
    val says = if (entry.discouraged) "ĝi estas malrekomendata" else "ekzistas pli simplaj vortoj"
    return "Laŭ <a class=\"bl-nomo\" href=\"${BonaLingvo.SITE}\"><i>Vortoj de la bona lingvo</i></a>, $says. " +
        notes.replaceFirstChar { it.uppercase(Locale.ROOT) }
}

/**
 * The page of a word only "Vortoj de la bona lingvo" has, as the app's
 * (its ListOnlyNote): the word, marked if advised against, that it isn't
 * in the dictionary, what the list says of it, and what to say instead,
 * each word a link to its article, or to its search.
 */
fun listOnlyPage(entry: BonaLingvoEntry, index: Trie, links: Links, path: String): String = buildString {
    val word = entry.word
    append(pageStart(escapeHtml(word), "../", description = "Laŭ Vortoj de la bona lingvo, " +
        (if (entry.discouraged) "ĝi estas malrekomendata" else "ekzistas pli simplaj vortoj") + ".", path = path))
    append("<article>\n<section class=\"vorto vikivortaro\">")
    append("<div class=\"vorto-kapo\"><h1 class=\"kapvorto-viki\">${escapeHtml(word)}</h1>")
    if (entry.discouragedEverywhere)
        append(" <span class=\"malrekomendata\">malrekomendata</span>")
    append("</div>")
    append("<p class=\"fonto-linio\">el Vortoj de la bona lingvo · ne en Reta Vortaro</p>")
    append("<p class=\"ne-en-vortaro\"><i>${escapeHtml(word)}</i> ne estas en la vortaro.</p>")
    append("<p class=\"rim bl\">${bonaLingvoAdvice(entry, index, links)}</p>")
    append("</section>\n")
    /* Its licence at the foot of the page, as everywhere */
    append("</article>\n")
    append(pageEnd())
}
