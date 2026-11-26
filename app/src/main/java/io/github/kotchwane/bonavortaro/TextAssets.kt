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
import android.content.res.AssetManager
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStream

/** The dictionary's files for the core: the app's assets */
class AndroidAssets(private val assets: AssetManager) : Assets {
    override fun open(path: String): InputStream = assets.open(path)

    override fun list(folder: String): List<String> = assets.list(folder)?.toList().orEmpty()
}

/** The reader's choices, from the settings, read at each use */
private class AndroidSettings(private val context: Context) : ReaderSettings {
    override fun searchLanguages() = BonaSettings.getSearchLanguages(context)
    override fun translationOrder() = BonaSettings.getTranslationOrder(context)
    override fun translationShown(language: String) = BonaSettings.translationFilter(context)(language)
}

/** The previews the search list shows, kept in their caches */
private class AndroidPreviews(private val context: Context) : ArticlePreviews {
    override fun preview(result: SearchResult, language: String) = SearchPreviews.get(context, result, language)
    override fun articleTitle(article: Int) = SearchPreviews.title(context, article)
}

/** The dictionary of the app, for the core's functions: its assets, its
 * settings and its previews. The application's context, kept by the
 * caches of the core. */
val Context.dictionary: Dictionary
    get() = applicationContext.let { Dictionary(AndroidAssets(it.assets), AndroidSettings(it), AndroidPreviews(it)) }

/** Opens a text file of the assets, [path] as in the sources
 * ("vikivortaro/eo-eo.tsv"): see [Assets.openText] */
@Throws(IOException::class)
fun AssetManager.openText(path: String): BufferedReader = AndroidAssets(this).openText(path)
