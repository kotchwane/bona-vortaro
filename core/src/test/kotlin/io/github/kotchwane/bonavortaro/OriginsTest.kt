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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class OriginsTest {
    private val assets = DirectoryAssets(File("../app/src/main/assets"))

    @Test
    fun rootAndItsWords() {
        /* hundo: Rajki's line on the root's card; hundino has its own */
        val notes = Origins.notes(assets, listOf(0 to "hundo", 1 to "hunda", 5 to "hundino"), "hund")
        val root = notes[0]
        assertNotNull(root)
        assertTrue(root!!.rajki.any { "⟨Hund⟩" in it })
        assertTrue(5 in notes)
        /* hunda, a form of the root, has nothing of its own on its card */
        assertTrue(1 !in notes)
    }

    @Test
    fun nothingForAnUnknownWord() {
        assertEquals(emptyMap<Int, Origins.Found>(), Origins.notes(assets, listOf(0 to "ĉiuĉiuĉiu"), null))
    }
}
