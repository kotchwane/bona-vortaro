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

/** The languages the reader chose, which the search and Vikivortaro's
 * translations follow. Read at each use: the reader may change them. */
interface ReaderSettings {
    /** The languages of the search tabs, in their order */
    fun searchLanguages(): List<String>

    /** The languages of the translations, in the reader's order */
    fun translationOrder(): List<String>

    /** Whether the articles show the translations in a language */
    fun translationShown(language: String): Boolean
}

/** The previews of the articles' words, as the search orders its results
 * by them. The app gives those it shows; a tool reads them from the
 * articles. */
interface ArticlePreviews {
    /** The preview of the word a result points to; for a translation into
     * [language], of the sense it translates. Null if the article can't be
     * read. */
    fun preview(result: SearchResult, language: String): WordPreview?

    /** The title of an article, "am/i" */
    fun articleTitle(article: Int): String?
}

/** The dictionary as the search reads it: its files, the reader's
 * choices and the previews of its words */
class Dictionary(
    val assets: Assets,
    val settings: ReaderSettings,
    val previews: ArticlePreviews,
) : Assets by assets
