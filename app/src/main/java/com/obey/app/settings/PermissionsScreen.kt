package com.obey.app.settings

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.obey.app.R
import com.obey.app.limits.LimitPermissions
import com.obey.app.limits.OemAutostart
import com.obey.app.limits.PermissionStatus

/**
 * Live permission status with a fix button for each.
 *
 * Both focus permissions are "special access": they cannot be granted by a
 * runtime dialog, only by the user finding a toggle in system Settings. That is
 * why each gets a plain-language explanation of what it actually allows — and,
 * just as importantly, what it does not.
 */
@Composable
fun PermissionsScreen(
    status: PermissionStatus,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var oemMessage by remember { mutableStateOf<String?>(null) }
    val guidance = remember { OemAutostart.guidanceFor() }

    // Resolved through stringResource, not context.getString: the latter is not
    // configuration-aware inside composition.
    val unavailableMessage = stringResource(R.string.perm_oem_unavailable)

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp),
    ) {
        Text(
            text = stringResource(R.string.permissions_title),
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(top = 24.dp, bottom = 8.dp),
        )

        PermissionBlock(
            title = stringResource(R.string.perm_usage_title),
            body = stringResource(R.string.perm_usage_body),
            granted = status.usageAccess,
            onFix = { context.launch(LimitPermissions.usageAccessIntent()) },
        )

        PermissionBlock(
            title = stringResource(R.string.perm_overlay_title),
            body = stringResource(R.string.perm_overlay_body),
            granted = status.overlay,
            onFix = { context.launch(LimitPermissions.overlayIntent(context)) },
        )

        PermissionBlock(
            title = stringResource(R.string.perm_battery_title),
            body = stringResource(R.string.perm_battery_body),
            granted = status.batteryUnrestricted,
            onFix = { context.launch(LimitPermissions.batteryOptimisationIntent(context)) },
        )

        // The number one support complaint for every app in this category.
        if (guidance != null) {
            Text(
                text = stringResource(R.string.perm_oem_title, guidance.manufacturer),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 32.dp),
            )
            Text(
                text = stringResource(R.string.perm_oem_body, guidance.manufacturer),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
                modifier = Modifier.padding(top = 6.dp, bottom = 12.dp),
            )
            guidance.steps.forEachIndexed { index, step ->
                Row(modifier = Modifier.padding(bottom = 8.dp)) {
                    Text(
                        text = "${index + 1}.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f),
                        modifier = Modifier.padding(end = 10.dp),
                    )
                    Text(text = step, style = MaterialTheme.typography.bodyMedium)
                }
            }
            TextButton(
                onClick = {
                    // Best effort: these deep links are undocumented and vary by
                    // firmware, so failing gracefully matters more than trying hard.
                    val opened = OemAutostart.openFirstAvailable(context, guidance)
                    if (!opened) oemMessage = unavailableMessage
                },
            ) { Text(stringResource(R.string.perm_oem_open)) }

            oemMessage?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                )
            }
        }

        TextButton(onClick = onClose, modifier = Modifier.padding(vertical = 32.dp)) {
            Text(stringResource(R.string.settings_close))
        }
    }
}

@Composable
private fun PermissionBlock(
    title: String,
    body: String,
    granted: Boolean,
    onFix: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(top = 24.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = stringResource(
                    if (granted) R.string.perm_granted else R.string.perm_missing,
                ),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onBackground.copy(
                    alpha = if (granted) 0.5f else 1f,
                ),
            )
        }
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
            modifier = Modifier.padding(top = 6.dp),
        )
        if (!granted) {
            TextButton(onClick = onFix) { Text(stringResource(R.string.perm_fix)) }
        }
    }
}

private fun Context.launch(intent: Intent) {
    runCatching { startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
