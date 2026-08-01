package com.obey.app.verse

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.obey.app.R
import com.obey.app.data.verse.DisplayVerse
import com.obey.app.theme.SheetRowStyle
import com.obey.app.theme.VerseReferenceStyle

/**
 * Long-pressing the verse offers exactly two things: keep it, or send it.
 *
 * Deliberately not the older four-item menu. "Next verse" and "Why this verse?"
 * are interesting but they are not what a long press on a piece of scripture is
 * reaching for, and burying Save behind three siblings made the common action
 * the slowest one.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VerseShareSaveSheet(
    verse: DisplayVerse,
    isSaved: Boolean,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
    onShare: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 8.dp),
        ) {
            Text(
                text = verse.reference,
                style = VerseReferenceStyle,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                modifier = Modifier.padding(bottom = 16.dp),
            )

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SheetAction(
                    label = stringResource(
                        if (isSaved) R.string.verse_action_unsave else R.string.verse_action_save,
                    ),
                    onClick = onSave,
                    modifier = Modifier.weight(1f),
                )
                SheetAction(
                    label = stringResource(R.string.verse_action_share),
                    onClick = onShare,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun SheetAction(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Text(
        text = label,
        style = SheetRowStyle,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
        modifier = modifier
            .clickable(onClick = onClick)
            .padding(vertical = 18.dp),
    )
}
