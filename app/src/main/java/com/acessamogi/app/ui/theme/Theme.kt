package com.acessamogi.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val MogiScheme = lightColorScheme(
    primary = MogiColors.Blue,
    onPrimary = MogiColors.Surface,
    primaryContainer = MogiColors.PaleBlue,
    onPrimaryContainer = MogiColors.DeepBlue,
    secondary = MogiColors.Green,
    onSecondary = MogiColors.Surface,
    secondaryContainer = MogiColors.PaleGreen,
    tertiary = MogiColors.Yellow,
    background = MogiColors.Background,
    onBackground = MogiColors.Text,
    surface = MogiColors.Surface,
    onSurface = MogiColors.Text,
    surfaceVariant = MogiColors.Muted,
    onSurfaceVariant = MogiColors.SecondaryText,
    outline = MogiColors.Border,
    error = MogiColors.Red,
)

// Fixed light palette from the official prototype, independent of system wallpaper.
@Composable
fun AcessaMogiTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MogiScheme,
        typography = Typography,
        shapes = Shapes(
            small = RoundedCornerShape(8.dp),
            medium = RoundedCornerShape(12.dp),
            large = RoundedCornerShape(16.dp),
        ),
        content = content,
    )
}
