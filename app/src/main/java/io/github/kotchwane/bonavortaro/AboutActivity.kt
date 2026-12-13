/*
 * Bona vortaro - an Esperanto dictionary for Android, based on PReVo
 * Copyright (C) 2012, 2016  Neil Roberts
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

import androidx.compose.ui.text.withStyle
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp

private const val PREVO_URL = "https://github.com/bpeel/prevo"
private const val SOURCE_URL = "https://github.com/kotchwane/bona-vortaro"
private const val RETA_VORTARO_URL = "https://reta-vortaro.de/"
private const val LICENSE_URL = "https://www.gnu.org/licenses/old-licenses/gpl-2.0-standalone.html"
private const val PRIVACY_URL = "https://kotchwane.github.io/bona-vortaro/privacy"
private const val VIKIVORTARO_URL = "https://fr.wiktionary.org/"
private const val VIKIVORTARO_EN_URL = "https://en.wiktionary.org/"
private const val VIKIVORTARO_DE_URL = "https://de.wiktionary.org/"
private const val VIKIVORTARO_EO_URL = "https://eo.wiktionary.org/"
private const val EAI_URL = "https://ikso.net/"
private const val CC_BY_SA_URL = "https://creativecommons.org/licenses/by-sa/4.0/"
private const val LEIPZIG_TERMS_URL = "https://wortschatz.uni-leipzig.de/en/usage"

/** About the app: what it is, that it is free software, works without
 * internet, asks for no permission and collects nothing (with a link to
 * its privacy policy, which Google Play requires), where its data comes
 * from, its copyright, and that it comes with no warranty. */
class AboutActivity : BonaActivity() {

    companion object {
        fun open(context: Context) {
            context.startActivity(Intent(context, AboutActivity::class.java))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            BonaTheme { AboutPage(onBack = ::finish) }
        }
    }
}

/* The parts of the page: a title, a text, and maybe a link */
/** A part of the page: its title, its text, maybe with some of its words
 * as links ([textLinks]: the words and their addresses), and a link under it */
private class AboutPart(
    val title: Int,
    val text: Int,
    val link: Pair<Int, String>? = null,
    val textLinks: List<Pair<String, String>> = emptyList(),
)

private val PARTS = listOf(
    AboutPart(R.string.about_free_title, R.string.about_free, R.string.about_source_link to SOURCE_URL),
    AboutPart(R.string.about_offline_title, R.string.about_offline),
    AboutPart(R.string.about_permissions_title, R.string.about_permissions),
    AboutPart(R.string.about_privacy_title, R.string.about_privacy, R.string.about_privacy_link to PRIVACY_URL),
    AboutPart(R.string.about_data_title, R.string.about_data, R.string.about_data_link to RETA_VORTARO_URL),
    AboutPart(
        R.string.about_viki_title, R.string.about_viki, R.string.about_viki_link to VIKIVORTARO_URL,
        textLinks = listOf(
            "fr.wiktionary.org" to VIKIVORTARO_URL,
            "en.wiktionary.org" to VIKIVORTARO_EN_URL,
            "de.wiktionary.org" to VIKIVORTARO_DE_URL,
            "eo.wiktionary.org" to VIKIVORTARO_EO_URL,
            "CC\u00A0BY-SA\u00A04.0" to CC_BY_SA_URL,
        ),
    ),
    AboutPart(
        R.string.about_komputeko_title, R.string.about_komputeko, R.string.about_komputeko_link to Komputeko.SITE,
        textLinks = listOf("E@I" to EAI_URL, "CC\u00A0BY-SA\u00A04.0" to CC_BY_SA_URL),
    ),
    AboutPart(
        R.string.about_bl_title, R.string.about_bl, R.string.about_bl_link to BonaLingvo.SITE,
        textLinks = listOf("CC\u00A0BY-SA\u00A04.0" to CC_BY_SA_URL),
    ),
    AboutPart(
        R.string.about_rajki_title, R.string.about_rajki, R.string.about_rajki_link to Deveno.RAJKI_SITE,
        textLinks = listOf(
            "eo.wiktionary.org" to VIKIVORTARO_EO_URL,
            "CC BY-SA 4.0" to CC_BY_SA_URL,
        ),
    ),
    AboutPart(
        R.string.about_frequency_title, R.string.about_frequency, R.string.about_frequency_link to Frequency.SITE,
        textLinks = listOf("CC\u00A0BY" to LEIPZIG_TERMS_URL),
    ),
    AboutPart(R.string.about_copyright_title, R.string.about_copyright),
    AboutPart(R.string.about_warranty_title, R.string.about_warranty, R.string.about_license_link to LICENSE_URL),
)

/** The version of the app, as the build names it */
fun appVersion(context: Context): String = try {
    context.packageManager.getPackageInfo(context.packageName, 0).versionName
} catch (e: PackageManager.NameNotFoundException) {
    null
} ?: "?"

@Composable
private fun AboutPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val body = MaterialTheme.typography.bodyLarge

    BonaScaffold(
        topBar = { BonaTopBar(title = { Text(stringResource(R.string.about_app)) }, onBack = onBack) },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .navigationBarsPadding(),
        ) {
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.about_version, appVersion(context)),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            NewsLink()
            Text(withLinks(stringResource(R.string.about_intro), listOf("Retan Vortaron" to RETA_VORTARO_URL)), style = body)
            /* Where it comes from, at once: PReVo is its starting point */
            Spacer(Modifier.height(8.dp))
            Text(withLinks(stringResource(R.string.about_origin), listOf("PReVo" to PREVO_URL)), style = body)
            /* The website, at once: the same dictionary, also for those
             * without the app */
            Spacer(Modifier.height(20.dp))
            Text(
                stringResource(R.string.about_website_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(4.dp))
            Text(stringResource(R.string.about_website), style = body)
            Link(R.string.about_website_link, WEBSITE_URL)

            for (part in PARTS) {
                Spacer(Modifier.height(20.dp))
                Text(
                    stringResource(part.title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(4.dp))
                val text = stringResource(part.text)
                Text(if (part.textLinks.isNotEmpty()) withLinks(text, part.textLinks) else withItalics(text), style = body)
                part.link?.let { (label, url) -> Link(label, url) }
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}

/** The text with its italics, and some of its words as links to websites,
 * each followed by "↗": a page outside the app */
@Composable
internal fun withLinks(text: String, links: List<Pair<String, String>>): AnnotatedString {
    val style = TextLinkStyles(
        SpanStyle(color = MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline)
    )
    val italics = withItalics(text)
    /* In the order of the text */
    val found = links.mapNotNull { (label, url) ->
        italics.text.indexOf(label).takeIf { it >= 0 }?.let { Triple(it, it + label.length, url) }
    }.sortedBy { it.first }

    return buildAnnotatedString {
        var at = 0
        for ((start, end, url) in found) {
            append(italics.subSequence(at, start))
            val linkStart = length
            append(italics.subSequence(start, end))
            addLink(LinkAnnotation.Url(url, style), linkStart, length)
            append("\u00A0$OUTSIDE_SIGN")
            at = end
        }
        append(italics.subSequence(at, italics.length))
    }
}

/** Under the version: what's new in it, the page shown once after the update */
@Composable
private fun NewsLink() {
    val context = LocalContext.current

    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(textDecoration = TextDecoration.Underline)) { append(stringResource(R.string.about_news_link)) }
            append("\u00A0›")
        },
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .clickable { NewsActivity.open(context) }
            .padding(vertical = 8.dp),
    )
}

/** A link to a website, opened in the browser */
@Composable
internal fun Link(label: Int, url: String) {
    val context = LocalContext.current

    Text(
        /* Underlined, then "↗": a page outside the app */
        buildAnnotatedString {
            withStyle(SpanStyle(textDecoration = TextDecoration.Underline)) { append(stringResource(label)) }
            append("\u00A0$OUTSIDE_SIGN")
        },
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .clickable { openOutside(context, Uri.parse(url)) }
            .padding(vertical = 8.dp),
    )
}
