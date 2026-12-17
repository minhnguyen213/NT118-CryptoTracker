package com.example.cryptotracker.ui.data

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import com.example.cryptotracker.CryptoCoin
import com.example.cryptotracker.ProfileFragment
import com.example.cryptotracker.ui.theme.ChartColorMode
import com.example.cryptotracker.ui.theme.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.Locale
import java.util.UUID

data class AuthState(
    val email: String? = null,
    val isLoggedIn: Boolean = false,
    val isLoading: Boolean = false,
    val statusMessage: String? = null
)

data class CoinGlassUiState(
    val themeMode: ThemeMode = ThemeMode.LIGHT,
    val chartColorMode: ChartColorMode = ChartColorMode.GREEN_UP_RED_DOWN,
    val currencyUnit: CurrencyUnit = CurrencyUnit.USD,
    val language: AppLanguage = AppLanguage.VI,
    val vndPerUsd: Double = 25_400.0,
    val eurPerUsd: Double = 0.92,
    val fiatRatesPerUsd: Map<String, Double> = mapOf(
        "USD" to 1.0,
        "VND" to 25_400.0,
        "EUR" to 0.92,
        "GBP" to 0.79,
        "JPY" to 153.5,
        "AUD" to 1.54,
        "SGD" to 1.34,
        "CAD" to 1.40
    ),
    val globalStats: GlobalMarketStats = GlobalMarketStats(),
    val cryptoAssets: List<MarketAsset> = CoinGlassMockProvider.fallbackCryptoAssets(),
    val usStockAssets: List<MarketAsset> = CoinGlassMockProvider.usStockAssets(),
    val commodityAssets: List<MarketAsset> = CoinGlassMockProvider.commodityAssets(),
    val etfAssets: List<MarketAsset> = CoinGlassMockProvider.etfAssets(),
    val favoriteSymbols: Set<String> = setOf("BTC", "ETH", "SOL", "BNB", "XRP"),
    val alerts: List<AlertItem> = CoinGlassMockProvider.defaultAlerts(),
    val authState: AuthState = AuthState(),
    val isRefreshing: Boolean = false
)

class CoinGlassViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = AppPreferences(application)
    private val httpClient = OkHttpClient()
    private var binanceWebSocket: WebSocket? = null
    private var lastWsEmitMs: Long = 0L

    private val _uiState = MutableStateFlow(
        CoinGlassUiState(
            themeMode = prefs.getThemeMode(),
            chartColorMode = prefs.getChartColorMode(),
            currencyUnit = prefs.getCurrencyUnit(),
            language = prefs.getLanguage(),
            favoriteSymbols = prefs.getFavorites(),
            alerts = prefs.getAlerts(),
            authState = AuthState(
                email = prefs.getSavedEmail(),
                isLoggedIn = prefs.getSavedEmail() != null && prefs.getSavedToken() != null
            )
        )
    )
    val uiState: StateFlow<CoinGlassUiState> = _uiState.asStateFlow()

    init {
        fetchGlobalMarketData()
        fetchFearAndGreedIndex()
        fetchFiatExchangeRates()
        startBinanceMiniTickerWebSocket()
    }

    /**
     * Binds live coin list emitted by the existing SharedViewModel (CoinGecko API).
     */
    fun bindCoinsFromSharedViewModel(coins: List<CryptoCoin>?) {
        if (coins.isNullOrEmpty()) return
        val mapped = coins.map { CoinGlassMockProvider.fromCryptoCoin(it) }
        _uiState.update { state ->
            state.copy(
                cryptoAssets = mapped,
                isRefreshing = false
            )
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.setThemeMode(mode)
        _uiState.update { it.copy(themeMode = mode) }
    }

    fun setChartColorMode(mode: ChartColorMode) {
        prefs.setChartColorMode(mode)
        _uiState.update { it.copy(chartColorMode = mode) }
    }

    fun setCurrencyUnit(unit: CurrencyUnit) {
        prefs.setCurrencyUnit(unit)
        _uiState.update { it.copy(currencyUnit = unit) }
    }

    fun setLanguage(language: AppLanguage) {
        prefs.setLanguage(language)
        _uiState.update { it.copy(language = language) }
    }

    fun toggleFavorite(symbol: String) {
        val upper = symbol.uppercase(Locale.ROOT)
        _uiState.update { state ->
            val next = if (state.favoriteSymbols.contains(upper)) {
                state.favoriteSymbols - upper
            } else {
                state.favoriteSymbols + upper
            }
            prefs.setFavorites(next)
            state.copy(favoriteSymbols = next)
        }
    }

    fun toggleAlert(alertId: String, enabled: Boolean) {
        _uiState.update { state ->
            val updated = state.alerts.map {
                if (it.id == alertId) it.copy(isEnabled = enabled) else it
            }
            prefs.saveAlerts(updated)
            state.copy(alerts = updated)
        }
    }

    fun addAlert(
        type: AlertType,
        exchange: String,
        pair: String,
        condition: String,
        targetValue: String,
        note: String
    ) {
        val newAlert = AlertItem(
            id = "alert_${UUID.randomUUID().toString().take(8)}",
            type = type,
            exchange = exchange,
            pair = pair,
            condition = condition,
            targetValue = targetValue,
            note = note.ifBlank { "Tạo bởi người dùng trên $exchange" },
            isEnabled = true,
            createdAt = "Vừa xong"
        )
        _uiState.update { state ->
            val updated = listOf(newAlert) + state.alerts
            prefs.saveAlerts(updated)
            state.copy(alerts = updated)
        }
    }

    fun deleteAlert(alertId: String) {
        _uiState.update { state ->
            val updated = state.alerts.filterNot { it.id == alertId }
            prefs.saveAlerts(updated)
            state.copy(alerts = updated)
        }
    }

    fun refreshAllData() {
        _uiState.update { it.copy(isRefreshing = true) }
        fetchGlobalMarketData()
        fetchFearAndGreedIndex()
        fetchFiatExchangeRates()
    }

    // Preserved existing API: CoinGecko Global
    private fun fetchGlobalMarketData() {
        val request = Request.Builder()
            .url("https://api.coingecko.com/api/v3/global")
            .build()
        httpClient.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                Log.w("CoinGlassVM", "Global data unavailable: ${e.message}")
                _uiState.update { it.copy(isRefreshing = false) }
            }

            override fun onResponse(call: Call, response: Response) {
                response.use { res ->
                    if (!res.isSuccessful) return
                    val bodyStr = res.body?.string() ?: return
                    try {
                        val dataObj = JSONObject(bodyStr).getJSONObject("data")
                        val marketCap = dataObj.getJSONObject("total_market_cap").optDouble("usd", 0.0)
                        val volume = dataObj.getJSONObject("total_volume").optDouble("usd", 0.0)
                        val capChange = dataObj.optDouble("market_cap_change_percentage_24h_usd", 2.15)
                        _uiState.update { state ->
                            state.copy(
                                globalStats = state.globalStats.copy(
                                    totalMarketCapUsd = if (marketCap > 0) marketCap else state.globalStats.totalMarketCapUsd,
                                    totalVolume24hUsd = if (volume > 0) volume else state.globalStats.totalVolume24hUsd,
                                    openInterestChange24h = capChange
                                ),
                                isRefreshing = false
                            )
                        }
                    } catch (e: Exception) {
                        Log.e("CoinGlassVM", "Parse global error", e)
                    }
                }
            }
        })
    }

    // Preserved existing API: Alternative.me Fear & Greed
    private fun fetchFearAndGreedIndex() {
        val request = Request.Builder()
            .url("https://api.alternative.me/fng/")
            .build()
        httpClient.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                Log.w("CoinGlassVM", "Fear & Greed unavailable: ${e.message}")
            }

            override fun onResponse(call: Call, response: Response) {
                response.use { res ->
                    if (!res.isSuccessful) return
                    val bodyStr = res.body?.string() ?: return
                    try {
                        val dataObj = JSONObject(bodyStr).getJSONArray("data").getJSONObject(0)
                        val score = dataObj.optString("value", "55").toIntOrNull() ?: 55
                        val classification = dataObj.optString("value_classification", "Neutral")
                        val labelVi = CoinGlassFormatters.translateFearGreed(classification, score)
                        _uiState.update { state ->
                            state.copy(
                                globalStats = state.globalStats.copy(
                                    fearGreedValue = score,
                                    fearGreedLabelVi = labelVi
                                )
                            )
                        }
                    } catch (e: Exception) {
                        Log.e("CoinGlassVM", "Parse F&G error", e)
                    }
                }
            }
        })
    }

    // Preserved existing API: ExchangeRate-API (used by ConvertFragment & global Currency selector)
    private fun fetchFiatExchangeRates() {
        val request = Request.Builder()
            .url("https://api.exchangerate-api.com/v4/latest/USD")
            .build()
        httpClient.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                Log.w("CoinGlassVM", "Exchange rates unavailable: ${e.message}")
            }

            override fun onResponse(call: Call, response: Response) {
                response.use { res ->
                    if (!res.isSuccessful) return
                    val bodyStr = res.body?.string() ?: return
                    try {
                        val ratesObj = JSONObject(bodyStr).getJSONObject("rates")
                        val vnd = ratesObj.optDouble("VND", 25_400.0)
                        val eur = ratesObj.optDouble("EUR", 0.92)
                        val updatedMap = mutableMapOf("USD" to 1.0, "VND" to vnd, "EUR" to eur)
                        listOf("GBP", "JPY", "AUD", "SGD", "CAD").forEach { code ->
                            if (ratesObj.has(code)) {
                                updatedMap[code] = ratesObj.getDouble(code)
                            }
                        }
                        _uiState.update { state ->
                            state.copy(
                                vndPerUsd = vnd,
                                eurPerUsd = eur,
                                fiatRatesPerUsd = updatedMap
                            )
                        }
                    } catch (e: Exception) {
                        Log.e("CoinGlassVM", "Parse exchange rates error", e)
                    }
                }
            }
        })
    }

    // Preserved existing WebSocket: Binance realtime miniTicker stream
    private fun startBinanceMiniTickerWebSocket() {
        val request = Request.Builder()
            .url("wss://stream.binance.com:9443/ws/!miniTicker@arr")
            .build()
        binanceWebSocket = httpClient.newWebSocket(request, object : WebSocketListener() {
            override fun onMessage(webSocket: WebSocket, text: String) {
                val now = System.currentTimeMillis()
                // Throttle UI recomposition cleanly to every ~850ms for silky scrolling
                if (now - lastWsEmitMs < 850L) return
                lastWsEmitMs = now
                try {
                    val arr = JSONArray(text)
                    val updates = HashMap<String, Triple<Double, Double, Double>>(64)
                    for (i in 0 until arr.length()) {
                        val obj = arr.getJSONObject(i)
                        val sym = obj.optString("s", "")
                        if (!sym.endsWith("USDT")) continue
                        val close = obj.optDouble("c", 0.0)
                        val high = obj.optDouble("h", 0.0)
                        val low = obj.optDouble("l", 0.0)
                        if (close > 0 && close.isFinite()) {
                            updates[sym.removeSuffix("USDT")] = Triple(close, high, low)
                        }
                    }
                    if (updates.isEmpty()) return
                    _uiState.update { state ->
                        val nextList = state.cryptoAssets.map { asset ->
                            val tick = updates[asset.symbol.uppercase(Locale.ROOT)]
                            if (tick != null) {
                                val newPrice = tick.first
                                val dir = when {
                                    newPrice > asset.priceUsd -> 1
                                    newPrice < asset.priceUsd -> -1
                                    else -> 0
                                }
                                asset.copy(
                                    priceUsd = newPrice,
                                    high24hUsd = if (tick.second > 0) tick.second else asset.high24hUsd,
                                    low24hUsd = if (tick.third > 0) tick.third else asset.low24hUsd,
                                    tickDirection = dir
                                )
                            } else {
                                asset
                            }
                        }
                        state.copy(cryptoAssets = nextList)
                    }
                } catch (e: Exception) {
                    Log.w("CoinGlassVM", "WS parse warning: ${e.message}")
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                Log.w("CoinGlassVM", "Binance WS closed: ${t.message}")
            }
        })
    }

    // Preserved existing Auth logic: Supabase Login (ProfileFragment.java)
    fun loginSupabase(email: String, password: String) {
        val trimmedEmail = email.trim()
        val trimmedPass = password.trim()
        if (trimmedEmail.isEmpty() || trimmedPass.isEmpty()) {
            _uiState.update { it.copy(authState = it.authState.copy(statusMessage = "Vui lòng nhập đầy đủ Email và Mật khẩu")) }
            return
        }
        _uiState.update { it.copy(authState = it.authState.copy(isLoading = true, statusMessage = null)) }
        try {
            val jsonBody = JSONObject().apply {
                put("email", trimmedEmail)
                put("password", trimmedPass)
            }
            val body = jsonBody.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
            val request = Request.Builder()
                .url("${ProfileFragment.SUPABASE_URL}/auth/v1/token?grant_type=password")
                .addHeader("apikey", ProfileFragment.SUPABASE_KEY)
                .addHeader("Authorization", "Bearer ${ProfileFragment.SUPABASE_KEY}")
                .post(body)
                .build()

            httpClient.newCall(request).enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    _uiState.update {
                        it.copy(authState = it.authState.copy(isLoading = false, statusMessage = "Lỗi kết nối mạng: ${e.message}"))
                    }
                }

                override fun onResponse(call: Call, response: Response) {
                    response.use { res ->
                        val responseData = res.body?.string().orEmpty()
                        if (res.isSuccessful) {
                            try {
                                val jsonRes = JSONObject(responseData)
                                val token = jsonRes.getString("access_token")
                                val userEmail = jsonRes.getJSONObject("user").getString("email")
                                prefs.saveAuthSession(userEmail, token)
                                _uiState.update {
                                    it.copy(
                                        authState = AuthState(
                                            email = userEmail,
                                            isLoggedIn = true,
                                            isLoading = false,
                                            statusMessage = "Đăng nhập thành công!"
                                        )
                                    )
                                }
                            } catch (e: Exception) {
                                _uiState.update {
                                    it.copy(authState = it.authState.copy(isLoading = false, statusMessage = "Lỗi xử lý dữ liệu máy chủ"))
                                }
                            }
                        } else {
                            val errMsg = try {
                                val err = JSONObject(responseData)
                                err.optString("error_description", err.optString("msg", "Sai thông tin đăng nhập"))
                            } catch (_: Exception) {
                                "Đăng nhập thất bại (HTTP ${res.code})"
                            }
                            _uiState.update {
                                it.copy(authState = it.authState.copy(isLoading = false, statusMessage = errMsg))
                            }
                        }
                    }
                }
            })
        } catch (e: Exception) {
            _uiState.update { it.copy(authState = it.authState.copy(isLoading = false, statusMessage = "Lỗi hệ thống: ${e.message}")) }
        }
    }

    // Preserved existing Auth logic: Supabase Signup (RegisterFragment.java)
    fun registerSupabase(email: String, password: String, confirmPassword: String) {
        val trimmedEmail = email.trim()
        val trimmedPass = password.trim()
        val trimmedConfirm = confirmPassword.trim()
        if (trimmedEmail.isEmpty() || !android.util.Patterns.EMAIL_ADDRESS.matcher(trimmedEmail).matches()) {
            _uiState.update { it.copy(authState = it.authState.copy(statusMessage = "Vui lòng nhập địa chỉ Email hợp lệ")) }
            return
        }
        if (trimmedPass.length < 6) {
            _uiState.update { it.copy(authState = it.authState.copy(statusMessage = "Mật khẩu phải có ít nhất 6 ký tự")) }
            return
        }
        if (trimmedPass != trimmedConfirm) {
            _uiState.update { it.copy(authState = it.authState.copy(statusMessage = "Mật khẩu xác nhận không khớp")) }
            return
        }
        _uiState.update { it.copy(authState = it.authState.copy(isLoading = true, statusMessage = null)) }
        try {
            val jsonBody = JSONObject().apply {
                put("email", trimmedEmail)
                put("password", trimmedPass)
            }
            val body = jsonBody.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
            val request = Request.Builder()
                .url("${ProfileFragment.SUPABASE_URL}/auth/v1/signup")
                .addHeader("apikey", ProfileFragment.SUPABASE_KEY)
                .addHeader("Authorization", "Bearer ${ProfileFragment.SUPABASE_KEY}")
                .post(body)
                .build()

            httpClient.newCall(request).enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    _uiState.update {
                        it.copy(authState = it.authState.copy(isLoading = false, statusMessage = "Lỗi kết nối mạng: ${e.message}"))
                    }
                }

                override fun onResponse(call: Call, response: Response) {
                    response.use { res ->
                        val responseData = res.body?.string().orEmpty()
                        if (res.isSuccessful) {
                            _uiState.update {
                                it.copy(authState = it.authState.copy(isLoading = false, statusMessage = "Tạo tài khoản thành công! Vui lòng đăng nhập."))
                            }
                        } else {
                            val errMsg = try {
                                val err = JSONObject(responseData)
                                err.optString("msg", err.optString("error_description", "Đăng ký thất bại"))
                            } catch (_: Exception) {
                                "Đăng ký thất bại (HTTP ${res.code})"
                            }
                            _uiState.update {
                                it.copy(authState = it.authState.copy(isLoading = false, statusMessage = errMsg))
                            }
                        }
                    }
                }
            })
        } catch (e: Exception) {
            _uiState.update { it.copy(authState = it.authState.copy(isLoading = false, statusMessage = "Lỗi hệ thống: ${e.message}")) }
        }
    }

    fun logoutSupabase() {
        prefs.clearAuthSession()
        _uiState.update {
            it.copy(authState = AuthState(email = null, isLoggedIn = false, statusMessage = "Đã đăng xuất tài khoản"))
        }
    }

    fun clearAuthMessage() {
        _uiState.update { it.copy(authState = it.authState.copy(statusMessage = null)) }
    }

    fun findAssetBySymbol(symbol: String): MarketAsset {
        val upper = symbol.uppercase(Locale.ROOT)
        val state = _uiState.value
        val all = state.cryptoAssets + state.usStockAssets + state.commodityAssets + state.etfAssets
        return all.firstOrNull { it.symbol.equals(upper, ignoreCase = true) }
            ?: state.cryptoAssets.first()
    }

    override fun onCleared() {
        super.onCleared()
        binanceWebSocket?.cancel()
        binanceWebSocket = null
        httpClient.dispatcher.cancelAll()
    }
}
