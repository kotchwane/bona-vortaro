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

/** The Esperanto words the Wiktionaries write with different capitals are
 * written one way in the tables (data/vikivortaro-case.tsv): the search
 * shows "kato de Schrödinger" once, not also "Kato de Schrödinger" */
class VikivortaroCaseTest {
    private val tables = File("../app/src/main/assets/vikivortaro")
    private val case = File("../data/vikivortaro-case.tsv").readLines()
        .filter { !it.startsWith("#") && '\t' in it }.map { it.split('\t') }.associate { it[0] to it[1] }

    /** The Esperanto words of a table: its second column for the tables of
     * translations, else its first (eo-eo.tsv too) */
    private fun esperanto(file: File): List<String> {
        val column = if (!file.name.startsWith("eo-") && file.name.matches(Regex("..-eo(-advised|-not)?\\.tsv"))) 1 else 0
        return file.readLines().filter { !it.startsWith("#") && '\t' in it }.mapNotNull { it.split('\t').getOrNull(column) }
    }

    @Test
    fun theListedSpellingsAreWrittenOneWay() {
        assertTrue(case.size >= 40)
        assertEquals("kato de Schrödinger", case["Kato de Schrödinger"])
        val files = tables.listFiles { f -> f.name.endsWith(".tsv") }!!.filter { it.name.contains("-eo") || it.name.startsWith("eo-") }
        assertTrue(files.size > 10)
        for (file in files) {
            val left = esperanto(file).filter { it in case }
            assertTrue("${file.name}: $left", left.isEmpty())
        }
        /* And written as the list says */
        assertTrue("kato de Schrödinger" in esperanto(File(tables, "en-eo.tsv")))
        /* The Esperanto Wiktionary's own words too, so that a definition stays
         * on the row of its word */
        assertTrue("s-ino" in esperanto(File(tables, "eo-eo.tsv")))
    }

    @Test
    fun twoDifferentWordsWrittenAlikeStayApart() {
        /* Atena the goddess, atena Athenian; Noa, noa n-th */
        val english = esperanto(File(tables, "en-eo.tsv"))
        assertTrue("Atena" in english && "atena" in english)
        assertTrue("Noa" in english && "noa" in english)
    }
}
