package com.obey.app.settings

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.obey.app.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun DataScreen(
    onExportSavedVerses: () -> Unit,
    onClearVerseHistory: () -> Unit,
    onResetOnboarding: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp),
    ) {
        Text(
            text = stringResource(R.string.data_title),
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(top = 24.dp, bottom = 12.dp),
        )

        TextButton(onClick = onExportSavedVerses) {
            Text(stringResource(R.string.data_export))
        }
        TextButton(onClick = onClearVerseHistory) {
            Text(stringResource(R.string.data_clear_history))
        }
        TextButton(onClick = onResetOnboarding) {
            Text(stringResource(R.string.data_reset_onboarding))
        }

        TextButton(onClick = onClose, modifier = Modifier.padding(vertical = 32.dp)) {
            Text(stringResource(R.string.settings_close))
        }
    }
}

/**
 * About, including the licences screen.
 *
 * The background licences are rendered from the shipped
 * assets/backgrounds/LICENSES.md rather than a hand-maintained copy, so what the
 * user reads is by construction the same file the fetcher generated.
 */
@Composable
fun AboutScreen(
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var showLicences by remember { mutableStateOf(false) }

    val licences by produceState(initialValue = "", showLicences) {
        value = if (!showLicences) {
            ""
        } else {
            withContext(Dispatchers.IO) { readLicences(context) }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp),
    ) {
        Text(
            text = stringResource(R.string.about_title),
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(top = 24.dp, bottom = 12.dp),
        )

        Text(
            text = stringResource(R.string.about_version, versionName(context)),
            style = MaterialTheme.typography.bodyMedium,
        )

        Text(
            text = stringResource(R.string.about_bible_attribution),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
            modifier = Modifier.padding(top = 16.dp),
        )

        TextButton(onClick = { showLicences = !showLicences }) {
            Text(stringResource(R.string.about_licences))
        }

        if (showLicences) {
            Text(
                text = licences,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.8f),
            )
        }

        TextButton(onClick = onClose, modifier = Modifier.padding(vertical = 32.dp)) {
            Text(stringResource(R.string.settings_close))
        }
    }
}

/** Read from the installed package rather than BuildConfig, which this module does not generate. */
private fun versionName(context: Context): String = runCatching {
    context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "?"
}.getOrDefault("?")

private fun readLicences(context: Context): String = runCatching {
    context.assets.open("backgrounds/LICENSES.md").bufferedReader().use { it.readText() }
}.getOrElse { "Licence file unavailable." }

/** Shares the saved-verse export as JSON. */
fun shareExport(context: Context, json: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "application/json"
        putExtra(Intent.EXTRA_TEXT, json)
    }
    runCatching {
        context.startActivity(
            Intent.createChooser(intent, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}
