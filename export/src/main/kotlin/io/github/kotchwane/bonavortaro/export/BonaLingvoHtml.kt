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
import io.github.kotchwane.bonavortaro.Vikivortaro
import java.net.URLEncoder

/**
 * What "Vortoj de la bona lingvo" says of the words of an article's cards,
 * by section, as HTML: core's BonaLingvo.remarks, written as the app writes
 * them (its BonaLingvoRemarks): "Laŭ Vortoj de la bona lingvo: prefere diru
 * akvokondukilo." Each word to say is a link: to its article when Reta
 * Vortaro has it, else to its search. [hasOwnRemark]: whether a card's
 * remarks of Reta Vortaro already say what the list says.
 */
fun bonaLingvoNotes(
    dictionary: Dictionary,
    index: Trie,
    links: Links,
    article: Int,
    words: List<Pair<Int, String>>,
    file: String?,
    hasOwnRemark: (Int) -> Boolean,
): Map<Int, String> =
    BonaLingvo.remarks(dictionary, words, file, hasOwnRemark).mapValues { (_, remark) ->
        buildString {
            append("Laŭ <a class=\"bl-nomo\" href=\"${BonaLingvo.SITE}\"><i>Vortoj de la bona lingvo</i></a>")
            if (remark.several) {
                append(":")
                for (line in remark.lines) {
                    append("<br>")
                    append(escapeHtml(line.headwords.joinToString(", ") { "„$it“" }))
                    append(remarkHtml(line.entry, line.extras, index, links, article))
                }
            } else
                append(remarkHtml(remark.lines[0].entry, emptyList(), index, links, article))
        }
    }

/* " (en la senco de …): prefere diru akvokondukilo." With [extras], the
 * words to say for one headword only: "; por „dezajno“ ankaŭ modelo" */
private fun remarkHtml(entry: BonaLingvoEntry, extras: List<Pair<String, List<String>>>, index: Trie, links: Links, article: Int, articles: String = ""): String =
    buildString {
        if (entry.context.isNotEmpty())
            append(" ${escapeHtml(entry.context)}")
        append(": ")
        append(if (entry.discouraged) "prefere diru " else "ankaŭ eblas diri ")
        entry.groups.forEachIndexed { group, (words, context) ->
            if (group > 0)
                append("; ")
            append(words.joinToString(", ") { wordHtml(it, index, links, article, articles) })
            if (context.isNotEmpty())
                append(" ${escapeHtml(context)}")
        }
        for ((headword, words) in extras) {
            append("; por „${escapeHtml(headword)}“ ankaŭ ")
            append(words.joinToString(", ") { wordHtml(it, index, links, article, articles) })
        }
        append(".")
    }

/* A word to say, a link to its article when Reta Vortaro has it, else to
 * its search; what is in brackets is said of it, not part of the link:
 * "(kristana) monaĥestro" */
private fun wordHtml(word: String, index: Trie, links: Links, article: Int, articles: String = ""): String {
    val bare = BonaLingvo.withoutBrackets(word)
    val found = if (bare.isEmpty()) null else Vikivortaro.revoEsperanto(index, bare)
    val href = found?.let { links.article(it.article, it.mark, article)?.let { link -> articles + link } }
        ?: ("../?q=" + URLEncoder.encode(bare.ifEmpty { word }, "UTF-8"))
    val at = word.indexOf(bare).takeIf { bare.isNotEmpty() && it >= 0 }
    val link = "<a href=\"${escapeHtml(href)}\">${escapeHtml(if (at != null) bare else word)}</a>"
    return if (at == null) link else escapeHtml(word.substring(0, at)) + link + escapeHtml(word.substring(at + bare.length))
}

/** "prefere diru akvokondukilo.", the words to say links, for the page of
 * a word Reta Vortaro doesn't have, from an article in vikivortaro/ */
fun bonaLingvoNotesFor(entry: BonaLingvoEntry, index: Trie, links: Links): String =
    remarkHtml(entry, emptyList(), index, links, -1, "../vortoj/").removePrefix(": ").let {
        /* Without the context before it, exactly: "(por lingvoj, ekzemple:
         * angleza)" has its own colon, where the text was cut */
        val context = " " + escapeHtml(entry.context) + ": "
        if (entry.context.isEmpty()) it else if (it.startsWith(context)) it.removePrefix(context) else it.substringAfter(": ")
    }
