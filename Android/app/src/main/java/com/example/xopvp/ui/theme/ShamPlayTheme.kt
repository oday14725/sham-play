package com.example.xopvp.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val ShamColorScheme = darkColorScheme(
    primary = Gold,
    onPrimary = Ink,
    secondary = AccentCyan,
    onSecondary = Ink,
    tertiary = AccentViolet,
    onTertiary = Ink,
    background = Ink,
    onBackground = TextPrimary,
    surface = Panel,
    onSurface = TextPrimary,
    surfaceVariant = PanelRaised,
    onSurfaceVariant = TextMuted,
    error = Danger,
)

@Composable
fun ShamPlayTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ShamColorScheme,
        typography = MaterialTheme.typography,
        content = content,
    )
}
