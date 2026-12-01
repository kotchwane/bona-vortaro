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
import android.util.Log
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.io.IOException
import java.util.Locale

/** A word of the history, found again in the index of its language, or
 * in the French Wiktionary. */
class RecentSearch(val entry: HistoryEntry, val found: FoundWord)

private const val TAG = "bonahistory"

/** Finds the words of the history in the index of their language, to
 * open their article. A word that an update of the dictionary removed is
 * left out. Disk access: not on the main thread. */
fun findRecentSearches(context: Context, entries: List<HistoryEntry>): List<RecentSearch> {
    val results = arrayOfNulls<SearchResult>(32)

    return entries.mapNotNull { entry ->
        val trie = try {
            TrieCache.getTrie(context.dictionary, entry.language)
        } catch (e: IOException) {
            Log.w(TAG, "Failed to load the index for ${entry.language}")
            return@mapNotNull null
        }
        /* A word of Vikivortaro: Reta Vortaro's entry, if it has one since */
        if (entry.wiktionary != null)
            return@mapNotNull Vikivortaro.revoEntry(
                trie, entry.word, esperanto = entry.language == "eo", language = VikiLanguage.of(entry.language) ?: VikiLanguage.FRENCH,
                esperantoIndex = try {
                    TrieCache.getTrie(context.dictionary, "eo")
                } catch (e: IOException) {
                    null
                },
                esperantoWord = entry.wiktionary,
            )
                ?.let { RecentSearch(entry, FoundWord.InRevo(it)) }
                ?: (
                    if (entry.language == "eo") Vikivortaro.esperantoResult(context.dictionary, entry.word)
                    else VikiLanguage.of(entry.language)?.let { Vikivortaro.result(context.dictionary, it, entry.word, entry.wiktionary) }
                )?.let { RecentSearch(entry, FoundWord.InWiktionary(it)) }
        fun find(key: String): List<SearchResult> {
            val count = trie.search(key, results)
            return results.take(count).filterNotNull().filter { it.word == entry.word }
        }
        val found = historyKeys(entry.word).asSequence().map { find(it) }.firstOrNull { it.isNotEmpty() }.orEmpty()
        /* The place it was opened at, if it is still there: its file,
         * there its section; else the first */
        val inFile = entry.file?.let { file -> found.filter { RevoFiles.fileOf(context, it.article) == file } }.orEmpty()
        (inFile.firstOrNull { it.mark == entry.section } ?: inFile.firstOrNull()
            ?: found.firstOrNull { !it.isExample } ?: found.firstOrNull())
            ?.let { RecentSearch(entry, FoundWord.InRevo(it)) }
            /* A word only "Vortoj de la bona lingvo" has */
            ?: entry.takeIf { it.language == "eo" }?.let { BonaLingvo.entry(context.dictionary, it.word) }
                ?.let { RecentSearch(entry, FoundWord.InBonaLingvo(it)) }
    }
}

/** The keys a word of the history may be found under in its index, the
 * likeliest first. The words as shown are not always the keys of the
 * index:
 * - the index is in lowercase: "Mario" is under "mario";
 * - a clarification is only shown: "conscience (morale)" is under
 *   "conscience";
 * - an expression is under its main word: "prendre conscience" under
 *   "conscience", "ouvrir les yeux" under "yeux".
 * The longest words first: a short one ("les") has too many results for
 * the expression to be among them. */
internal fun historyKeys(word: String): List<String> {
    val lower = word.lowercase(Locale.ROOT)
    val withoutClarification = lower.substringBefore(" (").trim()
    val words = withoutClarification.split(NOT_A_LETTER).filter { it.isNotEmpty() }.sortedByDescending { it.length }
    return (listOf(word, lower, withoutClarification) + words).filter { it.isNotEmpty() }.distinct()
}

private val NOT_A_LETTER = Regex("""[^\p{L}\p{N}'’-]+""")

/** What the search shows while nothing is typed: the words looked up
 * last, all of the languages together, the most recent first; or, while
 * there are none, how the search works. */
@Composable
fun RecentSearches(
    recent: List<RecentSearch>?,
    keepHistory: Boolean,
    /** Whether a bin shows next to each word, after a long press */
    editing: Boolean,
    onEditingChange: (Boolean) -> Unit,
    textSize: Int,
    onOpen: (RecentSearch) -> Unit,
    onRemove: (RecentSearch) -> Unit,
    modifier: Modifier = Modifier,
    /** At the top of the list, scrolled away with it (eg. the random root) */
    header: @Composable () -> Unit = {},
) {
    val wordStyle = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val rule = muted.copy(alpha = 0.25f)

    val showBins = editing && keepHistory && !recent.isNullOrEmpty()
    val focusManager = LocalFocusManager.current
    BackHandler(enabled = showBins) { onEditingChange(false) }

    /* The words at the text size of the settings */
    ScaledText(textSize) {
        LazyColumn(
            modifier
                .fillMaxSize()
                /* A tap where there is nothing to tap ends the editing; the
                 * words, the bins and the scrolling are left alone */
                .pointerInput(showBins) {
                    if (showBins)
                        detectTapGestures { onEditingChange(false) }
                },
            contentPadding = PaddingValues(bottom = 12.dp),
        ) {
            /* Not a word: at the size of the controls */
            item { UnscaledText(header) }
            item {
                RunningHeadText(stringResource(R.string.recent_searches)) {
                    if (showBins)
                        TextButton(onClick = { onEditingChange(false) }) { Text(stringResource(R.string.done)) }
                }
            }

            when {
                /* Still being read */
                recent == null -> {}
                recent.isEmpty() || !keepHistory -> item { SearchTips(keepHistory) }
                else -> {
                    itemsIndexed(recent, key = { _, it -> History.encode(listOf(it.entry)) }) { index, search ->
                        val label = search.entry.language.uppercase()
                        val onLongClick = {
                            /* The keyboard closes, so that the back button
                             * ends the editing at once */
                            focusManager.clearFocus()
                            onEditingChange(true)
                        }
                        val action: (@Composable () -> Unit)? = if (!showBins) null else {
                            {
                                IconButton(onClick = { onRemove(search) }) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = stringResource(R.string.remove_from_history),
                                        tint = muted,
                                    )
                                }
                            }
                        }
                        when (val found = search.found) {
                            is FoundWord.InRevo -> ResultRow(
                                found.result,
                                wordStyle,
                                inEsperanto = search.entry.language == "eo",
                                onClick = { onOpen(search) },
                                label = label,
                                onLongClick = onLongClick,
                                action = action,
                                language = search.entry.language,
                            )
                            is FoundWord.InWiktionary -> VikiResultRow(
                                found.result,
                                onClick = { onOpen(search) },
                                label = label,
                                onLongClick = onLongClick,
                                action = action,
                            )
                            is FoundWord.InBonaLingvo -> BonaLingvoRow(
                                found.entry,
                                onClick = { onOpen(search) },
                                label = label,
                                onLongClick = onLongClick,
                                action = action,
                            )
                        }
                        if (index != recent.lastIndex)
                            HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = rule)
                    }
                }
            }
        }
    }
}

/** A title between two rules, like the running head of the results,
 * and optionally a button after it. */
@Composable
internal fun RunningHeadText(
    text: String,
    style: TextStyle = MaterialTheme.typography.bodySmall,
    trailing: @Composable () -> Unit = {},
) {
    val rule = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)

    Row(
        Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HorizontalDivider(Modifier.weight(1f), color = rule)
        Text(
            text,
            style = style.copy(fontStyle = FontStyle.Italic),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp),
        )
        HorizontalDivider(Modifier.weight(1f), color = rule)
        trailing()
    }
}

/** While there is no history: where it will appear, and the three things
 * about the search that nobody guesses. They go away with the first
 * word looked up. */
@Composable
private fun SearchTips(keepHistory: Boolean) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val body = MaterialTheme.typography.bodyMedium

    Column(
        Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            stringResource(if (keepHistory) R.string.history_empty else R.string.history_off),
            style = body.copy(fontStyle = FontStyle.Italic),
            color = muted,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(stringResource(R.string.tip_languages), style = body, color = muted)
        Text(stringResource(R.string.tip_typing), style = body, color = muted)
    }
}
