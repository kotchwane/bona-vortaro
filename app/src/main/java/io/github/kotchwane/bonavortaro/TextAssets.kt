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

import android.content.res.AssetManager
import org.tukaani.xz.XZInputStream
import java.io.BufferedReader
import java.io.IOException

/** Opens a text file of the assets, [path] as in the sources
 * ("vikivortaro/eo-eo.tsv"): the build stores each compressed with xz, as
 * "<path>.xz", and leaves the text out (app/build.gradle,
 * CompressTextAssets). */
@Throws(IOException::class)
fun AssetManager.openText(path: String): BufferedReader {
    val input = open("$path.xz")
    return try {
        XZInputStream(input.buffered()).bufferedReader()
    } catch (e: IOException) {
        input.close()
        throw e
    }
}
