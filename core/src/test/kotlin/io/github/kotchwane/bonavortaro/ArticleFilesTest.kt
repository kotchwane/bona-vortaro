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
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.io.IOException

/** The articles the app ships, compact and compressed, read as prevodb
 * wrote them before: scripts/generate-dictionary.sh also writes them in
 * the old format into prevodb-build/raw-articles */
class ArticleFilesTest {
    private val compact = File("../app/src/main/assets/articles")
    private val raw = File("../prevodb-build/raw-articles")

    /** The articles of the old format, 16 to a file: each its length (4
     * bytes), its title, then its sections; a string, its length (2
     * bytes), its UTF-8, its spans (length, start, data1, data2: 2 bytes
     * each; type: 1 byte) up to a length of 0 */
    private fun oldArticles(): List<ArticleData> {
        val files = raw.listFiles { f -> f.name.matches(Regex("article-[0-9a-f]+x\\.bin")) }!!.sortedBy { it.name }
        val articles = ArrayList<ArticleData>()
        for (file in files) {
            val d = file.readBytes()
            var p = 0
            fun u16(): Int = ((d[p].toInt() and 0xff) or ((d[p + 1].toInt() and 0xff) shl 8)).also { p += 2 }
            fun text(): TextData {
                val length = u16()
                val text = String(d, p, length, Charsets.UTF_8)
                p += length
                val spans = ArrayList<SpanData>()
                while (true) {
                    val spanLength = u16()
                    if (spanLength == 0)
                        break
                    val start = u16()
                    val data1 = u16()
                    val data2 = u16()
                    val type = d[p++].toInt() and 0xff
                    spans.add(SpanData(type, start, spanLength, data1, data2))
                }
                return TextData(text, spans)
            }
            while (p < d.size) {
                val length = (d[p].toInt() and 0xff) or ((d[p + 1].toInt() and 0xff) shl 8) or
                    ((d[p + 2].toInt() and 0xff) shl 16) or ((d[p + 3].toInt() and 0xff) shl 24)
                p += 4
                val end = p + length
                val title = text()
                val sections = ArrayList<SectionData>()
                while (p < end) {
                    var codeLength = 3
                    while (codeLength > 0 && d[p + codeLength - 1] == 0.toByte()) codeLength--
                    val language = String(d, p, codeLength, Charsets.UTF_8)
                    p += 3
                    sections.add(SectionData(language, text(), text()))
                }
                assertEquals(file.name, end, p)
                articles.add(ArticleData(title, sections))
            }
        }
        return articles
    }

    private fun compactFiles(): List<File> {
        assumeTrue("The dictionary hasn't been built", raw.isDirectory && compact.isDirectory)
        return compact.listFiles { f -> f.name.matches(Regex("articles-[0-9a-f]+\\.xz")) }!!.sortedBy { it.name }
    }

    @Test
    fun everyArticleReadsAsPrevodbWroteIt() {
        val files = compactFiles()
        val old = oldArticles()
        var number = 0
        for ((index, file) in files.withIndex()) {
            assertEquals(String.format("articles-%03x.xz", index), file.name)
            val block = file.inputStream().use { ArticleFiles.block(it) }
            /* Full files, the last one partly */
            if (index < files.size - 1)
                assertEquals(file.name, ArticleFiles.PER_FILE, block.count)
            for (i in 0 until block.count) {
                assertEquals("article $number", old[number], ArticleFiles.parseArticle(block.data, block.starts[i], block.lengths[i]))
                number++
            }
        }
        assertEquals(old.size, number)
        /* As many as Reta Vortaro has */
        assertTrue(number > 13000)
    }

    @Test
    fun theArticlesHaveTheirWordsAndSpans() {
        val files = compactFiles()
        /* kato: its number from files.txt (the ReVo file of each article,
         * in order), which moves when Reta Vortaro gains articles */
        val number = File(compact, "files.txt").readLines().indexOf("kat")
        assertTrue("kat.xml in files.txt", number >= 0)
        val block = files[number / ArticleFiles.PER_FILE].inputStream().use { ArticleFiles.block(it) }
        val i = number % ArticleFiles.PER_FILE
        val kato = ArticleFiles.parseArticle(block.data, block.starts[i], block.lengths[i])
        /* "*kat/o": the star of the Fundamento, a superscript span */
        assertTrue(kato.title.text, "kat/o" in kato.title.text)
        assertTrue(kato.sections.any { it.language == "fr" && "chat" in it.content.text })
        assertTrue(kato.sections.first().content.spans.isNotEmpty())
    }

    @Test
    fun aDamagedFileIsRefused() {
        val file = compactFiles().first()
        val bytes = file.readBytes()
        /* A byte changed in the middle: xz's check finds it */
        bytes[bytes.size / 2] = (bytes[bytes.size / 2].toInt() xor 0x10).toByte()
        assertThrows(IOException::class.java) { bytes.inputStream().use { ArticleFiles.block(it) } }
        /* Not a file of articles */
        assertThrows(IOException::class.java) { ArticleFiles.parseBlock("BVX1....".toByteArray()) }
    }

    /** A file of articles from its parts: "BVA1", the count, the lengths */
    private fun file(count: Int, lengths: List<Int>, body: ByteArray): ByteArray {
        fun varint(n: Int): ByteArray {
            val out = java.io.ByteArrayOutputStream()
            var v = n
            do {
                var b = v and 0x7f
                v = v ushr 7
                if (v != 0) b = b or 0x80
                out.write(b)
            } while (v != 0)
            return out.toByteArray()
        }
        return "BVA1".toByteArray() + varint(count) + lengths.fold(ByteArray(0)) { a, l -> a + varint(l) } + body
    }

    @Test
    fun aDamagedArticleIsRefusedCleanly() {
        /* An article: an empty title (no text, no span), no section */
        val empty = byteArrayOf(0, 0, 0)
        val block = ArticleFiles.parseBlock(file(1, listOf(3), empty))
        assertEquals(ArticleData(TextData("", emptyList()), emptyList()), ArticleFiles.parseArticle(block.data, block.starts[0], block.lengths[0]))
        /* Lengths past the end, or short of it */
        assertThrows(IOException::class.java) { ArticleFiles.parseBlock(file(1, listOf(4), empty)) }
        assertThrows(IOException::class.java) { ArticleFiles.parseBlock(file(1, listOf(2), empty)) }
        /* A count far beyond the file, which mustn't ask for the memory */
        assertThrows(IOException::class.java) { ArticleFiles.parseBlock(file(1_000_000_000, listOf(3), empty)) }
        /* A number that never ends */
        assertThrows(IOException::class.java) { ArticleFiles.parseBlock("BVA1".toByteArray() + ByteArray(8) { 0xff.toByte() }) }
        /* An article cut short: a text of 5 bytes with 2 left, a missing
         * section, data after the end */
        val cut = byteArrayOf(5, 'a'.code.toByte(), 'b'.code.toByte())
        assertThrows(IOException::class.java) { ArticleFiles.parseArticle(cut, 0, cut.size) }
        val noSection = byteArrayOf(0, 0, 1)
        assertThrows(IOException::class.java) { ArticleFiles.parseArticle(noSection, 0, noSection.size) }
        val trailing = byteArrayOf(0, 0, 0, 7)
        assertThrows(IOException::class.java) { ArticleFiles.parseArticle(trailing, 0, trailing.size) }
        /* Counts of spans and of sections far beyond the article, or
         * negative: refused, not allocated */
        val huge = byteArrayOf(0xff.toByte(), 0xff.toByte(), 0xff.toByte(), 0xff.toByte(), 0x07)
        val negative = byteArrayOf(0xff.toByte(), 0xff.toByte(), 0xff.toByte(), 0xff.toByte(), 0x0f)
        for (count in listOf(huge, negative)) {
            val spans = byteArrayOf(0) + count
            assertThrows(IOException::class.java) { ArticleFiles.parseArticle(spans, 0, spans.size) }
            val sections = byteArrayOf(0, 0) + count
            assertThrows(IOException::class.java) { ArticleFiles.parseArticle(sections, 0, sections.size) }
        }
    }
}
