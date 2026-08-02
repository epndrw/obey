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

/**
 * Black by default.
 *
 * The reference design is a black screen with white text, so the app no longer
 * follows the system light/dark setting out of the box -- [darkTheme] is an
 * explicit preference the user changes in settings, defaulting to dark.
 */
@Composable
fun ObeyTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = ObeyTypography,
        shapes = ObeyShapes,
        content = content,
    )
}
