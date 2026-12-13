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

import java.net.URLEncoder

/**
 * Komputeko (komputeko.net), a project of E@I: computing terms in several
 * languages, by its contributors under the licence CC BY-SA 4.0. Bona
 * vortaro takes from it, in English only, the short terms that neither
 * Reta Vortaro nor the Wiktionaries have, reviewed one by one under the
 * rules of "La bona lingvo" (data/komputeko-review.tsv, GitHub issue #4).
 * [Vikivortaro] reads them with the English Wiktionary's pairs, and they
 * are found the same way; their words, pages and sources name Komputeko.
 */
object Komputeko {
    /** The language of its words that Bona vortaro has */
    const val LANGUAGE = "en"
    const val FOLDER = "komputeko"
    /** In [FOLDER]: an English word, a tab, its Esperanto term */
    const val FILE = "en-eo.tsv"
    const val NAME = "Komputeko"
    const val SITE = "https://komputeko.net/"

    /** Its page of a term: its search for it */
    fun page(word: String): String =
        SITE + "#" + URLEncoder.encode(word, "UTF-8").replace("+", "%20")
}
