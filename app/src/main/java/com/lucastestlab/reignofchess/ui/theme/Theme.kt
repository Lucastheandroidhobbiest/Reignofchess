package com.lucastestlab.reignofchess.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val RoyalColorScheme = darkColorScheme(
    primary = AntiqueGold,
    onPrimary = Color(0xFF1E170A),
    primaryContainer = Color(0xFF3E3118),
    onPrimaryContainer = WarmGoldBright,
    secondary = EmeraldGlow,
    onSecondary = Color(0xFF0A261A),
    tertiary = CrimsonAccent,
    onTertiary = Color.White,
    background = RoyalObsidian,
    onBackground = ParchmentCream,
    surface = RoyalSlate,
    onSurface = ParchmentCream,
    surfaceVariant = RoyalSurface,
    onSurfaceVariant = Color(0xFFC9C0AE),
    outline = Color(0xFF4A4259)
)

@Composable
fun ReignOfChessTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = RoyalColorScheme,
        typography = Typography,
        content = content
    )
}
