package com.example.cryptotracker.ui.data

import java.util.Locale
import kotlin.math.abs

object CoinGlassFormatters {

    fun convertFromUsd(amountUsd: Double, unit: CurrencyUnit, vndRate: Double, eurRate: Double): Double {
        return when (unit) {
            CurrencyUnit.USD -> amountUsd
            CurrencyUnit.VND -> amountUsd * vndRate
            CurrencyUnit.EUR -> amountUsd * eurRate
        }
    }

    fun formatPrice(
        priceUsd: Double,
        unit: CurrencyUnit = CurrencyUnit.USD,
        vndRate: Double = 25_400.0,
        eurRate: Double = 0.92
    ): String {
        val converted = convertFromUsd(priceUsd, unit, vndRate, eurRate)
        if (unit == CurrencyUnit.VND) {
            return when {
                converted >= 1000 -> String.format(Locale.US, "%,.0f ₫", converted)
                converted >= 1 -> String.format(Locale.US, "%,.2f ₫", converted)
                else -> String.format(Locale.US, "%.4f ₫", converted)
            }
        }
        val sym = unit.symbol
        return when {
            converted >= 1000 -> String.format(Locale.US, "%s%,.2f", sym, converted)
            converted >= 1 -> String.format(Locale.US, "%s%,.2f", sym, converted)
            converted >= 0.01 -> String.format(Locale.US, "%s%.4f", sym, converted)
            converted >= 0.0001 -> String.format(Locale.US, "%s%.6f", sym, converted)
            else -> String.format(Locale.US, "%s%.8f", sym, converted)
        }
    }

    fun formatCompactCurrency(
        amountUsd: Double,
        unit: CurrencyUnit = CurrencyUnit.USD,
        vndRate: Double = 25_400.0,
        eurRate: Double = 0.92
    ): String {
        val converted = convertFromUsd(amountUsd, unit, vndRate, eurRate)
        val absVal = abs(converted)
        val sign = if (converted < 0) "-" else ""
        if (unit == CurrencyUnit.VND) {
            return when {
                absVal >= 1_000_000_000_000.0 -> String.format(Locale.US, "%s%.2f Nghìn Tỷ ₫", sign, absVal / 1_000_000_000_000.0)
                absVal >= 1_000_000_000.0 -> String.format(Locale.US, "%s%.2f Tỷ ₫", sign, absVal / 1_000_000_000.0)
                absVal >= 1_000_000.0 -> String.format(Locale.US, "%s%.2f Tr ₫", sign, absVal / 1_000_000.0)
                else -> String.format(Locale.US, "%s%,.0f ₫", sign, absVal)
            }
        }
        val sym = unit.symbol
        return when {
            absVal >= 1_000_000_000_000.0 -> String.format(Locale.US, "%s%s%.2fT", sign, sym, absVal / 1_000_000_000_000.0)
            absVal >= 1_000_000_000.0 -> String.format(Locale.US, "%s%s%.2fB", sign, sym, absVal / 1_000_000_000.0)
            absVal >= 1_000_000.0 -> String.format(Locale.US, "%s%s%.2fM", sign, sym, absVal / 1_000_000.0)
            absVal >= 1_000.0 -> String.format(Locale.US, "%s%s%.2fK", sign, sym, absVal / 1_000.0)
            else -> String.format(Locale.US, "%s%s%.2f", sign, sym, absVal)
        }
    }

    fun formatPercent(value: Double): String {
        return if (value >= 0) {
            String.format(Locale.US, "+%.2f%%", value)
        } else {
            String.format(Locale.US, "%.2f%%", value)
        }
    }

    fun formatFundingRate(ratePercent: Double): String {
        return if (ratePercent >= 0) {
            String.format(Locale.US, "+%.4f%%", ratePercent)
        } else {
            String.format(Locale.US, "%.4f%%", ratePercent)
        }
    }

    fun translateFearGreed(classification: String, score: Int): String {
        return when {
            score <= 25 || classification.equals("Extreme Fear", true) -> "Sợ hãi tột độ"
            score <= 45 || classification.equals("Fear", true) -> "Sợ hãi"
            score <= 55 || classification.equals("Neutral", true) -> "Trung lập"
            score <= 75 || classification.equals("Greed", true) -> "Tham lam"
            else -> "Tham lam tột độ"
        }
    }
}
