package com.hipeteam.autoledger.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightPalette = lightColorScheme(
    primary = Color(0xFF48618F), onPrimary = Color.White,
    primaryContainer = Color(0xFFE5EBF6), onPrimaryContainer = Color(0xFF263D65),
    secondary = Color(0xFF128765), onSecondary = Color.White, secondaryContainer = Color(0xFFE2F4ED), onSecondaryContainer = Color(0xFF07594F),
    tertiary = Color(0xFFCE594C), tertiaryContainer = Color(0xFFFFECE8), onTertiaryContainer = Color(0xFF8B3028),
    background = Color(0xFFF6F7FB), surface = Color.White,
    surfaceContainer = Color(0xFFEBEDF3), surfaceContainerLow = Color.White, surfaceContainerHigh = Color(0xFFE8EBF3), surfaceContainerHighest = Color(0xFFE3E6EF),
    onSurface = Color(0xFF242937), onSurfaceVariant = Color(0xFF717787),
    outline = Color(0xFF7B8497), outlineVariant = Color(0xFFE0E4ED),
)
private val DarkPalette = darkColorScheme(
    primary = Color(0xFFB6C9F1), onPrimary = Color(0xFF1C3156),
    primaryContainer = Color(0xFF2B426B), onPrimaryContainer = Color(0xFFDCE7FF),
    secondary = Color(0xFF71D9C1), onSecondary = Color(0xFF00392F), secondaryContainer = Color(0xFF154B43), onSecondaryContainer = Color(0xFFA7F2DF),
    tertiary = Color(0xFFFFB596), tertiaryContainer = Color(0xFF573224), onTertiaryContainer = Color(0xFFFFDACA),
    background = Color(0xFF101420), surface = Color(0xFF191F2E),
    surfaceContainer = Color(0xFF202738), surfaceContainerLow = Color(0xFF191F2E), surfaceContainerHigh = Color(0xFF293144), surfaceContainerHighest = Color(0xFF333D51),
    onSurface = Color(0xFFEDF0F9), onSurfaceVariant = Color(0xFFADB6CB),
    outline = Color(0xFF8691A7), outlineVariant = Color(0xFF333D51),
)
@Composable
fun AutoLedgerTheme(darkTheme: Boolean = isSystemInDarkTheme(),content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if(darkTheme) DarkPalette else LightPalette,typography = Typography,
        shapes = Shapes(small = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
            medium = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),large = androidx.compose.foundation.shape.RoundedCornerShape(24.dp)),content = content)
}
