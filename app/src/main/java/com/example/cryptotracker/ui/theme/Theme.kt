package com.example.cryptotracker.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

enum class ThemeMode(val key: String) {
    LIGHT("light"),
    DARK("dark"),
    SYSTEM("system");

    companion object {
        fun fromKey(key: String?): ThemeMode =
            entries.firstOrNull { it.key == key } ?: LIGHT
    }
}

enum class ChartColorMode(val key: String) {
    GREEN_UP_RED_DOWN("green_up"),
    RED_UP_GREEN_DOWN("red_up");

    companion object {
        fun fromKey(key: String?): ChartColorMode =
            entries.firstOrNull { it.key == key } ?: GREEN_UP_RED_DOWN
    }
}

val LocalCoinGlassColors = staticCompositionLocalOf { lightCoinGlassColors() }

object CoinGlassTheme {
    val colors: CoinGlassColors
        @Composable
        @ReadOnlyComposable
        get() = LocalCoinGlassColors.current
}

@Composable
fun CoinGlassTheme(
    themeMode: ThemeMode = ThemeMode.LIGHT,
    chartColorMode: ChartColorMode = ChartColorMode.GREEN_UP_RED_DOWN,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> systemDark
    }
    val invertUpDown = chartColorMode == ChartColorMode.RED_UP_GREEN_DOWN

    val cgColors = if (useDark) {
        darkCoinGlassColors(invertUpDown)
    } else {
        lightCoinGlassColors(invertUpDown)
    }

    val materialColorScheme = if (useDark) {
        darkColorScheme(
            primary = AccentBlue,
            onPrimary = Color.White,
            secondary = AccentGold,
            onSecondary = DarkBackground,
            background = DarkBackground,
            onBackground = DarkTextPrimary,
            surface = DarkSurface,
            onSurface = DarkTextPrimary,
            surfaceVariant = DarkSurfaceElevated,
            onSurfaceVariant = DarkTextSecondary,
            outline = DarkBorder,
            error = TradingRed
        )
    } else {
        lightColorScheme(
            primary = AccentBlue,
            onPrimary = Color.White,
            secondary = AccentGold,
            onSecondary = LightTextPrimary,
            background = LightBackground,
            onBackground = LightTextPrimary,
            surface = LightSurface,
            onSurface = LightTextPrimary,
            surfaceVariant = LightSurface,
            onSurfaceVariant = LightTextSecondary,
            outline = LightBorder,
            error = TradingRed
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                @Suppress("DEPRECATION")
                window.statusBarColor = cgColors.background.toArgb()
                @Suppress("DEPRECATION")
                window.navigationBarColor = cgColors.background.toArgb()
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !useDark
                controller.isAppearanceLightNavigationBars = !useDark
            }
        }
    }

    CompositionLocalProvider(LocalCoinGlassColors provides cgColors) {
        MaterialTheme(
            colorScheme = materialColorScheme,
            typography = CoinGlassTypography,
            content = content
        )
    }
}
