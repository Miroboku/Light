package ua.kyiv.svitlo.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import ua.kyiv.svitlo.data.AppThemeMode

/**
 * M3 Expressive color scheme generated from the DTEK yellow seed #FFE300,
 * matching Swiftlyx/Light exactly in both light and dark modes.
 */
@Immutable
data class SvitloColors(
    val isDark: Boolean,
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val secondary: Color,
    val secondaryContainer: Color,
    val onSecondaryContainer: Color,
    val surface: Color,
    val onSurface: Color,
    val onSurfaceVariant: Color,
    val surfaceContainerLow: Color,
    val surfaceContainer: Color,
    val surfaceContainerHigh: Color,
    val surfaceContainerHighest: Color,
    val inverseSurface: Color,
    val inverseOnSurface: Color,
    val error: Color,
    val errorContainer: Color,
    val onErrorContainer: Color,
    val outline: Color,
    val outlineVariant: Color,
    val primaryFixed: Color,
    val primaryFixedDim: Color,
    val onPrimaryFixed: Color,
    val warning: Color,
    val onWarning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val success: Color,
    val offFill: Color,
    val onOffFill: Color
)

val LightSvitloColors = SvitloColors(
    isDark = false,
    primary = Color(0xFF6B5F00),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFF6E47E),
    onPrimaryContainer = Color(0xFF514700),
    secondary = Color(0xFF645F45),
    secondaryContainer = Color(0xFFEBE3C1),
    onSecondaryContainer = Color(0xFF4C472F),
    surface = Color(0xFFFFF9ED),
    onSurface = Color(0xFF1D1C15),
    onSurfaceVariant = Color(0xFF4A473B),
    surfaceContainerLow = Color(0xFFF9F3E8),
    surfaceContainer = Color(0xFFF3EDE2),
    surfaceContainerHigh = Color(0xFFEDE8DC),
    surfaceContainerHighest = Color(0xFFE7E2D7),
    inverseSurface = Color(0xFF323029),
    inverseOnSurface = Color(0xFFF6F0E5),
    error = Color(0xFFBA1A1A),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF93000A),
    outline = Color(0xFF7B776A),
    outlineVariant = Color(0xFFCCC6B7),
    primaryFixed = Color(0xFFF6E47E),
    primaryFixedDim = Color(0xFFD8C765),
    onPrimaryFixed = Color(0xFF201C00),
    warning = Color(0xFF825500),
    onWarning = Color(0xFFFFFFFF),
    warningContainer = Color(0xFFFFDDB2),
    onWarningContainer = Color(0xFF624000),
    success = Color(0xFF006A68),
    offFill = Color(0xFFB0AA9C),
    onOffFill = Color(0xFF1D1C15)
)

val DarkSvitloColors = SvitloColors(
    isDark = true,
    primary = Color(0xFFD8C765),
    onPrimary = Color(0xFF383100),
    primaryContainer = Color(0xFF514700),
    onPrimaryContainer = Color(0xFFF6E47E),
    secondary = Color(0xFFCFC7A7),
    secondaryContainer = Color(0xFF4C472F),
    onSecondaryContainer = Color(0xFFEBE3C1),
    surface = Color(0xFF15130D),
    onSurface = Color(0xFFE7E2D7),
    onSurfaceVariant = Color(0xFFCCC6B7),
    surfaceContainerLow = Color(0xFF1D1C15),
    surfaceContainer = Color(0xFF212019),
    surfaceContainerHigh = Color(0xFF2C2A23),
    surfaceContainerHighest = Color(0xFF37352D),
    inverseSurface = Color(0xFFE7E2D7),
    inverseOnSurface = Color(0xFF323029),
    error = Color(0xFFFFB4AB),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    outline = Color(0xFF959183),
    outlineVariant = Color(0xFF4A473B),
    primaryFixed = Color(0xFFF6E47E),
    primaryFixedDim = Color(0xFFD8C765),
    onPrimaryFixed = Color(0xFF201C00),
    warning = Color(0xFFFFB94E),
    onWarning = Color(0xFF452B00),
    warningContainer = Color(0xFF624000),
    onWarningContainer = Color(0xFFFFDDB2),
    success = Color(0xFF80D5D2),
    offFill = Color(0xFF4A473B),
    onOffFill = Color(0xFFE7E2D7)
)

val LocalSvitloColors = staticCompositionLocalOf { LightSvitloColors }

@Composable
fun SvitloTheme(
    themeMode: AppThemeMode,
    content: @Composable () -> Unit
) {
    val dark = when (themeMode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val palette = if (dark) DarkSvitloColors else LightSvitloColors

    val materialScheme = if (dark) {
        darkColorScheme(
            primary = palette.primary,
            onPrimary = palette.onPrimary,
            primaryContainer = palette.primaryContainer,
            onPrimaryContainer = palette.onPrimaryContainer,
            secondary = palette.secondary,
            secondaryContainer = palette.secondaryContainer,
            onSecondaryContainer = palette.onSecondaryContainer,
            background = palette.surface,
            onBackground = palette.onSurface,
            surface = palette.surface,
            onSurface = palette.onSurface,
            onSurfaceVariant = palette.onSurfaceVariant,
            surfaceContainerLow = palette.surfaceContainerLow,
            surfaceContainer = palette.surfaceContainer,
            surfaceContainerHigh = palette.surfaceContainerHigh,
            surfaceContainerHighest = palette.surfaceContainerHighest,
            inverseSurface = palette.inverseSurface,
            inverseOnSurface = palette.inverseOnSurface,
            error = palette.error,
            errorContainer = palette.errorContainer,
            onErrorContainer = palette.onErrorContainer,
            outline = palette.outline,
            outlineVariant = palette.outlineVariant
        )
    } else {
        lightColorScheme(
            primary = palette.primary,
            onPrimary = palette.onPrimary,
            primaryContainer = palette.primaryContainer,
            onPrimaryContainer = palette.onPrimaryContainer,
            secondary = palette.secondary,
            secondaryContainer = palette.secondaryContainer,
            onSecondaryContainer = palette.onSecondaryContainer,
            background = palette.surface,
            onBackground = palette.onSurface,
            surface = palette.surface,
            onSurface = palette.onSurface,
            onSurfaceVariant = palette.onSurfaceVariant,
            surfaceContainerLow = palette.surfaceContainerLow,
            surfaceContainer = palette.surfaceContainer,
            surfaceContainerHigh = palette.surfaceContainerHigh,
            surfaceContainerHighest = palette.surfaceContainerHighest,
            inverseSurface = palette.inverseSurface,
            inverseOnSurface = palette.inverseOnSurface,
            error = palette.error,
            errorContainer = palette.errorContainer,
            onErrorContainer = palette.onErrorContainer,
            outline = palette.outline,
            outlineVariant = palette.outlineVariant
        )
    }

    CompositionLocalProvider(LocalSvitloColors provides palette) {
        MaterialTheme(
            colorScheme = materialScheme,
            content = content
        )
    }
}
