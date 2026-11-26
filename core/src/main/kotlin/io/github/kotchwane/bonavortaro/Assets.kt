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

import org.tukaani.xz.XZInputStream
import java.io.BufferedReader
import java.io.File
import java.io.IOException
import java.io.InputStream

/**
 * The dictionary's files, by their path in app/src/main/assets
 * ("indices/index-eo.bin"): the app's assets on Android, a folder for the
 * tools ([DirectoryAssets]).
 */
interface Assets {
    @Throws(IOException::class)
    fun open(path: String): InputStream

    /** The names of the files of a folder */
    @Throws(IOException::class)
    fun list(folder: String): List<String>

    /** A text file, [path] as in the sources ("vikivortaro/eo-eo.tsv"):
     * the app's build stores each compressed with xz, as "<path>.xz", and
     * leaves the text out (app/build.gradle, CompressTextAssets) */
    @Throws(IOException::class)
    fun openText(path: String): BufferedReader {
        val input = open("$path.xz")
        return try {
            XZInputStream(input.buffered()).bufferedReader()
        } catch (e: IOException) {
            input.close()
            throw e
        }
    }
}

/** The dictionary's files in a folder, app/src/main/assets once the
 * dictionary is built: the text files as they are, or compressed */
class DirectoryAssets(private val root: File) : Assets {
    override fun open(path: String): InputStream = File(root, path).inputStream()

    override fun list(folder: String): List<String> =
        File(root, folder).list()?.sorted() ?: throw IOException("No folder $folder")

    override fun openText(path: String): BufferedReader =
        File(root, path).takeIf { it.isFile }?.bufferedReader() ?: super.openText(path)
}

/* The warnings of the core: on Android, System.err goes to the log */
internal fun warn(tag: String, message: String) = System.err.println("$tag: $message")
