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

import androidx.compose.ui.semantics.clearAndSetSemantics
import android.text.style.RelativeSizeSpan
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.res.painterResource
import android.graphics.drawable.Drawable
import androidx.compose.runtime.produceState
import android.content.Context
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.style.TextDecoration
import android.net.Uri
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.withContext
import androidx.compose.ui.res.stringArrayResource
import android.graphics.Canvas
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.remember
import androidx.compose.foundation.gestures.detectTapGestures
import android.view.MotionEvent
import android.graphics.Paint
import android.graphics.RectF
import android.text.method.LinkMovementMethod
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.ReplacementSpan
import android.util.TypedValue
import android.widget.TextView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Surface
import androidx.compose.ui.geometry.Offset
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.filterNotNull
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.delay
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.window.Popup
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.key
import androidx.compose.ui.window.PopupProperties
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** How many languages of translations a card shows before "+ n lingvoj",
 * when it shows all of the languages. */
private const val SHOWN_TRANSLATIONS = 4

/** A single example up to this length (in characters) is put at the end
 * of the text before it, like in a printed dictionary. */
private const val INLINE_EXAMPLE_LENGTH = 70

/** Examples up to this total length are shown, longer ones are folded
 * behind their first one and "5 pliaj ekzemploj ▾". */
private const val SHOWN_EXAMPLES_LENGTH = 120

/** A derived word of the article: its header with its officiality, its
 * content (text and remarks) and its translations. */
@Composable
fun WordCard(
    entry: WordEntry,
    unfoldExamples: Boolean,
    foldTranslations: Boolean,
    /** A long press on the headword, or where there is no word */
    onLongPress: () -> Unit,
    /** A long press on a word of the text, with its language */
    onLongPressWord: (word: String, language: String) -> Unit,
    modifier: Modifier = Modifier,
    vikiSearch: VikiSearch? = null,
    /** The languages whose Wiktionary words are shown: those whose
     * translations are */
    vikiLanguages: List<VikiLanguage> = emptyList(),
    /** The languages whose Wiktionary adds words to this card */
    onViki: (Set<String>) -> Unit = {},
    /** The example whose line of translations is shown: what was searched */
    example: SearchedExample? = null,
    /** Whether the list was scrolled to the card it was opened at: the
     * example's line is brought into view after */
    scrolled: Boolean = true,
    /** The sense a link pointed to, from 1 ("De⁴"): brought into view
     * after, like the example */
    sense: Int? = null,
) {
    /* What the Wiktionaries add to the translations of this word, for
     * each of its forms ("kukurbeto, itala kukurbo"); the word searched
     * first, if the article was opened from it */
    val context = LocalContext.current
    val viki by produceState(emptyMap<String, List<String>>(), entry, vikiSearch, vikiLanguages) {
        /* Only in the languages whose translations were chosen; again when
         * that changes in the settings */
        if (vikiLanguages.isEmpty()) {
            value = emptyMap()
            return@produceState
        }
        value = withContext(Dispatchers.IO) { vikiWordsOf(context, entry, vikiSearch, vikiLanguages) }
    }
    /* And to its examples that Reta Vortaro translates, but not into the
     * language: "bonvolu", "s'il vous plaît" */
    val vikiExamples by produceState(emptyList<VikiExample>(), entry, vikiLanguages, example) {
        if (vikiLanguages.isEmpty()) {
            value = emptyList()
            return@produceState
        }
        value = withContext(Dispatchers.IO) { vikiExamplesOf(context, entry, example, vikiLanguages) }
    }
    LaunchedEffect(viki, vikiExamples) { onViki(viki.keys + vikiExamples.map { it.language }) }
    val onLongPressText: (String?) -> Unit = { word ->
        if (word != null) onLongPressWord(word, "eo") else onLongPress()
    }
    val primary = MaterialTheme.colorScheme.primary

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        /* A sheet of paper on the page, with a thin edge instead of a
         * shadow */
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            Modifier
                /* The coloured edge on the left of the card */
                .drawBehind { drawRect(primary, size = Size(4.dp.toPx(), size.height)) }
                .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        ) {
            /* No title for a sub-article's text, under its number */
            if (entry.title.isNotEmpty() || entry.official.isNotEmpty() || entry.labels.isNotEmpty())
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                SpannedText(
                    entry.title,
                    style = MaterialTheme.typography.titleLarge
                        .copy(fontWeight = FontWeight.Bold),
                    color = bonaDesign.headword,
                    onLongPress = { onLongPress() },
                    modifier = Modifier.align(Alignment.CenterVertically),
                )
                /* One badge, the oldest, with the number of the others; the
                 * panel tells which form has which */
                entry.official.firstOrNull()?.let {
                    OfficialBadge(
                        it,
                        Modifier.align(Alignment.CenterVertically),
                        others = entry.official.drop(1),
                        showOthers = true,
                        forms = entry.forms,
                    )
                }
                for (label in entry.labels)
                    LabelChip(label, Modifier.align(Alignment.CenterVertically))
            }

            /* Its origin, under the headword, as most dictionaries have it */
            entry.blocks.firstNotNullOfOrNull { it as? ContentBlock.Origin }?.let {
                OriginView(it.text, onLongPressText)
            }

            val exampleColor = MaterialTheme.colorScheme.onSurfaceVariant.toArgb()
            /* An Esperanto word searched that Reta Vortaro has in an
             * example only, "vicreĝo" in vic-: its examples unfolded, the
             * word marked in them (user, 2026-11-10); not if the
             * translations mark its line already, and no more once tapped */
            val searchedWord = example?.takeIf { it.language == "eo" }?.example?.takeIf { word ->
                entry.translations.none { t -> t.examples.any { it.example == word } } &&
                    vikiExamples.none { it.example == word }
            }
            var markShown by rememberSaveable(searchedWord) { mutableStateOf(searchedWord != null) }
            val searchedColor = markColor().toArgb()
            fun marked(examples: List<ContentBlock.Example>) =
                if (searchedWord == null || !markShown) examples
                else examples.map { if (it.text.contains(searchedWord, ignoreCase = true)) ContentBlock.Example(markWord(it.text, searchedWord, searchedColor)) else it }

            for ((index, group) in groupExamples(entry.blocks, exampleColor).withIndex()) {
                when (group) {
                    is BlockGroup.Single -> when (val block = group.block) {
                        is ContentBlock.Text -> {
                            val shown = compactParagraphs(block.text)
                            SenseText(
                                shown,
                                senseAt = sense?.let { senseOffset(shown, it) },
                                scrolled = scrolled,
                                onLongPress = onLongPressText,
                            )
                        }
                        is ContentBlock.Example -> marked(listOf(block)).first().let { shown ->
                            ExampleLine(shown.text, onLongPressText,
                                onClick = if (shown !== block) { { markShown = false } } else null)
                        }
                        is ContentBlock.Note ->
                            NoteBox(block.text, key = "${entry.section}-note-$index", unfolded = unfoldExamples, onLongPressText)
                        /* Under the headword, above */
                        is ContentBlock.Origin -> {}
                    }
                    is BlockGroup.Examples -> {
                        val shown = marked(group.examples)
                        /* Unfolded for the word, and still once it is
                         * unmarked */
                        val holds = searchedWord != null && group.examples.any { it.text.contains(searchedWord, ignoreCase = true) }
                        FoldedExamples(shown, onLongPressText, key = "${entry.section}-$index",
                            unfolded = unfoldExamples || holds,
                            onClick = if (holds && markShown) { { markShown = false } } else null)
                    }
                    is BlockGroup.ShortExamples ->
                        for ((shown, block) in marked(group.examples).zip(group.examples))
                            ExampleLine(shown.text, onLongPressText,
                                onClick = if (shown !== block) { { markShown = false } } else null)
                }
            }

            if (entry.translations.isNotEmpty() || viki.isNotEmpty() || vikiExamples.isNotEmpty())
                TranslationsBox(entry.translations, foldTranslations, onLongPressWord, viki, example, vikiExamples, scrolled)
        }
    }
}

/** The origin of a word under its headword, after an outlined label
 * "deveno", grey like "homonimo": less loud than its senses */
@Composable
private fun OriginView(text: CharSequence, onLongPress: (String?) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current.density
    val label = stringResource(R.string.origin_label)
    val color = colors.onSurfaceVariant
    /* Smaller than the senses, with room before them: a long origin
     * ("ambaŭ") isn't read as the start of the definition */
    SpannedText(
        /* Over the word and a space, which TalkBack reads, and the pill
         * draws */
        SpannableStringBuilder("$label ").apply {
            setSpan(
                LinkTypeLabelSpan(label, color.toArgb(), radius = 50 * density, padding = 5 * density, stroke = 1 * density),
                0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
            )
            append(text)
        },
        style = MaterialTheme.typography.bodySmall,
        color = color,
        onLongPress = onLongPress,
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 6.dp),
    )
}

/** A text as shown: a label alone in its paragraph joins the next one,
 * "(malofte) Letero:" rather than on a line of its own, and between two
 * paragraphs the empty line is half as high, closer to the space between
 * two blocks (epistolo: "Letero:", "a) …", "b) …"). */
private fun compactParagraphs(text: CharSequence): CharSequence {
    if ("\n\n" !in text)
        return text
    val result = SpannableStringBuilder(text)
    Regex("""^\([^()\n]*\) *\n\n""").find(result)?.let { label ->
        result.replace(label.value.indexOf(')') + 1, label.range.last + 1, " ")
    }
    var at = result.indexOf("\n\n")
    while (at >= 0) {
        /* The second line break is the empty line */
        result.setSpan(RelativeSizeSpan(0.5f), at + 1, at + 2, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        at = result.indexOf("\n\n", at + 2)
    }
    return result
}

/** Where sense [sense] starts in a text of a word: its number, "4.", at
 * the start of a paragraph; null if it isn't there */
internal fun senseOffset(text: CharSequence, sense: Int): Int? =
    Regex("""(^|\n)\s*($sense\.)\s""").find(text)?.groups?.get(2)?.range?.first

/** The tint of what the reader came to see: the sense a link pointed to,
 * the example searched. Deeper on the light paper, where a pale one was
 * barely seen */
@Composable
private fun markColor(): Color =
    if (MaterialTheme.colorScheme.surface.luminance() > 0.5f) Color(0xFFEFCFB4)
    else MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f)

/* The number of a sense at the start of a paragraph */
private val NEXT_SENSE = Regex("""\n\s*\d+\.\s""")

/** A text of a word; the sense a link pointed to in it, if any, brought
 * near the top of the screen once the list is at the card, and marked for
 * a moment, as it doesn't always come first on the screen */
@Composable
private fun SenseText(text: CharSequence, senseAt: Int?, scrolled: Boolean, onLongPress: (String?) -> Unit) {
    val bringIntoView = remember { BringIntoViewRequester() }
    var view by remember { mutableStateOf<TextView?>(null) }
    var brought by rememberSaveable { mutableStateOf(false) }
    val mark = remember { Animatable(0f) }
    val markColor = markColor()
    val density = LocalDensity.current
    val margin = with(density) { 48.dp.toPx() }
    /* Room below it, so that it comes near the top rather than at the
     * bottom; less than the list's height, the bars aside, or the list
     * would show the bottom of that room rather than the sense (landscape) */
    val screenHeight = LocalConfiguration.current.screenHeightDp
    val below = with(density) { minOf(screenHeight * 0.8f, screenHeight - 160f).coerceAtLeast(0f).dp.toPx() }
    LaunchedEffect(senseAt, scrolled, view != null) {
        val at = senseAt ?: return@LaunchedEffect
        if (!scrolled || brought)
            return@LaunchedEffect
        delay(300)
        val layout = view?.layout ?: return@LaunchedEffect
        val top = layout.getLineTop(layout.getLineForOffset(at)).toFloat()
        bringIntoView.bringIntoView(Rect(0f, top - margin, layout.width.toFloat(), top + below))
        brought = true
        mark.snapTo(1f)
        delay(1500)
        mark.animateTo(0f, tween(1500))
    }
    SpannedText(
        text,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurface,
        onLongPress = onLongPress,
        onLayout = if (senseAt != null) ({ view = it }) else null,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .bringIntoViewRequester(bringIntoView)
            /* The text of the sense up to the next one, its sub-senses
             * included (its examples are blocks of their own) */
            .drawBehind {
                val at = senseAt ?: return@drawBehind
                val layout = view?.layout ?: return@drawBehind
                if (mark.value == 0f)
                    return@drawBehind
                val end = NEXT_SENSE.find(text, at + 1)?.range?.first ?: text.length
                val top = layout.getLineTop(layout.getLineForOffset(at)).toFloat()
                val bottom = layout.getLineBottom(layout.getLineForOffset((end - 1).coerceAtLeast(at))).toFloat()
                val edge = 4.dp.toPx()
                drawRoundRect(
                    markColor.copy(alpha = markColor.alpha * mark.value),
                    topLeft = Offset(-edge, top - edge / 2),
                    size = Size(size.width + 2 * edge, bottom - top + edge),
                    cornerRadius = CornerRadius(edge),
                )
            },
    )
}

/** The blocks of a word, with the runs of several examples together. */
private sealed class BlockGroup {
    class Single(val block: ContentBlock) : BlockGroup()
    /** Folded */
    class Examples(val examples: List<ContentBlock.Example>) : BlockGroup()
    /** Shown, without a title */
    class ShortExamples(val examples: List<ContentBlock.Example>) : BlockGroup()
}

/* Whether the examples are folded depends on their length, not on
 * their number: a title and a tap cost more than a few short words. */
private fun groupExamples(blocks: List<ContentBlock>, exampleColor: Int): List<BlockGroup> {
    val groups = mutableListOf<BlockGroup>()
    var run = mutableListOf<ContentBlock.Example>()

    fun endRun() {
        val before = (groups.lastOrNull() as? BlockGroup.Single)?.block as? ContentBlock.Text

        when {
            run.isEmpty() -> {}
            /* With its source, an example has its own line, like the
             * others, rather than making the definition longer */
            run.size == 1 && run[0].text.length <= INLINE_EXAMPLE_LENGTH && !run[0].text.hasSource() && before != null ->
                groups[groups.lastIndex] =
                    BlockGroup.Single(ContentBlock.Text(withExample(before.text, run[0].text, exampleColor)))
            run.sumOf { it.text.withoutSourceLength() } <= SHOWN_EXAMPLES_LENGTH ->
                groups.add(BlockGroup.ShortExamples(run))
            else -> groups.add(BlockGroup.Examples(run))
        }
        run = mutableListOf()
    }

    for (block in blocks) {
        if (block is ContentBlock.Example) {
            run.add(block)
        } else {
            endRun()
            groups.add(BlockGroup.Single(block))
        }
    }
    endRun()

    return groups
}

private fun CharSequence.hasSource(): Boolean =
    (this as? Spanned)?.getSpans(0, length, ExampleSource::class.java)?.isNotEmpty() == true

/** The length of an example without its source: shown or folded as it
 * was before the sources were */
private fun CharSequence.withoutSourceLength(): Int =
    length - ((this as? Spanned)?.getSpans(0, length, ExampleSource::class.java)
        ?.sumOf { getSpanEnd(it) - getSpanStart(it) + 1 } ?: 0)

/** An example with a word marked wherever it is, its case aside */
private fun markWord(text: CharSequence, word: String, color: Int): CharSequence {
    val result = SpannableStringBuilder(text)
    var at = text.indexOf(word, ignoreCase = true)
    while (at >= 0) {
        result.setSpan(android.text.style.BackgroundColorSpan(color), at, at + word.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        at = text.indexOf(word, at + word.length, ignoreCase = true)
    }
    return result
}

/** The text followed by a short example, in the colour of the
 * examples. The example keeps its italics and its links. */
private fun withExample(text: CharSequence, example: CharSequence, color: Int): CharSequence {
    val result = SpannableStringBuilder(text).append(' ')
    val start = result.length

    result.append(example)
    result.setSpan(ForegroundColorSpan(color), start, result.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)

    return result
}

/** An example on its own line, with a bar on its left. */
@Composable
private fun ExampleLine(
    text: CharSequence,
    onLongPress: (String?) -> Unit,
    onClick: (() -> Unit)? = null,
    onLayout: ((TextView) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val bar = MaterialTheme.colorScheme.outlineVariant

    SpannedText(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        onLongPress = onLongPress,
        onClick = onClick,
        onLayout = onLayout,
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
            .drawBehind { drawRect(bar, size = Size(2.dp.toPx(), size.height)) }
            .padding(start = 10.dp),
    )
}

/** The examples and remarks whose folding the reader changed, by their
 * key, for the whole article. The article screen keeps them rather than
 * their card: the state a card saves is lost when the screen is left
 * while the card is off screen. */
val LocalToggledParts = staticCompositionLocalOf<SnapshotStateList<String>?> { null }

/** Whether a part is unfolded, and how to change it: [unfolded] at first,
 * as the settings say, or as the reader made it. */
@Composable
private fun unfoldedState(key: String, unfolded: Boolean): Pair<Boolean, (Boolean) -> Unit> {
    val toggled = LocalToggledParts.current
    if (toggled != null) {
        val shown = unfolded != (key in toggled)
        return shown to { value ->
            if (value != shown) {
                if (!toggled.remove(key))
                    toggled.add(key)
            }
        }
    }
    var expanded by rememberSaveable(key, unfolded) { mutableStateOf(unfolded) }
    return expanded to { expanded = it }
}

/** Several examples, or one long one, folded: the first shown, cut to
 * its first lines if it is long, then "5 pliaj ekzemploj ▾", which says
 * plainly that there are more; a single one ends with "… legi plu ▾", as
 * a long remark. Unfolded, all of them, then "Faldi la ekzemplojn ▴". */
@Composable
private fun FoldedExamples(
    examples: List<ContentBlock.Example>,
    onLongPress: (String?) -> Unit,
    key: String,
    unfolded: Boolean,
    /** A tap on an example shown, links aside: the word searched unmarked */
    onClick: (() -> Unit)? = null,
) {
    /* Unfolded at first if the user chose it, and can still be folded */
    val (expanded, setExpanded) = unfoldedState(key, unfolded)
    val link = MaterialTheme.colorScheme.primary
    val first = examples.first().text
    val more = if (examples.size == 1) stringResource(R.string.note_more) else ""
    /* The first example cut at the end of its last shown line, for the
     * width and the size it was measured with; null while it fits. Kept
     * while unfolded, so that folding again doesn't show it whole first */
    /* With the lines of the others, at the same width and size, and for
     * the text and colour of links measured: one state, not a new one for
     * each theme, as for the remarks (see [NoteBox]) */
    var measured by remember { mutableStateOf<MeasuredExamples?>(null) }
    val linkArgb = link.toArgb()
    val current = measured?.takeIf { it.cut.source == first && it.cut.link == linkArgb }
    val folded = current?.cut?.folded
    val othersLines = current?.othersLines
    val latestExamples by rememberUpdatedState(examples)
    val latestLink by rememberUpdatedState(linkArgb)
    val measure: (TextView) -> Unit = { view ->
        val width = view.layout.width
        val size = view.paint.textSize
        val text = latestExamples.first().text
        val now = measured?.cut
        if (now == null || now.source != text || now.link != latestLink || now.width != width || now.size != size) {
            val cut = foldNote(text, view.paint, width, more, latestLink, FOLD_EXAMPLE_ABOVE, FOLDED_EXAMPLE_LINES) {
                setExpanded(true)
            }
            measured = MeasuredExamples(
                CutNote(cut, text, latestLink, width, size),
                latestExamples.drop(1).sumOf { lineCount(it.text, view.paint, width) },
            )
        }
    }
    /* Folding hides too little when the first example isn't cut and the
     * others take no more than 3 lines ("1 plia ekzemplo" for an example
     * of two lines): they are all shown */
    val all = folded == null && (othersLines ?: Int.MAX_VALUE) <= FOLD_EXAMPLE_ABOVE
    /* Something to unfold: other examples, or the end of the first one */
    val hidden = !all && (examples.size > 1 || folded != null)

    val start = remember { BringIntoViewRequester() }
    val top = topWithRoom()
    val scope = rememberCoroutineScope()
    if (expanded || all) {
        ExampleLine(first, onLongPress, onClick = onClick, onLayout = measure, modifier = Modifier.bringIntoViewRequester(start))
        for (example in examples.drop(1))
            ExampleLine(example.text, onLongPress, onClick = onClick)
        if (hidden)
            FoldLink(stringResource(R.string.examples_less), link) {
                /* Back to the start of the group first: folding removes
                 * the text above the link, and the list, kept at its
                 * offset, would land far past the card */
                scope.launch {
                    start.bringIntoView(top)
                    setExpanded(false)
                }
            }
        return
    }

    ExampleLine(
        folded?.text ?: first,
        onLongPress,
        onClick = if (hidden) ({ setExpanded(true) }) else null,
        /* Measured again when the width or the text size change */
        onLayout = measure,
    )
    if (examples.size > 1)
        FoldLink(
            if (examples.size == 2) stringResource(R.string.examples_one_more)
            else stringResource(R.string.examples_more, examples.size - 1),
            link,
        ) { setExpanded(true) }
}

/** "5 pliaj ekzemploj ▾", "Faldi la ekzemplojn ▴": as wide as the card,
 * which makes it easy to tap, without a large empty space around it */
@Composable
private fun FoldLink(text: String, color: Color, onClick: () -> Unit) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = color,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(top = 6.dp, bottom = 4.dp),
    )
}

/** A label of the whole word: its field, or its kind. */
@Composable
private fun LabelChip(label: Label, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = if (label.isField) colors.secondaryContainer else colors.surface,
        contentColor = if (label.isField) colors.onSecondaryContainer else colors.onSurfaceVariant,
        border = if (label.isField) null else BorderStroke(1.dp, colors.outlineVariant),
    ) {
        val style = MaterialTheme.typography.labelMedium
        val icon = label.field?.let { FIELD_ICONS[it] }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
        ) {
            /* As high as the letters: the chip keeps its height */
            if (icon != null) {
                val painter = painterResource(icon)
                /* As high as the letters, so that its details can be made out */
                val height = with(LocalDensity.current) { (style.fontSize * 1.2f).toDp() }
                Icon(
                    painter,
                    contentDescription = null,
                    modifier = Modifier
                        .padding(end = 4.dp)
                        .size(height * (painter.intrinsicSize.width / painter.intrinsicSize.height), height),
                )
            }
            Text(
                /* "landokodo: DE": an abbreviation says what it is */
                if (label.abbreviation < 0) label.text
                else stringArrayResource(R.array.abbreviation_kinds).getOrElse(label.abbreviation) { "" }
                    .let { kind -> if (kind.isEmpty()) label.text else "$kind: ${label.text}" },
                style = style,
            )
        }
    }
}

/** Draws a field or a kind of word left within the text, eg. at the
 * start of a sense, as a small label with a tinted background, after the
 * icon of the field if it has one, as high as the letters. A label in
 * pieces ("politiko, sociologio, administrado") is drawn joined, rounded
 * only where it opens and closes, as a highlight going on to the next line. */
class InlineLabelSpan(
    private val background: Int,
    private val foreground: Int,
    private val radius: Float,
    private val padding: Float,
    private val icon: Drawable? = null,
    private val first: Boolean = true,
    private val last: Boolean = true,
) : ReplacementSpan() {

    private fun labelPaint(paint: Paint) = Paint(paint).apply { textSize = paint.textSize * 0.85f }

    /* The icon's height: the whole height of the letters, so that its
     * details can be made out; its width as the drawing's */
    private fun iconSize(label: Paint) = if (icon == null) 0f else label.textSize

    private fun iconDrawnWidth(label: Paint) =
        icon?.let { iconSize(label) * it.intrinsicWidth / it.intrinsicHeight.coerceAtLeast(1) } ?: 0f

    private fun iconWidth(label: Paint) = if (icon == null) 0f else iconDrawnWidth(label) + padding * 0.75f

    override fun getSize(
        paint: Paint,
        text: CharSequence,
        start: Int,
        end: Int,
        fm: Paint.FontMetricsInt?,
    ): Int {
        val label = labelPaint(paint)
        fm?.let { fitPill(it, paint, label, padding, 0f) }
        return width(label, text, start, end).roundToInt()
    }

    private fun before(label: Paint) = if (first) padding + iconWidth(label) else 0f

    private fun width(label: Paint, text: CharSequence, start: Int, end: Int) =
        before(label) + label.measureText(text, start, end) + if (last) padding else 0f

    override fun draw(
        canvas: Canvas,
        text: CharSequence,
        start: Int,
        end: Int,
        x: Float,
        top: Int,
        y: Int,
        bottom: Int,
        paint: Paint,
    ) {
        val label = labelPaint(paint)
        val width = width(label, text, start, end)
        val rect = RectF(x, y + label.ascent() - padding / 2, x + width, y + label.descent() + padding / 2)

        val fill = Paint(paint).apply { color = background }
        canvas.drawRoundRect(rect, radius, radius, fill)
        if (!first)
            canvas.drawRect(rect.left, rect.top, rect.left + radius, rect.bottom, fill)
        if (!last)
            canvas.drawRect(rect.right - radius, rect.top, rect.right, rect.bottom, fill)
        icon?.let {
            /* Centred on the letters without descender */
            val size = iconSize(label)
            val middle = y - label.textSize * 0.36f
            it.setBounds(
                (x + padding).roundToInt(),
                (middle - size / 2).roundToInt(),
                (x + padding + iconDrawnWidth(label)).roundToInt(),
                (middle + size / 2).roundToInt(),
            )
            it.setTint(foreground)
            it.draw(canvas)
        }
        label.color = foreground
        canvas.drawText(text, start, end, x + before(label), y.toFloat(), label)
    }
}

/** The height of the line of the surrounding text, made taller if
 * needed so that a pill drawn around the smaller label text isn't cut
 * at the top or the bottom of the line. */
private fun fitPill(fm: Paint.FontMetricsInt, paint: Paint, label: Paint, padding: Float, stroke: Float) {
    paint.getFontMetricsInt(fm)

    val pillTop = floor(label.ascent() - padding / 2 - stroke).toInt()
    val pillBottom = ceil(label.descent() + padding / 2 + stroke).toInt()

    fm.ascent = min(fm.ascent, pillTop)
    fm.top = min(fm.top, pillTop)
    fm.descent = max(fm.descent, pillBottom)
    fm.bottom = max(fm.bottom, pillBottom)
}

/** Draws the symbol of the type of a link as a word in a rounded pill,
 * eg. "subnocioj" instead of "↘", in the colour of its family. */
class LinkTypeLabelSpan(
    private val label: String,
    private val color: Int,
    private val radius: Float,
    private val padding: Float,
    private val stroke: Float,
) : ReplacementSpan() {

    private fun labelPaint(paint: Paint) = Paint(paint).apply {
        textSize = paint.textSize * 0.78f
        isFakeBoldText = true
        color = this@LinkTypeLabelSpan.color
    }

    override fun getSize(paint: Paint, text: CharSequence, start: Int, end: Int, fm: Paint.FontMetricsInt?): Int {
        fm?.let { fitPill(it, paint, labelPaint(paint), padding, stroke) }
        /* The width of the pill and a space after it */
        return (labelPaint(paint).measureText(label) + 2 * padding + padding).roundToInt()
    }

    override fun draw(
        canvas: Canvas,
        text: CharSequence,
        start: Int,
        end: Int,
        x: Float,
        top: Int,
        y: Int,
        bottom: Int,
        paint: Paint,
    ) {
        val label = labelPaint(paint)
        val width = label.measureText(this.label) + 2 * padding
        /* The outline is drawn inside the pill, not across its edges */
        val inset = stroke / 2
        val rect = RectF(
            x + inset,
            y + label.ascent() - padding / 2 + inset,
            x + width - inset,
            y + label.descent() + padding / 2 - inset,
        )

        /* A light tint of the colour, and an outline */
        val fill = Paint(paint).apply {
            color = this@LinkTypeLabelSpan.color
            alpha = 0x1f
            style = Paint.Style.FILL
        }
        val outline = Paint(paint).apply {
            color = this@LinkTypeLabelSpan.color
            style = Paint.Style.STROKE
            strokeWidth = stroke
        }
        canvas.drawRoundRect(rect, radius, radius, fill)
        canvas.drawRoundRect(rect, radius, radius, outline)
        canvas.drawText(this.label, x + padding, y.toFloat(), label)
    }
}

/** "Fundamento" for "*", "n-a Oficiala Aldono" for a number. A tap
 * explains what it means, with a small ⓘ to show that it can be tapped. */
@Composable
fun OfficialBadge(
    official: String,
    modifier: Modifier = Modifier,
    /** The other officialities of the same word, shown in its panel */
    others: List<String> = emptyList(),
    /** Whether the label counts them: "Fundamento +1" */
    showOthers: Boolean = false,
    /** The forms of the title, for the panel to tell which has which */
    forms: OfficialTitle? = null,
    /** Only its sign in a circle, "F" or "8", as in the timeline: where the
     * root would be cut by the whole badge */
    compact: Boolean = false,
) {
    val level = officialLevel(official)
    val label = officialLabel(official, others, showOthers)
    var explain by rememberSaveable { mutableStateOf(false) }

    if (compact && level != null)
        Surface(
            onClick = { explain = true },
            modifier = modifier.semantics { contentDescription = label },
            shape = CircleShape,
            color = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.primary,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.defaultMinSize(28.dp, 28.dp)) {
                Text(
                    if (level == 0) "F" else "$level",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    /* Read as its label, "1a Oficiala Aldono", not "1" */
                    modifier = Modifier.padding(horizontal = 6.dp).clearAndSetSemantics {},
                )
            }
        }
    else Surface(
        onClick = { explain = true },
        enabled = level != null,
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        /* Its outline only, in the green of the links: quieter than a
         * green block (user, 2026-12-21) */
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.primary,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 8.dp, end = if (level != null) 5.dp else 8.dp, top = 2.dp, bottom = 2.dp),
        ) {
            Text(label, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
            if (level != null)
                Icon(
                    Icons.Outlined.Info,
                    contentDescription = stringResource(R.string.official_explain),
                    modifier = Modifier.padding(start = 3.dp).size(with(LocalDensity.current) { 13.sp.toDp() }),
                )
        }
    }

    /* The panel at the size of the other panels, not of the text */
    if (explain && level != null) UnscaledText {
        OfficialSheet(
            level,
            also = others.mapNotNull { officialLevel(it) }.toSet(),
            forms = forms?.takeIf { it.formsDiffer }?.forms.orEmpty(),
            onDismiss = { explain = false },
        )
    }
}

/** The words of an officiality badge: "Fundamento", "8a Oficiala
 * Aldono", with the number of the others if asked: "Fundamento +1" */
@Composable
fun officialLabel(official: String, others: List<String> = emptyList(), showOthers: Boolean = false): String {
    val name = when (val level = officialLevel(official)) {
        null -> official
        0 -> stringResource(R.string.official_fundamento)
        else -> stringResource(R.string.official_addition, level)
    }
    return if (showOthers && others.isNotEmpty()) "$name +${others.size}" else name
}

/** A remark, in a tinted box with its title. A long one is folded to
 * its first lines, which often say the main point, ending with
 * "… legi plu ▾" where the reading stops; a short one, folded, would only
 * cost a tap. */
@Composable
private fun NoteBox(text: CharSequence, key: String, unfolded: Boolean, onLongPress: (String?) -> Unit) {
    val link = MaterialTheme.colorScheme.primary
    val (expanded, setExpanded) = unfoldedState(key, unfolded)
    val more = stringResource(R.string.note_more)
    /* The text cut at the end of its last shown line, for the text, the
     * colour of its links, the width and the size it was measured with;
     * null while it fits. One state for the box, rather than a new one for
     * each theme: a measure posted before a second change of theme then
     * still lands in it, rather than in a forgotten one, which left the
     * remark whole (and the box at its unfolded height) */
    var cut by remember { mutableStateOf<CutNote?>(null) }
    val linkArgb = link.toArgb()
    val folded = cut?.takeIf { it.source == text && it.link == linkArgb }?.folded
    val latestText by rememberUpdatedState(text)
    val latestLink by rememberUpdatedState(linkArgb)

    val isFolded = folded != null && !expanded
    val start = remember { BringIntoViewRequester() }
    val top = topWithRoom()
    val scope = rememberCoroutineScope()

    Surface(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp).bringIntoViewRequester(start),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        /* Folded, the whole box unfolds it, its margins too: "legi plu" is
         * on its last line, a small target for a finger */
        Column(
            Modifier
                .clickable(enabled = isFolded) { setExpanded(true) }
                .padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
            Text(
                stringResource(R.string.remark),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary,
            )
            SpannedText(
                folded?.takeIf { !expanded }?.text ?: text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                onLongPress = onLongPress,
                /* Measured again when the width or the text size change,
                 * eg. when the phone is turned */
                onClick = if (isFolded) ({ setExpanded(true) }) else null,
                onLayout = { view ->
                    val width = view.layout.width
                    val size = view.paint.textSize
                    val now = cut
                    if (now == null || now.source != latestText || now.link != latestLink || now.width != width || now.size != size)
                        cut = CutNote(
                            foldNote(latestText, view.paint, width, more, latestLink) { setExpanded(true) },
                            latestText, latestLink, width, size,
                        )
                },
                modifier = Modifier.fillMaxWidth(),
            )
            if (expanded && folded != null)
                Text(
                    stringResource(R.string.note_less),
                    style = MaterialTheme.typography.labelLarge,
                    color = link,
                    /* A finger-sized target, without more room around it */
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .heightIn(min = 32.dp)
                        /* Back to its start first, as for the examples */
                        .clickable {
                            scope.launch {
                                start.bringIntoView(top)
                                setExpanded(false)
                            }
                        }
                        .wrapContentHeight(),
                )
        }
    }
}

/** The number of lines of a text at a width, as a remark or an example
 * is laid out. */
private fun lineCount(text: CharSequence, paint: android.text.TextPaint, width: Int): Int =
    android.text.StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
        .setLineSpacing(0f, 1.2f)
        .build()
        .lineCount

/** A remark cut to its first lines, and what it was measured for. */
private class FoldedNote(val text: CharSequence, val width: Int, val size: Float)

/** A remark as measured: [folded], null if it fits, for this text, colour
 * of links, width and size */
private class CutNote(val folded: FoldedNote?, val source: CharSequence, val link: Int, val width: Int, val size: Float)

/** Folded examples as measured: the first one, and the lines of the others */
private class MeasuredExamples(val cut: CutNote, val othersLines: Int)

/** The remark cut at the end of its [FOLDED_NOTE_LINES]th line, between two
 * words, with "… legi plu ▾" where it fits; null if it is not longer than
 * [FOLD_NOTES_ABOVE] lines. Android draws no "…" itself on a text with
 * links, so the text is cut here. */
private fun foldNote(
    text: CharSequence,
    paint: android.text.TextPaint,
    width: Int,
    more: String,
    linkColor: Int,
    above: Int = FOLD_NOTES_ABOVE,
    lines: Int = FOLDED_NOTE_LINES,
    onMore: () -> Unit,
): FoldedNote? {
    val layout = android.text.StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
        .setLineSpacing(0f, 1.2f)
        .build()
    if (layout.lineCount <= above)
        return null

    val label = "… $more"
    val last = lines - 1
    var cut = layout.getOffsetForHorizontal(last, width - paint.measureText(label))
        .coerceAtMost(layout.getLineEnd(last))
    /* Between two words, not in one */
    val space = text.subSequence(0, cut).indexOfLast { it.isWhitespace() }
    if (space > layout.getLineStart(last))
        cut = space

    /* "deduktas…", not "deduktas,…" */
    val cutText = android.text.SpannableStringBuilder(text.subSequence(0, cut).trimEnd { it.isWhitespace() || it in ",;:" })
    /* "…" against the last word, "legi plu ▾" the link, if there is one */
    if (more.isEmpty()) {
        /* "…" in the colour of the links, a tap unfolds: the rest is there */
        val start = cutText.length
        cutText.append("…")
        cutText.setSpan(object : android.text.style.ClickableSpan() {
            override fun onClick(widget: android.view.View) = onMore()
            override fun updateDrawState(ds: android.text.TextPaint) {
                ds.color = linkColor
                ds.isUnderlineText = false
            }
        }, start, cutText.length, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        return FoldedNote(cutText, width, paint.textSize)
    }
    cutText.append("… ")
    val start = cutText.length
    cutText.append(more)
    cutText.setSpan(object : android.text.style.ClickableSpan() {
        override fun onClick(widget: android.view.View) = onMore()
        override fun updateDrawState(ds: android.text.TextPaint) {
            ds.color = linkColor
            ds.isUnderlineText = false
        }
    }, start, cutText.length, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    return FoldedNote(cutText, width, paint.textSize)
}

/* A remark is folded beyond so many lines, to the first ones; the first
 * of folded examples too, shorter: the others are a tap away */
private const val FOLD_NOTES_ABOVE = 8
private const val FOLDED_NOTE_LINES = 5
/** The top of a part, to bring into view with room above it, for the
 * lines before it (the sense of the examples): all of it may not fit */
@Composable
private fun topWithRoom(): Rect {
    val room = with(LocalDensity.current) { 120.dp.toPx() }
    return Rect(0f, -room, 1f, 1f)
}
private const val FOLD_EXAMPLE_ABOVE = 3
private const val FOLDED_EXAMPLE_LINES = 2

/** What the Wiktionaries of [languages] add to the translations of a word
 * in their languages, for each of its forms ("kukurbeto, itala kukurbo");
 * the word searched first, if the article was opened from it; by language,
 * those that add something. Disk access: not on the main thread. */
fun vikiWordsOf(
    context: Context,
    entry: WordEntry,
    vikiSearch: VikiSearch?,
    languages: List<VikiLanguage>,
): Map<String, List<String>> =
    /* Its examples' too: "bonjour!" for "saluton!" */
    Vikivortaro.addedWords(context.dictionary, entry.title.toString(), { code ->
        entry.translations.filter { it.language == code }
            .joinToString(", ") { (listOf(it.text) + it.examples.map { e -> e.text }).joinToString(", ") }
    }, languages, vikiSearch)

/** And to its examples that Reta Vortaro translates, but not into their
 * language: "bonvolu", "s'il vous plaît"; with the example searched, which
 * Reta Vortaro may translate into no language: "drinki kiel funelo" (see
 * [Vikivortaro.addedExamples]). Disk access: not on the main thread. */
fun vikiExamplesOf(
    context: Context,
    entry: WordEntry,
    example: SearchedExample?,
    languages: List<VikiLanguage>,
): List<VikiExample> =
    Vikivortaro.addedExamples(
        context.dictionary,
        entry.translations.flatMap { it.examples }.map { it.example } + listOfNotNull(example?.takeIf { it.language == "eo" }?.example),
        { code -> entry.translations.firstOrNull { it.language == code }?.examples.orEmpty().map { it.example }.toSet() },
        { code -> entry.translations.firstOrNull { it.language == code }?.let { (listOf(it.text) + it.examples.map { e -> e.text }).joinToString(", ") } },
        languages,
    ).map { (language, phrase, words) -> VikiExample(language, phrase, words) }

/** The words that the Wiktionary of [language] gives for an example of the
 * word */
class VikiExample(val language: String, val example: String, val words: List<String>)

/** An example whose translation was searched, in [language] */
class SearchedExample(val example: String, val language: String)

/** The translations of the word, the user's languages first. After a few
 * languages, the others are shown on demand. */
@Composable
private fun TranslationsBox(
    translations: List<Translation>,
    foldable: Boolean,
    onLongPressWord: (word: String, language: String) -> Unit,
    /** Each Wiktionary's words, by language */
    viki: Map<String, List<String>> = emptyMap(),
    /** The example whose translations were searched: brought into view and
     * marked for a moment */
    example: SearchedExample? = null,
    /** The Wiktionaries' words for examples Reta Vortaro doesn't translate
     * into their language */
    vikiExamples: List<VikiExample> = emptyList(),
    scrolled: Boolean = true,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    /* The line searched stays marked while the article is open from the
     * search, until a tap on it; brought into view once */
    var markShown by rememberSaveable(example?.example, example?.language) { mutableStateOf(example != null) }
    var broughtIntoView by rememberSaveable(example?.example, example?.language) { mutableStateOf(false) }
    val markColor = markColor()
    /* A Wiktionary's words go on the line of Reta Vortaro's translation in
     * its language, which comes first if Reta Vortaro has none */
    val context = LocalContext.current
    /* In the order of the reader's translations, as Reta Vortaro's:
     * "angla" before "franca" if so chosen (test round 7); read again when
     * it changes, also on a card without Reta Vortaro's (round 8) */
    val order = BonaSettings.getTranslationOrder(context)
    val translations = remember(translations, viki, vikiExamples, order) {
        val missing = VikiLanguage.ALL.map { it.code }
            .filter { code -> (code in viki || vikiExamples.any { it.language == code }) && translations.none { it.language == code } }
        (missing.map { Translation(it, "") } + translations)
            .sortedBy { translation -> order.indexOf(translation.language).let { if (it < 0) Int.MAX_VALUE else it } }
    }
    val folded = foldable && !expanded
    val shown = if (folded) translations.take(SHOWN_TRANSLATIONS) else translations
    val body = MaterialTheme.typography.bodyMedium
    val nameStyle = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic)
    val dots = MaterialTheme.colorScheme.onSurfaceVariant

    /* The names of the languages, and a column as wide as the longest, up
     * to a share of the box that grows with the text; a longer name, at a
     * large text size or "internaci-signolingva", goes above its
     * translation rather than being cut */
    val names = remember(translations) {
        val list = LanguageList.getDefault(context)
        translations.associate { it.language to list.getLanguageName(it.language) }
    }
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val widths = remember(names, nameStyle, density) {
        names.mapValues { (_, name) -> with(density) { measurer.measure(name, nameStyle).size.width.toDp() + 10.dp } }
    }

    /* Outlined, to be told apart from the filled box of the remarks */
    Surface(
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
        shape = RoundedCornerShape(10.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp)) {
            Text(
                stringResource(R.string.translations),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                /* Grey, as "deveno": the green is for what can be tapped
                 * (user, 2026-12-21) */
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            /* A third of the box at most for the names */
            BoxWithConstraints {
            val limit = maxWidth / 3
            val nameWidth = widths.values.filter { it <= limit }.maxOrNull() ?: 0.dp
            Column {
            /* Each language its own state, as the French line may come
             * first once Vikivortaro's words are read */
            for (translation in shown) key(translation.language) {
                val apart = widths.getValue(translation.language) > limit
                if (apart)
                    Text(
                        names.getValue(translation.language),
                        style = nameStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 3.dp),
                    )
                Row(Modifier.padding(vertical = 3.dp)) {
                    /* The name of the language, in full like the rest of the
                     * app, quiet beside the translation it introduces */
                    Box(Modifier.width(nameWidth).padding(top = 2.dp)) {
                        if (!apart)
                            Text(
                                names.getValue(translation.language),
                                style = nameStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                    }
                    /* A long press looks up the word under the finger in
                     * the language of the translation */
                    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
                    /* Vikivortaro's words follow Reta Vortaro's, where they
                     * are in the text */
                    val vikiRanges = mutableListOf<IntRange>()
                    val words = viki[translation.language].orEmpty()
                    val text = if (words.isNotEmpty()) {
                        /* Some of Reta Vortaro's end with a comma: "…, net," */
                        val revo = typography(translation.language, translation.text.trimEnd(' ', ',', ';'))
                        buildString {
                            /* After senses with their numbers, on a line of
                             * their own: they would read as the last sense,
                             * "(3) perçant, …, saillant" */
                            if (revo.isNotEmpty())
                                append(if (Regex("\\(\\d").containsMatchIn(revo)) "$revo\n" else "$revo, ")
                            for ((index, word) in words.withIndex()) {
                                if (index > 0)
                                    append(", ")
                                vikiRanges.add(length until length + word.length)
                                append(word)
                            }
                        }
                    } else typography(translation.language, translation.text)
                    /* Then the translations of its examples, each on its
                     * line after its example, quiet like the examples of
                     * the article: "saluton! bonjour !, salut !"; the one
                     * searched marked */
                    var marked: IntRange? = null
                    val shownText = buildAnnotatedString {
                        append(text)
                        for (line in translation.examples) {
                            if (length > 0)
                                append("\n")
                            val start = length
                            withStyle(SpanStyle(fontStyle = FontStyle.Italic, color = dots)) { append(line.example) }
                            append(" ")
                            append(typography(translation.language, line.text))
                            if (line.example == example?.example &&
                                (example.language == "eo" || example.language == translation.language)) {
                                marked = start until length
                                if (markShown)
                                    addStyle(SpanStyle(background = markColor), start, length)
                            }
                        }
                        /* A Wiktionary's words for the examples Reta Vortaro
                         * doesn't translate into its language, dotted */
                        for (line in vikiExamples.filter { it.language == translation.language }) {
                            if (length > 0)
                                append("\n")
                            val start = length
                            withStyle(SpanStyle(fontStyle = FontStyle.Italic, color = dots)) { append(line.example) }
                            append(" ")
                            for ((index, word) in line.words.withIndex()) {
                                if (index > 0)
                                    append(", ")
                                vikiRanges.add(length until length + word.length)
                                append(word)
                            }
                            if (line.example == example?.example) {
                                marked = start until length
                                if (markShown)
                                    addStyle(SpanStyle(background = markColor), start, length)
                            }
                        }
                    }
                    val bringIntoView = remember { BringIntoViewRequester() }
                    val margin = with(LocalDensity.current) { 48.dp.toPx() }
                    /* Once the list is at the card; done only once it is in
                     * view: the text laid out again meanwhile (Vikivortaro's
                     * words coming) cancels it, and it starts again */
                    val markedNow by rememberUpdatedState(marked)
                    LaunchedEffect(marked != null, scrolled, markShown) {
                        if (markedNow == null || !markShown || broughtIntoView || !scrolled)
                            return@LaunchedEffect
                        delay(300)
                        val laid = snapshotFlow { layout }.filterNotNull().first()
                        val range = markedNow ?: return@LaunchedEffect
                        /* With room around it, above the bar of the
                         * system's buttons, not only just visible */
                        bringIntoView.bringIntoView(laid.getBoundingBox(range.first).let { box ->
                            Rect(
                                0f,
                                box.top - margin,
                                laid.size.width.toFloat(),
                                laid.getLineBottom(laid.getLineForOffset(range.last)) + 3 * margin,
                            )
                        })
                        broughtIntoView = true
                    }
                    /* A tap on one of them tells where it comes from; a screen
                     * reader says it after the line */
                    /* Closed when the screen turns: its place was the old one */
                    var bubble by remember(LocalConfiguration.current.orientation) { mutableStateOf<Pair<Offset, String>?>(null) }
                    val spoken = if (vikiRanges.isEmpty()) null
                        else shownText.text + ". " + stringResource(R.string.viki_word_source, vikiRanges.joinToString("“, „") { shownText.text.substring(it) })
                    Box(Modifier.weight(1f)) {
                        Text(
                            shownText,
                            style = body,
                            onTextLayout = { layout = it },
                            modifier = Modifier
                                .bringIntoViewRequester(bringIntoView)
                                .dottedUnder(vikiRanges, layout, dots)
                                .semantics { spoken?.let { contentDescription = it } }
                                .pointerInput(shownText) {
                                    detectTapGestures(
                                        onTap = { position ->
                                            val offset = layout?.getOffsetForPosition(position) ?: return@detectTapGestures
                                            val word = vikiRanges.firstOrNull { offset in it || offset == it.last + 1 }
                                            /* A tap on the line searched unmarks it, first,
                                             * even on its Wiktionary word ("viceroy") */
                                            if (markShown && marked?.let { offset in it } == true)
                                                markShown = false
                                            else if (word != null)
                                                bubble = position to shownText.text.substring(word)
                                        },
                                        onLongPress = { position ->
                                            val offset = layout?.getOffsetForPosition(position) ?: return@detectTapGestures
                                            WordLookup.wordAt(shownText.text, offset)
                                                ?.let { onLongPressWord(it, translation.language) }
                                        },
                                    )
                                },
                        )
                        bubble?.let { (position, word) ->
                            SourceBubble(stringResource(R.string.viki_word_source, word), position, onDismiss = { bubble = null })
                        }
                    }
                }
            }
            }
            }
            if (foldable && translations.size > SHOWN_TRANSLATIONS) {
                TextButton(onClick = { expanded = !expanded }) {
                    Text(
                        if (expanded) stringResource(R.string.fewer_languages)
                        else stringResource(R.string.more_languages, translations.size - SHOWN_TRANSLATIONS)
                    )
                }
            } else {
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

/** Dots under the given ranges of a text: Vikivortaro's words among Reta
 * Vortaro's, quietly, like a note there is to read */
internal fun Modifier.dottedUnder(ranges: List<IntRange>, layout: TextLayoutResult?, color: Color) =
    if (ranges.isEmpty()) this else drawBehind {
        val laid = layout ?: return@drawBehind
        val step = 3.dp.toPx()
        val radius = 0.75.dp.toPx()
        for (range in ranges)
            for (i in range) {
                if (i >= laid.layoutInput.text.length) break
                val box = laid.getBoundingBox(i)
                val y = laid.getLineBottom(laid.getLineForOffset(i)) - 2.dp.toPx()
                /* At the same steps on every letter, so that they join */
                var x = (box.left / step).toInt() * step + step / 2
                while (x < box.right) {
                    drawCircle(color, radius, Offset(x, y))
                    x += step
                }
            }
    }

/** A small bubble over a tapped place, closed by a tap anywhere: above it,
 * centred on it, kept in the window; below it, where there is no room
 * above */
@Composable
private fun SourceBubble(text: String, position: Offset, onDismiss: () -> Unit) {
    val gap = with(LocalDensity.current) { 8.dp.roundToPx() }
    val placement = remember(position, gap) {
        object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: IntRect,
                windowSize: IntSize,
                layoutDirection: LayoutDirection,
                popupContentSize: IntSize,
            ): IntOffset {
                val x = (anchorBounds.left + position.x.toInt() - popupContentSize.width / 2)
                    .coerceIn(0, maxOf(0, windowSize.width - popupContentSize.width))
                val above = anchorBounds.top + position.y.toInt() - gap - popupContentSize.height
                val y = if (above >= 0) above else anchorBounds.top + position.y.toInt() + gap
                return IntOffset(x, y)
            }
        }
    }
    Popup(
        popupPositionProvider = placement,
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true),
    ) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.inverseSurface,
            shadowElevation = 2.dp,
        ) {
            Text(
                text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.inverseOnSurface,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
    }
}

/** At the end of a page, where its text comes from, in a line: "Fontoj:
 * Reta Vortaro · Vikivortaro ›". A tap tells what comes from each, Reta
 * Vortaro first, with a link to read it there (their authors and licences
 * are in "Pri"): the article [revoArticle] on Reta
 * Vortaro's site, or on the page of a word only Vikivortaro has,
 * [vikiWord]'s page. */
@Composable
fun SourcesLine(
    revo: Boolean,
    /** The languages whose Wiktionary's words the page shows */
    vikiLanguages: List<String>,
    modifier: Modifier = Modifier,
    revoArticle: Int? = null,
    vikiWord: String? = null,
    /** Whether the page shows Vikivortaro's description of [vikiWord] */
    vikiDescription: Boolean = true,
    /** For a Wiktionary that doesn't describe [vikiWord] but translates
     * words of its language by it, those words: its pages are theirs,
     * "Belt" for belto, which has none of its own (user, 2026-11-11) */
    vikiPages: Map<String, List<String>> = emptyMap(),
    /** The definition of [vikiWord] from the Esperanto Wiktionary that the
     * page shows, if any */
    vikiEsperanto: EsperantoDefinition? = null,
    /** Whether the page shows a remark from "Vortoj de la bona lingvo" */
    bonaLingvo: Boolean = false,
    /** Whether the page shows origins from Rajki's dictionary */
    rajki: Boolean = false,
    /** Whether the page shows origins from the Esperanto Wiktionary */
    vikiOrigins: Boolean = false,
    /** The word, if it comes from Komputeko with its English words */
    komputekoWord: String? = null,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val revoPage by produceState<String?>(null, revoArticle) {
        value = revoArticle?.let { withContext(Dispatchers.IO) { RevoFiles.page(context, it)?.toString() } }
    }
    val revoName = stringResource(R.string.revo_name)
    val vikiName = stringResource(R.string.viki_name)
    val blName = stringResource(R.string.bl_name)
    val rajkiName = stringResource(R.string.rajki_name)
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val viki = vikiLanguages.isNotEmpty()
    val languageNames = LanguageList.getDefault(context)

    /* A button, as high as one should be to be tapped */
    Box(
        modifier
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button) { open = true },
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            stringResource(R.string.sources_line, listOfNotNull(revoName.takeIf { revo }, vikiName.takeIf { viki || vikiEsperanto != null || vikiOrigins },
                Komputeko.NAME.takeIf { komputekoWord != null }, blName.takeIf { bonaLingvo }, rajkiName.takeIf { rajki }).joinToString(" · ")),
            style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
            color = muted,
        )
    }
    if (open)
        AlertDialog(
            onDismissRequest = { open = false },
            confirmButton = { TextButton(onClick = { open = false }) { Text(stringResource(R.string.close)) } },
            title = { Text(stringResource(R.string.sources)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (revo)
                        Source(revoName, stringResource(R.string.sources_revo), revoPage ?: REVO_SITE)
                    /* The article on Reta Vortaro, where its "Redakti" button
                     * lets one correct it, and who changed what in it */
                    if (revo) revoPage?.let { page ->
                        val link = TextLinkStyles(SpanStyle(color = MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline))
                        Text(
                            buildAnnotatedString {
                                append(stringResource(R.string.sources_revo_article) + " ")
                                withLink(LinkAnnotation.Url(page, link)) { append(stringResource(R.string.sources_revo_read)) }
                                append("\u00A0$OUTSIDE_SIGN · ")
                                withLink(LinkAnnotation.Url(page.replace("/art/", "/hst/"), link)) {
                                    append(stringResource(R.string.sources_revo_history))
                                }
                                append("\u00A0$OUTSIDE_SIGN")
                            },
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    /* Vikivortaro once: with the other language too,
                     * "Vikivortaro (eo · fr)", each edition a link to the
                     * word's page */
                    if (vikiEsperanto != null && vikiWord != null) {
                        val page = "wiki/" + Uri.encode(vikiWord.replace(' ', '_'))
                        /* The edition's link: the word's own page, or,
                         * when "vidu la paĝon" links the pages of the words
                         * translated by it, the Wiktionary itself, not the
                         * same page twice */
                        fun pageIn(code: String) = if (vikiPages[code].isNullOrEmpty()) vikiSite(code) + page else vikiSite(code)
                        val code = vikiLanguages.firstOrNull()
                        if (code != null) {
                            val name = languageNames.getLanguageName(code)
                            Source(
                                stringResource(R.string.sources_viki_editions, vikiName, "eo", code),
                                /* "adaptitaj" for both if the definition was
                                 * adapted too, else for the other language's
                                 * words only */
                                if (vikiEsperanto.adapted)
                                    stringResource(
                                        R.string.sources_viki_eo_fr,
                                        stringResource(if (vikiDescription) R.string.sources_viki_foreign_description else R.string.sources_viki_foreign_translations, name),
                                    )
                                else
                                    stringResource(
                                        R.string.sources_viki_eo_fr_as_is,
                                        stringResource(if (vikiDescription) R.string.sources_viki_foreign_description_adapted else R.string.sources_viki_foreign_translations_adapted, name),
                                    ),
                                links = listOf("eo" to VIKI_EO_SITE + page, code to pageIn(code)),
                                pages = pagesOf(code, vikiPages),
                            )
                            /* Each other Wiktionary whose words the page
                             * shows, credited too (test round 7) */
                            for (other in vikiLanguages.drop(1))
                                Source(
                                    stringResource(R.string.sources_viki_editions_one, vikiName, other),
                                    stringResource(R.string.sources_viki_word_only, vikiWord),
                                    pageIn(other),
                                    pages = pagesOf(other, vikiPages),
                                )
                        }
                        else
                            Source(
                                vikiName,
                                stringResource(if (vikiEsperanto.adapted) R.string.sources_viki_eo_adapted else R.string.sources_viki_eo, vikiWord),
                                VIKI_EO_SITE + page,
                            )
                    } else for (code in vikiLanguages)
                        Source(
                            /* The edition named when there are several */
                            if (vikiLanguages.size > 1) stringResource(R.string.sources_viki_editions_one, vikiName, code) else vikiName,
                            if (vikiWord != null)
                                stringResource(if (vikiDescription) R.string.sources_viki_word else R.string.sources_viki_word_only, vikiWord)
                            else stringResource(R.string.sources_viki),
                            /* The word's page, or the Wiktionary when
                             * "vidu la paĝon" links the pages */
                            vikiSite(code) + (if (vikiPages[code].isNullOrEmpty()) vikiWord?.let(::wikiPath).orEmpty() else ""),
                            pages = pagesOf(code, vikiPages),
                        )
                    /* Its name a link to the term on Komputeko */
                    if (komputekoWord != null)
                        Source(Komputeko.NAME, stringResource(R.string.sources_komputeko, komputekoWord), Komputeko.page(komputekoWord))
                    if (bonaLingvo)
                        Source(blName, stringResource(R.string.sources_bl), BonaLingvo.SITE)
                    /* The origins: Vikivortaro's in Esperanto, where each
                     * word's page lets one correct it */
                    if (vikiOrigins)
                        Source(stringResource(R.string.sources_viki_editions_one, vikiName, "eo"), stringResource(R.string.sources_viki_origins), VIKI_EO_SITE)
                    if (rajki)
                        Source(rajkiName, stringResource(R.string.sources_rajki), Deveno.RAJKI_SITE)
                    /* Where to correct what, at the sources */
                    Text(
                        stringResource(R.string.contribute_from_sources),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clickable(role = Role.Button) { open = false; ContributeActivity.open(context) }
                            .wrapContentHeight(Alignment.CenterVertically),
                    )
                }
            },
        )
}

private const val REVO_SITE = "https://reta-vortaro.de/"
/* The Wiktionary of a language */
private fun vikiSite(code: String) = "https://$code.wiktionary.org/"
private const val VIKI_EO_SITE = "https://eo.wiktionary.org/"

/* The path of a word's page on a Wiktionary */
private fun wikiPath(word: String) = "wiki/" + Uri.encode(word.replace(' ', '_'))

/* The pages of the words translated by the word, a few, each its link */
private fun pagesOf(code: String, vikiPages: Map<String, List<String>>): List<Pair<String, String>> =
    vikiPages[code].orEmpty().take(MAX_SOURCE_PAGES).map { it to vikiSite(code) + wikiPath(it) }

private const val MAX_SOURCE_PAGES = 3

/** A source, its name a link to read it there ([url]); or, with several
 * places to read it, its name plain and each text of [links] in the name
 * ("eo" in "Vikivortaro (eo · fr)") a link to its address */
@Composable
private fun Source(
    name: String,
    what: String,
    url: String? = null,
    links: List<Pair<String, String>> = emptyList(),
    /** The pages where it is said, after [what]: "; vidu la paĝon Belt" */
    pages: List<Pair<String, String>> = emptyList(),
) {
    val pagesIntro = if (pages.isEmpty()) "" else stringResource(if (pages.size == 1) R.string.sources_viki_found_page else R.string.sources_viki_found_pages)
    val link = TextLinkStyles(
        SpanStyle(
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold,
            textDecoration = TextDecoration.Underline,
        )
    )
    Text(
        buildAnnotatedString {
            if (url != null)
                withLink(LinkAnnotation.Url(url, link)) { append(name) }
            else
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(name) }
            for ((text, address) in links) {
                val at = name.lastIndexOf(text)
                if (at >= 0)
                    addLink(LinkAnnotation.Url(address, link), at, at + text.length)
            }
            /* Pages outside the app, as the guide says of "↗" */
            if (url != null || links.isNotEmpty())
                append("\u00A0$OUTSIDE_SIGN")
            append(" — ")
            append(what)
            if (pages.isNotEmpty()) {
                append(pagesIntro)
                for ((index, page) in pages.withIndex()) {
                    if (index > 0) append(", ")
                    withLink(LinkAnnotation.Url(page.second, link)) { append(page.first) }
                }
                append("\u00A0$OUTSIDE_SIGN")
            }
        },
        style = MaterialTheme.typography.bodyMedium,
    )
}

/** Text with the spans of the articles (links, superscripts, italics…),
 * drawn by a TextView, which handles them. */
@Composable
fun SpannedText(
    text: CharSequence,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    /** With the word pressed, or null if the press wasn't on a word */
    onLongPress: ((String?) -> Unit)? = null,
    /** Once laid out: the view, with its width and paint */
    onLayout: ((TextView) -> Unit)? = null,
    /** A tap on the text, links aside */
    onClick: (() -> Unit)? = null,
) {
    val linkColor = MaterialTheme.colorScheme.primary
    /* In pixels: the TextView would only apply the font size of Android,
     * not the text size of the settings that the density carries */
    val size = with(LocalDensity.current) { style.fontSize.toPx() }

    val latestOnLayout by rememberUpdatedState(onLayout)

    AndroidView(
        factory = { context ->
            LinkTextView(context).apply {
                movementMethod = LinkMovementMethod.getInstance()
                setLineSpacing(0f, 1.2f)
                /* And after each layout: a text changed while the screen
                 * was hidden (a change of theme in the settings) has none
                 * yet when the above runs, only once it is shown again */
                addOnLayoutChangeListener { view, _, _, _, _, _, _, _, _ ->
                    view.post { (view as TextView).let { if (it.layout != null) latestOnLayout?.invoke(it) } }
                }
            }
        },
        update = { view ->
            view.setText(text, TextView.BufferType.SPANNABLE)
            view.setTextColor(color.toArgb())
            view.setLinkTextColor(linkColor.toArgb())
            view.setTextSize(TypedValue.COMPLEX_UNIT_PX, size)
            /* Laid out again or not: a new text of the same size isn't */
            if (onLayout != null)
                view.post { if (view.layout != null) onLayout(view) }
            /* Where the finger went down: the word under a long press, the
             * link under a tap */
            val down = FloatArray(2)
            var longPressed = false
            view.setOnTouchListener { _, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        down[0] = event.x
                        down[1] = event.y
                        longPressed = false
                    }
                    /* Not the lifting of the finger after a long press,
                     * which would follow the link pressed as well */
                    MotionEvent.ACTION_UP -> if (longPressed) event.action = MotionEvent.ACTION_CANCEL
                }
                false
            }
            /* Only away from the links, which open their page: found as
             * LinkMovementMethod finds them, by the line and the place on it */
            if (onClick != null)
                view.setOnClickListener {
                    val tapped = view.text as? Spanned
                    val layout = view.layout
                    val onLink = tapped != null && layout != null && run {
                        val line = layout.getLineForVertical((down[1] - view.totalPaddingTop + view.scrollY).toInt())
                        val offset = layout.getOffsetForHorizontal(line, down[0] - view.totalPaddingLeft + view.scrollX)
                        tapped.getSpans(offset, offset, android.text.style.ClickableSpan::class.java).isNotEmpty()
                    }
                    if (!onLink) onClick()
                }
            else
                view.setOnClickListener(null)
            /* Serif, like the rest of the design */
            view.typeface = android.graphics.Typeface.create(
                android.graphics.Typeface.SERIF,
                if ((style.fontWeight?.weight ?: 400) >= 600) android.graphics.Typeface.BOLD
                else android.graphics.Typeface.NORMAL,
            )
            if (onLongPress != null) {
                view.setOnLongClickListener {
                    longPressed = true
                    val offset = view.getOffsetForPosition(down[0], down[1])
                    /* Not the author or the work of an example */
                    val inSource = (view.text as? Spanned)
                        ?.getSpans(offset, offset, ExampleSource::class.java)?.isNotEmpty() == true
                    onLongPress(if (inSource) null else WordLookup.wordAt(view.text, offset))
                    true
                }
            }
        },
        modifier = modifier,
    )
}
