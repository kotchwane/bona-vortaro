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

import android.content.Context
import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ClickableSpan
import android.text.style.StyleSpan
import android.view.View
import java.io.IOException

/** What "Vortoj de la bona lingvo" says of the words of an article, as the
 * article shows it: text with links (the list itself: [BonaLingvo]) */
object BonaLingvoRemarks {
    /** For the words of an article that Reta Vortaro's remarks don't say
     * anything of from the list, by their section: what the list says,
     * "Laŭ Vortoj de la bona lingvo: prefere diru akvokondukilo.", the
     * words to say links: to their article when Reta Vortaro has them, else
     * to their search.
     * About 1,750 of its words have such a remark already ("Laŭ BL…"). Disk
     * access: not on the main thread. */
    fun remarks(context: Context, layout: ArticleLayout, file: String?): Map<Int, CharSequence> {
        val index = try {
            TrieCache.getTrie(context.dictionary, "eo")
        } catch (e: IOException) {
            null
        }
        return layout.words.mapNotNull { word ->
            if (word.blocks.any { it is ContentBlock.Note && (it.text.contains("bona lingvo", ignoreCase = true) || it.text.contains("BL:")) })
                return@mapNotNull null
            /* Each of its headwords: "faraĉi, fuŝfari" */
            val headwords = word.title.toString().split(",").map { it.trim() }.filter { it.isNotEmpty() }
            /* As written: "Xyz" the name isn't the list's "xyz" */
            val found = headwords.mapNotNull { headword ->
                BonaLingvo.exactEntry(context.dictionary, headword)?.takeIf { it.word == headword }?.let { entry ->
                    /* Of a word that heads several articles, what is about this one */
                    val here = entry.simplifications.filter { it.article == null || it.article == file }
                    if (here.isEmpty()) null else headword to BonaLingvoEntry(entry.word, entry.context, here)
                }
            }
            if (found.isEmpty())
                null
            else
                word.section to SpannableStringBuilder().apply {
                    append(credit(context))
                    /* The list named once; when the word has several
                     * headwords, what it says of each on its own line */
                    if (headwords.size > 1) {
                        append(":")
                        for ((words, entry, extras) in merged(found)) {
                            append("\n" + words.joinToString(", ") { "„$it“" })
                            append(remark(context, entry, index, extras))
                        }
                    } else
                        append(remark(context, found[0].second, index))
                }
        }.toMap()
    }

    /* "Laŭ Vortoj de la bona lingvo" */
    private fun credit(context: Context): CharSequence =
        SpannableStringBuilder().apply {
            val according = context.getString(R.string.bl_according, "\u0000")
            append(according.substringBefore('\u0000'))
            val name = context.getString(R.string.bl_name)
            append(name)
            setSpan(StyleSpan(Typeface.ITALIC), length - name.length, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            append(according.substringAfter('\u0000'))
        }

    /** Opens the search on a word that Reta Vortaro doesn't have */
    private class SearchSpan(private val word: String) : ClickableSpan() {
        override fun onClick(view: View) = Screens.searchFor(view.context, word)
    }

    /* The headwords of a card whose advice is nearly the same, as for the
     * spellings of a word, on one line: their shared words to say once, then
     * those of each one alone. "dizajno", "dezajno": "fasono, aspekto…; por
     * „dezajno“ ankaŭ modelo". Only advice without contexts, which then says
     * nothing more than the separate lines did; any other on its own line */
    private fun merged(found: List<Pair<String, BonaLingvoEntry>>): List<Triple<List<String>, BonaLingvoEntry, List<Pair<String, List<String>>>>> {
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
                return@map Triple(listOf(line[0].first), line[0].second, emptyList())
            val shared = line.map { words(it.second).toSet() }.reduce { a, b -> a intersect b }
            val first = line[0].second
            val entry = BonaLingvoEntry(first.word, first.context, first.simplifications.filter {
                it.discouraged != first.discouraged || it.word in shared
            })
            val extras = line.map { (headword, entry) -> headword to words(entry).filter { it !in shared } }
                .filter { it.second.isNotEmpty() }
            Triple(line.map { it.first }, entry, extras)
        }
    }

    /* " (en la senco de …): prefere diru akvokondukilo." With [extras], the
     * words to say for one headword only: "; por „dezajno“ ankaŭ modelo" */
    private fun remark(
        context: Context,
        entry: BonaLingvoEntry,
        index: Trie?,
        extras: List<Pair<String, List<String>>> = emptyList(),
    ): CharSequence =
        SpannableStringBuilder().apply {
            if (entry.context.isNotEmpty())
                append(" ${entry.context}")
            append(": ")
            append(context.getString(if (entry.discouraged) R.string.bl_say_instead else R.string.bl_also_say))
            append(" ")
            entry.groups.forEachIndexed { group, (words, wordsContext) ->
                if (group > 0)
                    append("; ")
                words.forEachIndexed { number, word ->
                    if (number > 0)
                        append(", ")
                    appendWord(word, index)
                }
                if (wordsContext.isNotEmpty())
                    append(" $wordsContext")
            }
            for ((headword, words) in extras) {
                append("; ")
                append(context.getString(R.string.bl_also_for, headword))
                append(" ")
                words.forEachIndexed { number, word ->
                    if (number > 0)
                        append(", ")
                    appendWord(word, index)
                }
            }
            append(".")
        }

    /* A word to say, as a link: to the word itself when Reta Vortaro has
     * it, else to its search */
    private fun SpannableStringBuilder.appendWord(word: String, index: Trie?) {
        val start = length
        append(word)
        /* A link, to the word itself when Reta Vortaro has it,
         * else to its search: what the list says of it, and how
         * it is built; what is in brackets is said of it, not
         * part of it: "(kristana) monaĥestro" */
        val bare = BonaLingvo.withoutBrackets(word)
        val at = word.indexOf(bare).takeIf { bare.isNotEmpty() && it >= 0 }
        val found = index?.let { index -> Vikivortaro.revoEsperanto(index, bare) }
        val link = if (found != null) ReferenceSpan(found.article, found.mark) else SearchSpan(bare.ifEmpty { word })
        if (at != null)
            setSpan(link, start + at, start + at + bare.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        else
            setSpan(link, start, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }

}
