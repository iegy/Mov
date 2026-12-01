package net.iegy.mov.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape

private val Light = lightColorScheme(
    primary = Color(0xFF0F766E), onPrimary = Color.White, primaryContainer = Color(0xFFCCEFEA), onPrimaryContainer = Color(0xFF00201D),
    secondary = Color(0xFF4F46E5), onSecondary = Color.White, secondaryContainer = Color(0xFFE3E1FF), onSecondaryContainer = Color(0xFF14105C),
    background = Color(0xFFF6F4EF), onBackground = Color(0xFF1A1C1B), surface = Color(0xFFFFFFFF), onSurface = Color(0xFF1A1C1B),
    surfaceVariant = Color(0xFFE9EEEC), onSurfaceVariant = Color(0xFF3F4947), outline = Color(0xFF6F7977), error = Color(0xFFBA1A1A),
)
private val Dark = darkColorScheme(
    primary = Color(0xFF5EEAD4), onPrimary = Color(0xFF00382F), primaryContainer = Color(0xFF0B4F48), onPrimaryContainer = Color(0xFFB9F5EA),
    secondary = Color(0xFFB4B1FF), onSecondary = Color(0xFF24207A), secondaryContainer = Color(0xFF3A3792), onSecondaryContainer = Color(0xFFE3E1FF),
    background = Color(0xFF0F1413), onBackground = Color(0xFFE0E4E2), surface = Color(0xFF171D1C), onSurface = Color(0xFFE0E4E2),
    surfaceVariant = Color(0xFF232B2A), onSurfaceVariant = Color(0xFFBEC9C6), outline = Color(0xFF889390), error = Color(0xFFFFB4AB),
)

@Composable
fun MovTheme(mode: Int, content: @Composable () -> Unit) {
    val dark = when (mode) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
    MaterialTheme(
        colorScheme = if (dark) Dark else Light,
        shapes = Shapes(small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(18.dp), large = RoundedCornerShape(24.dp)),
    ) { CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl, content = content) }
}
