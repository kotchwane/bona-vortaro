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

import io.github.kotchwane.bonavortaro.ArticleFiles
import io.github.kotchwane.bonavortaro.BonaLingvoEntry
import io.github.kotchwane.bonavortaro.Simplification
import io.github.kotchwane.bonavortaro.DirectoryAssets
import io.github.kotchwane.bonavortaro.SpanData
import io.github.kotchwane.bonavortaro.TextData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ArticleHtmlTest {
    private val links = Links(listOf("a", "hund"), listOf("https://example.org/fonto"), listOf("ZOO"))

    private fun span(type: Int, start: Int, length: Int, data1: Int = 0, data2: Int = 0) =
        SpanData(type, start, length, data1, data2)

    @Test
    fun nestedSpans() {
        val text = TextData("ekz — fonto", listOf(span(Span.ITALIC, 0, 11), span(Span.SOURCE, 4, 7, 1)))
        assertEquals(
            "<i>ekz <a class=\"fonto\" href=\"https://example.org/fonto\" rel=\"nofollow\">— fonto</a></i>",
            textHtml(text, links, 0),
        )
    }

    @Test
    fun crossedSpansStayBalanced() {
        val text = TextData("abcd", listOf(span(Span.ITALIC, 0, 3), span(Span.BOLD, 1, 3)))
        assertEquals("<i>a<b>bc</b></i><b>d</b>", textHtml(text, links, 0))
    }

    @Test
    fun referencesAndEscaping() {
        val text = TextData("a<b> & hundo", listOf(span(Span.REFERENCE, 7, 5, 1, 2), span(Span.REFERENCE, 0, 1, 0, 3)))
        assertEquals("<a href=\"#s3\">a</a>&lt;b&gt; &amp; <a href=\"hund.html#s2\">hundo</a>", textHtml(text, links, 0))
    }

    @Test
    fun titleWithoutMarks() {
        assertEquals("hundo", plainTitle(TextData("* hund/o", listOf(span(Span.SUPERSCRIPT, 0, 1)))))
        /* A number of homonym after a word stays */
        assertEquals("trovi1", plainTitle(TextData("trovi1", listOf(span(Span.SUPERSCRIPT, 5, 1)))))
    }

    @Test
    fun definition() {
        val content = TextData(
            "zoologio\n\n1. Ido1 de hundo: ekzemplo",
            listOf(span(Span.FIELD, 0, 8, 1), span(Span.SUPERSCRIPT, 16, 1), span(Span.EXAMPLE, 28, 8)),
        )
        assertEquals("Ido¹ de hundo", definitionOf(content))
    }

    /* The styles of the whole word stay before its definition: the search
     * puts the rare words last by them */
    @Test
    fun definitionWithStyles() {
        assertEquals("(malofte) Vinberoj", definitionOf(TextData("(malofte)\n\nVinberoj", emptyList())))
        assertEquals("(malofte) Vinberoj", definitionOf(TextData("(malofte) \nVinberoj.", emptyList())))
    }

    /* Every page of real articles has its tags closed */
    @Test
    fun realPagesAreBalanced() {
        val folder = File("../app/src/main/assets")
        if (!File(folder, "articles/files.txt").isFile)
            return
        val assets = DirectoryAssets(folder)
        val links = Links(
            assets.openText("articles/files.txt").readLines(),
            assets.openText("sources.txt").readLines(),
            assets.openText("fields.txt").readLines(),
        )
        val tag = Regex("""<(/?)(a|i|b|s|em|sup|sub|abbr|span)\b[^>]*>""")
        for (number in 0 until ArticleFiles.count(assets) step 97) {
            val page = articlePage(ArticleFiles.article(assets, number), number, links, emptyMap())
            val open = ArrayList<String>()
            for (match in tag.findAll(page)) {
                val (closing, name) = match.destructured
                if (closing.isEmpty())
                    open.add(name)
                else
                    assertEquals("article $number", open.removeAt(open.lastIndex), name)
            }
            assertTrue("article $number", open.isEmpty())
        }
    }

    /* index.php prints the list's advice as the export wrote it, HTML: each
     * word of the data must be escaped (security review, 2026-12-01) */
    @Test
    fun theListsAdviceIsEscaped() {
        val entry = BonaLingvoEntry("<b>x</b>", "", listOf(Simplification("<img src=x onerror=alert(1)>", "(<i>ĉe</i>)", true)))
        val html = preferredLineHtml(entry)
        assertFalse(html, "<img" in html || "<i>" in html)
        assertTrue(html, "&lt;img" in html)
    }

    /* A source that isn't a web address isn't a link: "javascript:" would
     * run on the page */
    @Test
    fun onlyWebAddressesAreLinks() {
        val links = Links(listOf("a"), listOf("javascript:alert(1)", "HTTPS://example.org", "data:text/html,x"), listOf())
        assertNull(links.source(1))
        assertEquals("HTTPS://example.org", links.source(2))
        assertNull(links.source(3))
    }

    /* The policy allows the inline script by its digest: the digest of the
     * script the pages carry, and every page has the policy */
    @Test
    fun thePolicyAllowsTheInlineScript() {
        val script = HEAD_SCRIPT.removePrefix("<script>").removeSuffix("</script>")
        val digest = java.util.Base64.getEncoder().encodeToString(java.security.MessageDigest.getInstance("SHA-256").digest(script.toByteArray()))
        assertTrue(CONTENT_SECURITY_POLICY, "'sha256-$digest'" in CONTENT_SECURITY_POLICY)
        val page = pageStart("hundo", "../")
        assertTrue(page.indexOf("Content-Security-Policy") in 0 until page.indexOf("<script"))
    }
}
