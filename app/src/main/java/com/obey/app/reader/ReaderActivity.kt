package com.obey.app.reader

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import com.obey.app.launcher.AppLocale
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.obey.app.ObeyApplication
import com.obey.app.R
import com.obey.app.data.verse.ChapterVerse
import com.obey.app.theme.ObeyTheme
import com.obey.app.verse.ShareableVerse
import com.obey.app.verse.VerseShare

/**
 * The chapter reader.
 *
 * A separate Activity from the launcher so a notification can deep-link
 * straight to a verse without going through the home surface first.
 */
class ReaderActivity : ComponentActivity() {

    private val viewModel: ReaderViewModel by viewModels {
        ReaderViewModel.factory((application as ObeyApplication).container)
    }

    /** Resources must resolve in the chosen language before anything inflates. */
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocale.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        openFrom(intent)

        setContent {
            ObeyTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    ReaderRoot(viewModel = viewModel, onClose = { finish() })
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openFrom(intent)
    }

    private fun openFrom(intent: Intent) {
        val book = intent.getIntExtra(EXTRA_BOOK, -1)
        val chapter = intent.getIntExtra(EXTRA_CHAPTER, -1)
        val verse = intent.getIntExtra(EXTRA_VERSE, -1).takeIf { it > 0 }

        if (book > 0 && chapter > 0) {
            viewModel.open(book, chapter, verse)
        } else {
            viewModel.openLastOrDefault()
        }
    }

    /**
     * The timer is driven by the Activity lifecycle rather than composition:
     * a recomposition is not a reading session, and onPause is the only
     * reliable "the user stopped looking at this" signal.
     */
    override fun onResume() {
        super.onResume()
        viewModel.onScreenVisible()
    }

    override fun onPause() {
        viewModel.onScreenHidden()
        super.onPause()
    }

    companion object {
        const val EXTRA_BOOK = "book"
        const val EXTRA_CHAPTER = "chapter"
        const val EXTRA_VERSE = "verse"

        fun intent(context: Context, book: Int, chapter: Int, verse: Int?): Intent =
            Intent(context, ReaderActivity::class.java).apply {
                putExtra(EXTRA_BOOK, book)
                putExtra(EXTRA_CHAPTER, chapter)
                verse?.let { putExtra(EXTRA_VERSE, it) }
            }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReaderRoot(viewModel: ReaderViewModel, onClose: () -> Unit) {
    val context = LocalContext.current

    val chapter by viewModel.chapter.collectAsStateWithLifecycle()
    val focusedVerse by viewModel.focusedVerse.collectAsStateWithLifecycle()
    val textScale by viewModel.textScale.collectAsStateWithLifecycle()
    val translation by viewModel.translation.collectAsStateWithLifecycle()
    val translations by viewModel.translations.collectAsStateWithLifecycle()
    val books by viewModel.books.collectAsStateWithLifecycle()
    val savedIds by viewModel.savedVerseIds.collectAsStateWithLifecycle()

    var picking by remember { mutableStateOf(false) }
    var actionVerse by remember { mutableStateOf<ChapterVerse?>(null) }

    val content = chapter ?: return

    if (picking) {
        BookChapterPicker(
            books = books,
            onPick = { book, chapterNumber ->
                picking = false
                viewModel.open(book, chapterNumber, null)
            },
            onDismiss = { picking = false },
        )
    }

    actionVerse?.let { verse ->
        val verseId = viewModel.verseIdFor(content.bookNumber, content.chapter, verse.number)
        ModalBottomSheet(
            onDismissRequest = { actionVerse = null },
            sheetState = rememberModalBottomSheetState(),
        ) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
                Text(
                    text = "${content.bookName} ${content.chapter}:${verse.number}",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
                )
                SheetRow(
                    if (verseId in savedIds) R.string.verse_action_unsave
                    else R.string.verse_action_save,
                ) {
                    viewModel.toggleSave(content.bookNumber, content.chapter, verse.number)
                    actionVerse = null
                }
                SheetRow(R.string.verse_action_share) {
                    VerseShare.share(
                        context,
                        ShareableVerse(
                            reference = "${content.bookName} ${content.chapter}:${verse.number}",
                            text = verse.text,
                        ),
                    )
                    actionVerse = null
                }
                SheetRow(R.string.verse_action_copy) {
                    val clipboard =
                        context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(
                        ClipData.newPlainText(
                            "verse",
                            "${verse.text}\n\n${content.bookName} ${content.chapter}:${verse.number}",
                        ),
                    )
                    Toast.makeText(context, R.string.verse_copied, Toast.LENGTH_SHORT).show()
                    actionVerse = null
                }
            }
        }
    }

    ReaderScreen(
        content = content,
        focusedVerse = focusedVerse,
        textScale = textScale,
        savedVerseIds = savedIds,
        translation = translation,
        onVerseLongClick = { actionVerse = it },
        onPreviousChapter = viewModel::previousChapter,
        onNextChapter = viewModel::nextChapter,
        onOpenPicker = { picking = true },
        onCycleTranslation = {
            // One bundled translation today; cycling is future-proofing so the
            // control exists and behaves once KJV/BSB land.
            val index = translations.indexOf(translation)
            val next = translations.getOrNull(index + 1) ?: translations.firstOrNull()
            next?.let(viewModel::setTranslation)
        },
        onTextScaleChange = viewModel::setTextScale,
        onClose = onClose,
    )
}

@Composable
private fun SheetRow(labelRes: Int, onClick: () -> Unit) {
    Text(
        text = stringResource(labelRes),
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 16.dp),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BookChapterPicker(
    books: List<com.obey.app.data.verse.BibleBook>,
    onPick: (book: Int, chapter: Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var expandedBook by remember { mutableStateOf<Int?>(null) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState()) {
        LazyColumn(Modifier.fillMaxWidth().navigationBarsPadding()) {
            items(books, key = { it.number }) { book ->
                Column {
                    Text(
                        text = book.name,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                expandedBook = if (expandedBook == book.number) null else book.number
                            }
                            .padding(horizontal = 24.dp, vertical = 12.dp),
                    )
                    if (expandedBook == book.number) {
                        ChapterGrid(book.chapterCount) { onPick(book.number, it) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChapterGrid(chapterCount: Int, onPick: (Int) -> Unit) {
    // Simple wrap of numbers rather than a nested scrollable grid, which would
    // fight the parent list's scrolling.
    androidx.compose.foundation.layout.FlowRow(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp),
    ) {
        for (chapter in 1..chapterCount) {
            Box(
                modifier = Modifier
                    .clickable { onPick(chapter) }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
                Text(text = "$chapter", style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
