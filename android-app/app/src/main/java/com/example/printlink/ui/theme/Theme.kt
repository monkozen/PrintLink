package com.example.printlink.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf

val LocalDeskColors = staticCompositionLocalOf { LightDeskColors }

private val LightColorScheme = with(LightDeskColors) {
    lightColorScheme(
        primary = primary, onPrimary = onPrimary,
        primaryContainer = badge, onPrimaryContainer = badgeInk,
        secondary = badgeInk, onSecondary = onPrimary,
        tertiary = warning, tertiaryContainer = warningContainer,
        background = canvas, onBackground = ink,
        surface = card, onSurface = ink,
        surfaceVariant = inset, onSurfaceVariant = secondary,
        surfaceContainerLow = card, surfaceContainer = inset,
        surfaceContainerHigh = inset, outline = border, outlineVariant = border,
        error = danger, errorContainer = dangerContainer, onErrorContainer = danger
    )
}

private val DarkColorScheme = with(DarkDeskColors) {
    darkColorScheme(
        primary = primary, onPrimary = onPrimary,
        primaryContainer = badge, onPrimaryContainer = badgeInk,
        secondary = primary, onSecondary = onPrimary,
        tertiary = warning, tertiaryContainer = warningContainer,
        background = canvas, onBackground = ink,
        surface = card, onSurface = ink,
        surfaceVariant = inset, onSurfaceVariant = secondary,
        surfaceContainerLow = card, surfaceContainer = inset,
        surfaceContainerHigh = inset, outline = border, outlineVariant = border,
        error = danger, errorContainer = dangerContainer, onErrorContainer = danger
    )
}

@Composable
fun PrintLinkTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    // Intentional fixed brand palette; wallpaper-derived dynamic colors are disabled.
    CompositionLocalProvider(
        LocalDeskColors provides if (darkTheme) DarkDeskColors else LightDeskColors
    ) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
            typography = Typography,
            content = content
        )
    }
}
