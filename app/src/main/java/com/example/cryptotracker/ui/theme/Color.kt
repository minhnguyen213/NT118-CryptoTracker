package com.example.cryptotracker.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

// Light Mode (DEFAULT) - CoinGlass Exact Palette
val LightBackground = Color(0xFFFFFFFF)
val LightSurface = Color(0xFFF5F7FA)
val LightSurfaceElevated = Color(0xFFFFFFFF)
val LightBorder = Color(0xFFE6E8EA)
val LightTextPrimary = Color(0xFF1E2329)
val LightTextSecondary = Color(0xFF707A8A)

// Dark Mode (Opt-in via Settings) - CoinGlass Exact Palette
val DarkBackground = Color(0xFF0B0E11)
val DarkSurface = Color(0xFF161A1E)
val DarkSurfaceElevated = Color(0xFF1E2329)
val DarkBorder = Color(0xFF2B3139)
val DarkTextPrimary = Color(0xFFEAECEF)
val DarkTextSecondary = Color(0xFF848E9C)

// Trading & Brand Colors (Consistent across Light & Dark)
val TradingGreen = Color(0xFF0ECB81)
val TradingRed = Color(0xFFF6465D)
val AccentBlue = Color(0xFF2962FF)
val AccentGold = Color(0xFFF0B90B)

// Liquidation Heatmap Gradient
val HeatmapDeepPurple = Color(0xFF1A0B2E)
val HeatmapIndigo = Color(0xFF2A1454)
val HeatmapTeal = Color(0xFF007A99)
val HeatmapCyan = Color(0xFF00F0FF)
val HeatmapYellow = Color(0xFFFFE600)

// Exchange Chart Colors
val ExchangeBinance = Color(0xFFF0B90B)
val ExchangeBybit = Color(0xFF2962FF)
val ExchangeOKX = Color(0xFF0ECB81)
val ExchangeCME = Color(0xFF8B5CF6)
val ExchangeBitget = Color(0xFF00C2D1)
val ExchangeOther = Color(0xFF94A3B8)

@Immutable
data class CoinGlassColors(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val border: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val upColor: Color,
    val downColor: Color,
    val upBackground: Color,
    val downBackground: Color,
    val accentBlue: Color,
    val accentGold: Color
)

fun lightCoinGlassColors(invertUpDown: Boolean = false): CoinGlassColors {
    val up = if (invertUpDown) TradingRed else TradingGreen
    val down = if (invertUpDown) TradingGreen else TradingRed
    return CoinGlassColors(
        isDark = false,
        background = LightBackground,
        surface = LightSurface,
        surfaceElevated = LightSurfaceElevated,
        border = LightBorder,
        textPrimary = LightTextPrimary,
        textSecondary = LightTextSecondary,
        upColor = up,
        downColor = down,
        upBackground = up.copy(alpha = 0.12f),
        downBackground = down.copy(alpha = 0.12f),
        accentBlue = AccentBlue,
        accentGold = AccentGold
    )
}

fun darkCoinGlassColors(invertUpDown: Boolean = false): CoinGlassColors {
    val up = if (invertUpDown) TradingRed else TradingGreen
    val down = if (invertUpDown) TradingGreen else TradingRed
    return CoinGlassColors(
        isDark = true,
        background = DarkBackground,
        surface = DarkSurface,
        surfaceElevated = DarkSurfaceElevated,
        border = DarkBorder,
        textPrimary = DarkTextPrimary,
        textSecondary = DarkTextSecondary,
        upColor = up,
        downColor = down,
        upBackground = up.copy(alpha = 0.16f),
        downBackground = down.copy(alpha = 0.16f),
        accentBlue = AccentBlue,
        accentGold = AccentGold
    )
}
