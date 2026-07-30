package com.obey.app.verse

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.obey.app.data.verse.DisplayVerse

/**
 * The verse in the bottom third of the home screen.
 *
 * This is the whole point of the product, so it gets the plainest possible
 * treatment: no card, no border, no icon. Just text in the space the design
 * deliberately left empty.
 */
@Composable
fun VerseBlock(
    verse: DisplayVerse?,
    modifier: Modifier = Modifier,
) {
    // Nothing renders while the verse is still loading -- an empty bottom third
    // is the design's resting state, so there is no spinner to show.
    if (verse == null) return

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.Bottom,
    ) {
        Text(
            text = verse.text,
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = 15.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.Light,
            ),
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 6,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = verse.reference.uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 2.sp),
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.45f),
            modifier = Modifier.padding(top = 12.dp),
        )
    }
}
