package com.example.myapplication.walletora.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Official Walletora Electric Indigo Brand Palette & Surface Tokens.
 *
 * Approved foundation colors:
 * - Primary brand: #3730A3
 * - Brand accent:  #A5B4FC
 * - Light bg:      #F4F5FC
 * - Dark bg:       #131427
 */
object WalletoraBrandColors {
    // Approved Core Electric Indigo Foundation
    val ElectricIndigo = Color(0xFF3730A3)
    val ElectricIndigoDeep = Color(0xFF25206B)
    val ElectricIndigoSecondary = Color(0xFF6366F1)
    val ElectricIndigoSoft = Color(0xFF818CF8)
    val IndigoAccent = Color(0xFFA5B4FC)
    val IndigoContainerLight = Color(0xFFE0E7FF)
    val IndigoContainerDarkText = Color(0xFFEEF0FF)
    val HeroSecondaryLight = Color(0xFFD9DEFF)

    // Light Mode Surface & Text Tokens
    val LightBackground = Color(0xFFF4F5FC)
    val LightSurface = Color(0xFFFFFFFF)
    val LightSurfaceVariant = Color(0xFFEEF0FA)
    val LightTextPrimary = Color(0xFF17182C)
    val LightTextSecondary = Color(0xFF60657D)
    val LightTextMuted = Color(0xFF747990)
    val LightOutline = Color(0xFFDDE1F0)
    val LightDivider = Color(0xFFE5E7F2)
    val LightSelectedNavBackground = Color(0xFFE0E7FF)
    val LightSelectedNavIcon = Color(0xFF3730A3)
    val LightInactiveNavIcon = Color(0xFF6B7087)

    // Dark Mode Surface & Text Tokens
    val DarkBackground = Color(0xFF131427)
    val DarkSurface = Color(0xFF1B1D34)
    val DarkSurfaceElevated = Color(0xFF222440)
    val DarkSurfaceVariant = Color(0xFF292C49)
    val DarkTextPrimary = Color(0xFFF4F5FF)
    val DarkTextSecondary = Color(0xFFB5B9D0)
    val DarkTextMuted = Color(0xFF9297B2)
    val DarkOutline = Color(0xFF383B58)
    val DarkDivider = Color(0xFF30334F)
    val DarkSelectedNavBackground = Color(0xFF30335B)
    val DarkSelectedNavIcon = Color(0xFFA5B4FC)
    val DarkInactiveNavIcon = Color(0xFF9297B2)

    // Curated Multi-Hue Report Chart Palette (Electric Indigo anchored, high distinguishability)
    val ChartPalette: List<Color> = listOf(
        Color(0xFF3730A3),
        Color(0xFF6366F1),
        Color(0xFF818CF8),
        Color(0xFFA5B4FC),
        Color(0xFF0EA5E9),
        Color(0xFF0D9488),
        Color(0xFFD97706),
        Color(0xFFDB2777),
        Color(0xFF15803D),
        Color(0xFFE11D48),
    )
}

@Immutable
data class WalletoraSemanticColors(
    val income: Color,
    val incomeContainer: Color,
    val expense: Color,
    val expenseContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val transfer: Color,
    val transferContainer: Color,
    val overdue: Color,
    val overdueContainer: Color,
    val neutral: Color,
    val neutralContainer: Color,
    val mutedText: Color,
    val cardBorder: Color,
    val divider: Color,
    val elevatedSurface: Color,
    val selectedNavBackground: Color,
    val selectedNavIcon: Color,
    val inactiveNavIcon: Color,
    val heroBackground: Color,
    val heroContentPrimary: Color,
    val heroContentSecondary: Color,
    val heroAccent: Color,
)

val LightSemanticColors = WalletoraSemanticColors(
    income = Color(0xFF15803D),
    incomeContainer = Color(0xFFDCFCE7),
    expense = Color(0xFFB91C1C),
    expenseContainer = Color(0xFFFEE2E2),
    warning = Color(0xFF92400E),
    warningContainer = Color(0xFFFEF3C7),
    transfer = Color(0xFF2563EB),
    transferContainer = Color(0xFFDBEAFE),
    overdue = Color(0xFFBE123C),
    overdueContainer = Color(0xFFFFE4E6),
    neutral = WalletoraBrandColors.LightTextSecondary,
    neutralContainer = WalletoraBrandColors.LightSurfaceVariant,
    mutedText = WalletoraBrandColors.LightTextMuted,
    cardBorder = WalletoraBrandColors.LightOutline,
    divider = WalletoraBrandColors.LightDivider,
    elevatedSurface = WalletoraBrandColors.LightSurface,
    selectedNavBackground = WalletoraBrandColors.LightSelectedNavBackground,
    selectedNavIcon = WalletoraBrandColors.LightSelectedNavIcon,
    inactiveNavIcon = WalletoraBrandColors.LightInactiveNavIcon,
    heroBackground = WalletoraBrandColors.ElectricIndigo,
    heroContentPrimary = Color(0xFFFFFFFF),
    heroContentSecondary = WalletoraBrandColors.HeroSecondaryLight,
    heroAccent = WalletoraBrandColors.IndigoAccent,
)

val DarkSemanticColors = WalletoraSemanticColors(
    income = Color(0xFF86EFAC),
    incomeContainer = Color(0xFF173A2B),
    expense = Color(0xFFFDA4AF),
    expenseContainer = Color(0xFF45232D),
    warning = Color(0xFFFCD34D),
    warningContainer = Color(0xFF44351D),
    transfer = Color(0xFF93C5FD),
    transferContainer = Color(0xFF1D2C4D),
    overdue = Color(0xFFFDA4AF),
    overdueContainer = Color(0xFF4C1D2E),
    neutral = WalletoraBrandColors.DarkTextSecondary,
    neutralContainer = WalletoraBrandColors.DarkSurfaceVariant,
    mutedText = WalletoraBrandColors.DarkTextMuted,
    cardBorder = WalletoraBrandColors.DarkOutline,
    divider = WalletoraBrandColors.DarkDivider,
    elevatedSurface = WalletoraBrandColors.DarkSurfaceElevated,
    selectedNavBackground = WalletoraBrandColors.DarkSelectedNavBackground,
    selectedNavIcon = WalletoraBrandColors.DarkSelectedNavIcon,
    inactiveNavIcon = WalletoraBrandColors.DarkInactiveNavIcon,
    heroBackground = WalletoraBrandColors.ElectricIndigo,
    heroContentPrimary = Color(0xFFFFFFFF),
    heroContentSecondary = WalletoraBrandColors.HeroSecondaryLight,
    heroAccent = WalletoraBrandColors.IndigoAccent,
)

object WalletoraSpacing {
    val xxs: Dp = 4.dp
    val xs: Dp = 8.dp
    val sm: Dp = 12.dp
    val md: Dp = 16.dp
    val lg: Dp = 20.dp
    val xl: Dp = 24.dp
    val xxl: Dp = 32.dp
}

object WalletoraRadius {
    val compact: Dp = 10.dp
    val input: Dp = 14.dp
    val card: Dp = 20.dp
    val hero: Dp = 24.dp
    val sheet: Dp = 28.dp
}

object WalletoraIconSize {
    val xs: Dp = 16.dp
    val sm: Dp = 20.dp
    val md: Dp = 24.dp
    val lg: Dp = 32.dp
    val badge: Dp = 42.dp
}

object WalletoraElevation {
    val none: Dp = 0.dp
    val subtle: Dp = 1.dp
    val card: Dp = 2.dp
    val floating: Dp = 6.dp
}

object WalletoraMotion {
    const val FAST_MS = 150
    const val STANDARD_MS = 250
    const val EMPHASIS_MS = 350
}

val WalletoraShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(WalletoraRadius.compact),
    medium = RoundedCornerShape(WalletoraRadius.input),
    large = RoundedCornerShape(WalletoraRadius.card),
    extraLarge = RoundedCornerShape(WalletoraRadius.hero),
)

@Immutable
data class WalletoraNumericStyles(
    val balanceHero: TextStyle,
    val balanceLarge: TextStyle,
    val balanceMedium: TextStyle,
    val balanceSmall: TextStyle,
    val amountInput: TextStyle,
)

val DefaultNumericStyles = WalletoraNumericStyles(
    balanceHero = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 38.sp,
        letterSpacing = (-0.5).sp,
        fontFeatureSettings = "tnum",
    ),
    balanceLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.25).sp,
        fontFeatureSettings = "tnum",
    ),
    balanceMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        fontFeatureSettings = "tnum",
    ),
    balanceSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        fontFeatureSettings = "tnum",
    ),
    amountInput = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 36.sp,
        lineHeight = 44.sp,
        letterSpacing = (-0.5).sp,
        fontFeatureSettings = "tnum",
    ),
)

val WalletoraTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.4).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.2).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
    ),
)

val LocalWalletoraColors = staticCompositionLocalOf { LightSemanticColors }
val LocalWalletoraNumericStyles = staticCompositionLocalOf { DefaultNumericStyles }
val LocalReducedMotion = staticCompositionLocalOf { false }
