package com.obey.app.launcher

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.obey.app.R
import com.obey.app.theme.AppListItemStyle

/**
 * One calm screen, shown only until we are the default launcher.
 *
 * Deliberately not a carousel and not a permission wall: it explains what will
 * happen, then hands over to the system's own dialog.
 */
@Composable
fun SetAsDefaultScreen(
    onSetDefault: () -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 32.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = stringResource(R.string.onboarding_title),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
        )

        Text(
            text = stringResource(R.string.onboarding_body),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
            modifier = Modifier.padding(top = 24.dp),
        )

        TextButton(
            onClick = onSetDefault,
            modifier = Modifier.padding(top = 40.dp),
        ) {
            Text(stringResource(R.string.onboarding_set_default), style = AppListItemStyle)
        }

        TextButton(onClick = onSkip) {
            Text(
                text = stringResource(R.string.onboarding_later),
                style = AppListItemStyle,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f),
            )
        }
    }
}
