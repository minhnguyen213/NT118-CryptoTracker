package com.example.cryptotracker.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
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
    chartColorMode: ChartColorMode = ChartColorMode.GREEN_UP_RED_DOWN,
    content: @Composable () -> Unit
) {
    val invertUpDown = chartColorMode == ChartColorMode.RED_UP_GREEN_DOWN
    val cgColors = lightCoinGlassColors(invertUpDown)

    val materialColorScheme = lightColorScheme(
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
                controller.isAppearanceLightStatusBars = true
                controller.isAppearanceLightNavigationBars = true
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
