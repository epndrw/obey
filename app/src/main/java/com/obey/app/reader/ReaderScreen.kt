package com.obey.app.reader

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.obey.app.R
import com.obey.app.data.reader.ChapterContent
import com.obey.app.data.verse.ChapterVerse
import kotlin.math.abs

/** Base reading size; the text-size control scales this. */
private const val BASE_TEXT_SP = 18f
private const val LINE_HEIGHT_MULTIPLIER = 1.7f
private val READING_MARGIN = 28.dp

/**
 * Full-chapter reader.
 *
 * Serif, generous leading and wide margins: this screen is for actually reading,
 * not scanning, and the typography is the feature.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ReaderScreen(
    content: ChapterContent,
    focusedVerse: Int?,
    textScale: Float,
    savedVerseIds: Set<String>,
    translation: String,
    onVerseLongClick: (ChapterVerse) -> Unit,
    onPreviousChapter: () -> Unit,
    onNextChapter: () -> Unit,
    onOpenPicker: () -> Unit,
    onCycleTranslation: () -> Unit,
    onTextScaleChange: (Float) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()

    // Land on the tapped verse rather than the top of the chapter.
    LaunchedEffect(content.bookNumber, content.chapter, focusedVerse) {
        val index = focusedVerse?.let { verse ->
            content.verses.indexOfFirst { it.number == verse }
        } ?: -1
        if (index >= 0) listState.scrollToItem(index)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            // Horizontal-only drag detection, so it never fights the vertical
            // scroll of the chapter itself.
            .pointerInput(content.bookNumber, content.chapter) {
                var total = 0f
                detectHorizontalDragGestures(
                    onDragEnd = {
                        if (abs(total) > SWIPE_THRESHOLD_PX) {
                            if (total < 0) onNextChapter() else onPreviousChapter()
                        }
                        total = 0f
                    },
                ) { _, dragAmount -> total += dragAmount }
            },
    ) {
        ReaderTopBar(
            title = "${content.bookName} ${content.chapter}",
            translation = translation,
            onOpenPicker = onOpenPicker,
            onCycleTranslation = onCycleTranslation,
            onTextScaleChange = onTextScaleChange,
            currentScale = textScale,
            onClose = onClose,
        )

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = READING_MARGIN,
                end = READING_MARGIN,
                top = 8.dp,
                bottom = 96.dp,
            ),
        ) {
            items(content.verses, key = { it.number }) { verse ->
                VerseParagraph(
                    verse = verse,
                    highlighted = verse.number == focusedVerse,
                    saved = "${ReaderViewModel.bookOsis(content.bookNumber)}." +
                        "${content.chapter}.${verse.number}" in savedVerseIds,
                    textScale = textScale,
                    onLongClick = { onVerseLongClick(verse) },
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VerseParagraph(
    verse: ChapterVerse,
    highlighted: Boolean,
    saved: Boolean,
    textScale: Float,
    onLongClick: () -> Unit,
) {
    val onBackground = MaterialTheme.colorScheme.onBackground
    val size = (BASE_TEXT_SP * textScale).sp

    // Verse number is inline and quiet: part of the paragraph flow rather than a
    // separate column, so the text reads as prose.
    val annotated = buildAnnotatedString {
        withStyle(
            SpanStyle(
                fontSize = size * 0.65f,
                color = onBackground.copy(alpha = 0.4f),
                fontWeight = FontWeight.Normal,
            ),
        ) {
            append("${verse.number}  ")
        }
        append(verse.text)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (highlighted) {
                    onBackground.copy(alpha = 0.07f)
                } else {
                    androidx.compose.ui.graphics.Color.Transparent
                },
            )
            .combinedClickable(onClick = {}, onLongClick = onLongClick)
            .padding(vertical = 6.dp, horizontal = if (highlighted) 8.dp else 0.dp),
    ) {
        Text(
            text = annotated,
            style = TextStyle(
                fontFamily = FontFamily.Serif,
                fontSize = size,
                lineHeight = size * LINE_HEIGHT_MULTIPLIER,
                fontWeight = FontWeight.Normal,
            ),
            color = onBackground.copy(alpha = if (saved) 1f else 0.92f),
        )
    }
}

@Composable
private fun ReaderTopBar(
    title: String,
    translation: String,
    currentScale: Float,
    onOpenPicker: () -> Unit,
    onCycleTranslation: () -> Unit,
    onTextScaleChange: (Float) -> Unit,
    onClose: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        TextButton(onClick = onOpenPicker) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onCycleTranslation) {
                Text(text = translation, style = MaterialTheme.typography.labelLarge)
            }
            TextButton(
                onClick = { onTextScaleChange((currentScale - 0.1f).coerceAtLeast(0.8f)) },
            ) { Text("A", fontSize = 13.sp) }
            TextButton(
                onClick = { onTextScaleChange((currentScale + 0.1f).coerceAtMost(1.6f)) },
            ) { Text("A", fontSize = 19.sp) }
            TextButton(onClick = onClose) {
                Text(stringResource(R.string.reader_close))
            }
        }
    }
}

private const val SWIPE_THRESHOLD_PX = 120f
