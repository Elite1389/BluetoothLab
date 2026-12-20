package com.bluetoothlab.core.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object LabColors {
    val Bg = Color(0xFF080B12)
    val Secondary = Color(0xFF101622)
    val Card = Color(0xFF151E2B)
    val Elevated = Color(0xFF1B2635)
    val Cyan = Color(0xFF38BDF8)
    val Indigo = Color(0xFF818CF8)
    val Success = Color(0xFF22C55E)
    val Warning = Color(0xFFF59E0B)
    val Error = Color(0xFFEF4444)
    val TextPrimary = Color(0xFFF1F5F9)
    val TextSecondary = Color(0xFF94A3B8)
    val Border = Color(0xFF273449)
}

/**
 * Inter / JetBrains Mono are not bundled (font files cannot be shipped in source form here).
 * Drop inter_*.ttf and jetbrains_mono_*.ttf into res/font and replace these two lines (see README).
 */
val InterFamily: FontFamily = FontFamily.SansSerif
val MonoFamily: FontFamily = FontFamily.Monospace

private val scheme = darkColorScheme(
    primary = LabColors.Cyan, onPrimary = LabColors.Bg,
    secondary = LabColors.Indigo, onSecondary = LabColors.Bg,
    background = LabColors.Bg, onBackground = LabColors.TextPrimary,
    surface = LabColors.Card, onSurface = LabColors.TextPrimary,
    surfaceVariant = LabColors.Elevated, onSurfaceVariant = LabColors.TextSecondary,
    error = LabColors.Error, outline = LabColors.Border,
)

private val typography = Typography(
    headlineSmall = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Bold, fontSize = 22.sp),
    titleMedium = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
    bodyMedium = TextStyle(fontFamily = InterFamily, fontSize = 14.sp),
    bodySmall = TextStyle(fontFamily = InterFamily, fontSize = 12.sp),
    labelSmall = TextStyle(fontFamily = InterFamily, fontSize = 11.sp, letterSpacing = 1.2.sp),
)

@Composable
fun LabTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = typography, content = content)
}
