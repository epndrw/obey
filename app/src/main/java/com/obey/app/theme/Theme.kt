package com.obey.app.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val LightColors = lightColorScheme(
    background = ObeyWhite,
    onBackground = ObeyNearBlack,
    surface = ObeyWhite,
    onSurface = ObeyNearBlack,
    primary = ObeyNearBlack,
    onPrimary = ObeyWhite,
)

private val DarkColors = darkColorScheme(
    background = ObeyNearBlack,
    onBackground = ObeyWhite,
    surface = ObeyNearBlack,
    onSurface = ObeyWhite,
    primary = ObeyWhite,
    onPrimary = ObeyNearBlack,
)

@Composable
fun ObeyTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        shapes = ObeyShapes,
        content = content,
    )
}
