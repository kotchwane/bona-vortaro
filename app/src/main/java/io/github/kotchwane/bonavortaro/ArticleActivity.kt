/*
 * Bona vortaro - an Esperanto dictionary for Android, based on PReVo
 * Copyright (C) 2012, 2013, 2016, 2018  Neil Roberts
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

import androidx.compose.ui.unit.sp
import androidx.compose.material3.LocalTextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.toMutableStateList
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.res.stringArrayResource
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.mutableStateListOf
import androidx.activity.compose.BackHandler
import android.util.LruCache
import androidx.compose.foundation.layout.size
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.foundation.layout.Spacer
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.produceState
import androidx.compose.material3.Surface
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.BorderStroke
import android.net.Uri
import android.os.Bundle
import android.text.method.LinkMovementMethod
import android.util.Log
import android.util.TypedValue
import android.view.KeyEvent
import android.widget.TextView
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.material.icons.filled.Settings
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import java.io.IOException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.draw.alpha
import kotlinx.coroutines.launch

class ArticleActivity : BonaActivity() {

    companion object {
        const val EXTRA_ARTICLE_NUMBER = "io.github.kotchwane.bonavortaro.ArticleNumber"
        const val EXTRA_MARK_NUMBER = "io.github.kotchwane.bonavortaro.MarkNumber"
        /** The sense of the word of [EXTRA_MARK_NUMBER] to show, from 1 */
        const val EXTRA_SENSE_NUMBER = "io.github.kotchwane.bonavortaro.SenseNumber"
        /** The word searched, in the language of [EXTRA_VIKI_LANGUAGE], which
         * only its Wiktionary translates by the Esperanto word of
         * [EXTRA_VIKI_WORD]. Its value kept from when it was French only */
        const val EXTRA_VIKI_FOREIGN = "io.github.kotchwane.bonavortaro.VikiFrench"
        const val EXTRA_VIKI_LANGUAGE = "io.github.kotchwane.bonavortaro.VikiLanguage"
        const val EXTRA_VIKI_WORD = "io.github.kotchwane.bonavortaro.VikiWord"
        /** The translation of an example searched, or the example in
         * Esperanto ("bonjour", "saluton!"): its line is shown */
        const val EXTRA_EXAMPLE_WORD = "io.github.kotchwane.bonavortaro.ExampleWord"
        /** The language it was searched in: its line only, all of them
         * for Esperanto */
        const val EXTRA_EXAMPLE_LANGUAGE = "io.github.kotchwane.bonavortaro.ExampleLanguage"

        /* http://www.openintents.org/en/node/720
         * This probably only works with AnkiDroid 2.0 */
        private const val ACTION_CREATE_FLASHCARD = "org.openintents.action.CREATE_FLASHCARD"
        const val SOURCE_TEXT = "SOURCE_TEXT"
        const val TARGET_TEXT = "TARGET_TEXT"

        private const val TAG = "bonaarticle"
        private const val STATE_ROOTS = "roots"
    }

    /* The roots read on this screen, the one shown last: the previous,
     * next and random roots are added to it, in place, and back takes
     * them off again, root by root */
    private val roots = mutableStateListOf<Int>()
    private val articleNumber get() = roots.lastOrNull() ?: -1

    /* The articles already read: those of the cards of the previous and
     * next roots, and those of the roots before, for back */
    private val articleCache = LruCache<Int, Article>(16)
    private var loadedSources: Boolean? = null
    private var article by mutableStateOf<Article?>(null)
    /* The language of the example searched, if any, and, if it isn't
     * among the translations, that language, shown for its line alone */
    private var exampleLanguage: String? = null
    private var extraLanguage by mutableStateOf<String?>(null)
    private var extraArticle: Pair<Int, Article>? = null
    private var textSize by mutableIntStateOf(BonaSettings.DEFAULT_TEXT_SIZE)
    private var unfoldExamples by mutableStateOf(false)
    private var foldTranslations by mutableStateOf(true)

    /* The user's languages, whose translations are shown first */
    private var preferredLanguages by mutableStateOf(emptyList<String>())
    /* Whether Vikivortaro's French is shown: with the French translations */
    private var vikiLanguages by mutableStateOf(emptyList<VikiLanguage>())
    /* Whether the origins of the words are shown (see Deveno) */
    private var showOrigins by mutableStateOf(false)
    private var showNoFlashcard by mutableStateOf(false)

    /* The translations that were shown when the article was loaded, to
     * reload it if they are changed in the settings */
    private var loadedTranslations: Set<String>? = null

    /* Sections to scroll to: the one of the intent, then the ones of the
     * links within the article */
    private val sectionRequests = MutableSharedFlow<Int>(extraBufferCapacity = 1)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        roots.addAll(
            savedInstanceState?.getIntArray(STATE_ROOTS)?.toList()
                ?: listOf(intent.getIntExtra(EXTRA_ARTICLE_NUMBER, -1))
        )
        val mark = intent.getIntExtra(EXTRA_MARK_NUMBER, -1)
        val sense = intent.getIntExtra(EXTRA_SENSE_NUMBER, -1)
        val vikiSearch = intent.getStringExtra(EXTRA_VIKI_FOREIGN)?.let { foreign ->
            intent.getStringExtra(EXTRA_VIKI_WORD)?.let {
                VikiSearch(intent.getStringExtra(EXTRA_VIKI_LANGUAGE) ?: VikiLanguage.FRENCH.code, foreign, it)
            }
        }
        /* Also when the activity comes back: whether it is still marked is
         * kept with the card */
        val searched = intent.getStringExtra(EXTRA_EXAMPLE_WORD)
            ?.let { ExampleSearch(it, intent.getStringExtra(EXTRA_EXAMPLE_LANGUAGE) ?: "eo", mark) }
        exampleLanguage = searched?.language

        setContent {
            /* Each root read keeps its own state, its scroll above all,
             * to find it as it was left on the way back */
            val rootStates = rememberSaveableStateHolder()
            val depth = roots.size

            BackHandler(enabled = depth > 1) {
                rootStates.removeState(rootKey(depth))
                roots.removeAt(roots.lastIndex)
                showCurrentRoot()
            }

            BonaTheme {
              rootStates.SaveableStateProvider(rootKey(depth)) {
                ArticleScreen(
                    articleNumber = articleNumber,
                    article = article,
                    textSize = textSize,
                    unfoldExamples = unfoldExamples,
                    foldTranslations = foldTranslations,
                    preferredLanguages = preferredLanguages,
                    vikiLanguages = vikiLanguages,
                    showOrigins = showOrigins,
                    /* The section of the intent, for the root it opened */
                    initialSection = if (savedInstanceState == null && depth == 1) mark else -1,
                    initialSense = if (savedInstanceState == null && depth == 1) sense else -1,
                    /* For the root the search opened */
                    vikiSearch = if (depth == 1) vikiSearch else null,
                    searched = if (depth == 1) searched else null,
                    extraLanguage = if (depth == 1) extraLanguage else null,
                    sectionRequests = sectionRequests,
                    onSearch = { Screens.goSearch(this) },
                    onPreferences = { Screens.goPreferences(this) },
                    onCopy = ::copyDefinition,
                    onFlashcard = ::createFlashcard,
                    onLookUpInPiv = ::lookUpInPiv,
                    onShare = ::share,
                    /* Tapped from this root only: a second tap before the
                     * next root shows opens nothing more */
                    onOpenNeighbour = { openRoot(it, depth) },
                    onOpenRandom = { openRoot(it, depth) },
                    onOpenEntry = ::openEntry,
                    onCopyWord = ::copyWord,
                    loadArticle = ::loadCachedArticle,
                    peekArticle = { articleCache.get(it) },
                )
              }

                if (showNoFlashcard) {
                    AlertDialog(
                        onDismissRequest = { showNoFlashcard = false },
                        text = { Text(stringResource(R.string.no_flashcard)) },
                        confirmButton = {
                            TextButton(onClick = { showNoFlashcard = false }) {
                                Text(stringResource(R.string.close))
                            }
                        },
                    )
                }
            }
        }
    }


    override fun onStart() {
        super.onStart()

        /* The settings may have changed while another screen was shown */
        textSize = BonaSettings.getTextSize(this)
        unfoldExamples = BonaSettings.getUnfoldExamples(this)
        preferredLanguages = BonaSettings.getTranslationOrder(this)
        vikiLanguages = Vikivortaro.shownLanguages(this.dictionary)
        showOrigins = BonaSettings.getShowOrigins(this)
        extraLanguage = exampleLanguage?.takeIf { it != "eo" && !BonaSettings.translationFilter(this)(it) }

        /* The articles read before show the sources of the examples, or
         * not, as the setting was */
        val sources = BonaSettings.getShowSources(this)
        if (sources != loadedSources) {
            if (loadedSources != null) {
                articleCache.evictAll()
                extraArticle = null
                article = null
            }
            loadedSources = sources
        }

        val translations = currentTranslations()
        /* The translations are folded only when all of the languages
         * are shown: the ones the user chose are all shown */
        foldTranslations = translations.size == LanguageList.getDefault(this).allLanguages.size
        if (article == null || translations != loadedTranslations) {
            /* The articles read before show other translations */
            if (translations != loadedTranslations) {
                articleCache.evictAll()
                extraArticle = null
            }
            showCurrentRoot()
            loadedTranslations = translations
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_SEARCH) {
            Screens.goSearch(this)
            return true
        }

        return super.onKeyDown(keyCode, event)
    }

    /* Only which languages, not their order: the order doesn't need
     * the article to be loaded again */
    private fun currentTranslations(): Set<String> {
        val languages = LanguageList.getDefault(this).allLanguages.toList()
        return BonaSettings.getTranslationLanguages(this, languages).toSet()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putIntArray(STATE_ROOTS, roots.toIntArray())
    }

    /* The key of the state of the root at a depth: the same root read
     * twice in a row has two states */
    private fun rootKey(depth: Int) = "$depth:${roots.getOrNull(depth - 1)}"

    /** An article, from the cache if it was read already. Disk access
     * otherwise. */
    @Throws(IOException::class)
    private fun loadCachedArticle(number: Int): Article {
        /* The article of an example searched in a language that isn't
         * among the translations, opened from the search: with it, for the
         * line of the example */
        val extra = extraLanguage?.takeIf { roots.size == 1 && number == roots.first() }
        if (extra != null) {
            extraArticle?.takeIf { it.first == number }?.let { return it.second }
            val shown = BonaSettings.translationFilter(this)
            return ArticleLoader.load(
                this,
                number,
                onShowSection = { sectionRequests.tryEmit(it) },
                quoteColor = QUOTE_COLOR,
                languages = { shown(it) || it == extra },
            ).also { extraArticle = number to it }
        }
        return articleCache.get(number)
            ?: ArticleLoader.load(
                this,
                number,
                onShowSection = { sectionRequests.tryEmit(it) },
                quoteColor = QUOTE_COLOR,
            ).also { articleCache.put(number, it) }
    }

    private fun showCurrentRoot() {
        if (articleNumber < 0)
            return

        article = try {
            loadCachedArticle(articleNumber)
        } catch (e: IOException) {
            Log.wtf(TAG, "Error while loading an asset", e)
            null
        }
    }

    private fun copyDefinition(section: ArticleSection) {
        SpannedCopy.copyText(this, getText(R.string.definition_label), withoutOutsideSigns(section.content))
    }

    private fun createFlashcard(source: CharSequence, target: CharSequence) {
        val intent = Intent(ACTION_CREATE_FLASHCARD)
            .putExtra(SOURCE_TEXT, source.toString())
            .putExtra(TARGET_TEXT, target.toString())

        try {
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Log.i(TAG, "Failed to start activity: ${e.message}")
            showNoFlashcard = true
        }
    }

    private fun lookUpInPiv(word: CharSequence) {
        /* Only the letters and a few punctuation marks, in lowercase.
         * Stop at the first comma, which usually separates several words
         * with the same definition: searching for all of them is useless. */
        val query = StringBuilder()
        for (ch in word) {
            if (ch == ',')
                break
            if (ch.isLetter() || ch in " .-'!’()")
                query.append(ch.lowercaseChar())
        }

        val uri = Uri.Builder()
            .scheme("https")
            .encodedPath("//vortaro.net/")
            .fragment(query.toString())
            .build()

        openOutside(this, uri)
    }

    /* The previous, next or random root replaces this one on the same
     * screen, at once, without the animation of a new screen. Back
     * returns to this one, where it was left; the search, at the top
     * left, to the search at once */
    private fun openRoot(number: Int, from: Int) {
        if (roots.size != from)
            return
        roots.add(number)
        showCurrentRoot()
    }

    /* An entry found from a word of the text, on top of this article,
     * as a link would */
    private fun openEntry(entry: SearchResult) {
        startActivity(
            Intent(this, ArticleActivity::class.java)
                .putExtra(EXTRA_ARTICLE_NUMBER, entry.article)
                .putExtra(EXTRA_MARK_NUMBER, entry.mark)
        )
    }

    private fun copyWord(word: String) {
        SpannedCopy.copyText(this, getText(R.string.word_label), word)
    }

    private fun share(section: ArticleSection) {
        val intent = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, "${section.headword}\n\n${withoutOutsideSigns(section.content)}")

        startActivity(Intent.createChooser(intent, null))
    }
}

/* A neutral grey that is readable in both light and dark themes */
internal const val QUOTE_COLOR = 0xFF9E9E9E.toInt()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ArticleScreen(
    articleNumber: Int,
    article: Article?,
    textSize: Int,
    unfoldExamples: Boolean,
    foldTranslations: Boolean,
    preferredLanguages: List<String>,
    vikiLanguages: List<VikiLanguage>,
    showOrigins: Boolean,
    initialSection: Int,
    /** The sense of its word to show, from 1, or -1 */
    initialSense: Int,
    vikiSearch: VikiSearch?,
    /** The example searched, whose line is shown */
    searched: ExampleSearch?,
    /** Its language, if it isn't among the translations: only its line */
    extraLanguage: String?,
    sectionRequests: MutableSharedFlow<Int>,
    onSearch: () -> Unit,
    onPreferences: () -> Unit,
    onCopy: (ArticleSection) -> Unit,
    onFlashcard: (CharSequence, CharSequence) -> Unit,
    onLookUpInPiv: (CharSequence) -> Unit,
    onShare: (ArticleSection) -> Unit,
    onOpenNeighbour: (Int) -> Unit,
    onOpenRandom: (Int) -> Unit,
    onOpenEntry: (SearchResult) -> Unit,
    onCopyWord: (String) -> Unit,
    loadArticle: (Int) -> Article,
    /** An article only if it is in the cache, without reading it */
    peekArticle: (Int) -> Article?,
) {
    val listState = rememberLazyListState()
    /* The words whose card has words of Vikivortaro, for the sources */
    val vikiSections = remember(articleNumber) { mutableStateMapOf<Int, Set<String>>() }
    val scope = rememberCoroutineScope()
    /* The examples and remarks folded or unfolded by a tap, for this root */
    val toggledParts = rememberSaveable(
        articleNumber,
        saver = listSaver(save = { it.toList() }, restore = { it.toMutableStateList() }),
    ) { mutableStateListOf<String>() }
    /* The section pressed, with its pages outside, found before the menu
     * opens so that it doesn't change size */
    var actionsFor by remember { mutableStateOf<DefinitionTarget?>(null) }
    /* Read with the article, so that they are there before the end of it
     * can be reached */
    val context = LocalContext.current
    /* Coming back to a root, its neighbours are in the cache: shown at
     * once, the list has its whole length when its scroll is restored,
     * down to the cards */
    val neighbours by produceState(cachedNeighbours(peekArticle, articleNumber), articleNumber) {
        if (value == null)
            value = withContext(Dispatchers.IO) { loadNeighbours(loadArticle, articleNumber) }
    }
    /* The word pressed in the text, and its language */
    var wordFor by remember { mutableStateOf<Pair<String, String>?>(null) }
    /* Opens the menu of a section once its pages outside are known */
    fun showActions(section: ArticleSection, number: Int?) {
        scope.launch {
            actionsFor = withContext(Dispatchers.IO) {
                DefinitionTarget(
                    section,
                    vikipedio = number?.let { VikipedioLinks.page(context, articleNumber, it) },
                    revo = RevoFiles.page(context, articleNumber),
                )
            }
        }
    }

    /* One card per word, with its translations */
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current.density
    val abbreviationKinds = stringArrayResource(R.array.abbreviation_kinds).toList()
    val revoLayout = remember(article, preferredLanguages, colors) {
        article?.let {
            layoutArticle(
                it,
                preferredLanguages,
                abbreviationKinds = abbreviationKinds,
                markLabel = { field, first, last ->
                    InlineLabelSpan(
                        background = colors.secondaryContainer.toArgb(),
                        foreground = colors.onSecondaryContainer.toArgb(),
                        radius = 6 * density,
                        padding = 4 * density,
                        icon = field?.takeIf { first }?.let { FIELD_ICONS[it] }?.let { context.getDrawable(it)?.mutate() },
                        first = first,
                        last = last,
                    )
                },
                markLinkType = { type, label ->
                    LinkTypeLabelSpan(
                        label = label,
                        /* Only primary and tertiary are strong colours
                         * with the wallpaper's colours, secondary is
                         * almost grey like outline. The words tell the
                         * hierarchy and the parts apart. */
                        color = when (type.family) {
                            LinkFamily.HIERARCHY, LinkFamily.PARTS -> colors.primary
                            LinkFamily.EQUIVALENCE -> colors.tertiary
                            /* outline would be too pale for the words */
                            LinkFamily.OTHER -> colors.onSurfaceVariant
                        }.toArgb(),
                        radius = 50 * density,
                        padding = 5 * density,
                        stroke = 1 * density,
                    )
                },
            )
        }
    }

    /* What "Vortoj de la bona lingvo" says of its words, when Reta
     * Vortaro's remarks don't: a remark after the others, once read */
    /* Each with the layout it was read for, so the first scroll can wait
     * for those of this one: they add lines above the word opened */
    val bonaLingvoFor by produceState<Pair<ArticleLayout?, Map<Int, CharSequence>>>(null to emptyMap(), revoLayout, articleNumber) {
        value = revoLayout to (revoLayout?.let {
            withContext(Dispatchers.IO) { BonaLingvoRemarks.remarks(context, it, RevoFiles.fileOf(context, articleNumber)) }
        } ?: emptyMap())
    }
    val bonaLingvo = bonaLingvoFor.second
    /* Where its words come from, for those who turned it on: a box after
     * the remarks */
    val originsFor by produceState<Pair<ArticleLayout?, Map<Int, Deveno.Note>>>(null to emptyMap(), revoLayout, showOrigins) {
        value = revoLayout to (revoLayout?.takeIf { showOrigins }?.let {
            withContext(Dispatchers.IO) { Deveno.notes(context, it, RevoFiles.fileOf(context, articleNumber)) }
        } ?: emptyMap())
    }
    val origins = originsFor.second
    val extrasRead by rememberUpdatedState(revoLayout != null && bonaLingvoFor.first === revoLayout && originsFor.first === revoLayout)
    val layout = remember(revoLayout, bonaLingvo, origins) {
        revoLayout?.withRemarks(bonaLingvo)?.withOrigins(origins.mapValues { it.value.text })
    }

    /* Where the card of each section is in the list */
    val positions = remember(layout) {
        layout?.words?.mapIndexed { position, word -> word.section to position }?.toMap() ?: emptyMap()
    }

    /* Show the section the article was opened at, once it is loaded, and
     * only once: coming back to this root, its own scroll is restored */
    var showedSection by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(layout != null) {
        if (layout != null && !showedSection) {
            positions[initialSection]?.let { position ->
                /* Once the roots before and after are below, else the list,
                 * shorter, would stop before its end; and once the remarks
                 * and origins are in, which can push the card down */
                withTimeoutOrNull(1000) { snapshotFlow { neighbours != null && extrasRead }.first { it } }
                /* Their cards laid out */
                repeat(2) { withFrameNanos { } }
                /* Not if its card is already whole on the screen, the list
                 * at its top: a short article couldn't bring it to the top,
                 * and would stop in the middle of the card before ("massacre":
                 * masakro, after masakri) */
                val info = snapshotFlow { listState.layoutInfo }.first { it.visibleItemsInfo.isNotEmpty() }
                val card = info.visibleItemsInfo.firstOrNull { it.index == position }
                if (card == null || card.offset + card.size > info.viewportEndOffset - info.afterContentPadding)
                    listState.scrollToItem(position)
            }
            showedSection = true
        }
    }

    /* The example searched: its line on its card, found in the layout, with
     * only that line in the language searched if it isn't among the
     * translations */
    val example = remember(layout, searched) {
        searched?.let { s ->
            val entry = layout?.words?.firstOrNull { it.section == s.section } ?: return@let null
            (exampleOf(entry, s.word, s.language, preferredLanguages)?.example ?: s.word.takeIf { s.language == "eo" })
                ?.let { SearchedExample(it, s.language) }
        }
    }
    val words = remember(layout, example, extraLanguage) {
        layout?.words?.map { word ->
            if (extraLanguage == null) word
            else word.withTranslations(word.translations.mapNotNull { translation ->
                when {
                    translation.language != extraLanguage -> translation
                    word.section == searched?.section && example != null ->
                        Translation(translation.language, "", translation.examples.filter { it.example == example.example })
                            .takeIf { it.examples.isNotEmpty() }
                    else -> null
                }
            })
        } ?: emptyList()
    }

    /* Of every card, not only those drawn: the article may open at a later
     * one, and the credit is due all the same */
    /* Reta Vortaro's layout: the list's remarks, coming after, change no
     * translation */
    val articleViki by produceState(emptySet<String>(), revoLayout, vikiLanguages, vikiSearch, searched) {
        value = emptySet()
        val all = revoLayout?.words ?: return@produceState
        if (vikiLanguages.isNotEmpty())
            value = withContext(Dispatchers.IO) {
                all.flatMap { word ->
                    vikiWordsOf(context, word, vikiSearch, vikiLanguages).keys +
                        vikiExamplesOf(context, word, searched?.takeIf { it.section == word.section && it.language == "eo" }
                            ?.let { SearchedExample(it.word, "eo") }, vikiLanguages).map { it.language }
                }.toSet()
            }
    }
    /* The languages whose Wiktionary adds words to the page, in their order */
    val withViki = (articleViki + vikiSections.values.flatten()).let { codes ->
        (vikiLanguages + VikiLanguage.ALL).distinct().map { it.code }.filter { it in codes }
    }

    /* Links to another section of the same article. This keeps running,
     * so it needs to see the current article, not the one it started
     * with. */
    val currentPositions by rememberUpdatedState(positions)
    LaunchedEffect(Unit) {
        sectionRequests.collect { section ->
            currentPositions[section]?.let { scope.launch { listState.animateScrollToItem(it) } }
        }
    }

    /* Whether the bar shows only the sign of the root's badge ("3"): the
     * card then keeps its whole badge, which says it in words */
    var barBadgeCompact by remember { mutableStateOf(false) }

    BonaScaffold(
        topBar = {
            BonaTopBar(
                title = {
                    val official = article?.title?.let { parseOfficial(it) }
                    val first = official?.forms?.firstOrNull()

                    /* The officiality of the root of the article, which
                     * the words of the article share; only its sign
                     * ("F") when the whole badge would cut the root */
                    val levels = first?.marks.orEmpty().distinct().sortedBy { officialLevel(it) ?: Int.MAX_VALUE }
                    val measurer = rememberTextMeasurer()
                    val titleStyle = LocalTextStyle.current
                    val badgeStyle = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                    val badgeLabel = levels.firstOrNull()?.let { officialLabel(it, levels.drop(1), showOthers = true) }
                    val density = LocalDensity.current
                    BoxWithConstraints {
                    val compact = badgeLabel != null && with(density) {
                        val root = measurer.measure(first?.text.orEmpty(), titleStyle, maxLines = 1).size.width
                        /* Its words, its margins, the ⓘ and the space before it */
                        val badge = measurer.measure(badgeLabel, badgeStyle, maxLines = 1).size.width +
                            (8 + 5 + 3 + 8).dp.toPx() + 13.sp.toPx()
                        root + badge > constraints.maxWidth
                    }
                    SideEffect { barBadgeCompact = compact }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        /* The first form only ("monarĥ/o" for "monarĥ/o,
                         * ⁸monark/o"): the variants, with their own marks,
                         * are in the card below, which has the room */
                        Text(
                            first?.text.orEmpty(),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        /* The oldest officiality only, with the number of
                         * the others: the root keeps its room */
                        levels.firstOrNull()?.let {
                            OfficialBadge(
                                it,
                                others = levels.drop(1),
                                showOthers = true,
                                forms = official,
                                compact = compact,
                                modifier = Modifier.padding(start = 8.dp),
                            )
                        }
                    }
                    }
                },
                /* No back arrow, which the back of the phone does: in its
                 * place, the search, where the way back usually is and away
                 * from the settings; larger, as it is the main way back */
                onBack = null,
                navigation = {
                    IconButton(onClick = onSearch, modifier = Modifier.size(56.dp)) {
                        Icon(Icons.Default.Search, stringResource(R.string.menu_search), Modifier.size(28.dp))
                    }
                },
                actions = {
                    IconButton(onClick = onPreferences) {
                        Icon(Icons.Default.Settings, stringResource(R.string.preferences))
                    }
                },
            )
        },
    ) { padding ->
        val layoutDirection = LocalLayoutDirection.current
        /* What is read at the text size of the settings; the bar above
         * stays as it is */
        ScaledText(textSize) {
            CompositionLocalProvider(LocalToggledParts provides toggledParts) {
                LazyColumn(
                    state = listState,
                    /* Opened at a later card: not drawn until it is in place,
                     * rather than the top of the root shown, then a jump to
                     * it ("akvumi") */
                    modifier = Modifier.fillMaxSize()
                        .alpha(if (showedSection || (positions[initialSection] ?: 0) == 0) 1f else 0f),
                    /* Beside the bar of the phone too, when it is on the
                     * side, in landscape */
                    contentPadding = PaddingValues(
                        start = padding.calculateStartPadding(layoutDirection) + 12.dp,
                        end = padding.calculateEndPadding(layoutDirection) + 12.dp,
                        top = padding.calculateTopPadding() + 4.dp,
                        bottom = padding.calculateBottomPadding() + 16.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val rootTitle = article?.title?.let { parseOfficial(it) }
                    items(words, key = { it.section }) { word ->
                        /* A sub-article's number as a line across; its
                         * text, if any, in a card below, without the number */
                        val subArticle = word.isSubArticle
                        if (subArticle)
                            SubArticleNumber(word.title.toString().trim())
                        if (subArticle && !word.hasContent)
                            return@items
                        /* No badge that only repeats the root's ("kato" in
                         * "kat/o"): the bar shows it, unless the bar shows
                         * only its sign */
                        val shown = if (!subArticle && rootTitle != null && !barBadgeCompact && repeatsRootOfficiality(
                                rootTitle.forms.map { it.text }, rootTitle.forms.flatMap { it.marks },
                                word.forms.forms.map { it.text }, word.official))
                            WordEntry(word.section, word.source, emptyList(), word.forms, word.title, word.labels, word.blocks, word.translations)
                        else word
                        WordCard(
                            if (subArticle) word.untitled() else shown, unfoldExamples, foldTranslations,
                            vikiSearch = vikiSearch,
                            vikiLanguages = vikiLanguages,
                            example = example.takeIf { word.section == searched?.section },
                            scrolled = showedSection,
                            sense = initialSense.takeIf { it > 0 && word.section == initialSection },
                            onViki = { vikiSections[word.section] = it },
                            onLongPress = { showActions(word.source, word.section) },
                            onLongPressWord = { pressed, language -> wordFor = pressed to language },
                        )
                    }
                    /* Translations that couldn't be given to a word, if any */
                    items(layout?.otherTranslations ?: emptyList()) { section ->
                        Section(section, onLongPress = { showActions(section, null) })
                    }
                    /* The roots before and after, once the article is there, and
                     * whole: if it grew after a scroll reached the end, the cards
                     * would be left below the screen. A way to move on, not text
                     * to read: at the size of the controls, where its three
                     * narrow cards keep their words whole */
                    if (layout != null)
                        item(key = "sources") {
                            SourcesLine(
                                revo = true, vikiLanguages = withViki, revoArticle = articleNumber, bonaLingvo = bonaLingvo.isNotEmpty(),
                                rajki = origins.values.any { it.rajki },
                                vikiOrigins = origins.values.any { it.vikivortaro },
                                modifier = Modifier.padding(horizontal = 8.dp))
                        }
                    if (layout != null && neighbours != null)
                        item(key = "neighbours") {
                            UnscaledText {
                                NeighbourRoots(
                                    neighbours!!,
                                    onOpen = onOpenNeighbour,
                                    onRandom = { scope.launch { onOpenRandom(withContext(Dispatchers.IO) { RandomRoot.pick(context) }) } },
                                )
                            }
                        }
                }
            }
        }
    }

    wordFor?.let { (word, language) ->
        WordActions(
            word = word,
            language = language,
            onDismiss = { wordFor = null },
            onOpen = onOpenEntry,
            onCopy = { onCopyWord(word) },
        )
    }

    actionsFor?.let { (section, vikipedio, revo) ->
        DefinitionActions(
            section = section,
            vikipedio = vikipedio,
            revo = revo,
            onOpenPage = { page -> openOutside(context, page) },
            onDismiss = { actionsFor = null },
            onCopy = { onCopy(section) },
            /* "definition → word": the definition is asked, the word is
             * the answer, and the other way round */
            onFlashcardWord = { onFlashcard(withoutSources(section.content), section.headword) },
            onFlashcardDefinition = { onFlashcard(section.headword, withoutSources(section.content)) },
            onLookUpInPiv = { onLookUpInPiv(section.headword) },
            onShare = { onShare(section) },
        )
    }
}


/** A section: its header, then its content. The texts are drawn by
 * TextViews, which already handle the spans of the articles (links,
 * superscripts, quotations…). */
@Composable
private fun Section(section: ArticleSection, onLongPress: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    /* In pixels, with the text size of the settings that the density
     * carries */
    val (headerSize, bodySize) = with(LocalDensity.current) {
        MaterialTheme.typography.titleSmall.fontSize.toPx() to MaterialTheme.typography.bodyLarge.fontSize.toPx()
    }

    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        AndroidView(
            factory = { context ->
                TextView(context).apply {
                    isAllCaps = true
                    typeface = android.graphics.Typeface.DEFAULT_BOLD
                }
            },
            update = { view ->
                view.text = section.header
                view.setTextColor(colors.primary.toArgb())
                view.setTextSize(TypedValue.COMPLEX_UNIT_PX, headerSize)
            },
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp),
        )
        AndroidView(
            factory = { context ->
                LinkTextView(context).apply {
                    movementMethod = LinkMovementMethod.getInstance()
                    setLineSpacing(0f, 1.2f)
                }
            },
            update = { view ->
                view.setText(section.content, TextView.BufferType.SPANNABLE)
                view.setTextColor(colors.onSurface.toArgb())
                view.setLinkTextColor(colors.primary.toArgb())
                view.setTextSize(TypedValue.COMPLEX_UNIT_PX, bodySize)
                view.setOnLongClickListener {
                    onLongPress()
                    true
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** What can be done with a word of the text, shown on a long press: its
 * entries in the dictionary, found from the form it has in the text
 * ("arbojn" → arbo), each with the start of its definition, then copy
 * it. Vortaro.net stays in the menu of the headword: this one keeps to
 * the dictionary. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WordActions(
    word: String,
    language: String,
    onDismiss: () -> Unit,
    onOpen: (SearchResult) -> Unit,
    onCopy: () -> Unit,
) {
    val context = LocalContext.current
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    /* null while it is looked up */
    val entries by produceState<List<Pair<SearchResult, WordPreview?>>?>(null, word, language) {
        value = withContext(Dispatchers.IO) {
            WordLookup.find(context.dictionary, word, language).map { it to SearchPreviews.get(context, it) }
        }
    }
    /* A word of another language that only its Wiktionary has, as the
     * search shows it: "einhergehen → iri" (test round 10) */
    /* null while it is looked up: not "ne trovita" a moment before its
     * rows (review, 2026-11-11) */
    val wiktionary by produceState<List<VikiResult>?>(null, word, language) {
        value = if (language == "eo") emptyList()
        else withContext(Dispatchers.IO) { WordLookup.findInWiktionary(context.dictionary, word, language) }
    }
    /* A word of Esperanto missing from the dictionary: how it may be built.
     * Not with a capital, most often a name ("Paris", "Seneca"), even if
     * the first word of a sentence is left out with them */
    val analysis by produceState<ShownAnalysis?>(null, entries) {
        if (entries?.isEmpty() == true && language == "eo" && !word.first().isUpperCase())
            value = withContext(Dispatchers.IO) { WordAnalyses.find(context, word, needsEnding = true) }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        /* Scrolled when it is taller than the screen, as with the
         * analysis of a long word in landscape */
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Text(
                if (language == "eo") word
                else "$word (${LanguageList.getDefault(context).getLanguageName(language)})",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            when {
                entries == null || wiktionary == null -> {}
                entries!!.isEmpty() && wiktionary!!.isNotEmpty() -> {}
                entries!!.isEmpty() -> {
                    Text(
                        stringResource(R.string.word_not_found, word),
                        style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                        color = muted,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                    analysis?.let {
                        WordAnalysisView(
                            it,
                            onOpen = { entry -> onDismiss(); onOpen(entry) },
                            modifier = Modifier.padding(horizontal = 0.dp),
                        )
                    }
                }
                else -> for ((entry, preview) in entries!!)
                    ListItem(
                        headlineContent = {
                            Text(
                                preview?.title ?: entry.word,
                                fontWeight = FontWeight.Bold,
                                color = bonaDesign.headword,
                            )
                        },
                        supportingContent = preview?.let {
                            {
                                Text(
                                    it.definition,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        },
                        modifier = Modifier.clickable { onDismiss(); onOpen(entry) },
                    )
            }
            /* After Reta Vortaro's entries, the more since the search
             * shows them so; opened as from the search, its article or
             * the page of the Esperanto word */
            if (entries != null)
                for (result in wiktionary.orEmpty().take(maxOf(0, WordLookup.MAX_ENTRIES - entries!!.size)))
                    VikiResultRow(result, onClick = {
                        onDismiss()
                        result.revo?.let(onOpen) ?: VikivortaroActivity.open(context, result.esperanto)
                    })
            HorizontalDivider(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), color = muted.copy(alpha = 0.25f))
            ListItem(
                headlineContent = { Text(stringResource(R.string.copy_word)) },
                modifier = Modifier.clickable { onDismiss(); onCopy() },
            )
            Spacer(Modifier.height(16.dp))
        }
    }
}

/** What can be done with a definition, shown on a long press. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DefinitionActions(
    section: ArticleSection,
    onDismiss: () -> Unit,
    onCopy: () -> Unit,
    onFlashcardWord: () -> Unit,
    onFlashcardDefinition: () -> Unit,
    onLookUpInPiv: () -> Unit,
    onShare: () -> Unit,
    /** The page of Vikipedio about the word, if there is one */
    vikipedio: Uri?,
    /** The page of the article on Reta Vortaro's site */
    revo: Uri?,
    onOpenPage: (Uri) -> Unit,
) {
    val actions = listOfNotNull(
        R.string.menu_copy_definition to onCopy,
        R.string.share to onShare,
        R.string.menu_create_flashcard_word to onFlashcardWord,
        R.string.menu_create_flashcard_definition to onFlashcardDefinition,
        R.string.menu_look_up_in_piv to onLookUpInPiv,
        vikipedio?.let { R.string.menu_vikipedio to { onOpenPage(it) } },
        revo?.let { R.string.menu_revo to { onOpenPage(it) } },
    )

    /* Opened whole, and scrolling when it is higher than the screen
     * (landscape, a large font) */
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Text(
                section.headword.toString(),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            val outsideLink = stringResource(R.string.outside_link)
            for ((label, action) in actions) {
                val text = stringResource(label)
                ListItem(
                    headlineContent = { Text(text) },
                    /* "↗" read as words by TalkBack */
                    modifier = Modifier
                        .clickable { onDismiss(); action() }
                        .semantics(mergeDescendants = true) { contentDescription = spokenOutside(text, outsideLink) },
                )
            }
        }
    }
}


/** A section whose menu is open, with its pages outside: Vikipedio's if
 * Reta Vortaro links to one, and Reta Vortaro's */
private data class DefinitionTarget(val section: ArticleSection, val vikipedio: Uri?, val revo: Uri?)

/** An article next to this one, in the order of the dictionary */
internal class Neighbour(val number: Int, val root: String, val definition: String)

/** The neighbours of an article if both are in the cache, else null */
private fun cachedNeighbours(peekArticle: (Int) -> Article?, articleNumber: Int): List<Neighbour?>? {
    val numbers = listOf(articleNumber - 1, articleNumber + 1)
    if (numbers.any { it >= 0 && peekArticle(it) == null })
        return null
    return loadNeighbours({ peekArticle(it)!! }, numbers)
}

/** The articles before and after one, null where there is none: before
 * the first article, and after the last. They are read as the article
 * itself, into its cache, so that opening them reads nothing more. Disk
 * access. */
private fun loadNeighbours(loadArticle: (Int) -> Article, articleNumber: Int): List<Neighbour?> =
    loadNeighbours(loadArticle, listOf(articleNumber - 1, articleNumber + 1))

/** The articles of these numbers, the one before and the one after a
 * place, null where there is none. Disk access. */
internal fun loadNeighbours(loadArticle: (Int) -> Article, numbers: List<Int>): List<Neighbour?> =
    numbers.map { number ->
        if (number < 0) return@map null
        try {
            val article = loadArticle(number)
            Neighbour(
                number,
                splitOfficial(article.title).second.toString(),
                previewOf(article, 0)?.definition.orEmpty(),
            )
        } catch (e: IOException) {
            null
        }
    }

/** Where a sub-article of the root starts, with only its number ("II."):
 * a line across, like the one above the neighbouring roots, rather than a
 * card with nothing in it */
@Composable
private fun SubArticleNumber(number: String) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)) {
        HorizontalDivider(Modifier.weight(1f), color = muted.copy(alpha = 0.4f))
        Text(
            number,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = muted,
            modifier = Modifier.padding(horizontal = 10.dp),
        )
        HorizontalDivider(Modifier.weight(1f), color = muted.copy(alpha = 0.4f))
    }
}

/** The roots just before and after this one, as on the page of a printed
 * dictionary, to read on from one to the next, and between them a root
 * drawn at random. A tap opens it. */
@Composable
internal fun NeighbourRoots(neighbours: List<Neighbour?>, onOpen: (Int) -> Unit, onRandom: () -> Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
            HorizontalDivider(Modifier.weight(1f), color = muted.copy(alpha = 0.4f))
            Text(
                stringResource(R.string.neighbours_title),
                style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                color = muted,
                modifier = Modifier.padding(horizontal = 10.dp),
            )
            HorizontalDivider(Modifier.weight(1f), color = muted.copy(alpha = 0.4f))
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            /* The three cards as high as the highest */
            modifier = Modifier.padding(top = 6.dp).height(IntrinsicSize.Min),
        ) {
            for ((index, neighbour) in neighbours.withIndex()) {
                val before = index == 0
                if (index == 1)
                    RandomRootCard(onRandom, Modifier.width(RANDOM_CARD_WIDTH).fillMaxHeight())
                if (neighbour == null) {
                    Spacer(Modifier.weight(1f))
                    continue
                }
                Surface(
                    onClick = { onOpen(neighbour.number) },
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, muted.copy(alpha = 0.3f)),
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                ) {
                    Column(
                        Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                        horizontalAlignment = if (before) Alignment.Start else Alignment.End,
                    ) {
                        Text(
                            stringResource(if (before) R.string.neighbour_previous else R.string.neighbour_next),
                            style = MaterialTheme.typography.labelMedium,
                            color = muted,
                            /* Wrapped at a large text, on the side of the root */
                            textAlign = if (before) TextAlign.Start else TextAlign.End,
                        )
                        Text(
                            neighbour.root,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = bonaDesign.headword,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            neighbour.definition,
                            style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                            color = muted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = if (before) TextAlign.Start else TextAlign.End,
                        )
                    }
                }
            }
        }
    }
}

private val RANDOM_CARD_WIDTH = 84.dp

/** The card between the previous and the next roots: a root at random */
@Composable
private fun RandomRootCard(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val label = stringResource(R.string.random_root)

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, muted.copy(alpha = 0.3f)),
        modifier = modifier.semantics { contentDescription = label },
    ) {
        Column(
            Modifier.padding(horizontal = 6.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Dice(bonaDesign.headword, size = 30.dp)
            /* Its words whole or not at all: with a large text (the
             * phone's), "hazarda" no longer fits the card, and the dice
             * says it alone */
            val short = stringResource(R.string.random_root_short)
            val style = MaterialTheme.typography.labelMedium
            val measurer = rememberTextMeasurer()
            val room = with(LocalDensity.current) { (RANDOM_CARD_WIDTH - 12.dp).roundToPx() }
            val fits = remember(short, style, room) { short.split(' ').all { measurer.measure(it, style).size.width <= room } }
            if (fits)
                Text(
                    short,
                    style = style,
                    color = muted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 8.dp),
                )
        }
    }
}
