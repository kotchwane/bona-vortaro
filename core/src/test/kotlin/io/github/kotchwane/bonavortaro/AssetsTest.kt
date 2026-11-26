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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.tukaani.xz.LZMA2Options
import org.tukaani.xz.XZOutputStream
import java.io.File
import java.nio.file.Files

/** The dictionary read from a folder, as the tools of the website do */
class AssetsTest {
    private val assets = DirectoryAssets(File("../app/src/main/assets"))

    @Test
    fun readsTheAppsData() {
        assertTrue(Frequency.of(assets, "tamen") > 100f)
        assertTrue(ArticleFiles.count(assets) > 10_000)
        val index = TrieCache.getTrie(assets, "eo")
        assertTrue(index.search("hundo", arrayOfNulls(8)) > 0)
    }

    @Test
    fun textFilesPlainOrCompressed() {
        val folder = Files.createTempDirectory("assets").toFile()
        try {
            File(folder, "plain.tsv").writeText("a\tb\n")
            File(folder, "packed.tsv.xz").outputStream().use { out ->
                XZOutputStream(out, LZMA2Options()).use { it.write("c\td\n".toByteArray()) }
            }
            val files = DirectoryAssets(folder)
            assertEquals(listOf("a\tb"), files.openText("plain.tsv").readLines())
            assertEquals(listOf("c\td"), files.openText("packed.tsv").readLines())
            assertEquals(listOf("packed.tsv.xz", "plain.tsv"), files.list(""))
        } finally {
            folder.deleteRecursively()
        }
    }
}
