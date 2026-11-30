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

import java.util.Locale

/** The entries of the index of Esperanto, looked up by how they are
 * written ("hundo", "-ej", "mal-"). Nothing is kept from one word to the
 * next: the analysis keeps what it looked up for its word, and a cache
 * here would grow all the time the app is open. Not thread-safe. */
class IndexEntries(
    private val trie: Trie,
    /** The officiality of the root of an article (0 for the Fundamento),
     * null if it has none */
    private val articleLevel: (Int) -> Int? = { null },
) : (String) -> String?, EntryLookup {
    private val results = arrayOfNulls<SearchResult>(16)

    /** The entry written exactly so, if the index has it; of two written
     * alike, the official one, the oldest: "koro" the heart (Fundamento),
     * not the measure of volume; and the one written in the same case,
     * "bovo" the animal before "Bovo" the constellation */
    fun result(form: String): SearchResult? {
        /* The index has "ne-" and "al-" with their hyphen: looked up
         * without it, they came after the 16 first results, behind "ne
         * antaŭ" and the proverbs, and the prefix was taken for the word
         * "ne". Some forms are only there without their hyphens. It gives
         * the words of the node first */
        val bare = form.replace("-", "")
        return found(form, form) ?: found(bare, form)
    }

    private fun found(key: String, form: String): SearchResult? {
        val count = trie.search(key, results)
        val bare = form.replace("-", "")
        return results.take(count).filterNotNull().filter { it.word.lowercase(Locale.ROOT) == form }
            .minWithOrNull(compareBy({ it.word.replace("-", "") != bare }, { articleLevel(it.article) ?: Int.MAX_VALUE }))
    }

    override fun invoke(form: String): String? = result(form)?.let { form }

    /** Whether the index has the form only with a capital, as a name:
     * "remo" only as Remo */
    override fun isNameOnly(form: String): Boolean {
        val count = trie.search(form, results)
        val found = results.take(count).filterNotNull().filter { it.word.lowercase(Locale.ROOT) == form }
        return found.isNotEmpty() && found.none { it.word == form }
    }

    /** The officiality of the entry written so (0 for the Fundamento),
     * null if it has none or isn't there */
    override fun level(form: String): Int? = result(form)?.let { articleLevel(it.article) }
}

fun indexEntries(trie: Trie) = IndexEntries(trie)
