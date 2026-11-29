package com.walletto.mt.core.design

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.example.R

// Official Wallettoᵐᵗ Dark Emerald Green Palette
object WallettoColors {
    val PrimaryGreen = Color(0xFF00B04F)
    val PrimaryGreenBright = Color(0xFF19D46A)
    val PrimaryGreenDeep = Color(0xFF007A37)

    val MainBackgroundDark = Color(0xFF101914)
    val CardBackgroundDark = Color(0xFF0D0D0D)
    val SecondaryBackgroundDark = Color(0xFF1F3026)
    val BorderDark = Color(0xFF293A30)
    val PrimaryTextDark = Color(0xFFFFFFFF)
    val SecondaryTextDark = Color(0xFFAAB5AE)

    // Light Mode Palette (Optional in Settings)
    val MainBackgroundLight = Color(0xFFF3F7F4)
    val CardBackgroundLight = Color(0xFFFFFFFF)
    val SecondaryBackgroundLight = Color(0xFFE4EFE8)
    val BorderLight = Color(0xFFCCE0D3)
    val PrimaryTextLight = Color(0xFF0F1B14)
    val SecondaryTextLight = Color(0xFF4F6457)

    // Semantic Financial Indicators
    val PositiveGreen = Color(0xFF00B04F)
    val NegativeRed = Color(0xFFEF5350)
    val WarningAmber = Color(0xFFF5A623)
    val InfoTeal = Color(0xFF26A69A)
    val TransferBlue = Color(0xFF42A5F5)
}

@Immutable
data class WallettoExtendedColors(
    val cardBackground: Color,
    val secondaryBackground: Color,
    val border: Color,
    val secondaryText: Color,
    val positive: Color,
    val negative: Color,
    val warning: Color,
    val transfer: Color,
    val isDark: Boolean
)

val LocalWallettoColors = staticCompositionLocalOf {
    WallettoExtendedColors(
        cardBackground = WallettoColors.CardBackgroundDark,
        secondaryBackground = WallettoColors.SecondaryBackgroundDark,
        border = WallettoColors.BorderDark,
        secondaryText = WallettoColors.SecondaryTextDark,
        positive = WallettoColors.PositiveGreen,
        negative = WallettoColors.NegativeRed,
        warning = WallettoColors.WarningAmber,
        transfer = WallettoColors.TransferBlue,
        isDark = true
    )
}

private val WallettoDarkColorScheme = darkColorScheme(
    primary = WallettoColors.PrimaryGreen,
    onPrimary = Color.White,
    primaryContainer = WallettoColors.SecondaryBackgroundDark,
    onPrimaryContainer = WallettoColors.PrimaryGreenBright,
    secondary = WallettoColors.PrimaryGreenBright,
    onSecondary = WallettoColors.CardBackgroundDark,
    secondaryContainer = WallettoColors.SecondaryBackgroundDark,
    onSecondaryContainer = WallettoColors.PrimaryTextDark,
    tertiary = WallettoColors.WarningAmber,
    onTertiary = Color.Black,
    background = WallettoColors.MainBackgroundDark,
    onBackground = WallettoColors.PrimaryTextDark,
    surface = WallettoColors.CardBackgroundDark,
    onSurface = WallettoColors.PrimaryTextDark,
    surfaceVariant = WallettoColors.SecondaryBackgroundDark,
    onSurfaceVariant = WallettoColors.SecondaryTextDark,
    outline = WallettoColors.BorderDark,
    outlineVariant = WallettoColors.BorderDark,
    error = WallettoColors.NegativeRed,
    onError = Color.White
)

private val WallettoLightColorScheme = lightColorScheme(
    primary = WallettoColors.PrimaryGreen,
    onPrimary = Color.White,
    primaryContainer = WallettoColors.SecondaryBackgroundLight,
    onPrimaryContainer = WallettoColors.PrimaryGreenDeep,
    secondary = WallettoColors.PrimaryGreenDeep,
    onSecondary = Color.White,
    secondaryContainer = WallettoColors.SecondaryBackgroundLight,
    onSecondaryContainer = WallettoColors.PrimaryTextLight,
    tertiary = WallettoColors.WarningAmber,
    onTertiary = Color.Black,
    background = WallettoColors.MainBackgroundLight,
    onBackground = WallettoColors.PrimaryTextLight,
    surface = WallettoColors.CardBackgroundLight,
    onSurface = WallettoColors.PrimaryTextLight,
    surfaceVariant = WallettoColors.SecondaryBackgroundLight,
    onSurfaceVariant = WallettoColors.SecondaryTextLight,
    outline = WallettoColors.BorderLight,
    outlineVariant = WallettoColors.BorderLight,
    error = WallettoColors.NegativeRed,
    onError = Color.White
)

val PlusJakartaSansFamily = FontFamily(
    Font(R.font.plus_jakarta_sans, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans, FontWeight.Bold)
)

val JetBrainsMonoFamily = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal),
    Font(R.font.jetbrains_mono, FontWeight.Medium),
    Font(R.font.jetbrains_mono, FontWeight.SemiBold),
    Font(R.font.jetbrains_mono, FontWeight.Bold)
)

val WallettoTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = PlusJakartaSansFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 38.sp,
        letterSpacing = (-0.5).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = PlusJakartaSansFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.25).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = PlusJakartaSansFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp
    ),
    titleLarge = TextStyle(
        fontFamily = PlusJakartaSansFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp
    ),
    titleMedium = TextStyle(
        fontFamily = PlusJakartaSansFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp
    ),
    titleSmall = TextStyle(
        fontFamily = PlusJakartaSansFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = PlusJakartaSansFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = PlusJakartaSansFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 19.sp
    ),
    bodySmall = TextStyle(
        fontFamily = PlusJakartaSansFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        lineHeight = 16.sp
    ),
    labelLarge = TextStyle(
        fontFamily = PlusJakartaSansFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontFamily = PlusJakartaSansFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontFamily = PlusJakartaSansFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.4.sp
    )
)

val WallettoShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun WallettoTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) WallettoDarkColorScheme else WallettoLightColorScheme
    val extendedColors = if (darkTheme) {
        WallettoExtendedColors(
            cardBackground = WallettoColors.CardBackgroundDark,
            secondaryBackground = WallettoColors.SecondaryBackgroundDark,
            border = WallettoColors.BorderDark,
            secondaryText = WallettoColors.SecondaryTextDark,
            positive = WallettoColors.PositiveGreen,
            negative = WallettoColors.NegativeRed,
            warning = WallettoColors.WarningAmber,
            transfer = WallettoColors.TransferBlue,
            isDark = true
        )
    } else {
        WallettoExtendedColors(
            cardBackground = WallettoColors.CardBackgroundLight,
            secondaryBackground = WallettoColors.SecondaryBackgroundLight,
            border = WallettoColors.BorderLight,
            secondaryText = WallettoColors.SecondaryTextLight,
            positive = WallettoColors.PositiveGreen,
            negative = WallettoColors.NegativeRed,
            warning = WallettoColors.WarningAmber,
            transfer = WallettoColors.TransferBlue,
            isDark = false
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !darkTheme
                    isAppearanceLightNavigationBars = !darkTheme
                }
            }
        }
    }

    CompositionLocalProvider(LocalWallettoColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = WallettoTypography,
            shapes = WallettoShapes,
            content = content
        )
    }
}

object WallettoThemeTokens {
    val colors: WallettoExtendedColors
        @Composable get() = LocalWallettoColors.current
}
