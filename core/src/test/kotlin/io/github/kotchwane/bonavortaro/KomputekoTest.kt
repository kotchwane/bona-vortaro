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
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/** The terms Bona vortaro takes from Komputeko: found as Wiktionary's,
 * named as Komputeko's, and under the rule of Wiktionary's words (see
 * [VikivortaroRuleTest]): none on a root Reta Vortaro lacks, as Komputeko
 * defines none. */
class KomputekoTest {
    private val assets = File("../app/src/main/assets")
    private val dictionary = Dictionary(
        DirectoryAssets(assets),
        object : ReaderSettings {
            override fun searchLanguages() = listOf("eo", "en")
            override fun translationOrder() = listOf("en")
            override fun translationShown(language: String) = true
        },
        object : ArticlePreviews {
            override fun preview(result: SearchResult, language: String): WordPreview? = null
            override fun articleTitle(article: Int): String? = null
        },
    )

    private fun built() = assumeTrue("The dictionary hasn't been built", File(assets, "indices/index-eo.bin").exists())

    @Test
    fun foundInEnglishAsKomputekos() {
        built()
        val subnet = Vikivortaro.search(dictionary, VikiLanguage.ENGLISH, "subnet").first { it.esperanto == "subreto" }
        assertTrue(subnet.komputeko)
        assertTrue(subnet.revo == null)
    }

    /* Where Reta Vortaro has the English word, Komputeko's word stays,
     * after its own: "scan" → skani, then fluglegi (user, 2026-12-13) */
    @Test
    fun keptWhereRevoHasTheWord() {
        built()
        val scan = Vikivortaro.search(dictionary, VikiLanguage.ENGLISH, "scan").first { it.esperanto == "fluglegi" }
        assertTrue(scan.komputeko)
        assertTrue(Vikivortaro.allResults(dictionary, VikiLanguage.ENGLISH).any { it.esperanto == "fluglegi" && it.komputeko })
    }

    /* Wiktionary's words don't: where Reta Vortaro has the word, only an
     * Esperanto word it has too */
    @Test
    fun wiktionarysStillLeftOutWhereRevoHasTheWord() {
        built()
        assertTrue(Vikivortaro.allResults(dictionary, VikiLanguage.ENGLISH).none { !it.komputeko && it.revo == null &&
            Vikivortaro.inRevo(TrieCache.getTrie(dictionary, "en"), it.foreign, language = VikiLanguage.ENGLISH) })
    }

    @Test
    fun foundInEsperanto() {
        built()
        val subreto = Vikivortaro.searchEsperanto(dictionary, "subret").first { it.esperanto == "subreto" }
        assertTrue(subreto.komputeko)
        assertTrue(subreto.onlyTranslation)
        assertTrue("subnet" in subreto.foreignWords)
        assertTrue(Vikivortaro.fromKomputeko(dictionary, "subreto"))
    }

    @Test
    fun wiktionarysWordsAreNotKomputekos() {
        built()
        assertTrue(Vikivortaro.search(dictionary, VikiLanguage.ENGLISH, "dreamcatcher").none { it.komputeko })
    }

    @Test
    fun noTermOnANewRoot() {
        built()
        val esperanto = File(assets, "indices/index-eo.bin").inputStream().use { Trie(it) }
        val breaking = File(assets, "${Komputeko.FOLDER}/${Komputeko.FILE}").readLines().filter { !it.startsWith("#") }
            .map { it.split('\t')[1] }.distinct().filter { Vikivortaro.newRoot(esperanto, it) && it !in ANALYSIS_MISSES }.sorted()
        assertEquals(emptyList<String>(), breaking)
    }

    /* Built from Reta Vortaro's roots, which the word analysis doesn't
     * find yet: a suffix as a root before a vowel, il·o·bret·o; a
     * particle as the first part, ĉu·sign·o (2026-12-13) */
    private val ANALYSIS_MISSES = setOf("ilobreto", "ĉusigno")

    @Test
    fun pageLink() {
        assertEquals("https://komputeko.net/#subreta%20masko", Komputeko.page("subreta masko"))
    }
}
