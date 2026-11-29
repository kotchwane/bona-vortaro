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
import io.github.kotchwane.bonavortaro.Origins
import java.net.URLEncoder

/**
 * Where the words come from, as HTML lines: what core's Origins finds, as
 * the app shows it (its Deveno), "jida <i>hunt</i> — Rajki", the name of
 * Vikivortaro a link to the word's page there, to correct it. [words]: the
 * article's words, their section and title, its root first.
 */
fun originNotes(assets: Assets, words: List<Pair<Int, String>>, file: String?): Map<Int, String> =
    Origins.notes(assets, words, file).mapValues { (_, found) -> originHtml(found) }

private fun originHtml(found: Origins.Found): String {
    val lines = found.rajki.map { foreign(it) + " <span class=\"fonto\">—\u00a0Rajki</span>" } +
        listOfNotNull(found.vikivortaro?.let { text ->
            val page = Origins.VIKI_PAGE + URLEncoder.encode(found.vikiWord.orEmpty().replace(' ', '_'), "UTF-8").replace("+", "%20")
            foreign(text) + " <a class=\"fonto\" href=\"${escapeHtml(page)}\" rel=\"nofollow\">—\u00a0Vikivortaro</a>"
        })
    return lines.joinToString("<br>")
}

/* The words of other languages, between ⟨⟩, in italics */
private fun foreign(text: String): String =
    escapeHtml(text).replace(Regex("⟨([^⟩]*)⟩")) { "<i>${it.groupValues[1]}</i>" }
