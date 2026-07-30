package com.obey.app.verse

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.obey.app.R
import com.obey.app.data.verse.DisplayVerse
import com.obey.app.launcher.struggleLabel
import com.obey.app.theme.AppListItemStyle

/**
 * Long-press menu for the verse.
 *
 * "Why this verse?" is the interesting one: it reveals the pool and struggle tag
 * that actually produced this verse. Showing the mechanism is what makes the
 * selection feel deliberate instead of random.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VerseActionsSheet(
    verse: DisplayVerse,
    isSaved: Boolean,
    onDismiss: () -> Unit,
    onToggleSave: () -> Unit,
    onShare: () -> Unit,
    onNextVerse: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState()
    var showingReason by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
            Text(
                text = verse.reference,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
            )

            if (showingReason) {
                Text(
                    text = reasonText(verse),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                )
            }

            SheetAction(
                if (isSaved) R.string.verse_action_unsave else R.string.verse_action_save,
                onToggleSave,
            )
            SheetAction(R.string.verse_action_share, onShare)
            SheetAction(R.string.verse_action_next, onNextVerse)
            SheetAction(R.string.verse_action_why) { showingReason = !showingReason }
        }
    }
}

@Composable
private fun reasonText(verse: DisplayVerse): String {
    val poolName = stringResource(
        when (verse.pool) {
            VersePool.STRUGGLE -> R.string.pool_struggle
            VersePool.POPULAR -> R.string.pool_popular
            VersePool.CORE -> R.string.pool_core
        },
    )
    return if (verse.tag != null) {
        stringResource(R.string.verse_why_struggle, poolName, stringResource(struggleLabel(verse.tag)))
    } else {
        stringResource(R.string.verse_why_pool, poolName)
    }
}

@Composable
private fun SheetAction(labelRes: Int, onClick: () -> Unit) {
    Text(
        text = stringResource(labelRes),
        style = AppListItemStyle,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 16.dp),
    )
}
