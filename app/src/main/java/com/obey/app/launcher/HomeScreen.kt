package com.obey.app.launcher

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.obey.app.R
import com.obey.app.data.apps.AppItem
import com.obey.app.data.calendar.AgendaEvent
import com.obey.app.data.verse.DisplayVerse
import com.obey.app.theme.AppListItemStyle
import com.obey.app.theme.ClockStyle
import com.obey.app.theme.StatusLineStyle
import com.obey.app.theme.VerseReferenceStyle
import com.obey.app.theme.VerseTextStyle
import com.obey.app.theme.legibility.LegibilityPlan
import com.obey.app.theme.legibility.TextTone
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as JavaTextStyle
import java.util.Locale

private val EDGE_MARGIN = 26.dp

/** Nudges the whole surface right, and lifts it, as a share of the screen. */
private const val SHIFT_RIGHT_FRACTION = 0.05f
private const val LIFT_UP_FRACTION = 0.05f

/** Gap above the clock before the lift is subtracted. */
private val TOP_SPACE = 48.dp

/** Six fixed positions, so the layout never reflows as apps are added. */
const val APP_SLOT_COUNT = 6

/**
 * Lay favourites out by their stored position.
 *
 * Position is read from favouriteOrder rather than from list order, so a gap in
 * the middle stays a gap: an app in slot 5 must not slide up to slot 1 just
 * because slot 1 is empty. Out-of-range or duplicate orders are dropped rather
 * than shuffled somewhere arbitrary.
 */
fun slotsFrom(favourites: List<AppItem>): List<AppItem?> {
    val byOrder = favourites
        .filter { it.favouriteOrder in 0 until APP_SLOT_COUNT }
        .associateBy { it.favouriteOrder }
    return List(APP_SLOT_COUNT) { byOrder[it] }
}

/**
 * The home surface.
 *
 * Reading order top to bottom: clock, the small day/date/battery line, the
 * verse, then the app slots. That ordering is the design — the verse sits above
 * the apps so it is read before anything is opened, rather than being a footer
 * the eye skips.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun IdleHome(
    now: LocalDateTime,
    batteryPercent: Int?,
    use24Hour: Boolean,
    nextEvent: AgendaEvent?,
    slots: List<AppItem?>,
    verse: DisplayVerse?,
    legibility: LegibilityPlan,
    onAppClick: (AppItem) -> Unit,
    onAppLongClick: (AppItem) -> Unit,
    onEmptySlotClick: (Int) -> Unit,
    onVerseClick: () -> Unit,
    onVerseLongClick: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // One tone for the whole surface, taken from the background. Without this
    // the app names stay near-black over a dark photo and disappear.
    val tint = if (legibility.tone == TextTone.DARK) Color(0xFF0A0A0A) else Color.White
    val shadow = if (!legibility.needsHalo) {
        null
    } else {
        Shadow(
            color = (if (legibility.tone == TextTone.DARK) Color.White else Color.Black)
                .copy(alpha = 0.55f),
            offset = Offset(0f, 2f),
            blurRadius = 12f,
        )
    }

    // Proportional rather than a fixed dp so the shift looks the same on a
    // small phone and a tablet.
    val configuration = LocalConfiguration.current
    val shiftRight = configuration.screenWidthDp.dp * SHIFT_RIGHT_FRACTION
    val liftUp = configuration.screenHeightDp.dp * LIFT_UP_FRACTION

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            // Long-pressing anywhere empty opens settings. Placed on the column
            // itself so the gaps between slots count as "empty", which is what
            // makes the gesture discoverable rather than a hidden hotspot.
            .combinedClickable(
                // No ripple: a full-screen flash on every stray tap would be
                // louder than anything else on this surface.
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
                onLongClick = onOpenSettings,
            )
            // Everything on this screen is left-aligned to one edge, so
            // widening that one margin moves the lot without disturbing the
            // alignment between them.
            .padding(start = EDGE_MARGIN + shiftRight, end = EDGE_MARGIN),
    ) {
        Spacer(Modifier.height((TOP_SPACE - liftUp).coerceAtLeast(0.dp)))

        ClockBlock(
            now = now,
            batteryPercent = batteryPercent,
            use24Hour = use24Hour,
            nextEvent = nextEvent,
            tint = tint,
            shadow = shadow,
        )

        Spacer(Modifier.height(44.dp))

        VerseBlock(
            verse = verse,
            tint = tint,
            shadow = shadow,
            onClick = onVerseClick,
            onLongClick = onVerseLongClick,
        )

        Spacer(Modifier.height(52.dp))

        AppSlots(
            slots = slots,
            tint = tint,
            shadow = shadow,
            onAppClick = onAppClick,
            onAppLongClick = onAppLongClick,
            onEmptySlotClick = onEmptySlotClick,
            onOpenSettings = onOpenSettings,
        )
    }
}

/**
 * The active locale, read observably.
 *
 * Locale.getDefault() is a plain static read that Compose cannot see change, so
 * a language switch would leave a stale day name on screen.
 */
@Composable
private fun currentLocale(): Locale = LocalConfiguration.current.locales[0]

@Composable
private fun ClockBlock(
    now: LocalDateTime,
    batteryPercent: Int?,
    use24Hour: Boolean,
    nextEvent: AgendaEvent?,
    tint: Color,
    shadow: Shadow?,
) {
    val locale = currentLocale()
    val pattern = if (use24Hour) "HH:mm" else "h:mm"
    val time = now.format(DateTimeFormatter.ofPattern(pattern, locale))
    val day = now.dayOfWeek.getDisplayName(JavaTextStyle.SHORT, locale).lowercase(locale)
    val date = now.format(DateTimeFormatter.ofPattern("d MMM", locale)).lowercase(locale)

    // Built from parts, so switching the battery off removes the item instead
    // of leaving a dangling separator.
    val status = listOfNotNull(day, date, batteryPercent?.let { "$it%" }).joinToString(", ")

    Column {
        Text(
            text = time,
            style = ClockStyle.copy(shadow = shadow),
            color = tint,
        )
        Text(
            text = status,
            style = StatusLineStyle.copy(shadow = shadow),
            color = tint.copy(alpha = 0.75f),
            modifier = Modifier.padding(top = 2.dp),
        )
        if (nextEvent != null) {
            val whenLabel = if (nextEvent.allDay) {
                stringResource(R.string.agenda_all_day)
            } else {
                nextEvent.start.format(DateTimeFormatter.ofPattern(pattern, locale))
            }
            Text(
                text = "$whenLabel  ${nextEvent.title}",
                style = StatusLineStyle.copy(shadow = shadow),
                color = tint.copy(alpha = 0.75f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VerseBlock(
    verse: DisplayVerse?,
    tint: Color,
    shadow: Shadow?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    if (verse == null) return

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        Text(
            text = verse.text,
            style = VerseTextStyle.copy(shadow = shadow),
            color = tint,
            // Must stay in step with VerseTrimmer.DEFAULT_BUDGET: the trimmer
            // cuts at a sentence or clause, maxLines cuts mid-word, and
            // whichever is tighter is the one the reader sees.
            maxLines = 6,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = verse.reference,
            style = VerseReferenceStyle.copy(shadow = shadow),
            color = tint.copy(alpha = 0.6f),
            modifier = Modifier.padding(top = 10.dp),
        )
    }
}

@Composable
private fun AppSlots(
    slots: List<AppItem?>,
    tint: Color,
    shadow: Shadow?,
    onAppClick: (AppItem) -> Unit,
    onAppLongClick: (AppItem) -> Unit,
    onEmptySlotClick: (Int) -> Unit,
    onOpenSettings: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        // Always exactly six rows. An empty one is still a row, so filling a
        // slot never shifts the ones below it.
        repeat(APP_SLOT_COUNT) { index ->
            val app = slots.getOrNull(index)
            if (app == null) {
                EmptySlot(
                    tint = tint,
                    shadow = shadow,
                    onClick = { onEmptySlotClick(index) },
                    // Long-press keeps meaning "settings" everywhere on this
                    // screen, including on a placeholder.
                    onLongClick = onOpenSettings,
                )
            } else {
                AppRow(
                    app = app,
                    tint = tint,
                    shadow = shadow,
                    onClick = { onAppClick(app) },
                    onLongClick = { onAppLongClick(app) },
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EmptySlot(
    tint: Color,
    shadow: Shadow?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = stringResource(R.string.slot_empty),
            style = AppListItemStyle.copy(shadow = shadow),
            // Dimmed so six placeholders read as an invitation, not as clutter.
            color = tint.copy(alpha = 0.30f),
        )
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
    tint: Color = Color.Unspecified,
    shadow: Shadow? = null,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = app.displayLabel,
            style = AppListItemStyle.copy(shadow = shadow),
            color = if (tint == Color.Unspecified) {
                MaterialTheme.colorScheme.onBackground
            } else {
                tint
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
