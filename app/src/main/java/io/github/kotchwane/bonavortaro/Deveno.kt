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
import android.net.Uri
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextPaint
import android.text.style.ClickableSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.view.View

/**
 * Where the words come from, as the articles show it when the user turns
 * it on: what core's [Origins] finds (Rajki, CC0; Vikivortaro, CC BY-SA),
 * as text for the cards, the words of other languages in italics and each
 * source after its line.
 */
object Deveno {
    const val RAJKI_SITE = Origins.RAJKI_SITE

    /** What a card shows of a word's origins, and from which sources */
    class Note(val text: CharSequence, val rajki: Boolean, val vikivortaro: Boolean)

    /** For the words of the article [file] that have origins, by their
     * section: a line for each source, "franca ⟨dent⟩, itala ⟨dente⟩ —
     * Rajki", the name of Vikivortaro a link to the word's page there, to
     * correct or complete it (see [Origins.notes]). Disk access: not on the
     * main thread. */
    fun notes(context: Context, layout: ArticleLayout, file: String?): Map<Int, Note> =
        Origins.notes(context.dictionary, layout.words.map { it.section to it.title.toString() }, file)
            .mapValues { (_, found) -> note(context, found) }

    private fun note(context: Context, origins: Origins.Found): Note =
        Note(note(context, origins.vikiWord.orEmpty(), origins), origins.rajki.isNotEmpty(), origins.vikivortaro != null)

    private fun note(context: Context, word: String, origins: Origins.Found): CharSequence =
        SpannableStringBuilder().apply {
            for (line in origins.rajki) {
                if (isNotEmpty())
                    append("\n")
                appendForeign(line)
                appendSource(context.getString(R.string.rajki_name), null)
            }
            origins.vikivortaro?.let {
                if (isNotEmpty())
                    append("\n")
                appendForeign(it)
                appendSource(context.getString(R.string.viki_name), Origins.VIKI_PAGE + Uri.encode(word.replace(' ', '_')))
            }
        }

    /* The text, its words of other languages in italics, without their ⟨⟩ */
    private fun SpannableStringBuilder.appendForeign(text: String) {
        var at = 0
        while (at < text.length) {
            val open = text.indexOf('⟨', at)
            val close = if (open >= 0) text.indexOf('⟩', open) else -1
            if (open < 0 || close < 0) {
                append(text, at, text.length)
                break
            }
            append(text, at, open)
            val start = length
            append(text, open + 1, close)
            setSpan(StyleSpan(Typeface.ITALIC), start, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            at = close + 1
        }
    }

    /* " — Rajki", paler, like the source of an example; with an address,
     * a link to it, followed by "↗" */
    private fun SpannableStringBuilder.appendSource(name: String, url: String?) {
        append(" ")
        val start = length
        append("—\u00A0").append(name)
        if (url != null)
            append(" $OUTSIDE_SIGN")
        setSpan(if (url != null) OriginLinkSpan(url) else SourceSpan(), start, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        /* Smaller, as the sources of the examples are */
        setSpan(RelativeSizeSpan(0.85f), start, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }

    /** The source of an origin whose page a tap opens */
    private class OriginLinkSpan(private val url: String) : ClickableSpan(), ExampleSource {
        override fun updateDrawState(paint: TextPaint) = paler(paint)

        override fun onClick(view: View) = openOutside(view.context, Uri.parse(url))
    }
}
