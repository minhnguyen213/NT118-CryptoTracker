package com.example.cryptotracker.ui.data

import android.content.Context
import com.example.cryptotracker.ui.theme.ChartColorMode
import com.example.cryptotracker.ui.theme.ThemeMode
import org.json.JSONArray
import org.json.JSONObject

enum class CurrencyUnit(val code: String, val symbol: String, val label: String) {
    USD("USD", "$", "USD ($)"),
    VND("VND", "₫", "VND (₫)"),
    EUR("EUR", "€", "EUR (€)");

    companion object {
        fun fromCode(code: String?): CurrencyUnit =
            entries.firstOrNull { it.code == code } ?: USD
    }
}

enum class AppLanguage(val code: String, val label: String) {
    VI("vi", "Tiếng Việt"),
    EN("en", "English");

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code == code } ?: VI
    }
}

class AppPreferences(context: Context) {
    private val prefs = context.getSharedPreferences("CoinGlassPrefs", Context.MODE_PRIVATE)
    private val authPrefs = context.getSharedPreferences("AuthPrefs", Context.MODE_PRIVATE)

    // Strictly default to Light Mode on first launch
    fun getThemeMode(): ThemeMode =
        ThemeMode.fromKey(prefs.getString(KEY_THEME_MODE, ThemeMode.LIGHT.key))

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.key).apply()
    }

    fun getChartColorMode(): ChartColorMode =
        ChartColorMode.fromKey(prefs.getString(KEY_CHART_COLOR, ChartColorMode.GREEN_UP_RED_DOWN.key))

    fun setChartColorMode(mode: ChartColorMode) {
        prefs.edit().putString(KEY_CHART_COLOR, mode.key).apply()
    }

    fun getCurrencyUnit(): CurrencyUnit =
        CurrencyUnit.fromCode(prefs.getString(KEY_CURRENCY, CurrencyUnit.USD.code))

    fun setCurrencyUnit(unit: CurrencyUnit) {
        prefs.edit().putString(KEY_CURRENCY, unit.code).apply()
    }

    fun getLanguage(): AppLanguage =
        AppLanguage.fromCode(prefs.getString(KEY_LANGUAGE, AppLanguage.VI.code))

    fun setLanguage(language: AppLanguage) {
        prefs.edit().putString(KEY_LANGUAGE, language.code).apply()
    }

    fun getFavorites(): Set<String> {
        val stored = prefs.getStringSet(KEY_FAVORITES, null)
        return stored?.toSet() ?: setOf("BTC", "ETH", "SOL", "BNB", "XRP")
    }

    fun setFavorites(favorites: Set<String>) {
        prefs.edit().putStringSet(KEY_FAVORITES, favorites).apply()
    }

    fun getAlerts(): List<AlertItem> {
        val raw = prefs.getString(KEY_ALERTS, null) ?: return CoinGlassMockProvider.defaultAlerts()
        return try {
            val arr = JSONArray(raw)
            val result = mutableListOf<AlertItem>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                result.add(
                    AlertItem(
                        id = obj.optString("id", "alert_$i"),
                        type = AlertType.fromKey(obj.optString("type")),
                        exchange = obj.optString("exchange", "Binance"),
                        pair = obj.optString("pair", "BTC/USDT"),
                        condition = obj.optString("condition", "Vượt lên trên"),
                        targetValue = obj.optString("targetValue", "$75,000"),
                        note = obj.optString("note", ""),
                        isEnabled = obj.optBoolean("isEnabled", true),
                        createdAt = obj.optString("createdAt", "Hôm nay")
                    )
                )
            }
            if (result.isEmpty()) CoinGlassMockProvider.defaultAlerts() else result
        } catch (_: Exception) {
            CoinGlassMockProvider.defaultAlerts()
        }
    }

    fun saveAlerts(alerts: List<AlertItem>) {
        val arr = JSONArray()
        alerts.forEach { item ->
            val obj = JSONObject().apply {
                put("id", item.id)
                put("type", item.type.key)
                put("exchange", item.exchange)
                put("pair", item.pair)
                put("condition", item.condition)
                put("targetValue", item.targetValue)
                put("note", item.note)
                put("isEnabled", item.isEnabled)
                put("createdAt", item.createdAt)
            }
            arr.put(obj)
        }
        prefs.edit().putString(KEY_ALERTS, arr.toString()).apply()
    }

    // Preserved AuthPrefs compatibility with ProfileFragment.java
    fun getSavedEmail(): String? = authPrefs.getString("user_email", null)
    fun getSavedToken(): String? = authPrefs.getString("access_token", null)

    fun saveAuthSession(email: String, accessToken: String) {
        authPrefs.edit()
            .putString("user_email", email)
            .putString("access_token", accessToken)
            .apply()
    }

    fun clearAuthSession() {
        authPrefs.edit().clear().apply()
    }

    companion object {
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_CHART_COLOR = "chart_color"
        private const val KEY_CURRENCY = "currency_unit"
        private const val KEY_LANGUAGE = "app_language"
        private const val KEY_FAVORITES = "favorite_symbols"
        private const val KEY_ALERTS = "price_alerts_json"
    }
}
