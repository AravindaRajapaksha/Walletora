package com.example.myapplication.walletora.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.example.myapplication.walletora.domain.model.ThemeMode

val LocalWalletoraIsDarkTheme = staticCompositionLocalOf { false }

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private val WalletoraLightColorScheme = lightColorScheme(
    primary = WalletoraBrandColors.ElectricIndigo,
    onPrimary = Color.White,
    primaryContainer = WalletoraBrandColors.IndigoContainerLight,
    onPrimaryContainer = WalletoraBrandColors.ElectricIndigoDeep,
    secondary = WalletoraBrandColors.ElectricIndigoSecondary,
    onSecondary = Color.White,
    secondaryContainer = WalletoraBrandColors.IndigoContainerLight,
    onSecondaryContainer = WalletoraBrandColors.ElectricIndigoDeep,
    tertiary = Color(0xFF2563EB),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFDBEAFE),
    onTertiaryContainer = Color(0xFF1E3A8A),
    error = Color(0xFFB91C1C),
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D),
    background = WalletoraBrandColors.LightBackground,
    onBackground = WalletoraBrandColors.LightTextPrimary,
    surface = WalletoraBrandColors.LightSurface,
    onSurface = WalletoraBrandColors.LightTextPrimary,
    surfaceVariant = WalletoraBrandColors.LightSurfaceVariant,
    onSurfaceVariant = WalletoraBrandColors.LightTextSecondary,
    outline = WalletoraBrandColors.LightOutline,
    outlineVariant = WalletoraBrandColors.LightDivider,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF9FAFE),
    surfaceContainer = WalletoraBrandColors.LightBackground,
    surfaceContainerHigh = WalletoraBrandColors.LightSurfaceVariant,
    surfaceContainerHighest = Color(0xFFE4E7F5),
)

private val WalletoraDarkColorScheme = darkColorScheme(
    primary = WalletoraBrandColors.IndigoAccent,
    onPrimary = WalletoraBrandColors.LightTextPrimary,
    primaryContainer = WalletoraBrandColors.ElectricIndigo,
    onPrimaryContainer = WalletoraBrandColors.IndigoContainerDarkText,
    secondary = WalletoraBrandColors.ElectricIndigoSoft,
    onSecondary = WalletoraBrandColors.LightTextPrimary,
    secondaryContainer = WalletoraBrandColors.DarkSelectedNavBackground,
    onSecondaryContainer = WalletoraBrandColors.IndigoContainerDarkText,
    tertiary = Color(0xFF93C5FD),
    onTertiary = Color(0xFF0F1D3A),
    tertiaryContainer = Color(0xFF1D2C4D),
    onTertiaryContainer = Color(0xFFDBEAFE),
    error = Color(0xFFFDA4AF),
    onError = Color(0xFF4C0519),
    errorContainer = Color(0xFF45232D),
    onErrorContainer = Color(0xFFFFE4E6),
    background = WalletoraBrandColors.DarkBackground,
    onBackground = WalletoraBrandColors.DarkTextPrimary,
    surface = WalletoraBrandColors.DarkSurface,
    onSurface = WalletoraBrandColors.DarkTextPrimary,
    surfaceVariant = WalletoraBrandColors.DarkSurfaceVariant,
    onSurfaceVariant = WalletoraBrandColors.DarkTextSecondary,
    outline = WalletoraBrandColors.DarkOutline,
    outlineVariant = WalletoraBrandColors.DarkDivider,
    surfaceContainerLowest = Color(0xFF0E0F20),
    surfaceContainerLow = WalletoraBrandColors.DarkSurface,
    surfaceContainer = WalletoraBrandColors.DarkSurfaceElevated,
    surfaceContainerHigh = WalletoraBrandColors.DarkSurfaceVariant,
    surfaceContainerHighest = Color(0xFF323557),
)

object WalletoraThemeTokens {
    val semantic: WalletoraSemanticColors
        @Composable get() = LocalWalletoraColors.current

    val numeric: WalletoraNumericStyles
        @Composable get() = LocalWalletoraNumericStyles.current

    val reducedMotion: Boolean
        @Composable get() = LocalReducedMotion.current
}

/**
 * Walletora Material 3 theme using the approved Electric Indigo brand palette.
 * Dynamic wallpaper-based Android colors are intentionally disabled so brand identity
 * and financial contrast remain strictly consistent across all devices.
 */
@Composable
fun WalletoraTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val colorScheme = if (darkTheme) WalletoraDarkColorScheme else WalletoraLightColorScheme
    val semanticColors = if (darkTheme) DarkSemanticColors else LightSemanticColors

    val context = LocalContext.current
    val reducedMotion = remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) == 0f
        }.getOrDefault(false)
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivity()?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    CompositionLocalProvider(
        LocalWalletoraColors provides semanticColors,
        LocalWalletoraNumericStyles provides DefaultNumericStyles,
        LocalReducedMotion provides reducedMotion,
        LocalWalletoraIsDarkTheme provides darkTheme,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = WalletoraTypography,
            shapes = WalletoraShapes,
            content = content,
        )
    }
}
