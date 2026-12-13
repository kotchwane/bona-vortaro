/*
 * Bona vortaro - an Esperanto dictionary for Android, based on PReVo
 * Copyright (C) 2012, 2013, 2016  Neil Roberts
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

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.AnnotatedString
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarHost
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.Lifecycle
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints

class SearchActivity : BonaActivity() {

    companion object {
        const val EXTRA_LANGUAGE = "io.github.kotchwane.bonavortaro.Language"
        const val EXTRA_SEARCH_TERM = "io.github.kotchwane.bonavortaro.SearchTerm"
        /** Coming back with the magnifier: the query is cleared */
        const val EXTRA_NEW_SEARCH = "io.github.kotchwane.bonavortaro.NewSearch"

        private const val STATE_SELECTED = "selected"
    }

    /* The language whose tab is selected, and the user's search
     * languages, re-read when coming back to the screen in case they were
     * changed meanwhile */
    private var selected by mutableStateOf("eo")
    private var searchLanguages by mutableStateOf(listOf("eo"))

    /* Re-read when coming back, in case it was changed in the settings */
    private var textSize by mutableIntStateOf(BonaSettings.DEFAULT_TEXT_SIZE)

    /* The words looked up last, shown while nothing is typed; null while
     * they are read. Re-read when coming back from an article. */
    private var recent by mutableStateOf<List<RecentSearch>?>(null)
    /* How many words the history has, known before they are looked up */
    private var historySize by mutableStateOf<Int?>(null)
    private var keepHistory by mutableStateOf(true)
    /* Whether Vikivortaro's French shows: the French translations do */
    /* The languages whose Wiktionary words are shown */
    private var vikiShown by mutableStateOf(emptyList<String>())
    /* Counts the new searches asked for with the magnifier of an article */
    private var newSearch by mutableIntStateOf(0)
    /* The article being opened, and whether it was: a second tap
     * meanwhile, or before it shows, opens nothing */
    private var opening: Job? = null
    private var opened = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        /* Vikivortaro's data, which the search in Esperanto reads too:
         * read meanwhile, rather than at the first word typed */
        lifecycleScope.launch(Dispatchers.IO) { Vikivortaro.preload(applicationContext.dictionary) }
        lifecycleScope.launch(Dispatchers.IO) { BonaLingvo.preload(applicationContext.dictionary) }
        lifecycleScope.launch(Dispatchers.IO) { Frequency.preload(applicationContext.dictionary) }

        searchLanguages = BonaSettings.getSearchLanguages(this)
        selected = (savedInstanceState?.getString(STATE_SELECTED)
            ?: intent.getStringExtra(EXTRA_LANGUAGE))
            ?.takeIf { it in searchLanguages }
            ?: searchLanguages.first()

        val initialQuery = intent.getStringExtra(EXTRA_SEARCH_TERM) ?: ""

        setContent {
            BonaTheme {
                SearchScreen(
                    languages = searchLanguages,
                    selected = selected,
                    textSize = textSize,
                    initialQuery = initialQuery,
                    newSearch = newSearch,
                    onLanguageChosen = ::chooseLanguage,
                    onResultClick = ::openArticle,
                    onVikiClick = ::openViki,
                    onBonaLingvoClick = ::openBonaLingvo,
                    onChooseLanguage = { SelectLanguageActivity.open(this) },
                    onRandomRoot = ::openRandomRoot,
                    onPreferences = { Screens.goPreferences(this) },
                    recent = recent,
                    historySize = historySize,
                    keepHistory = keepHistory,
                    vikiShown = vikiShown,
                    onRemoveRecent = ::removeFromHistory,
                    onRestoreHistory = ::restoreHistory,
                )
            }
        }
    }

    /* The search is already open, brought back by the magnifier of an
     * article: a new search, empty, with the keyboard */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(EXTRA_NEW_SEARCH, false))
            newSearch++
    }

    override fun onStart() {
        super.onStart()
        textSize = BonaSettings.getTextSize(this)
        keepHistory = BonaSettings.getKeepHistory(this)
        vikiShown = Vikivortaro.shownLanguages(this.dictionary).map { it.code }
        loadHistory()
    }

    private fun loadHistory() {
        lifecycleScope.launch {
            /* Read first, quick, so that the invitation, which depends on
             * it, is in place before the history is shown, rather than
             * pushing it down once it is (a cold start) */
            val entries = withContext(Dispatchers.IO) { History.get(applicationContext) }
            historySize = entries.size
            recent = withContext(Dispatchers.IO) { findRecentSearches(applicationContext, entries) }
        }
    }

    /** Removes a word from the history, and returns the history as it was
     * before, to undo it. */
    private fun removeFromHistory(search: RecentSearch): List<HistoryEntry> {
        val before = History.get(this)
        History.remove(this, search.entry)
        recent = recent?.filter { it !== search }
        historySize = historySize?.minus(1)
        return before
    }

    private fun restoreHistory(entries: List<HistoryEntry>) {
        History.set(this, entries)
        loadHistory()
    }

    override fun onRestart() {
        super.onRestart()
        /* The languages may have been changed meanwhile */
        searchLanguages = BonaSettings.getSearchLanguages(this)
        if (selected !in searchLanguages)
            selected = searchLanguages.first()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_SELECTED, selected)
    }


    private fun chooseLanguage(language: String) {
        if (language != selected) {
            selected = language

            /* Reopened at the next start */
            BonaSettings.setLastLanguage(this, language)
        }
    }

    /* Not a search: not kept in the history. One root for a double tap, as
     * for a result */
    private fun openRandomRoot() {
        if (opening?.isActive == true || opened)
            return

        opening = lifecycleScope.launch {
            val number = withContext(Dispatchers.IO) { RandomRoot.pick(applicationContext) }
            if (!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
                return@launch
            opened = true
            startActivity(
                Intent(this@SearchActivity, ArticleActivity::class.java)
                    .putExtra(ArticleActivity.EXTRA_ARTICLE_NUMBER, number)
            )
        }
    }

    /* A word of a Wiktionary: Reta Vortaro's article for its Esperanto
     * word, told which word was searched; else Wiktionary's own page. Kept
     * in the history with its Esperanto word */
    private fun openViki(result: VikiResult) {
        if (keepHistory) {
            val entry = if (result.inEsperanto) HistoryEntry("eo", result.esperanto, result.esperanto)
                else HistoryEntry(result.language, result.foreign, result.esperanto)
            lifecycleScope.launch(Dispatchers.IO) { History.add(applicationContext, entry) }
        }
        val revo = result.revo
        if (revo == null) {
            VikivortaroActivity.open(this, result.esperanto)
            return
        }
        startActivity(
            Intent(this, ArticleActivity::class.java)
                .putExtra(ArticleActivity.EXTRA_ARTICLE_NUMBER, revo.article)
                .putExtra(ArticleActivity.EXTRA_MARK_NUMBER, revo.mark)
                .putExtra(ArticleActivity.EXTRA_VIKI_FOREIGN, result.foreign)
                .putExtra(ArticleActivity.EXTRA_VIKI_LANGUAGE, result.language)
                .putExtra(ArticleActivity.EXTRA_VIKI_WORD, result.esperanto)
                /* A word Reta Vortaro has in an example only, "vicreĝo" in
                 * vic-: its line shown, unfolded (user, 2026-11-10) */
                .apply {
                    if (revo.isExample) {
                        putExtra(ArticleActivity.EXTRA_EXAMPLE_WORD, revo.word)
                        putExtra(ArticleActivity.EXTRA_EXAMPLE_LANGUAGE, "eo")
                    }
                }
        )
    }

    /* A word only "Vortoj de la bona lingvo" has: its page, as a word only
     * Vikivortaro has; kept in the history */
    private fun openBonaLingvo(entry: BonaLingvoEntry) {
        if (keepHistory)
            lifecycleScope.launch(Dispatchers.IO) { History.add(applicationContext, HistoryEntry("eo", entry.word)) }
        VikivortaroActivity.open(this, entry.word)
    }

    override fun onResume() {
        super.onResume()
        opened = false
    }

    /** Opens the article of a result, found in the given language, and
     * keeps the word in the history. */
    private fun openArticle(result: SearchResult, language: String) {
        if (opening?.isActive == true || opened)
            return

        opening = lifecycleScope.launch {
            /* A translation of one sense opens the word at that sense, the
             * one its preview shows ("maison (lignée)": domo 2) */
            val place = withContext(Dispatchers.IO) { SearchPreviews.translationPlace(applicationContext, result, language) }
            /* Not once the reader has left the search */
            if (!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
                return@launch
            if (keepHistory)
                lifecycleScope.launch(Dispatchers.IO) {
                    /* With its place, for a word found in several */
                    val entry = HistoryEntry(language, result.word, file = RevoFiles.fileOf(applicationContext, result.article), section = result.mark)
                    History.add(applicationContext, entry)
                }
            val intent = Intent(this@SearchActivity, ArticleActivity::class.java)
            intent.putExtra(ArticleActivity.EXTRA_ARTICLE_NUMBER, result.article)
            intent.putExtra(ArticleActivity.EXTRA_MARK_NUMBER, place?.first ?: result.mark)
            place?.second?.toIntOrNull()?.let { intent.putExtra(ArticleActivity.EXTRA_SENSE_NUMBER, it) }
            /* Found in an example: the article shows its line */
            if (result.isExample) {
                intent.putExtra(ArticleActivity.EXTRA_EXAMPLE_WORD, result.word)
                intent.putExtra(ArticleActivity.EXTRA_EXAMPLE_LANGUAGE, language)
            }
            opened = true
            startActivity(intent)
        }
    }
}

@Composable
private fun SearchScreen(
    languages: List<String>,
    selected: String,
    textSize: Int,
    initialQuery: String,
    /** Raised for each new search asked for */
    newSearch: Int,
    onLanguageChosen: (String) -> Unit,
    onResultClick: (SearchResult, String) -> Unit,
    onVikiClick: (VikiResult) -> Unit,
    onBonaLingvoClick: (BonaLingvoEntry) -> Unit,
    onChooseLanguage: () -> Unit,
    onRandomRoot: () -> Unit,
    onPreferences: () -> Unit,
    recent: List<RecentSearch>?,
    historySize: Int?,
    keepHistory: Boolean,
    vikiShown: List<String>,
    onRemoveRecent: (RecentSearch) -> List<HistoryEntry>,
    onRestoreHistory: (List<HistoryEntry>) -> Unit,
) {
    val context = LocalContext.current
    var query by rememberSaveable { mutableStateOf(initialQuery) }
    LaunchedEffect(newSearch) {
        if (newSearch > 0)
            query = ""
    }
    /* The bins of the history: any action but removing or scrolling
     * ends them */
    var editing by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { editing = false }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val removed = stringResource(R.string.history_removed)
    val undo = stringResource(R.string.undo)

    /* A removal from the history can be undone for a moment: a notice
     * with an action stays until closed unless given a duration (user,
     * 2026-11-10) */
    fun offerUndo(message: String, before: List<HistoryEntry>) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            if (snackbar.showSnackbar(message, actionLabel = undo, withDismissAction = true, duration = SnackbarDuration.Long) ==
                SnackbarResult.ActionPerformed)
                onRestoreHistory(before)
        }
    }

    /* The selected language is searched first, then the others in the
     * order of the tabs */
    val searchOrder = listOf(selected) + languages.filter { it != selected }

    /* null until the first search is done, so that "no results" isn't
     * shown while the index is still loading */
    /* Again when the reader's languages of Wiktionary change, in the
     * settings: "anakondo" gives the words of their first one (round 8) */
    val outcome by produceState<SearchOutcome?>(null, query, selected, languages, vikiShown) {
        /* Nothing is searched while nothing is typed: the history shows */
        value = if (query.isBlank()) null else withContext(Dispatchers.Default) {
            /* Stopped when another key is typed: its words would come too
             * late to be shown */
            DictionarySearch.search(context.dictionary, searchOrder, query) { !isActive }
        }
    }

    /* When nothing is found in any of the languages, while searching in
     * Esperanto: how the word may be built, as it is typed. Not on another
     * tab, where a missing "bonjour" isn't Esperanto. The last one stays
     * until the next is ready */
    var analysis by remember { mutableStateOf<ShownAnalysis?>(null) }
    /* Also when only Vikivortaro has the word, and nothing in the
     * reader's languages to say of it: neither a definition from the
     * Esperanto Wiktionary nor, for them, French */
    val nothingToRead = outcome?.let { found ->
        /* A word that only the list proposes, "glandinflamo", too */
        found.isEmpty || found.words.isEmpty() || (found.results.isEmpty() && found.lemmas.none { it is FoundWord.InRevo } &&
            found.wiktionary.all { it.inEsperanto && it.definition == null && it.language !in vikiShown } && found.bonaLingvo.isEmpty())
    } == true
    /* A word the list proposes: its parts as the group cut it, rather
     * than a guess */
    val listParts = outcome?.let { found ->
        found.proposedInstead.flatMap { it.first.preferred }
            .firstOrNull { Vikivortaro.key(it.word) == Vikivortaro.key(found.query.trim()) && it.parts != null }?.parts
    }
    /* A word the list proposes, without its parts: a guess only if it
     * explains the whole word; "dis + it + …mo" for "disitmo", a slip of
     * the list, would make it look explained */
    val proposed = outcome?.proposedInstead?.isNotEmpty() == true
    LaunchedEffect(query, nothingToRead, selected, listParts, proposed) {
        if (!nothingToRead || selected != "eo" || isPattern(query) || query.isBlank()) {
            analysis = null
            return@LaunchedEffect
        }
        analysis = withContext(Dispatchers.IO) {
            listParts?.let { WordAnalyses.fromList(context, it) }
                ?: WordAnalyses.find(context, normaliseQuery(withoutEndPunctuation(query)))?.let { found ->
                    if (!proposed) found
                    else found.readings.filter { it.analysis.complete }.takeIf { it.isNotEmpty() }?.let { ShownAnalysis(it) }
                }
        }
    }

    BonaScaffold(
        /* Above the keyboard, which the search opens with */
        snackbarHost = { SnackbarHost(snackbar, Modifier.imePadding()) },
        topBar = {
            /* Beside the bar of the phone too, when it is on the side,
             * in landscape */
            Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))) {
                Wordmark()
                SearchField(
                    newSearch = newSearch,
                    /* Opened on a word, from a link: its results, without
                     * the keyboard over them */
                    openKeyboard = initialQuery.isEmpty(),
                    query = query,
                    onQueryChange = { editing = false; query = it },
                    onPreferences = { editing = false; onPreferences() },
                    onFocused = { editing = false },
                )
                LanguageTabs(
                    languages = languages,
                    selected = selected,
                    onSelect = { editing = false; onLanguageChosen(it) },
                    onMore = { editing = false; onChooseLanguage() },
                )
            }
        },
    ) { padding ->
        val current = outcome

        if (query.isBlank()) {
          Column(Modifier.padding(padding).consumeWindowInsets(padding).imePadding()) {
            RecentSearches(
                recent = recent,
                keepHistory = keepHistory,
                editing = editing,
                onEditingChange = { editing = it },
                textSize = textSize,
                onOpen = { search ->
                    editing = false
                    when (val found = search.found) {
                        is FoundWord.InRevo -> onResultClick(found.result, search.entry.language)
                        is FoundWord.InWiktionary -> onVikiClick(found.result)
                        is FoundWord.InBonaLingvo -> onBonaLingvoClick(found.entry)
                    }
                },
                onRemove = { offerUndo(removed, onRemoveRecent(it)) },
                modifier = Modifier.weight(1f),
                /* The random root scrolls away with the history, which
                 * gets the room once scrolled */
                header = {
                    Column {
                        RandomRootButton(onClick = { editing = false; onRandomRoot() })
                        /* The size of the history as kept, read first: not the words
                         * found again in it, fewer when an update dropped
                         * some, which showed it and then hid it (test round 7) */
                        ContributeInvitation(historySize ?: recent?.size ?: 0)
                        WebsiteLine()
                    }
                },
            )
          }
        } else if (current != null && current.isEmpty && analysis != null) {
            /* Nothing in any language: how the word may be built, if it
             * is Esperanto */
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .consumeWindowInsets(padding)
                    .imePadding()
                    .verticalScroll(rememberScrollState()),
            ) {
                /* What is said first, as large as when nothing follows */
                RunningHeadText(stringResource(R.string.no_results), style = MaterialTheme.typography.bodyLarge)
                /* The words at the text size of the settings, like the results */
                ScaledText(textSize) {
                    WordAnalysisView(analysis!!, onOpen = { onResultClick(it, "eo") })
                }
                MissingWordLink(Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
            }
        } else if (current != null && current.isEmpty) {
            Box(
                Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding(),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        stringResource(R.string.no_results),
                        style = MaterialTheme.typography.bodyLarge.copy(fontStyle = FontStyle.Italic),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    MissingWordLink(Modifier.padding(top = 8.dp))
                }
            }
        } else if (current != null) {
            ResultList(
                outcome = current,
                analysis = analysis,
                searchOrder = searchOrder,
                textSize = textSize,
                vikiShown = vikiShown,
                onResultClick = onResultClick,
                onVikiClick = onVikiClick,
                onBonaLingvoClick = onBonaLingvoClick,
                modifier = Modifier.padding(padding).consumeWindowInsets(padding).imePadding(),
            )
        }
    }
}

/** The name of the app with the star of Esperanto, like the title of a
 * dictionary, and the name of ReVo: at the end of the line, or under the
 * title when its words don't fit beside it, with a large font on a narrow
 * screen. */
@Composable
private fun Wordmark() {
    Layout(
        content = {
            /* The star in the same text, after a no-break space: with a
             * large font, it goes to the next line with "vortaro" rather
             * than alone, or squeezed beside it */
            val star = bonaDesign.star
            Text(
                buildAnnotatedString {
                    append(stringResource(R.string.brand_name))
                    withStyle(SpanStyle(fontSize = 20.sp, fontWeight = FontWeight.Normal, color = star)) { append("\u00A0★") }
                },
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = bonaDesign.headword,
            )
            Text(
                stringResource(R.string.brand_subtitle),
                style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 2.dp),
    ) { (title, subtitle), constraints ->
        val shownTitle = title.measure(constraints.copy(minWidth = 0, minHeight = 0))
        val left = constraints.maxWidth - shownTitle.width
        /* Beside it, on two lines if needed, as long as no word is cut */
        if (subtitle.minIntrinsicWidth(constraints.maxHeight) <= left) {
            val shown = subtitle.measure(Constraints(maxWidth = left))
            val height = maxOf(shownTitle.height, shown.height)
            layout(constraints.maxWidth, height) {
                shownTitle.place(0, (height - shownTitle.height) / 2)
                shown.place(constraints.maxWidth - shown.width, (height - shown.height) / 2)
            }
        } else {
            val shown = subtitle.measure(constraints.copy(minWidth = 0, minHeight = 0))
            layout(constraints.maxWidth, shownTitle.height + shown.height) {
                shownTitle.place(0, 0)
                shown.place(0, shownTitle.height)
            }
        }
    }
}

@Composable
private fun SearchField(
    newSearch: Int,
    openKeyboard: Boolean,
    query: String,
    onQueryChange: (String) -> Unit,
    onPreferences: () -> Unit,
    /** The field is tapped, or gets the focus otherwise */
    onFocused: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    /* Like the original search screen, start with the keyboard open, and
     * again for each new search */
    LaunchedEffect(newSearch) {
        if (!openKeyboard && newSearch == 0)
            return@LaunchedEffect
        focusRequester.requestFocus()
        keyboard?.show()
    }

    /* The settings beside the field, not in it, where they would look
     * like a setting of the search */
    Row(
        Modifier.padding(start = 16.dp, end = 4.dp, top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RoundedSearchField(
            query = query,
            onQueryChange = onQueryChange,
            placeholder = stringResource(R.string.type_to_filter),
            modifier = Modifier
                .weight(1f)
                .focusRequester(focusRequester)
                .onFocusChanged { if (it.isFocused) onFocused() },
            imeAction = ImeAction.Search,
            keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
        )
        IconButton(onClick = onPreferences) {
            Icon(Icons.Default.Settings, contentDescription = stringResource(R.string.preferences))
        }
    }
}

/** The search languages, like the thumb index of a printed dictionary:
 * their codes in small capitals, the selected one underlined. */
@Composable
private fun LanguageTabs(
    languages: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
    onMore: () -> Unit,
) {
    val context = LocalContext.current
    val languageList = remember { LanguageList.getDefault(context) }
    val chooseLanguage = stringResource(R.string.menu_choose_language)
    val ink = bonaDesign.headword
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (language in languages) {
            val isSelected = language == selected
            val name = languageList.getLanguageName(language)

            Text(
                language.uppercase(),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                letterSpacing = 2.sp,
                color = if (isSelected) ink else muted,
                modifier = Modifier
                    .selectable(selected = isSelected, role = Role.Tab) { onSelect(language) }
                    .semantics { contentDescription = name }
                    .padding(horizontal = 10.dp, vertical = 12.dp)
                    .drawBehind {
                        if (isSelected) {
                            val thickness = 2.dp.toPx()
                            drawRect(
                                ink,
                                topLeft = Offset(0f, size.height + 3.dp.toPx()),
                                size = Size(size.width - 2.sp.toPx(), thickness),
                            )
                        }
                    },
            )
        }
        IconButton(onClick = onMore) {
            Icon(Icons.Default.Add, contentDescription = chooseLanguage, tint = muted)
        }
    }
}

@Composable
private fun ResultList(
    outcome: SearchOutcome,
    /** How the word may be built, when what was found says nothing in the
     * reader's languages */
    analysis: ShownAnalysis?,
    searchOrder: List<String>,
    textSize: Int,
    vikiShown: List<String>,
    onResultClick: (SearchResult, String) -> Unit,
    onVikiClick: (VikiResult) -> Unit,
    onBonaLingvoClick: (BonaLingvoEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val wordStyle = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
    val rule = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f)

    /* The words at the text size of the settings */
    ScaledText(textSize) {
        LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 12.dp)) {
            /* Explain when the words come from another language than the
             * selected one */
            if (outcome.languageIndex > 0) {
                item {
                    val languageList = LanguageList.getDefault(context)
                    Text(
                        stringResource(
                            R.string.other_language_note,
                            languageList.getLanguageName(searchOrder[0], true),
                            languageList.getLanguageName(outcome.language, true),
                        ),
                        style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                    )
                }
            }

            val words = outcome.words
            if (words.isNotEmpty())
                item { RunningHead(words.first().word, words.last().word) }

            /* For a search in another language, the preview starts with the
             * Esperanto word that the result translates */
            /* The language where the words were found, kept with them in the
             * history: the search's, not the tab's, which may have changed
             * meanwhile */
            val language = outcome.language
            val inEsperanto = language == "eo"

            /* Among Reta Vortaro's, the French words that only the French
             * Wiktionary has, marked so */
            itemsIndexed(words) { index, found ->
                when (found) {
                    is FoundWord.InRevo ->
                        ResultRow(found.result, wordStyle, inEsperanto, onClick = { onResultClick(found.result, language) }, language = language)
                    is FoundWord.InWiktionary ->
                        VikiResultRow(found.result, onClick = { onVikiClick(found.result) }, inLanguage = found.result.language in vikiShown)
                    is FoundWord.InBonaLingvo ->
                        BonaLingvoRow(found.entry, onClick = { onBonaLingvoClick(found.entry) })
                }
                if (index != words.lastIndex)
                    HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = rule)
            }
            /* A word the list proposes, typed in full: what instead of */
            if (outcome.proposedInstead.isNotEmpty())
                item {
                    ProposedInstead(
                        BonaLingvo.proposedWord(outcome.proposedInstead.map { it.first }, outcome.query.trim()),
                        outcome.proposedInstead,
                        onOpenEntry = { onResultClick(it, "eo") },
                        onOpenListWord = onBonaLingvoClick,
                    )
                }
            /* Where the words not bold come from, quietly, after them */
            if (outcome.bonaLingvo.isNotEmpty())
                item {
                    Text(
                        stringResource(R.string.bl_not_bold),
                        style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp),
                    )
                }
            if (outcome.wiktionary.isNotEmpty())
                item {
                    Text(
                        stringResource(
                            /* "The other words not bold" after the list's own: the two
                             * notes don't contradict each other */
                            if (outcome.bonaLingvo.isNotEmpty()) R.string.viki_not_bold_others else R.string.viki_not_bold,
                            /* Komputeko's words named as its own */
                            when {
                                outcome.wiktionary.none { it.komputeko } -> stringResource(R.string.viki_name)
                                outcome.wiktionary.all { it.komputeko } -> stringResource(R.string.komputeko_name)
                                else -> stringResource(R.string.viki_and_komputeko)
                            },
                        ),
                        style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                    )
                }
            if (analysis != null)
                item { WordAnalysisView(analysis, onOpen = { onResultClick(it, "eo") }) }
        }
    }
}

/** The first and the last word of the results, like at the top of a page
 * of a printed dictionary. */
@Composable
private fun RunningHead(first: String, last: String) {
    val rule = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)

    Row(
        Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HorizontalDivider(Modifier.weight(1f), color = rule)
        Text(
            if (first == last) first else "$first — $last",
            style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp),
        )
        HorizontalDivider(Modifier.weight(1f), color = rule)
    }
}

/** "maison → domo": a word of another language, plain, and its
 * Esperanto, in the colour of the headwords, in the weight of [style]
 * (bold for Reta Vortaro's); the word alone while the Esperanto is read */
@Composable
internal fun translationTitle(foreign: String, esperanto: String?, style: TextStyle): AnnotatedString {
    val plain = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val headword = bonaDesign.headword
    return buildAnnotatedString {
        withStyle(SpanStyle(fontWeight = FontWeight.Normal, color = plain)) { append(foreign) }
        if (!esperanto.isNullOrEmpty()) {
            /* The arrow goes with the Esperanto when the line wraps */
            withStyle(SpanStyle(fontWeight = FontWeight.Normal, color = muted)) { append(" →\u00A0") }
            withStyle(SpanStyle(fontWeight = style.fontWeight, color = headword)) { append(esperanto) }
        }
    }
}

/** A search result: the word, and under it the start of its definition,
 * read from its article once the row is shown. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ResultRow(
    result: SearchResult,
    wordStyle: TextStyle,
    inEsperanto: Boolean,
    onClick: () -> Unit,
    /** Shown small at the right of the word, eg. the language "FR" */
    label: String? = null,
    onLongClick: (() -> Unit)? = null,
    /** A button at the right of the row, eg. to remove it */
    action: (@Composable () -> Unit)? = null,
    /** The language of the search, to tell a translation of an example
     * of the word from one of the word */
    language: String? = null,
) {
    val context = LocalContext.current
    val preview by produceState<WordPreview?>(null, result, language) {
        /* Not the preview of the word the row showed before, while its own
         * is read */
        value = null
        value = withContext(Dispatchers.IO) { SearchPreviews.get(context, result, language) }
    }
    /* Found in an example of the word: which, rather than the word's
     * definition, "abunde — ekzemplo ĉe abunda" */
    val example by produceState<ExamplePreview?>(null, result, language) {
        value = null
        if (language != null)
            value = withContext(Dispatchers.IO) {
                SearchPreviews.example(context, result, language, BonaSettings.getTranslationOrder(context))
            }
    }
    /* The word in bold: two rows of the same example, a proverb of two
     * articles, differ only by it ("kie estas volo, tie estas vojo") */
    val exampleOfText = stringResource(R.string.example_of, "\u0000")
    val exampleOf = example?.let {
        buildAnnotatedString {
            append(exampleOfText.substringBefore('\u0000'))
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(it.word) }
            append(exampleOfText.substringAfter('\u0000'))
        }
    }
    val languageName = example?.language?.let { LanguageList.getDefault(context).getLanguageName(it) }
    val small = MaterialTheme.typography.bodyMedium

    Row(
        Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(start = 20.dp, end = if (action != null) 8.dp else 20.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            /* A word of another language: what it is in Esperanto, on its
             * line, "maison → domo"; the example it is found in, "maison à
             * colombages → trabfaka domo" */
            val esperanto = if (inEsperanto) null else example?.example ?: preview?.title
            /* What "Vortoj de la bona lingvo" says of a word of Reta Vortaro
             * isn't in the search, only in its article, where it is
             * credited: the search shows the dictionary's description, as
             * for every word (user, 2026-10-27) */
            Row(verticalAlignment = Alignment.CenterVertically) {
                /* The label after the word, on the next line when it doesn't
                 * fit: never the word broken to make room for it */
                FlowRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    if (inEsperanto)
                        Text(result.word, style = wordStyle, color = bonaDesign.headword)
                    else
                        Text(translationTitle(result.word, esperanto, wordStyle), style = wordStyle)
                }
                if (label != null)
                    Text(
                        label,
                        style = MaterialTheme.typography.labelMedium,
                        letterSpacing = 1.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 12.dp),
                    )
            }

            val text = if (example != null) {
                val shown = example!!
                if (inEsperanto)
                    exampleOf!! + AnnotatedString(shown.translation?.let { " — $languageName: " + typography(shown.language.orEmpty(), it) } ?: "")
                else exampleOf!!
            } else AnnotatedString(preview?.definition ?: "")
            /* Keep the height of the row while the preview is loading */
            Text(
                text,
                style = small.copy(fontStyle = FontStyle.Italic),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        action?.invoke()
    }
}

/* How many words the history must have for the invitation to show: the
 * app is used, not discovered */
private const val INVITE_AFTER = 20

/** Under "Neniu vorto troviĝis": a word the dictionary may lack, and how
 * to help add it (user, 2026-11-10) */
@Composable
private fun MissingWordLink(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Text(
        stringResource(R.string.no_results_contribute),
        style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button) { ContributeActivity.open(context) }
            .padding(horizontal = 12.dp)
            .wrapContentHeight(Alignment.CenterVertically),
    )
}

/** Always on the home screen, under the random root: the website, the
 * same dictionary for those without the app (user, 2026-12-11) */
@Composable
private fun WebsiteLine() {
    val context = LocalContext.current
    Text(
        stringResource(R.string.website_from_home, "bona-vortaro.org\u00A0$OUTSIDE_SIGN"),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button) { openOutside(context, Uri.parse(WEBSITE_URL)) }
            .padding(horizontal = 24.dp)
            .wrapContentHeight(Alignment.CenterVertically),
    )
}

/** Once, to those who use the app: an invitation to the page on improving
 * the dictionary, until it is tapped or closed. From the history the app
 * keeps anyway, nothing counted for it. */
@Composable
private fun ContributeInvitation(historySize: Int) {
    val context = LocalContext.current
    var shown by remember { mutableStateOf(!BonaSettings.getContributeInvited(context)) }
    /* Closed meanwhile on another search screen, opened from an article:
     * not back on this one */
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        if (BonaSettings.getContributeInvited(context)) shown = false
    }
    if (!shown || historySize < INVITE_AFTER)
        return
    val done = { shown = false; BonaSettings.setContributeInvited(context) }
    Row(
        Modifier.fillMaxWidth().padding(start = 24.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.contribute_from_home),
            style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .clickable(role = Role.Button) { done(); ContributeActivity.open(context) }
                .wrapContentHeight(Alignment.CenterVertically),
        )
        IconButton(onClick = done) {
            Icon(
                Icons.Default.Clear,
                contentDescription = stringResource(R.string.contribute_dismiss),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
