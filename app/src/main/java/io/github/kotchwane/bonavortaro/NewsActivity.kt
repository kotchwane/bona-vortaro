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
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** The website: the same dictionary, in any browser */
const val WEBSITE_URL = "https://bona-vortaro.org/"

/** What's new in this version: shown once, at the first start after an
 * update, above the search; then from the About page. */
class NewsActivity : BonaActivity() {

    companion object {
        /** The version whose news are in the strings (`news_*`): raise it,
         * and rewrite them, for news worth showing to everyone */
        const val VERSION = 14

        fun open(context: Context) {
            context.startActivity(Intent(context, NewsActivity::class.java))
        }

        /** Whether to show the news at this start, once: never after a
         * first install, which has nothing to compare to. Versions before
         * 0.10 kept no trace of news seen, so an update from them is told
         * from a first install by the app's own dates. */
        fun dueAtStart(context: Context): Boolean {
            val seen = BonaSettings.getNewsSeen(context)
            if (seen >= VERSION)
                return false
            if (seen < 0 && !wasUpdated(context)) {
                BonaSettings.setNewsSeen(context, VERSION)
                return false
            }
            return true
        }

        /** Seen, at the first start: no news for this version later */
        fun markSeen(context: Context) {
            BonaSettings.setNewsSeen(context, VERSION)
        }

        private fun wasUpdated(context: Context): Boolean = try {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            info.lastUpdateTime > info.firstInstallTime
        } catch (e: PackageManager.NameNotFoundException) {
            false
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        /* Seen as soon as it is open: once, even if the app is closed now */
        markSeen(this)

        setContent {
            BonaTheme { NewsPage(onDone = ::finish) }
        }
    }
}

/* The news of this version, each a title and a text (italics between _) */
private val NEWS = listOf(
    R.string.news_revo_title to R.string.news_revo,
    R.string.news_remarks_title to R.string.news_remarks,
    R.string.news_viki_title to R.string.news_viki,
    R.string.news_frequency_title to R.string.news_frequency,
)

@Composable
private fun NewsPage(onDone: () -> Unit) {
    val context = LocalContext.current

    BonaScaffold(
        topBar = { BonaTopBar(title = { Text(stringResource(R.string.news_title)) }, onBack = onDone) },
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
            /* The website first: the news most worth knowing */
            Spacer(Modifier.height(16.dp))
            WebsiteCard()
            for ((title, text) in NEWS) {
                Spacer(Modifier.height(18.dp))
                Text(
                    stringResource(title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(4.dp))
                Text(withItalics(stringResource(text), marker = '_'), style = MaterialTheme.typography.bodyLarge)
            }
            Spacer(Modifier.height(24.dp))
            Button(onClick = onDone, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(R.string.news_done))
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** The website, as news: what it is, and its address to open */
@Composable
private fun WebsiteCard() {
    val context = LocalContext.current
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    Surface(
        onClick = { openOutside(context, Uri.parse(WEBSITE_URL)) },
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, muted.copy(alpha = 0.3f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text(
                stringResource(R.string.news_website_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = bonaDesign.headword,
            )
            Spacer(Modifier.height(4.dp))
            Text(stringResource(R.string.news_website), style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(8.dp))
            Text(
                "bona-vortaro.org\u00A0$OUTSIDE_SIGN",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}
