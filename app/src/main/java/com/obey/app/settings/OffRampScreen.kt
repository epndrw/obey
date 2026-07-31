package com.obey.app.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.obey.app.R

/**
 * The off-ramp, written generously.
 *
 * A launcher that makes itself hard to leave is a hostage-taker. Both exits are
 * one tap, explained plainly, with no confirmation designed to talk the user out
 * of it and no "are you sure you want to lose your progress".
 */
@Composable
fun OffRampScreen(
    launcherEnabled: Boolean,
    onSetLauncherEnabled: (Boolean) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp),
    ) {
        Text(
            text = stringResource(R.string.offramp_title),
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(top = 24.dp, bottom = 8.dp),
        )

        // (a) Leave completely.
        Section(
            title = stringResource(R.string.offramp_switch_title),
            body = stringResource(R.string.offramp_switch_body),
            action = stringResource(R.string.offramp_switch_action),
            onAction = {
                runCatching { context.startActivity(LauncherRole.homeSettingsIntent()) }
            },
        )

        // (b) Keep everything except the launcher.
        Section(
            title = stringResource(R.string.offramp_keep_title),
            body = stringResource(R.string.offramp_keep_body),
            action = stringResource(
                if (launcherEnabled) {
                    R.string.offramp_keep_action
                } else {
                    R.string.offramp_restore_action
                },
            ),
            onAction = { onSetLauncherEnabled(!launcherEnabled) },
        )

        if (!launcherEnabled) {
            Text(
                text = stringResource(R.string.offramp_keep_active),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                modifier = Modifier.padding(top = 4.dp),
            )
        }

        TextButton(onClick = onClose, modifier = Modifier.padding(vertical = 32.dp)) {
            Text(stringResource(R.string.settings_close))
        }
    }
}

@Composable
private fun Section(
    title: String,
    body: String,
    action: String,
    onAction: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(top = 28.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
            modifier = Modifier.padding(top = 6.dp),
        )
        TextButton(onClick = onAction, modifier = Modifier.padding(top = 4.dp)) { Text(action) }
    }
}
