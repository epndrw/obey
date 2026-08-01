package com.obey.app.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.obey.app.R
import com.obey.app.theme.BackgroundMode
import com.obey.app.theme.ThemeFamily

@Composable
fun AppearanceScreen(
    family: ThemeFamily,
    mode: BackgroundMode,
    availableSlugs: List<String>,
    availableSlugsFor: (ThemeFamily) -> List<String>,
    fixedSlug: String?,
    grayscale: Boolean,
    contrastRatio: Double,
    onFamilyChange: (ThemeFamily) -> Unit,
    onModeChange: (BackgroundMode) -> Unit,
    onFixedSlugChange: (String) -> Unit,
    onGrayscaleChange: (Boolean) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp),
    ) {
        Text(
            text = stringResource(R.string.appearance_title),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(top = 24.dp, bottom = 20.dp),
        )

        Heading(stringResource(R.string.appearance_family))
        // A family with no bundled images would silently fall back to PURE and
        // look broken, so it is not offered at all. nature_illustrated is empty
        // today: public-domain botanical plates are printed on white paper and
        // none of them pass the dark-background bar.
        ThemeFamily.entries.filter { candidate ->
            candidate == ThemeFamily.PURE ||
                candidate == ThemeFamily.MINIMAL_GRAPHIC ||
                availableSlugsFor(candidate).isNotEmpty()
        }.forEach { candidate ->
            OptionRow(
                label = stringResource(familyLabel(candidate)),
                selected = candidate == family,
                onClick = { onFamilyChange(candidate) },
            )
        }

        if (family != ThemeFamily.PURE) {
            Heading(stringResource(R.string.appearance_mode))
            BackgroundMode.entries.forEach { candidate ->
                OptionRow(
                    label = stringResource(modeLabel(candidate)),
                    selected = candidate == mode,
                    onClick = { onModeChange(candidate) },
                )
            }

            if (mode == BackgroundMode.FIXED) {
                Heading(stringResource(R.string.appearance_pick_image))
                if (availableSlugs.isEmpty()) {
                    Text(
                        text = stringResource(R.string.appearance_no_images),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                    )
                } else {
                    availableSlugs.forEach { slug ->
                        OptionRow(
                            label = slug.replace('_', ' '),
                            selected = slug == fixedSlug,
                            onClick = { onFixedSlugChange(slug) },
                        )
                    }
                }
            }

            // Surfacing the measured ratio makes the legibility engine legible
            // in turn -- if it ever regresses, it shows up here rather than as a
            // vague "the verse looks washed out".
            Text(
                text = stringResource(
                    R.string.appearance_contrast,
                    "%.1f".format(contrastRatio),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f),
                modifier = Modifier.padding(top = 16.dp),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 28.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
                Text(
                    text = stringResource(R.string.appearance_grayscale),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = stringResource(R.string.appearance_grayscale_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                )
            }
            Switch(checked = grayscale, onCheckedChange = onGrayscaleChange)
        }

        TextButton(onClick = onClose, modifier = Modifier.padding(vertical = 32.dp)) {
            Text(stringResource(R.string.settings_close))
        }
    }
}

@Composable
private fun Heading(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.padding(top = 24.dp, bottom = 4.dp),
    )
}

@Composable
private fun OptionRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            color = MaterialTheme.colorScheme.onBackground.copy(
                alpha = if (selected) 1f else 0.6f,
            ),
        )
        if (selected) {
            Text(
                text = "·",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }
    }
}

private fun familyLabel(family: ThemeFamily): Int = when (family) {
    ThemeFamily.PURE -> R.string.family_pure
    ThemeFamily.NATURE_PHOTO -> R.string.family_nature_photo
    ThemeFamily.NATURE_ILLUSTRATED -> R.string.family_nature_illustrated
    ThemeFamily.MINIMAL_GRAPHIC -> R.string.family_minimal_graphic
}

private fun modeLabel(mode: BackgroundMode): Int = when (mode) {
    BackgroundMode.DAILY -> R.string.mode_daily
    BackgroundMode.FIXED -> R.string.mode_fixed
}
