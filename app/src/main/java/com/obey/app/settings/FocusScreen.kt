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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.obey.app.data.limits.FocusSettings
import com.obey.app.data.limits.LimitStatus
import kotlin.math.roundToInt

/** 5 minutes to 4 hours, in 5-minute steps. */
private const val MIN_LIMIT_MINUTES = 5
private const val MAX_LIMIT_MINUTES = 240
private const val STEP_MINUTES = 5

@Composable
fun FocusScreen(
    limits: List<LimitStatus>,
    focus: FocusSettings,
    allApps: List<AppItem>,
    labelFor: (String) -> String,
    onSetLimit: (packageName: String, seconds: Int) -> Unit,
    onRemoveLimit: (String) -> Unit,
    onFocusChange: (FocusSettings) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var picking by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<String?>(null) }

    if (picking) {
        AppPickerDialog(
            apps = allApps.filterNot { app -> limits.any { it.packageName == app.packageName } },
            onPick = {
                picking = false
                editing = it.packageName
            },
            onDismiss = { picking = false },
        )
    }

    editing?.let { packageName ->
        LimitDialog(
            label = labelFor(packageName),
            initialMinutes = limits.firstOrNull { it.packageName == packageName }
                ?.limitSeconds?.div(60) ?: 30,
            onConfirm = { minutes ->
                editing = null
                onSetLimit(packageName, minutes * 60)
            },
            onDismiss = { editing = null },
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
            text = stringResource(R.string.focus_title),
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(top = 24.dp, bottom = 12.dp),
        )

        Text(
            text = stringResource(R.string.focus_limits_heading),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(bottom = 4.dp),
        )

        if (limits.isEmpty()) {
            Text(
                text = stringResource(R.string.focus_no_limits),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
            )
        }

        limits.forEach { status ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { editing = status.packageName }
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = labelFor(status.packageName),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                    )
                    // Today's usage inline, so the number means something.
                    Text(
                        text = stringResource(
                            R.string.focus_used_of,
                            formatDuration(status.usedSeconds),
                            formatDuration(status.limitSeconds.toLong()),
                        ),
                        style = MaterialTheme.typography.bodySmall,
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

        TextButton(onClick = { picking = true }) {
            Text(stringResource(R.string.focus_add_app))
        }

        Text(
            text = stringResource(R.string.focus_dismissal_heading),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(top = 28.dp, bottom = 4.dp),
        )

        ToggleRow(
            label = stringResource(R.string.focus_allow_read),
            checked = focus.allowRead,
            onChange = { onFocusChange(focus.copy(allowRead = it)) },
        )
        ToggleRow(
            label = stringResource(R.string.focus_allow_wait),
            checked = focus.allowWait,
            onChange = { onFocusChange(focus.copy(allowWait = it)) },
        )

        ChoiceRow(
            label = stringResource(R.string.focus_read_minutes),
            options = FocusSettings.READ_OPTIONS,
            selected = focus.readMinutes,
            format = { stringResource(R.string.focus_minutes, it) },
            onSelect = { onFocusChange(focus.copy(readMinutes = it)) },
        )
        ChoiceRow(
            label = stringResource(R.string.focus_wait_seconds),
            options = FocusSettings.WAIT_OPTIONS,
            selected = focus.waitSeconds,
            format = { stringResource(R.string.focus_seconds, it) },
            onSelect = { onFocusChange(focus.copy(waitSeconds = it)) },
        )

        TextButton(onClick = onClose, modifier = Modifier.padding(vertical = 28.dp)) {
            Text(stringResource(R.string.settings_close))
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun <T> ChoiceRow(
    label: String,
    options: List<T>,
    selected: T,
    format: @Composable (T) -> String,
    onSelect: (T) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { option ->
                Text(
                    text = format(option),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (option == selected) FontWeight.Bold else FontWeight.Normal,
                    color = MaterialTheme.colorScheme.onBackground.copy(
                        alpha = if (option == selected) 1f else 0.5f,
                    ),
                    modifier = Modifier
                        .clickable { onSelect(option) }
                        .padding(vertical = 8.dp, horizontal = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun LimitDialog(
    label: String,
    initialMinutes: Int,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var minutes by remember { mutableFloatStateOf(initialMinutes.toFloat()) }
    val snapped = snapToStep(minutes)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(label) },
        text = {
            Column {
                Text(
                    text = formatDuration(snapped * 60L),
                    style = MaterialTheme.typography.headlineSmall,
                )
                Slider(
                    value = minutes,
                    onValueChange = { minutes = it },
                    valueRange = MIN_LIMIT_MINUTES.toFloat()..MAX_LIMIT_MINUTES.toFloat(),
                    // 5-minute granularity: 47 discrete steps between the ends.
                    steps = (MAX_LIMIT_MINUTES - MIN_LIMIT_MINUTES) / STEP_MINUTES - 1,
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

@Composable
private fun AppPickerDialog(
    apps: List<AppItem>,
    onPick: (AppItem) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.focus_add_app)) },
        text = {
            LazyColumn {
                items(apps, key = { it.componentKey }) { app ->
                    Text(
                        text = app.displayLabel,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPick(app) }
                            .padding(vertical = 12.dp),
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

private fun snapToStep(minutes: Float): Int =
    ((minutes / STEP_MINUTES).roundToInt() * STEP_MINUTES)
        .coerceIn(MIN_LIMIT_MINUTES, MAX_LIMIT_MINUTES)

private fun formatDuration(seconds: Long): String {
    val totalMinutes = seconds / 60
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return when {
        hours > 0 && minutes > 0 -> "${hours}h ${minutes}m"
        hours > 0 -> "${hours}h"
        else -> "${minutes}m"
    }
}
