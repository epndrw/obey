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
import androidx.compose.material3.Slider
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
import com.obey.app.launcher.struggleLabel
import com.obey.app.verse.CooldownWindow
import com.obey.app.verse.PoolWeights
import com.obey.app.verse.RotationInterval
import com.obey.app.verse.StruggleTags
import kotlin.math.roundToInt

/**
 * Pool weights, struggle list, rotation and cooldown.
 *
 * The three sliders are always shown as normalised percentages, so the numbers
 * on screen are the actual probabilities rather than raw slider positions that
 * happen to sum to something else.
 */
@Composable
fun VersePrioritiesScreen(
    weights: PoolWeights,
    struggles: List<String>,
    rotation: RotationInterval,
    cooldown: CooldownWindow,
    perSurfaceCooldown: Boolean,
    onWeightsChange: (PoolWeights) -> Unit,
    onStrugglesChange: (List<String>) -> Unit,
    onRotationChange: (RotationInterval) -> Unit,
    onCooldownChange: (CooldownWindow) -> Unit,
    onPerSurfaceChange: (Boolean) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val normalised = weights.normalised()

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp),
    ) {
        Text(
            text = stringResource(R.string.verse_settings_title),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(top = 24.dp),
        )
        Text(
            text = stringResource(R.string.verse_settings_body),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
            modifier = Modifier.padding(top = 8.dp, bottom = 20.dp),
        )

        WeightSlider(
            label = stringResource(R.string.pool_struggle),
            share = normalised.struggle,
            onChange = { onWeightsChange(weights.copy(struggle = it)) },
        )
        WeightSlider(
            label = stringResource(R.string.pool_popular),
            share = normalised.popular,
            onChange = { onWeightsChange(weights.copy(popular = it)) },
        )
        WeightSlider(
            label = stringResource(R.string.pool_core),
            share = normalised.core,
            onChange = { onWeightsChange(weights.copy(core = it)) },
        )

        SectionHeading(
            title = stringResource(R.string.verse_settings_struggles),
            body = stringResource(R.string.verse_settings_struggles_body),
        )

        StruggleTags.ALL.forEach { tag ->
            val position = struggles.indexOf(tag)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        onStrugglesChange(
                            when {
                                position >= 0 -> struggles - tag
                                struggles.size < StruggleTags.REQUIRED_SELECTION ->
                                    struggles + tag
                                // Full: replace the lowest-priority one.
                                else -> struggles.dropLast(1) + tag
                            },
                        )
                    }
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (position >= 0) "${position + 1}" else "·",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onBackground.copy(
                        alpha = if (position >= 0) 1f else 0.3f,
                    ),
                    modifier = Modifier.padding(end = 16.dp),
                )
                Text(
                    text = stringResource(struggleLabel(tag)),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (position >= 0) FontWeight.Medium else FontWeight.Normal,
                    color = MaterialTheme.colorScheme.onBackground.copy(
                        alpha = if (position >= 0) 1f else 0.55f,
                    ),
                )
            }
        }

        SectionHeading(title = stringResource(R.string.verse_settings_rotation))
        ChoiceRow(
            options = RotationInterval.entries.map { it to rotationLabel(it) },
            selected = rotation,
            onSelect = onRotationChange,
        )

        SectionHeading(title = stringResource(R.string.verse_settings_cooldown))
        ChoiceRow(
            options = CooldownWindow.entries.map { it to cooldownLabel(it) },
            selected = cooldown,
            onSelect = onCooldownChange,
        )

        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
                Text(
                    text = stringResource(R.string.verse_settings_per_surface),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = stringResource(R.string.verse_settings_per_surface_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                )
            }
            Switch(checked = perSurfaceCooldown, onCheckedChange = onPerSurfaceChange)
        }

        TextButton(onClick = onClose, modifier = Modifier.padding(vertical = 32.dp)) {
            Text(stringResource(R.string.settings_close))
        }
    }
}

@Composable
private fun WeightSlider(label: String, share: Double, onChange: (Double) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = "${(share * 100).roundToInt()}%",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
            )
        }
        Slider(
            value = share.toFloat(),
            onValueChange = { onChange(it.toDouble()) },
            // Never let a pool reach exactly zero: the fallback chain can cope,
            // but a permanently dead pool is almost never what someone meant.
            valueRange = 0.05f..1f,
        )
    }
}

@Composable
private fun SectionHeading(title: String, body: String? = null) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.padding(top = 28.dp),
    )
    if (body != null) {
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
            modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
        )
    }
}

@Composable
private fun <T> ChoiceRow(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { (value, label) ->
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (value == selected) FontWeight.Bold else FontWeight.Normal,
                color = MaterialTheme.colorScheme.onBackground.copy(
                    alpha = if (value == selected) 1f else 0.5f,
                ),
                modifier = Modifier
                    .clickable { onSelect(value) }
                    .padding(vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun rotationLabel(interval: RotationInterval): String = stringResource(
    when (interval) {
        RotationInterval.HOURLY -> R.string.rotation_1
        RotationInterval.EVERY_3_HOURS -> R.string.rotation_3
        RotationInterval.EVERY_6_HOURS -> R.string.rotation_6
        RotationInterval.DAILY -> R.string.rotation_24
    },
)

@Composable
private fun cooldownLabel(window: CooldownWindow): String = stringResource(
    when (window) {
        CooldownWindow.SEVEN -> R.string.cooldown_7
        CooldownWindow.FOURTEEN -> R.string.cooldown_14
        CooldownWindow.TWENTY_ONE -> R.string.cooldown_21
    },
)
