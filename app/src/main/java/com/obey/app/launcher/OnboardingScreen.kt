package com.obey.app.launcher

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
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
import com.obey.app.theme.AppListItemStyle
import com.obey.app.verse.StruggleTags

/**
 * Four calm screens. No progress bar, no percentages, no "we're personalising
 * your experience" theatre -- the spec is explicit that pressure is the enemy
 * here, so each screen is one idea and every step can be left.
 */
@Composable
fun OnboardingFlow(
    isDefaultLauncher: Boolean,
    onFinish: (struggles: List<String>, themeId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var step by remember { mutableIntStateOf(0) }
    val struggles = remember { mutableStateListOf<String>() }
    var themeId by remember { mutableStateOf("default") }

    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 32.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            when (step) {
                0 -> IntroStep(onNext = { step = 1 })
                1 -> StruggleStep(
                    selected = struggles,
                    onToggle = { tag ->
                        // Tap order IS priority order, so append/remove rather
                        // than treating this as an unordered set.
                        if (tag in struggles) struggles.remove(tag)
                        else if (struggles.size < StruggleTags.MAX_SELECTION) struggles.add(tag)
                    },
                    onNext = { step = 2 },
                )
                2 -> ThemeStep(
                    selected = themeId,
                    onSelect = { themeId = it },
                    onNext = { step = 3 },
                )
                else -> PermissionsStep(
                    isDefaultLauncher = isDefaultLauncher,
                    onDone = { onFinish(struggles.toList(), themeId) },
                )
            }
        }
    }
}

@Composable
private fun IntroStep(onNext: () -> Unit) {
    Text(
        text = stringResource(R.string.onboarding_intro_headline),
        style = MaterialTheme.typography.headlineSmall,
        color = MaterialTheme.colorScheme.onBackground,
    )
    Text(
        text = stringResource(R.string.onboarding_intro_body),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
        modifier = Modifier.padding(top = 20.dp),
    )
    TextButton(onClick = onNext, modifier = Modifier.padding(top = 36.dp)) {
        Text(stringResource(R.string.onboarding_continue), style = AppListItemStyle)
    }
}

@Composable
private fun StruggleStep(
    selected: List<String>,
    onToggle: (String) -> Unit,
    onNext: () -> Unit,
) {
    // Two is enough to alternate between; seven is where the last choice would
    // start coming round too rarely to be worth having picked.
    val complete = selected.size >= StruggleTags.MIN_SELECTION

    Text(
        text = stringResource(R.string.onboarding_struggles_headline),
        style = MaterialTheme.typography.headlineSmall,
        color = MaterialTheme.colorScheme.onBackground,
    )
    Text(
        text = stringResource(R.string.onboarding_struggles_body_v2),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
        modifier = Modifier.padding(top = 8.dp, bottom = 20.dp),
    )

    StruggleTags.ALL.forEach { tag ->
        val position = selected.indexOf(tag)
        StruggleRow(
            label = stringResource(struggleLabel(tag)),
            // Showing the tap number makes the priority ordering visible
            // instead of a hidden side effect.
            position = if (position >= 0) position + 1 else null,
            onClick = { onToggle(tag) },
        )
    }

    TextButton(
        onClick = onNext,
        enabled = complete,
        modifier = Modifier.padding(top = 24.dp),
    ) {
        Text(
            text = if (complete) {
                stringResource(R.string.onboarding_continue)
            } else {
                stringResource(
                    R.string.onboarding_pick_count,
                    selected.size,
                    StruggleTags.MAX_SELECTION,
                )
            },
            style = AppListItemStyle,
        )
    }
}

@Composable
private fun StruggleRow(label: String, position: Int?, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(28.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (position != null) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.size(24.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = position.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.background,
                        )
                    }
                }
            }
        }
        Text(
            text = label,
            style = AppListItemStyle,
            color = MaterialTheme.colorScheme.onBackground.copy(
                alpha = if (position != null) 1f else 0.65f,
            ),
            fontWeight = if (position != null) FontWeight.Medium else FontWeight.Normal,
            modifier = Modifier.padding(start = 12.dp),
        )
    }
}

@Composable
private fun ThemeStep(
    selected: String,
    onSelect: (String) -> Unit,
    onNext: () -> Unit,
) {
    // Stub: the real options arrive with the theme work. Kept in the flow so the
    // step order doesn't shift under the user later.
    val stubThemes = listOf("default" to R.string.theme_default, "ink" to R.string.theme_ink)

    Text(
        text = stringResource(R.string.onboarding_theme_headline),
        style = MaterialTheme.typography.headlineSmall,
        color = MaterialTheme.colorScheme.onBackground,
    )
    Text(
        text = stringResource(R.string.onboarding_theme_body),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
        modifier = Modifier.padding(top = 8.dp, bottom = 16.dp),
    )

    stubThemes.forEach { (id, labelRes) ->
        StruggleRow(
            label = stringResource(labelRes),
            position = if (id == selected) 1 else null,
            onClick = { onSelect(id) },
        )
    }

    TextButton(onClick = onNext, modifier = Modifier.padding(top = 24.dp)) {
        Text(stringResource(R.string.onboarding_continue), style = AppListItemStyle)
    }
}

@Composable
private fun PermissionsStep(
    isDefaultLauncher: Boolean,
    onDone: () -> Unit,
) {
    val context = LocalContext.current

    val roleLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { }
    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { }

    Text(
        text = stringResource(R.string.onboarding_permissions_headline),
        style = MaterialTheme.typography.headlineSmall,
        color = MaterialTheme.colorScheme.onBackground,
    )
    Text(
        text = stringResource(R.string.onboarding_permissions_body),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
        modifier = Modifier.padding(top = 8.dp, bottom = 20.dp),
    )

    PermissionBlock(
        title = stringResource(R.string.permission_home_title),
        reason = stringResource(R.string.permission_home_reason),
        granted = isDefaultLauncher,
        onRequest = { roleLauncher.launch(DefaultLauncher.requestIntent(context)) },
    )

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        PermissionBlock(
            title = stringResource(R.string.permission_notifications_title),
            reason = stringResource(R.string.permission_notifications_reason),
            granted = false,
            onRequest = {
                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            },
        )
    }

    TextButton(onClick = onDone, modifier = Modifier.padding(top = 28.dp)) {
        Text(stringResource(R.string.onboarding_finish), style = AppListItemStyle)
    }
}

@Composable
private fun PermissionBlock(
    title: String,
    reason: String,
    granted: Boolean,
    onRequest: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp)) {
        Text(
            text = title,
            style = AppListItemStyle,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            text = reason,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
            modifier = Modifier.padding(top = 4.dp),
        )
        if (granted) {
            Text(
                text = stringResource(R.string.permission_granted),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.45f),
                modifier = Modifier.padding(top = 6.dp),
            )
        } else {
            TextButton(onClick = onRequest, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
                Text(stringResource(R.string.permission_allow), style = AppListItemStyle)
            }
        }
    }
}

/** Maps a corpus tag to its display string. */
fun struggleLabel(tag: String): Int = when (tag) {
    StruggleTags.LUST_AND_PURITY -> R.string.struggle_lust_and_purity
    StruggleTags.ANXIETY_AND_FEAR -> R.string.struggle_anxiety_and_fear
    StruggleTags.ANGER -> R.string.struggle_anger
    StruggleTags.LONELINESS -> R.string.struggle_loneliness
    StruggleTags.DOUBT -> R.string.struggle_doubt
    StruggleTags.PRIDE -> R.string.struggle_pride
    StruggleTags.LAZINESS_AND_DISCIPLINE -> R.string.struggle_laziness_and_discipline
    StruggleTags.COMPARISON_AND_ENVY -> R.string.struggle_comparison_and_envy
    StruggleTags.ADDICTION -> R.string.struggle_addiction
    StruggleTags.BITTERNESS_AND_FORGIVENESS -> R.string.struggle_bitterness_and_forgiveness
    StruggleTags.GRIEF -> R.string.struggle_grief
    StruggleTags.MONEY_AND_GREED -> R.string.struggle_money_and_greed
    StruggleTags.IDENTITY_AND_PURPOSE -> R.string.struggle_identity_and_purpose
    else -> R.string.struggle_discouragement
}
