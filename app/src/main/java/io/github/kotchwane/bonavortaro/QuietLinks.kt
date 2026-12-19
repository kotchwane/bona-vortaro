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
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.text.Spanned
import android.text.TextPaint
import android.text.style.ClickableSpan
import android.widget.TextView
import kotlin.math.max
import kotlin.math.min

/**
 * A link in the text of the articles: in the colour of the links, without
 * Android's underline, thick and through the descenders. [LinkTextView]
 * draws a quiet one under it instead: thin, faint, below the letters. A
 * reader found the links' underlines ugly (2026-12-19); colour alone isn't
 * enough, the green is hardly darker or lighter than the text.
 */
abstract class QuietLinkSpan : ClickableSpan() {
    override fun updateDrawState(paint: TextPaint) {
        paint.color = paint.linkColor
        paint.isUnderlineText = false
    }
}

/** A TextView that draws the line under its [QuietLinkSpan]s */
class LinkTextView(context: Context) : TextView(context) {
    private val line = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val layout = layout ?: return
        val text = text as? Spanned ?: return
        val links = text.getSpans(0, text.length, QuietLinkSpan::class.java)
        if (links.isEmpty())
            return

        val color = linkTextColors.defaultColor
        line.color = Color.argb(Color.alpha(color) * LINE_ALPHA / 100, Color.red(color), Color.green(color), Color.blue(color))
        val thickness = max(1f, resources.displayMetrics.density)
        val below = paint.textSize * LINE_BELOW

        canvas.save()
        canvas.translate(totalPaddingLeft.toFloat(), totalPaddingTop.toFloat())
        for (link in links) {
            val start = text.getSpanStart(link)
            val end = text.getSpanEnd(link)
            /* One line on each line of text the link is on, up to the
             * last letter: not under the space where it wraps */
            for (number in layout.getLineForOffset(start)..layout.getLineForOffset(end)) {
                val visibleEnd = layout.getLineVisibleEnd(number)
                val from = max(start, layout.getLineStart(number))
                val to = min(end, visibleEnd)
                if (to <= from)
                    continue
                val left = layout.getPrimaryHorizontal(from)
                val right = if (to >= visibleEnd) layout.getLineRight(number) else layout.getPrimaryHorizontal(to)
                val y = layout.getLineBaseline(number) + below
                canvas.drawRect(min(left, right), y, max(left, right), y + thickness, line)
            }
        }
        canvas.restore()
    }

    private companion object {
        /* As the website's articles: 40% of the links' colour */
        const val LINE_ALPHA = 40
        /* Below the baseline, in parts of the text size: under the
         * descenders of "p" and "g", above the next line */
        const val LINE_BELOW = 0.3f
    }
}
