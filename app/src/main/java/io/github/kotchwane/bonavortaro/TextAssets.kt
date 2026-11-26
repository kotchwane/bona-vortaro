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

/** The dictionary's files of the app, for the core's functions */
val Context.dictionary: Assets get() = AndroidAssets(assets)

/** Opens a text file of the assets, [path] as in the sources
 * ("vikivortaro/eo-eo.tsv"): see [Assets.openText] */
@Throws(IOException::class)
fun AssetManager.openText(path: String): BufferedReader = AndroidAssets(this).openText(path)
