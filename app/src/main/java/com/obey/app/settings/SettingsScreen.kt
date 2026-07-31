package com.obey.app.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.obey.app.R
import com.obey.app.theme.AppListItemStyle

@Composable
fun SettingsScreen(
    autoLaunchSingleResult: Boolean,
    doubleTapToLock: Boolean,
    deviceAdminGranted: Boolean,
    onAutoLaunchChange: (Boolean) -> Unit,
    onDoubleTapLockChange: (Boolean) -> Unit,
    onGrantDeviceAdmin: () -> Unit,
    onOpenVersePriorities: () -> Unit,
    onOpenAppearance: () -> Unit,
    onOpenSaved: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenFocus: () -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenOffRamp: () -> Unit,
    onOpenData: () -> Unit,
    onOpenAbout: () -> Unit,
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
            text = stringResource(R.string.settings_title),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(vertical = 24.dp),
        )

        ToggleRow(
            title = stringResource(R.string.settings_auto_launch_title),
            body = stringResource(R.string.settings_auto_launch_body),
            checked = autoLaunchSingleResult,
            onCheckedChange = onAutoLaunchChange,
        )

        ToggleRow(
            title = stringResource(R.string.settings_double_tap_lock_title),
            body = stringResource(R.string.settings_double_tap_lock_body),
            // The toggle is only meaningful once device-admin exists, so it stays
            // disabled until the user has granted it.
            checked = doubleTapToLock && deviceAdminGranted,
            enabled = deviceAdminGranted,
            onCheckedChange = onDoubleTapLockChange,
        )

        if (!deviceAdminGranted) {
            TextButton(onClick = onGrantDeviceAdmin) {
                Text(stringResource(R.string.settings_grant), style = AppListItemStyle)
            }
        }

        TextButton(onClick = onOpenVersePriorities, modifier = Modifier.padding(top = 16.dp)) {
            Text(stringResource(R.string.verse_settings_open), style = AppListItemStyle)
        }

        TextButton(onClick = onOpenAppearance) {
            Text(stringResource(R.string.appearance_open), style = AppListItemStyle)
        }

        TextButton(onClick = onOpenSaved) {
            Text(stringResource(R.string.saved_open), style = AppListItemStyle)
        }

        TextButton(onClick = onOpenNotifications) {
            Text(stringResource(R.string.notif_settings_title), style = AppListItemStyle)
        }

        TextButton(onClick = onOpenFocus) {
            Text(stringResource(R.string.focus_open), style = AppListItemStyle)
        }

        TextButton(onClick = onOpenPermissions) {
            Text(stringResource(R.string.permissions_open), style = AppListItemStyle)
        }

        TextButton(onClick = onOpenOffRamp) {
            Text(stringResource(R.string.offramp_open), style = AppListItemStyle)
        }

        TextButton(onClick = onOpenData) {
            Text(stringResource(R.string.data_open), style = AppListItemStyle)
        }

        TextButton(onClick = onOpenAbout) {
            Text(stringResource(R.string.about_open), style = AppListItemStyle)
        }

        TextButton(onClick = onClose, modifier = Modifier.padding(top = 32.dp)) {
            Text(stringResource(R.string.settings_close), style = AppListItemStyle)
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    body: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
            Text(
                text = title,
                style = AppListItemStyle,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}
