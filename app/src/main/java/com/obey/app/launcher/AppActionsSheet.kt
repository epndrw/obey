package com.obey.app.launcher

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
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
import com.obey.app.data.apps.AppItem
import com.obey.app.theme.AppListItemStyle

/**
 * Long-press menu for an app entry.
 *
 * Actions here write straight through to Room, so a rename or hide applies
 * everywhere at once — home, drawer and search — because all three read the same
 * flow.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppActionsSheet(
    app: AppItem,
    onDismiss: () -> Unit,
    onChange: () -> Unit,
    onRename: (String?) -> Unit,
    onHide: (Boolean) -> Unit,
    onFavourite: (Boolean) -> Unit,
    onAppInfo: () -> Unit,
    onUninstall: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState()
    var renaming by remember { mutableStateOf(false) }

    if (renaming) {
        RenameDialog(
            app = app,
            onDismiss = { renaming = false },
            onConfirm = { newLabel ->
                renaming = false
                onRename(newLabel)
            },
        )
        return
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
            Text(
                text = app.displayLabel,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
            )

            // First, because swapping what sits in a slot is the commonest
            // reason to long-press a home entry at all.
            if (app.isFavourite) SheetAction(R.string.action_change, onChange)

            SheetAction(R.string.action_rename) { renaming = true }

            if (app.isFavourite) {
                SheetAction(R.string.action_remove_favourite) { onFavourite(false) }
            } else {
                SheetAction(R.string.action_add_favourite) { onFavourite(true) }
            }

            SheetAction(
                if (app.isHidden) R.string.action_unhide else R.string.action_hide,
            ) { onHide(!app.isHidden) }

            SheetAction(R.string.action_app_info, onAppInfo)
            SheetAction(R.string.action_uninstall, onUninstall)
        }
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

@Composable
private fun RenameDialog(
    app: AppItem,
    onDismiss: () -> Unit,
    onConfirm: (String?) -> Unit,
) {
    var text by remember { mutableStateOf(app.displayLabel) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.rename_title)) },
        text = {
            TextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text) }) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            Column {
                // Passing null clears the override and restores the system label.
                TextButton(onClick = { onConfirm(null) }) {
                    Text(stringResource(R.string.rename_reset))
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        },
    )
}
