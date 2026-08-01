package com.obey.app.reader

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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import com.obey.app.data.reader.VerseFolder
import com.obey.app.R
import com.obey.app.data.reader.SavedVerse
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Saved verses: newest first, grouped by month.
 *
 * Search runs through the Bible's FTS index rather than a substring scan, so it
 * finds verses by meaning-adjacent words, not just literal matches.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavedVersesScreen(
    verses: List<SavedVerse>,
    query: String,
    folders: List<VerseFolder>,
    selectedFolder: Long?,
    onQueryChange: (String) -> Unit,
    onOpen: (SavedVerse) -> Unit,
    onDelete: (SavedVerse) -> Unit,
    onNoteChange: (SavedVerse, String) -> Unit,
    onSelectFolder: (Long?) -> Unit,
    onCreateFolder: (String) -> Unit,
    onRenameFolder: (Long, String) -> Unit,
    onDeleteFolder: (Long) -> Unit,
    onMoveToFolder: (SavedVerse, Long?) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Long-press opens this rather than a delete button sitting on every row:
    // deleting something you chose to keep should take a deliberate second act.
    var actionTarget by remember { mutableStateOf<SavedVerse?>(null) }
    var namingFolder by remember { mutableStateOf(false) }
    var renamingFolder by remember { mutableStateOf<VerseFolder?>(null) }

    actionTarget?.let { target ->
        SavedVerseActionsSheet(
            verse = target,
            folders = folders,
            onDismiss = { actionTarget = null },
            onDelete = { actionTarget = null; onDelete(target) },
            onMove = { folderId -> actionTarget = null; onMoveToFolder(target, folderId) },
        )
    }

    if (namingFolder) {
        FolderNameDialog(
            initial = "",
            titleRes = R.string.folder_new,
            onDismiss = { namingFolder = false },
            onConfirm = { name -> namingFolder = false; onCreateFolder(name) },
        )
    }

    renamingFolder?.let { folder ->
        FolderNameDialog(
            initial = folder.name,
            titleRes = R.string.folder_rename,
            onDismiss = { renamingFolder = null },
            onConfirm = { name -> renamingFolder = null; onRenameFolder(folder.id, name) },
        )
    }
    // Via LocalConfiguration, not Locale.getDefault(): the static read isn't
    // observable, so month headers would go stale on a language change.
    val locale = LocalConfiguration.current.locales[0]
    val monthFormatter = remember(locale) {
        DateTimeFormatter.ofPattern("LLLL yyyy", locale)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 24.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.saved_title),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onClose) { Text(stringResource(R.string.settings_close)) }
        }

        TextField(
            value = query,
            onValueChange = onQueryChange,
            singleLine = true,
            placeholder = { Text(stringResource(R.string.saved_search_hint)) },
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
            ),
            modifier = Modifier.fillMaxWidth(),
        )

        FolderChips(
            folders = folders,
            selected = selectedFolder,
            onSelect = onSelectFolder,
            onNew = { namingFolder = true },
            onRename = { renamingFolder = it },
            onDelete = onDeleteFolder,
        )

        if (verses.isEmpty()) {
            Text(
                text = stringResource(R.string.saved_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.55f),
                modifier = Modifier.padding(top = 24.dp),
            )
            return@Column
        }

        // Already newest-first from the repository, so grouping preserves order.
        val grouped = verses.groupBy { verse ->
            Instant.ofEpochMilli(verse.savedAt)
                .atZone(ZoneId.systemDefault())
                .toLocalDate()
                .withDayOfMonth(1)
        }

        LazyColumn(modifier = Modifier.fillMaxSize().navigationBarsPadding()) {
            grouped.forEach { (month, monthVerses) ->
                item(key = "header-$month") {
                    Text(
                        text = month.format(monthFormatter).uppercase(locale),
                        style = MaterialTheme.typography.labelMedium,
                        letterSpacing = 2.sp,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.45f),
                        modifier = Modifier.padding(top = 24.dp, bottom = 8.dp),
                    )
                }

                items(monthVerses, key = { it.verseId }) { verse ->
                    SavedVerseRow(
                        verse = verse,
                        onOpen = { onOpen(verse) },
                        onLongPress = { actionTarget = verse },
                        onNoteChange = { onNoteChange(verse, it) },
                    )
                }
            }
        }
    }
}

@Composable
private fun SavedVerseRow(
    verse: SavedVerse,
    onOpen: () -> Unit,
    onLongPress: () -> Unit,
    onNoteChange: (String) -> Unit,
) {
    var editingNote by remember(verse.verseId) { mutableStateOf(false) }
    var noteDraft by remember(verse.verseId) { mutableStateOf(verse.note.orEmpty()) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onOpen, onLongClick = onLongPress)
            .padding(vertical = 12.dp),
    ) {
        Text(
            text = verse.text,
            style = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Serif),
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 4,
        )
        Text(
            text = verse.reference.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            letterSpacing = 1.5.sp,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f),
            modifier = Modifier.padding(top = 6.dp),
        )

        if (editingNote) {
            TextField(
                value = noteDraft,
                onValueChange = { noteDraft = it },
                placeholder = { Text(stringResource(R.string.saved_note_hint)) },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
            TextButton(onClick = {
                editingNote = false
                onNoteChange(noteDraft)
            }) { Text(stringResource(R.string.action_save)) }
        } else {
            Text(
                text = verse.note?.takeIf { it.isNotBlank() }
                    ?: stringResource(R.string.saved_note_hint),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = if (verse.note.isNullOrBlank()) FontWeight.Normal else FontWeight.Medium,
                color = MaterialTheme.colorScheme.onBackground.copy(
                    alpha = if (verse.note.isNullOrBlank()) 0.35f else 0.7f,
                ),
                modifier = Modifier
                    .padding(top = 8.dp)
                    .clickable { editingNote = true },
            )
        }
    }
}


/** Filter chips: All, then each folder. Long-press a folder to rename or delete it. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FolderChips(
    folders: List<VerseFolder>,
    selected: Long?,
    onSelect: (Long?) -> Unit,
    onNew: () -> Unit,
    onRename: (VerseFolder) -> Unit,
    onDelete: (Long) -> Unit,
) {
    var menuFor by remember { mutableStateOf<VerseFolder?>(null) }

    menuFor?.let { folder ->
        AlertDialog(
            onDismissRequest = { menuFor = null },
            title = { Text(folder.name) },
            text = { Text(stringResource(R.string.folder_delete_keeps_verses)) },
            confirmButton = {
                TextButton(onClick = { menuFor = null; onDelete(folder.id) }) {
                    Text(stringResource(R.string.folder_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { val f = folder; menuFor = null; onRename(f) }) {
                    Text(stringResource(R.string.folder_rename))
                }
            },
        )
    }

    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
    ) {
        item {
            FilterChip(
                selected = selected == null,
                onClick = { onSelect(null) },
                label = { Text(stringResource(R.string.folder_all)) },
            )
        }
        items(folders, key = { it.id }) { folder ->
            FilterChip(
                selected = selected == folder.id,
                onClick = { onSelect(folder.id) },
                label = { Text("${folder.name} · ${folder.count}") },
                modifier = Modifier.combinedClickable(
                    onClick = { onSelect(folder.id) },
                    onLongClick = { menuFor = folder },
                ),
            )
        }
        item {
            FilterChip(
                selected = false,
                onClick = onNew,
                label = { Text(stringResource(R.string.folder_new)) },
            )
        }
    }
}

/** Delete, or file into a folder. Reached by long-pressing a saved verse. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SavedVerseActionsSheet(
    verse: SavedVerse,
    folders: List<VerseFolder>,
    onDismiss: () -> Unit,
    onDelete: () -> Unit,
    onMove: (Long?) -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
            Text(
                text = verse.reference,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
            )

            if (verse.folderId != null) {
                SheetRowAction(stringResource(R.string.folder_remove_from)) { onMove(null) }
            }
            folders.filter { it.id != verse.folderId }.forEach { folder ->
                SheetRowAction(stringResource(R.string.folder_move_to, folder.name)) {
                    onMove(folder.id)
                }
            }

            SheetRowAction(stringResource(R.string.saved_delete), onDelete)
        }
    }
}

@Composable
private fun SheetRowAction(label: String, onClick: () -> Unit) {
    Text(
        text = label,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 16.dp),
    )
}

@Composable
private fun FolderNameDialog(
    initial: String,
    titleRes: Int,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var name by remember { mutableStateOf(initial) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(titleRes)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                label = { Text(stringResource(R.string.folder_name)) },
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name) }, enabled = name.isNotBlank()) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}
