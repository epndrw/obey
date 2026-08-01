package com.obey.app.settings

import android.content.Context
import android.content.Intent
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.obey.app.R
import com.obey.app.theme.ClockStyle
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Clock format.
 *
 * One setting, shown with a live preview: the point of a format switch is
 * seeing the result, not reading a label describing it.
 */
@Composable
fun ClockScreen(
    use24Hour: Boolean,
    onUse24HourChange: (Boolean) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val locale = LocalConfiguration.current.locales[0]
    val preview = LocalDateTime.now()
        .format(DateTimeFormatter.ofPattern(if (use24Hour) "HH:mm" else "h:mm a", locale))

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp),
    ) {
        Text(
            text = stringResource(R.string.clock_title),
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(top = 24.dp, bottom = 24.dp),
        )

        Text(text = preview, style = ClockStyle, color = MaterialTheme.colorScheme.onBackground)

        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 32.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.clock_24_hour),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
            )
            Switch(checked = use24Hour, onCheckedChange = onUse24HourChange)
        }

        TextButton(onClick = onClose, modifier = Modifier.padding(vertical = 32.dp)) {
            Text(stringResource(R.string.settings_close))
        }
    }
}

/**
 * Community.
 *
 * Obey has no server and no account, so "community" here means the things a
 * user can genuinely do from an offline launcher: pass it on, and write to the
 * people who make it. Every action hands off to an app the user already has —
 * nothing is collected, and nothing is sent without them pressing send.
 */
@Composable
fun CommunityScreen(
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val shareText = stringResource(R.string.community_share_text)

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp),
    ) {
        Text(
            text = stringResource(R.string.community_title),
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(top = 24.dp, bottom = 8.dp),
        )
        Text(
            text = stringResource(R.string.community_intro),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
            modifier = Modifier.padding(bottom = 16.dp),
        )

        TextButton(onClick = { shareApp(context, shareText) }) {
            Text(stringResource(R.string.community_invite))
        }
        TextButton(onClick = { email(context, R.string.community_feedback_subject) }) {
            Text(stringResource(R.string.community_feedback))
        }
        TextButton(onClick = { email(context, R.string.community_verse_subject) }) {
            Text(stringResource(R.string.community_suggest_verse))
        }

        TextButton(onClick = onClose, modifier = Modifier.padding(vertical = 32.dp)) {
            Text(stringResource(R.string.settings_close))
        }
    }
}

private fun shareApp(context: Context, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    runCatching {
        context.startActivity(
            Intent.createChooser(intent, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

/**
 * Opens the user's mail app with the subject filled in. ACTION_SENDTO with a
 * mailto: URI so only mail apps match — a plain ACTION_SEND would offer every
 * messenger on the device for something that has to reach an inbox.
 */
private fun email(context: Context, subjectRes: Int) {
    val intent = Intent(Intent.ACTION_SENDTO, "mailto:$SUPPORT_ADDRESS".toUri()).apply {
        putExtra(Intent.EXTRA_SUBJECT, context.getString(subjectRes))
    }
    runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

/**
 * PLACEHOLDER — replace with the real inbox before release. Mail sent here goes
 * nowhere; it is a stand-in so the button is wired end to end.
 */
private const val SUPPORT_ADDRESS = "hello@example.com"
