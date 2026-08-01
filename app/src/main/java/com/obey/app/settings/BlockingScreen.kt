package com.obey.app.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.obey.app.R
import com.obey.app.data.apps.AppItem
import com.obey.app.data.limits.LimitStatus
import com.obey.app.theme.SheetCaptionStyle
import com.obey.app.theme.SheetRowStyle
import kotlin.math.roundToInt

private const val MIN_MINUTES = 5
private const val MAX_MINUTES = 240
private const val STEP_MINUTES = 5

/**
 * App blocking: name an app, set how long you get, and the overlay appears once
 * that time is spent.
 *
 * The app is chosen by typing rather than scrolling a full list — with a couple
 * of hundred packages installed, typing "insta" is far faster than hunting, and
 * it matches how the rest of the launcher works.
 */
@Composable
fun BlockingScreen(
    limits: List<LimitStatus>,
    allApps: List<AppItem>,
    labelFor: (String) -> String,
    onSetLimit: (packageName: String, seconds: Int) -> Unit,
    onRemoveLimit: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var query by remember { mutableStateOf("") }
    var pending by remember { mutableStateOf<AppItem?>(null) }

    pending?.let { app ->
        DeadlineDialog(
            label = app.displayLabel,
            initialMinutes = limits.firstOrNull { it.packageName == app.packageName }
                ?.limitSeconds?.div(60) ?: 30,
            onConfirm = { minutes ->
                pending = null
                query = ""
                onSetLimit(app.packageName, minutes * 60)
            },
            onDismiss = { pending = null },
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp),
    ) {
        Text(
            text = stringResource(R.string.blocking_title),
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(top = 24.dp, bottom = 4.dp),
        )
        Text(
            text = stringResource(R.string.blocking_body),
            style = SheetCaptionStyle,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
            modifier = Modifier.padding(bottom = 12.dp),
        )

        // Existing limits first: what is already set matters more than adding more.
        limits.forEach { status ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = labelFor(status.packageName),
                        style = SheetRowStyle,
                    )
                    Text(
                        text = stringResource(
                            R.string.blocking_used,
                            formatMinutes(status.usedSeconds / 60),
                            formatMinutes(status.limitSeconds.toLong() / 60),
                        ),
                        style = SheetCaptionStyle,
                        color = MaterialTheme.colorScheme.onBackground.copy(
                            alpha = if (status.isOverLimit) 1f else 0.6f,
                        ),
                    )
                }
                TextButton(onClick = { onRemoveLimit(status.packageName) }) {
                    Text(stringResource(R.string.saved_delete))
                }
            }
        }

        TextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            placeholder = { Text(stringResource(R.string.blocking_type_app)) },
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        )

        if (query.isNotBlank()) {
            val matches = allApps
                .filter { it.displayLabel.contains(query, ignoreCase = true) }
                .filterNot { app -> limits.any { it.packageName == app.packageName } }
                .take(8)

            LazyColumn(modifier = Modifier.fillMaxWidth()) {
                items(matches, key = { it.componentKey }) { app ->
                    Text(
                        text = app.displayLabel,
                        style = SheetRowStyle,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { pending = app }
                            .padding(vertical = 14.dp),
                    )
                }
            }
        }

        TextButton(onClick = onClose, modifier = Modifier.padding(top = 16.dp)) {
            Text(stringResource(R.string.settings_close))
        }
    }
}

@Composable
private fun DeadlineDialog(
    label: String,
    initialMinutes: Int,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var minutes by remember { mutableFloatStateOf(initialMinutes.toFloat()) }
    val snapped = ((minutes / STEP_MINUTES).roundToInt() * STEP_MINUTES)
        .coerceIn(MIN_MINUTES, MAX_MINUTES)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(label) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.blocking_deadline),
                    style = SheetCaptionStyle,
                )
                Text(
                    text = formatMinutes(snapped.toLong()),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                Slider(
                    value = minutes,
                    onValueChange = { minutes = it },
                    valueRange = MIN_MINUTES.toFloat()..MAX_MINUTES.toFloat(),
                    steps = (MAX_MINUTES - MIN_MINUTES) / STEP_MINUTES - 1,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(snapped) }) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

private fun formatMinutes(total: Long): String {
    val hours = total / 60
    val minutes = total % 60
    return when {
        hours > 0 && minutes > 0 -> "${hours}h ${minutes}m"
        hours > 0 -> "${hours}h"
        else -> "${minutes}m"
    }
}
