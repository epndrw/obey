package com.obey.app.launcher

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.obey.app.R
import com.obey.app.data.apps.AppItem
import com.obey.app.data.verse.DisplayVerse
import com.obey.app.data.weather.Temperature
import com.obey.app.theme.legibility.LegibilityPlan
import com.obey.app.verse.VerseBlock
import com.obey.app.theme.AppListItemStyle
import com.obey.app.theme.OverlayLineStyle
import com.obey.app.theme.WordmarkStyle
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as JavaTextStyle
import java.util.Locale

private val HORIZONTAL_MARGIN = 24.dp

/** ~48dp rhythm between app entries, which is also a proper touch target. */
private val APP_ROW_HEIGHT = 48.dp

/** See DayWordmark: keeps the overlaid status line legible. */
private const val WORDMARK_ALPHA = 0.45f

/**
 * The idle home surface: three equal thirds.
 *
 *  1. wordmark with the status line struck across it
 *  2. the favourites list
 *  3. deliberately empty — reserved for the verse
 */
@Composable
@OptIn(ExperimentalFoundationApi::class)
fun IdleHome(
    now: LocalDateTime,
    temperature: Temperature?,
    favourites: List<AppItem>,
    verse: DisplayVerse?,
    legibility: LegibilityPlan,
    onAppClick: (AppItem) -> Unit,
    onAppLongClick: (AppItem) -> Unit,
    onVerseClick: () -> Unit,
    onVerseLongClick: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .statusBarsPadding()
                // Long-pressing the wordmark is the way into settings. Chosen
                // because it collides with none of the five home gestures.
                .combinedClickable(
                    onClick = {},
                    onLongClick = onOpenSettings,
                )
                .padding(horizontal = HORIZONTAL_MARGIN),
            contentAlignment = Alignment.Center,
        ) {
            DayWordmark(now = now)
            StatusLine(now = now, temperature = temperature)
        }

        FavouritesColumn(
            favourites = favourites,
            onAppClick = onAppClick,
            onAppLongClick = onAppLongClick,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = HORIZONTAL_MARGIN),
        )

        // The bottom third. VerseBlock owns its own margins and scrim, so no
        // padding here -- the scrim must reach the screen edges.
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            VerseBlock(
                verse = verse,
                plan = legibility,
                onClick = onVerseClick,
                onLongClick = onVerseLongClick,
            )
        }
    }
}

/**
 * The active locale, read observably.
 *
 * Locale.getDefault() is a plain static read: Compose can't see it change, so a
 * language switch would leave a stale day name on screen. LocalConfiguration is
 * observable state, so reading through it recomposes correctly.
 */
@Composable
private fun currentLocale(): Locale = LocalConfiguration.current.locales[0]

/** The oversized, ultra-thin day-of-week mark, e.g. "MON". */
@Composable
private fun DayWordmark(now: LocalDateTime, modifier: Modifier = Modifier) {
    val locale = currentLocale()
    val day = now.dayOfWeek
        .getDisplayName(JavaTextStyle.SHORT, locale)
        .uppercase(locale)

    Text(
        text = day,
        style = WordmarkStyle,
        // Recessive on purpose. The status line is drawn ACROSS the wordmark's
        // middle, and at full strength the two collide: a two-letter
        // abbreviation (Czech "PÁ", German "MI") is narrow, so the centred date
        // lands directly on a letterform and neither reads. Dropping the
        // wordmark to a watermark keeps it the centrepiece by sheer scale while
        // letting 13sp text sit cleanly on top, in every locale.
        color = MaterialTheme.colorScheme.onBackground.copy(alpha = WORDMARK_ALPHA),
        maxLines = 1,
        modifier = modifier,
    )
}

/**
 * "13:50    29 DEC    4°C" laid across the middle of the wordmark.
 *
 * Three equal-weight slots rather than SpaceBetween, so the date stays optically
 * centred on the wordmark even when the temperature is absent — which in v1 it
 * always is.
 */
@Composable
private fun StatusLine(
    now: LocalDateTime,
    temperature: Temperature?,
    modifier: Modifier = Modifier,
) {
    val locale = currentLocale()
    val time = now.format(DateTimeFormatter.ofPattern("HH:mm", locale))
    val date = now.format(DateTimeFormatter.ofPattern("d MMM", locale)).uppercase(locale)
    val onBackground = MaterialTheme.colorScheme.onBackground

    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = time,
            style = OverlayLineStyle,
            color = onBackground,
            textAlign = TextAlign.Start,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = date,
            style = OverlayLineStyle,
            color = onBackground,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        Box(modifier = Modifier.weight(1f)) {
            // Hidden entirely while null: no placeholder dashes.
            if (temperature != null) {
                Text(
                    text = temperature.format(),
                    style = OverlayLineStyle,
                    color = onBackground,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun FavouritesColumn(
    favourites: List<AppItem>,
    onAppClick: (AppItem) -> Unit,
    onAppLongClick: (AppItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.Center) {
        if (favourites.isEmpty()) {
            Text(
                text = stringResource(R.string.home_no_favourites),
                style = AppListItemStyle,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.4f),
            )
            return@Column
        }

        favourites.forEach { app ->
            AppRow(
                app = app,
                onClick = { onAppClick(app) },
                onLongClick = { onAppLongClick(app) },
            )
        }
    }
}

/** A single plain-text app entry. No icon, ever. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppRow(
    app: AppItem,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(APP_ROW_HEIGHT)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = app.displayLabel,
            style = AppListItemStyle,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

