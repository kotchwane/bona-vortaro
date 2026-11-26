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
import java.io.File

/** The whole search without Android, as the tools of the website run it */
class DictionarySearchTest {
    private val dictionary = Dictionary(
        DirectoryAssets(File("../app/src/main/assets")),
        object : ReaderSettings {
            override fun searchLanguages() = listOf("eo", "fr")
            override fun translationOrder() = listOf("fr")
            override fun translationShown(language: String) = true
        },
        /* No previews: the order without them */
        object : ArticlePreviews {
            override fun preview(result: SearchResult, language: String): WordPreview? = null
            override fun articleTitle(article: Int): String? = null
        },
    )

    @Test
    fun esperanto() {
        val outcome = DictionarySearch.search(dictionary, listOf("eo"), "hundo")
        assertEquals("eo", outcome.language)
        assertTrue(outcome.results.any { it.word == "hundo" })
    }

    @Test
    fun frenchThroughTheTabs() {
        /* Not an Esperanto word: found in the next tab's language */
        val outcome = DictionarySearch.search(dictionary, listOf("eo", "fr"), "chien")
        assertEquals("fr", outcome.language)
        assertTrue(outcome.results.any { it.word == "chien" })
    }

    @Test
    fun xSystemAndEndings() {
        val outcome = DictionarySearch.search(dictionary, listOf("eo"), "cxevalojn")
        assertTrue(outcome.words.any { it.word == "ĉevalo" })
    }

    @Test
    fun onlyInWiktionary() {
        /* "amplement": Reta Vortaro has no such French word; Vikivortaro does */
        val outcome = DictionarySearch.search(dictionary, listOf("fr"), "amplement")
        assertTrue(outcome.results.isNotEmpty() || outcome.wiktionary.isNotEmpty())
    }
}
