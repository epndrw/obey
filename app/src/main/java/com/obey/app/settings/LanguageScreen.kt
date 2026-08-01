package com.obey.app.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.obey.app.R
import com.obey.app.data.language.LanguagePack
import com.obey.app.data.language.LanguageRow
import com.obey.app.data.language.PackState

/**
 * The language picker.
 *
 * Each language is written in its own script and never translated — someone
 * looking for their language scans for the word they recognise, not for what
 * English calls it. The translation's name sits underneath, because which
 * translation you are reading is a real decision for this audience.
 */
@Composable
fun LanguageScreen(
    rows: List<LanguageRow>,
    storageUsed: String,
    onSelect: (LanguagePack) -> Unit,
    onDelete: (LanguagePack) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp),
    ) {
        item {
            Column {
                Text(
                    text = stringResource(R.string.language_title),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.padding(top = 24.dp, bottom = 8.dp),
                )
                Text(
                    text = stringResource(R.string.language_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
                    modifier = Modifier.padding(bottom = 16.dp),
                )
            }
        }

        items(rows, key = { it.pack.translationCode }) { row ->
            LanguageRowItem(row = row, onSelect = onSelect, onDelete = onDelete)
        }

        item {
            Column {
                Text(
                    text = stringResource(R.string.language_storage, storageUsed),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                    modifier = Modifier.padding(top = 24.dp),
                )
                TextButton(onClick = onClose, modifier = Modifier.padding(vertical = 24.dp)) {
                    Text(stringResource(R.string.settings_close))
                }
            }
        }
    }
}

@Composable
private fun LanguageRowItem(
    row: LanguageRow,
    onSelect: (LanguagePack) -> Unit,
    onDelete: (LanguagePack) -> Unit,
) {
    val state = row.state
    // An unpublished language is shown but inert: offering a tap that cannot
    // succeed is worse than showing the language greyed out.
    val selectable = state !is PackState.Unpublished && state !is PackState.Downloading

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (selectable) Modifier.clickable { onSelect(row.pack) } else Modifier,
            )
            .padding(vertical = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = row.pack.endonym,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = if (row.isActive) FontWeight.Bold else FontWeight.Normal,
                    ),
                    color = MaterialTheme.colorScheme.onBackground.copy(
                        alpha = if (selectable) 1f else 0.4f,
                    ),
                )
                Text(
                    text = row.pack.translationName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                )
            }
            Text(
                text = statusLabel(row),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
            )
        }

        if (state is PackState.Downloading) {
            val fraction = state.fraction
            if (fraction == null) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
            } else {
                LinearProgressIndicator(
                    progress = { fraction },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
            }
        }

        // Only a downloaded, inactive pack can be removed: deleting the one in
        // use would blank every verse until the fallback kicked in.
        if (state is PackState.Installed && !row.pack.isBundled && !row.isActive) {
            TextButton(onClick = { onDelete(row.pack) }) {
                Text(stringResource(R.string.language_delete))
            }
        }
    }
}

@Composable
private fun statusLabel(row: LanguageRow): String = when (val state = row.state) {
    is PackState.Installed ->
        if (row.isActive) {
            stringResource(R.string.language_active)
        } else {
            stringResource(R.string.language_installed)
        }

    is PackState.Available ->
        stringResource(R.string.language_download, formatBytes(state.sizeBytes))

    is PackState.Downloading -> state.fraction?.let {
        stringResource(R.string.language_downloading, (it * 100).toInt())
    } ?: stringResource(R.string.language_downloading_unknown)

    is PackState.Failed -> state.reason
        ?.let { stringResource(R.string.language_failed_reason, it) }
        ?: stringResource(R.string.language_failed)
    is PackState.Unpublished -> stringResource(R.string.language_unpublished)
}

/** Whole megabytes: nobody needs three decimals to decide about a download. */
fun formatBytes(bytes: Long): String = when {
    bytes <= 0 -> "0 MB"
    bytes < 1024 * 1024 -> "${bytes / 1024} kB"
    else -> "${bytes / (1024 * 1024)} MB"
}
