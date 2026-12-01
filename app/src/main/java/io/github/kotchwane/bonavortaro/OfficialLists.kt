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

/** What each list contains, read once from assets/officiality.txt
 * (Officiality, in core). */
object OfficialLists {
    private const val FILE = "officiality.txt"

    @Volatile
    private var entries: List<OfficialEntry>? = null

    /** All of the entries. Reads the file the first time: not on the
     * main thread. */
    fun get(context: Context): List<OfficialEntry> =
        entries ?: synchronized(this) {
            entries ?: context.assets.openText(FILE).use { Officiality.parse(it.readText()) }
                .also { entries = it }
        }
}
