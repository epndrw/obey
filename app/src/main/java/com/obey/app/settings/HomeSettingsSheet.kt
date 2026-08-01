package com.obey.app.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.obey.app.R
import com.obey.app.theme.SheetCaptionStyle
import com.obey.app.theme.SheetRowStyle

/** Every action the home settings sheet can raise. */
data class HomeSheetActions(
    val onOpenBible: () -> Unit,
    val onOpenSaved: () -> Unit,
    val onOpenBackgrounds: () -> Unit,
    val onOpenQuoteThemes: () -> Unit,
    val onOpenBlocking: () -> Unit,
    val onOpenClock: () -> Unit,
    val onOpenLanguage: () -> Unit,
    val onOpenSettings: () -> Unit,
    val onOpenCommunity: () -> Unit,
    val onSwitchLauncher: () -> Unit,
    val onCalendarChange: (Boolean) -> Unit,
    val onBatteryChange: (Boolean) -> Unit,
)

data class HomeSheetState(
    val calendarEnabled: Boolean,
    val batteryEnabled: Boolean,
)

/**
 * The home settings sheet.
 *
 * Slides up from the bottom over two thirds of the screen and is dismissed by
 * dragging it back down, which is what ModalBottomSheet already does — so the
 * gesture is the platform's, not a bespoke one that would feel subtly wrong.
 *
 * Bible sits at the top because it is the reason the app exists; everything
 * below it is configuration.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeSettingsSheet(
    state: HomeSheetState,
    actions: HomeSheetActions,
    sheetState: SheetState,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                // Two thirds of the screen, sized on the CONTENT rather than on
                // the sheet itself. Constraining ModalBottomSheet directly left
                // it anchored to the top of the screen instead of rising from
                // the bottom, which is the opposite of what a bottom sheet is.
                .fillMaxHeight(0.67f)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 24.dp),
        ) {
            SheetRow(
                label = stringResource(R.string.sheet_bible),
                emphasised = true,
                onClick = actions.onOpenBible,
            )
            SheetRow(
                label = stringResource(R.string.sheet_saved),
                caption = stringResource(R.string.sheet_saved_caption),
                onClick = actions.onOpenSaved,
            )

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 12.dp),
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f),
            )

            SheetRow(
                label = stringResource(R.string.sheet_background),
                caption = stringResource(R.string.sheet_background_caption),
                onClick = actions.onOpenBackgrounds,
            )
            SheetRow(
                label = stringResource(R.string.sheet_quote_theme),
                caption = stringResource(R.string.sheet_quote_theme_caption),
                onClick = actions.onOpenQuoteThemes,
            )
            SheetRow(
                label = stringResource(R.string.sheet_blocking),
                caption = stringResource(R.string.sheet_blocking_caption),
                onClick = actions.onOpenBlocking,
            )
            SheetRow(
                label = stringResource(R.string.sheet_clock),
                onClick = actions.onOpenClock,
            )
            SheetRow(
                label = stringResource(R.string.sheet_language),
                onClick = actions.onOpenLanguage,
            )

            SheetToggle(
                label = stringResource(R.string.sheet_calendar),
                caption = stringResource(R.string.sheet_calendar_caption),
                checked = state.calendarEnabled,
                onCheckedChange = actions.onCalendarChange,
            )
            SheetToggle(
                label = stringResource(R.string.sheet_battery),
                checked = state.batteryEnabled,
                onCheckedChange = actions.onBatteryChange,
            )

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 12.dp),
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f),
            )

            SheetRow(
                label = stringResource(R.string.sheet_settings),
                onClick = actions.onOpenSettings,
            )
            SheetRow(
                label = stringResource(R.string.sheet_community),
                onClick = actions.onOpenCommunity,
            )

            Spacer(Modifier.height(16.dp))

            // Red, and last. Leaving must be obvious and easy to find, not
            // buried three screens deep.
            Text(
                text = stringResource(R.string.sheet_switch_launcher),
                style = SheetRowStyle.copy(fontWeight = FontWeight.SemiBold),
                color = Color(0xFFD9534F),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = actions.onSwitchLauncher)
                    .padding(vertical = 18.dp),
            )

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SheetRow(
    label: String,
    onClick: () -> Unit,
    caption: String? = null,
    emphasised: Boolean = false,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp),
    ) {
        Text(
            text = label,
            style = SheetRowStyle.copy(
                fontWeight = if (emphasised) FontWeight.Bold else FontWeight.Medium,
            ),
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (caption != null) {
            Text(
                text = caption,
                style = SheetCaptionStyle,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            )
        }
    }
}

@Composable
private fun SheetToggle(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    caption: String? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
            Text(
                text = label,
                style = SheetRowStyle,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (caption != null) {
                Text(
                    text = caption,
                    style = SheetCaptionStyle,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                )
            }
        }
        Box { Switch(checked = checked, onCheckedChange = onCheckedChange) }
    }
}
