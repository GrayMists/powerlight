package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColorScheme = darkColorScheme(
    primary = VoltageAmber,
    onPrimary = Color(0xFF1A1200),
    primaryContainer = VoltageAmberContainer,
    onPrimaryContainer = VoltageAmber,
    secondary = VoltEmeraldBright,
    onSecondary = Color(0xFF022C22),
    secondaryContainer = VoltEmeraldContainer,
    onSecondaryContainer = VoltEmeraldBright,
    tertiary = PossibleSlateAmber,
    onTertiary = Color(0xFF1F1300),
    tertiaryContainer = PossibleContainerDark,
    onTertiaryContainer = PossibleSlateAmber,
    error = OutageCrimsonSoft,
    onError = Color(0xFF2B0709),
    errorContainer = OutageCrimsonContainer,
    onErrorContainer = OutageCrimsonSoft,
    background = ObsidianBg,
    onBackground = ObsidianTextPrimary,
    surface = ObsidianSurface,
    onSurface = ObsidianTextPrimary,
    surfaceVariant = ObsidianSurfaceElevated,
    onSurfaceVariant = ObsidianTextSecondary,
    surfaceContainerHigh = ObsidianSurfaceElevated,
    surfaceContainerHighest = ObsidianSurfaceHighest,
    outline = ObsidianOutline,
    outlineVariant = Color(0xFF1E293B)
)

private val LightColorScheme = lightColorScheme(
    primary = VoltageAmberDark,
    onPrimary = Color.White,
    primaryContainer = VoltageAmberContainerLight,
    onPrimaryContainer = Color(0xFF78350F),
    secondary = VoltEmerald,
    onSecondary = Color.White,
    secondaryContainer = VoltEmeraldContainerLight,
    onSecondaryContainer = Color(0xFF065F46),
    tertiary = PossibleSlateAmber,
    onTertiary = Color.White,
    tertiaryContainer = PossibleContainerLight,
    onTertiaryContainer = Color(0xFF92400E),
    error = OutageCrimson,
    onError = Color.White,
    errorContainer = OutageCrimsonContainerLight,
    onErrorContainer = Color(0xFF991B1B),
    background = PaperBg,
    onBackground = PaperTextPrimary,
    surface = PaperSurface,
    onSurface = PaperTextPrimary,
    surfaceVariant = PaperSurfaceVariant,
    onSurfaceVariant = PaperTextSecondary,
    surfaceContainerHigh = PaperSurface,
    surfaceContainerHighest = PaperSurfaceVariant,
    outline = PaperOutline,
    outlineVariant = Color(0xFFE2E8F0)
)

@Composable
fun SvitloTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        content = content
    )
}
