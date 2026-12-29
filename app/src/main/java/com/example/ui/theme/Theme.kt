package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class GopalExtendedColors(
    val border: Color,
    val borderGlow: Color,
    val cardBg: Color,
    val cardElevated: Color,
    val inputBg: Color,
    val sidebarBg: Color,
    val accent: Color,
    val accentDeep: Color,
    val gold: Color,
    val goldBg: Color,
    val warn: Color,
    val danger: Color,
    val cyan: Color,
    val purple: Color,
    val mutedText: Color,
    val isDark: Boolean
)

private val DarkExtended = GopalExtendedColors(
    border = NeonBorder,
    borderGlow = NeonBorderBright,
    cardBg = CarbonSurface,
    cardElevated = CarbonElevated,
    inputBg = CarbonInput,
    sidebarBg = VoidBlack,
    accent = NeonGreen,
    accentDeep = NeonGreenDeep,
    gold = GoldPremium,
    goldBg = GoldContainer,
    warn = AmberWarn,
    danger = CoralDanger,
    cyan = CyanAccent,
    purple = PurpleMod,
    mutedText = TextMuted,
    isDark = true
)

private val LightExtended = GopalExtendedColors(
    border = LightBorder,
    borderGlow = EmeraldLightPrimary,
    cardBg = LightSurface,
    cardElevated = LightElevated,
    inputBg = LightElevated,
    sidebarBg = Color(0xFFE9F2EC),
    accent = EmeraldLightPrimary,
    accentDeep = Color(0xFF007A29),
    gold = Color(0xFFC28E00),
    goldBg = Color(0xFFFFF6D6),
    warn = Color(0xFFD17A00),
    danger = Color(0xFFC62828),
    cyan = Color(0xFF007A99),
    purple = Color(0xFF6A3CC7),
    mutedText = Color(0xFF56735F),
    isDark = false
)

val LocalGopalColors = staticCompositionLocalOf { DarkExtended }

private val DarkScheme = darkColorScheme(
    primary = NeonGreen,
    onPrimary = Color(0xFF002108),
    primaryContainer = NeonGreenDim,
    onPrimaryContainer = NeonGreen,
    secondary = CyanAccent,
    onSecondary = Color(0xFF002026),
    secondaryContainer = Color(0xFF0C2A33),
    onSecondaryContainer = CyanAccent,
    tertiary = GoldPremium,
    onTertiary = Color(0xFF2B2000),
    tertiaryContainer = GoldContainer,
    onTertiaryContainer = GoldPremium,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = CarbonSurface,
    onSurface = TextPrimary,
    surfaceVariant = CarbonElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = VoidBlack,
    surfaceContainerLow = ObsidianBg,
    surfaceContainer = CarbonSurface,
    surfaceContainerHigh = CarbonElevated,
    surfaceContainerHighest = CarbonHighest,
    outline = NeonBorder,
    outlineVariant = Color(0xFF193822),
    error = CoralDanger,
    onError = Color.White
)

private val LightScheme = lightColorScheme(
    primary = EmeraldLightPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD0F5DC),
    onPrimaryContainer = Color(0xFF003B14),
    secondary = Color(0xFF007A99),
    onSecondary = Color.White,
    background = LightBg,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightElevated,
    onSurfaceVariant = LightTextSecondary,
    outline = LightBorder,
    outlineVariant = Color(0xFFCBE3D2),
    error = Color(0xFFC62828),
    onError = Color.White
)

val LauncherShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(20.dp)
)

@Composable
fun GopalLauncherTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val extended = if (darkTheme) DarkExtended else LightExtended
    val colorScheme = if (darkTheme) DarkScheme else LightScheme

    CompositionLocalProvider(LocalGopalColors provides extended) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = LauncherShapes,
            content = content
        )
    }
}
