package com.example.cryptotracker.ui.screens

import android.annotation.SuppressLint
import android.app.Activity
import android.content.pm.ActivityInfo
import android.graphics.Color as AndroidColor
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.cryptotracker.ui.components.CoinAvatar
import com.example.cryptotracker.ui.components.CoinGlassDivider
import com.example.cryptotracker.ui.components.PercentBadge
import com.example.cryptotracker.ui.data.CandlePoint
import com.example.cryptotracker.ui.data.CoinGlassFormatters
import com.example.cryptotracker.ui.data.CoinGlassMockProvider
import com.example.cryptotracker.ui.data.CoinGlassUiState
import com.example.cryptotracker.ui.data.MarketAsset
import com.example.cryptotracker.ui.data.MarketCategory
import com.example.cryptotracker.ui.theme.AccentBlue
import com.example.cryptotracker.ui.theme.AccentGold
import com.example.cryptotracker.ui.theme.CoinGlassTheme
import com.example.cryptotracker.ui.theme.HeatmapCyan
import com.example.cryptotracker.ui.theme.HeatmapYellow
import com.example.cryptotracker.ui.theme.TabularTextStyles
import kotlinx.coroutines.delay
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.util.Locale

@Composable
fun SuperchartDetailScreen(
    asset: MarketAsset,
    uiState: CoinGlassUiState,
    onBack: () -> Unit,
    onToggleFavorite: (String) -> Unit,
    onQuickCreateAlert: (String) -> Unit
) {
    val colors = CoinGlassTheme.colors
    val context = LocalContext.current
    val activity = context as? Activity

    var livePrice by remember(asset.symbol) { mutableDoubleStateOf(asset.priceUsd) }
    var liveHigh by remember(asset.symbol) { mutableDoubleStateOf(asset.high24hUsd) }
    var liveLow by remember(asset.symbol) { mutableDoubleStateOf(asset.low24hUsd) }
    var priceFlashDir by remember { mutableIntStateOf(0) }

    var selectedTimeframe by remember { mutableStateOf("15p") }
    var showOI by remember { mutableStateOf(true) }
    var showLiquidation by remember { mutableStateOf(true) }
    var showMA by remember { mutableStateOf(true) }
    var showMACD by remember { mutableStateOf(false) }
    var useTradingView by remember { mutableStateOf(false) }
    var isFullscreen by remember { mutableStateOf(false) }
    var selectedBottomTab by remember { mutableIntStateOf(0) } // 0=Sổ lệnh, 1=Thanh lý, 2=Funding
    var selectedOrderBookFilter by remember { mutableStateOf("Hợp nhất") }

    val isFavorite = uiState.favoriteSymbols.contains(asset.symbol.uppercase(Locale.ROOT))

    // Reset orientation automatically when leaving Superchart screen
    DisposableEffect(activity) {
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    // Preserved single-coin realtime Binance WebSocket (from DetailFragment.java)
    DisposableEffect(asset.symbol, asset.category) {
        if (asset.category != MarketCategory.CRYPTO) {
            onDispose {}
        } else {
            val client = OkHttpClient()
            val streamSymbol = asset.symbol.lowercase(Locale.ROOT) + "usdt"
            val req = Request.Builder()
                .url("wss://stream.binance.com:9443/ws/${streamSymbol}@miniTicker")
                .build()
            val ws = client.newWebSocket(req, object : WebSocketListener() {
                override fun onMessage(webSocket: WebSocket, text: String) {
                    try {
                        val obj = JSONObject(text)
                        val newPrice = obj.optDouble("c", 0.0)
                        val newHigh = obj.optDouble("h", 0.0)
                        val newLow = obj.optDouble("l", 0.0)
                        if (newPrice > 0 && newPrice.isFinite()) {
                            val dir = when {
                                newPrice > livePrice -> 1
                                newPrice < livePrice -> -1
                                else -> 0
                            }
                            livePrice = newPrice
                            if (newHigh > 0) liveHigh = newHigh
                            if (newLow > 0) liveLow = newLow
                            if (dir != 0) priceFlashDir = dir
                        }
                    } catch (_: Exception) {
                    }
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {}
            })
            onDispose {
                ws.cancel()
                client.dispatcher.cancelAll()
            }
        }
    }

    LaunchedEffect(priceFlashDir) {
        if (priceFlashDir != 0) {
            delay(550L)
            priceFlashDir = 0
        }
    }

    val candles = remember(asset.symbol, livePrice.toInt(), selectedTimeframe) {
        CoinGlassMockProvider.generateCandles(asset.symbol, livePrice, selectedTimeframe)
    }
    val orderBookPair = remember(asset.symbol, livePrice.toInt()) {
        CoinGlassMockProvider.generateOrderBook(asset.symbol, livePrice)
    }
    val liquidations = remember(asset.symbol, livePrice.toInt()) {
        CoinGlassMockProvider.generateLiquidations(asset.symbol, livePrice)
    }
    val fundingItems = remember(asset.symbol, asset.fundingRate) {
        CoinGlassMockProvider.generateExchangeFunding(asset.symbol, asset.fundingRate)
    }

    val toggleFullscreen = {
        isFullscreen = !isFullscreen
        activity?.requestedOrientation = if (isFullscreen) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    val priceTextColor = when (priceFlashDir) {
        1 -> colors.upColor
        -1 -> colors.downColor
        else -> colors.textPrimary
    }

    // Fullscreen Landscape Chart Mode
    if (isFullscreen) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "${asset.pairDisplay}  ",
                        style = TabularTextStyles.metricLarge,
                        color = colors.textPrimary
                    )
                    Text(
                        text = CoinGlassFormatters.formatPrice(livePrice, uiState.currencyUnit, uiState.vndPerUsd, uiState.eurPerUsd),
                        style = TabularTextStyles.metricLarge,
                        color = priceTextColor
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    PercentBadge(changePercent = asset.change24h)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("1p", "5p", "15p", "1H", "4H", "1D").forEach { tf ->
                        TimeframeChip(tf, selectedTimeframe == tf) { selectedTimeframe = tf }
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(colors.surface)
                            .border(1.dp, colors.border, RoundedCornerShape(6.dp))
                            .clickable(onClick = toggleFullscreen)
                            .padding(horizontal = 8.dp, vertical = 5.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.FullscreenExit,
                                contentDescription = "Thu nhỏ",
                                tint = colors.textPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Thu nhỏ", style = TabularTextStyles.dataMicro, color = colors.textPrimary)
                        }
                    }
                }
            }
            CoinGlassDivider()
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (useTradingView) {
                    TradingViewChartWebView(
                        symbol = asset.symbol,
                        timeframe = selectedTimeframe,
                        isDark = colors.isDark,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    InteractiveSuperchartCanvas(
                        candles = candles,
                        showOI = showOI,
                        showLiquidation = showLiquidation,
                        showMA = showMA,
                        showMACD = showMACD,
                        currencyUnit = uiState.currencyUnit,
                        vndRate = uiState.vndPerUsd,
                        eurRate = uiState.eurPerUsd,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
        return
    }

    // Portrait Standard Superchart Detail Layout
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        // Top App Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Quay lại",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            CoinAvatar(symbol = asset.symbol, imageUrl = asset.imageUrl, size = 26.dp)
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = asset.pairDisplay,
                    style = TabularTextStyles.metricLarge.copy(fontSize = 16.sp),
                    color = colors.textPrimary,
                    maxLines = 1
                )
                Text(
                    text = "${asset.name} · Vĩnh cửu & Giao ngay",
                    style = TabularTextStyles.dataMicro.copy(fontSize = 10.sp),
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.Outlined.NotificationsActive,
                contentDescription = "Tạo cảnh báo",
                tint = colors.textSecondary,
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { onQuickCreateAlert(asset.pairDisplay) }
                    .padding(6.dp)
            )
            Icon(
                imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                contentDescription = "Yêu thích",
                tint = if (isFavorite) colors.accentGold else colors.textSecondary,
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { onToggleFavorite(asset.symbol) }
                    .padding(6.dp)
            )
        }
        CoinGlassDivider()

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 20.dp)
        ) {
            // Price & 24h High/Low/Volume Stats Header
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1.1f)) {
                        Text(
                            text = CoinGlassFormatters.formatPrice(
                                livePrice,
                                uiState.currencyUnit,
                                uiState.vndPerUsd,
                                uiState.eurPerUsd
                            ),
                            style = TabularTextStyles.priceHero,
                            color = priceTextColor,
                            maxLines = 1
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            PercentBadge(changePercent = asset.change24h)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Funding ${CoinGlassFormatters.formatFundingRate(asset.fundingRate)}",
                                style = TabularTextStyles.dataMicro,
                                color = if (asset.fundingRate >= 0) colors.upColor else colors.downColor
                            )
                        }
                    }

                    // 2x2 Compact 24h Stats
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            StatMiniColumn(
                                label = "Cao 24h",
                                value = CoinGlassFormatters.formatPrice(liveHigh, uiState.currencyUnit, uiState.vndPerUsd, uiState.eurPerUsd)
                            )
                            StatMiniColumn(
                                label = "Thấp 24h",
                                value = CoinGlassFormatters.formatPrice(liveLow, uiState.currencyUnit, uiState.vndPerUsd, uiState.eurPerUsd),
                                alignEnd = true
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            StatMiniColumn(
                                label = "KL 24h",
                                value = CoinGlassFormatters.formatCompactCurrency(asset.volume24hUsd, uiState.currencyUnit, uiState.vndPerUsd, uiState.eurPerUsd)
                            )
                            StatMiniColumn(
                                label = "Hợp đồng mở",
                                value = CoinGlassFormatters.formatCompactCurrency(asset.openInterestUsd, uiState.currencyUnit, uiState.vndPerUsd, uiState.eurPerUsd),
                                alignEnd = true
                            )
                        }
                    }
                }
                CoinGlassDivider()
            }

            // Timeframe & Fullscreen Bar
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf("1p", "5p", "15p", "1H", "4H", "1D").forEach { tf ->
                            TimeframeChip(tf, selectedTimeframe == tf) { selectedTimeframe = tf }
                        }
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    // Chart Engine Switch (Superchart vs TradingView WebView)
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(if (useTradingView) colors.accentBlue.copy(alpha = 0.14f) else colors.surface)
                            .border(1.dp, if (useTradingView) colors.accentBlue else colors.border, RoundedCornerShape(5.dp))
                            .clickable { useTradingView = !useTradingView }
                            .padding(horizontal = 7.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = if (useTradingView) "TradingView" else "Superchart",
                            style = TabularTextStyles.dataMicro.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                            color = if (useTradingView) colors.accentBlue else colors.textPrimary
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    // Landscape Fullscreen Button
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(colors.surface)
                            .border(1.dp, colors.border, RoundedCornerShape(5.dp))
                            .clickable(onClick = toggleFullscreen),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Fullscreen,
                            contentDescription = "Xoay ngang toàn màn hình",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Interactive Chart Area
            item {
                val chartHeight = if (showMACD && !useTradingView) 300.dp else 248.dp
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(chartHeight)
                        .background(colors.background)
                ) {
                    if (useTradingView) {
                        TradingViewChartWebView(
                            symbol = asset.symbol,
                            timeframe = selectedTimeframe,
                            isDark = colors.isDark,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        InteractiveSuperchartCanvas(
                            candles = candles,
                            showOI = showOI,
                            showLiquidation = showLiquidation,
                            showMA = showMA,
                            showMACD = showMACD,
                            currencyUnit = uiState.currencyUnit,
                            vndRate = uiState.vndPerUsd,
                            eurRate = uiState.eurPerUsd,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }

            // Indicators Toggle Row: Hợp đồng mở OI, Dữ liệu thanh lý, MA, MACD
            item {
                CoinGlassDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Chỉ báo:",
                        style = TabularTextStyles.dataMicro,
                        color = colors.textSecondary
                    )
                    IndicatorChip("Hợp đồng mở OI", showOI, AccentBlue) { showOI = !showOI }
                    IndicatorChip("Dữ liệu thanh lý", showLiquidation, AccentGold) { showLiquidation = !showLiquidation }
                    IndicatorChip("MA", showMA, Color(0xFF8B5CF6)) { showMA = !showMA }
                    IndicatorChip("MACD", showMACD, colors.upColor) { showMACD = !showMACD }
                }
                CoinGlassDivider()
            }

            // Bottom Sub-Tabs: Sổ lệnh | Thanh lý | Funding
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.surface)
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    listOf("Sổ lệnh", "Thanh lý", "Funding").forEachIndexed { idx, label ->
                        val selected = selectedBottomTab == idx
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clickable { selectedBottomTab = idx }
                                .padding(top = 10.dp)
                        ) {
                            Text(
                                text = label,
                                style = TabularTextStyles.dataRegular.copy(
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (selected) colors.textPrimary else colors.textSecondary
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Box(
                                modifier = Modifier
                                    .width(28.dp)
                                    .height(2.5.dp)
                                    .background(if (selected) colors.accentBlue else Color.Transparent)
                            )
                        }
                    }
                }
                CoinGlassDivider()
            }

            // Sub-Tab Content
            item {
                when (selectedBottomTab) {
                    0 -> ConsolidatedOrderBookSection(
                        bids = orderBookPair.first,
                        asks = orderBookPair.second,
                        selectedFilter = selectedOrderBookFilter,
                        onFilterChange = { selectedOrderBookFilter = it },
                        uiState = uiState
                    )
                    1 -> LiveLiquidationsSection(
                        events = liquidations,
                        uiState = uiState
                    )
                    else -> MultiExchangeFundingSection(
                        items = fundingItems,
                        uiState = uiState
                    )
                }
            }
        }
    }
}

@Composable
private fun StatMiniColumn(
    label: String,
    value: String,
    alignEnd: Boolean = false
) {
    val colors = CoinGlassTheme.colors
    Column(horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start) {
        Text(
            text = label,
            style = TabularTextStyles.dataMicro.copy(fontSize = 10.sp),
            color = colors.textSecondary
        )
        Text(
            text = value,
            style = TabularTextStyles.dataMicro.copy(fontWeight = FontWeight.SemiBold),
            color = colors.textPrimary,
            maxLines = 1
        )
    }
}

@Composable
private fun TimeframeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = CoinGlassTheme.colors
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(if (selected) colors.accentBlue.copy(alpha = 0.14f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = label,
            style = TabularTextStyles.dataMicro.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = if (selected) colors.accentBlue else colors.textSecondary
        )
    }
}

@Composable
private fun IndicatorChip(label: String, active: Boolean, dotColor: Color, onClick: () -> Unit) {
    val colors = CoinGlassTheme.colors
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (active) dotColor.copy(alpha = 0.14f) else colors.surface)
            .border(1.dp, if (active) dotColor else colors.border, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(if (active) dotColor else colors.textSecondary.copy(alpha = 0.4f))
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = label,
            style = TabularTextStyles.dataMicro.copy(
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
            ),
            color = if (active) colors.textPrimary else colors.textSecondary
        )
    }
}

@Composable
private fun InteractiveSuperchartCanvas(
    candles: List<CandlePoint>,
    showOI: Boolean,
    showLiquidation: Boolean,
    showMA: Boolean,
    showMACD: Boolean,
    currencyUnit: com.example.cryptotracker.ui.data.CurrencyUnit,
    vndRate: Double,
    eurRate: Double,
    modifier: Modifier = Modifier
) {
    val colors = CoinGlassTheme.colors
    var inspectedIndex by remember { mutableIntStateOf(-1) }

    val minPrice = candles.minOfOrNull { it.low } ?: 0.0
    val maxPrice = candles.maxOfOrNull { it.high } ?: 1.0
    val priceRange = (maxPrice - minPrice).coerceAtLeast(maxPrice * 0.002)

    val minOi = candles.minOfOrNull { it.openInterest } ?: 0.0
    val maxOi = candles.maxOfOrNull { it.openInterest } ?: 1.0
    val oiRange = (maxOi - minOi).coerceAtLeast(1.0)

    val activeCandle = if (inspectedIndex in candles.indices) candles[inspectedIndex] else candles.lastOrNull()

    Column(modifier = modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
        // OHLC + Indicator Live Legend Header
        if (activeCandle != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Mở: ${CoinGlassFormatters.formatPrice(activeCandle.open, currencyUnit, vndRate, eurRate)}",
                    style = TabularTextStyles.dataMicro.copy(fontSize = 10.sp),
                    color = colors.textSecondary
                )
                Text(
                    text = "Cao: ${CoinGlassFormatters.formatPrice(activeCandle.high, currencyUnit, vndRate, eurRate)}",
                    style = TabularTextStyles.dataMicro.copy(fontSize = 10.sp),
                    color = colors.upColor
                )
                Text(
                    text = "Thấp: ${CoinGlassFormatters.formatPrice(activeCandle.low, currencyUnit, vndRate, eurRate)}",
                    style = TabularTextStyles.dataMicro.copy(fontSize = 10.sp),
                    color = colors.downColor
                )
                Text(
                    text = "Đóng: ${CoinGlassFormatters.formatPrice(activeCandle.close, currencyUnit, vndRate, eurRate)}",
                    style = TabularTextStyles.dataMicro.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                    color = colors.textPrimary
                )
                if (showOI) {
                    Text(
                        text = "OI: ${CoinGlassFormatters.formatCompactCurrency(activeCandle.openInterest, currencyUnit, vndRate, eurRate)}",
                        style = TabularTextStyles.dataMicro.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                        color = AccentBlue
                    )
                }
            }
        }

        // Main Candlestick + OI + Liquidation + MA + Optional MACD Canvas
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(candles) {
                        detectTapGestures { offset ->
                            val chartWidth = size.width - 56.dp.toPx()
                            val idx = ((offset.x / chartWidth.coerceAtLeast(1f)) * candles.size)
                                .toInt()
                                .coerceIn(0, candles.lastIndex)
                            inspectedIndex = if (inspectedIndex == idx) -1 else idx
                        }
                    }
            ) {
                if (candles.isEmpty()) return@Canvas
                val rightAxisWidth = 54.dp.toPx()
                val chartW = (size.width - rightAxisWidth).coerceAtLeast(10f)
                val macdHeight = if (showMACD) size.height * 0.24f else 0f
                val mainH = (size.height - macdHeight - 6.dp.toPx()).coerceAtLeast(40f)
                val stepX = chartW / candles.size
                val candleBodyW = (stepX * 0.62f).coerceIn(3f, 14f)

                // Horizontal Grid Lines
                val gridLines = 4
                for (g in 0..gridLines) {
                    val y = (mainH / gridLines) * g
                    drawLine(
                        color = colors.border.copy(alpha = 0.7f),
                        start = Offset(0f, y),
                        end = Offset(chartW, y),
                        strokeWidth = 1f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
                    )
                }

                // OI Line Overlay
                if (showOI) {
                    val oiPath = Path()
                    candles.forEachIndexed { idx, c ->
                        val x = idx * stepX + stepX / 2f
                        val norm = ((c.openInterest - minOi) / oiRange).toFloat()
                        val y = mainH * (0.92f - norm * 0.55f)
                        if (idx == 0) oiPath.moveTo(x, y) else oiPath.lineTo(x, y)
                    }
                    drawPath(
                        path = oiPath,
                        color = AccentBlue.copy(alpha = 0.75f),
                        style = Stroke(width = 2.2f)
                    )
                }

                // Candlesticks + Liquidation Bubbles
                candles.forEachIndexed { idx, c ->
                    val centerX = idx * stepX + stepX / 2f
                    val isUp = c.close >= c.open
                    val barColor = if (isUp) colors.upColor else colors.downColor

                    fun yFor(price: Double): Float {
                        val norm = ((price - minPrice) / priceRange).toFloat()
                        return mainH * (0.94f - norm * 0.86f)
                    }

                    val highY = yFor(c.high)
                    val lowY = yFor(c.low)
                    val openY = yFor(c.open)
                    val closeY = yFor(c.close)

                    // Wick
                    drawLine(
                        color = barColor,
                        start = Offset(centerX, highY),
                        end = Offset(centerX, lowY),
                        strokeWidth = 1.6f
                    )
                    // Body
                    val top = minOf(openY, closeY)
                    val bodyH = (maxOf(openY, closeY) - top).coerceAtLeast(2.2f)
                    drawRect(
                        color = barColor,
                        topLeft = Offset(centerX - candleBodyW / 2f, top),
                        size = Size(candleBodyW, bodyH)
                    )

                    // Liquidation Markers
                    if (showLiquidation && c.liquidationUsd > 0) {
                        val radius = ((c.liquidationUsd / 45_000_000.0).toFloat() * 7f).coerceIn(3f, 8.5f)
                        val markerY = if (c.isLongLiqDominant) lowY + 4f else highY - 4f
                        val liqColor = if (c.isLongLiqDominant) HeatmapYellow else HeatmapCyan
                        drawCircle(
                            color = liqColor.copy(alpha = 0.35f),
                            radius = radius * 1.6f,
                            center = Offset(centerX, markerY.coerceIn(6f, mainH - 6f))
                        )
                        drawCircle(
                            color = liqColor,
                            radius = radius * 0.7f,
                            center = Offset(centerX, markerY.coerceIn(6f, mainH - 6f))
                        )
                    }
                }

                // MA(7) & MA(25) Lines
                if (showMA) {
                    fun drawMa(period: Int, lineColor: Color) {
                        val path = Path()
                        var started = false
                        for (i in candles.indices) {
                            val startIdx = (i - period + 1).coerceAtLeast(0)
                            val avg = candles.subList(startIdx, i + 1).map { it.close }.average()
                            val x = i * stepX + stepX / 2f
                            val norm = ((avg - minPrice) / priceRange).toFloat()
                            val y = mainH * (0.94f - norm * 0.86f)
                            if (!started) {
                                path.moveTo(x, y)
                                started = true
                            } else {
                                path.lineTo(x, y)
                            }
                        }
                        drawPath(path = path, color = lineColor, style = Stroke(width = 2.0f))
                    }
                    drawMa(7, AccentGold)
                    drawMa(20, Color(0xFF8B5CF6))
                }

                // Inspected Crosshair
                if (inspectedIndex in candles.indices) {
                    val cx = inspectedIndex * stepX + stepX / 2f
                    drawLine(
                        color = colors.textSecondary.copy(alpha = 0.8f),
                        start = Offset(cx, 0f),
                        end = Offset(cx, mainH),
                        strokeWidth = 1.2f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f))
                    )
                }

                // Optional MACD Sub-Pane
                if (showMACD && macdHeight > 20f) {
                    val topY = mainH + 8.dp.toPx()
                    val midY = topY + macdHeight / 2f
                    drawLine(
                        color = colors.border,
                        start = Offset(0f, topY),
                        end = Offset(chartW, topY),
                        strokeWidth = 1f
                    )
                    drawLine(
                        color = colors.border.copy(alpha = 0.6f),
                        start = Offset(0f, midY),
                        end = Offset(chartW, midY),
                        strokeWidth = 1f
                    )
                    val difPath = Path()
                    val deaPath = Path()
                    candles.forEachIndexed { i, _ ->
                        val shortAvg = candles.subList((i - 5).coerceAtLeast(0), i + 1).map { it.close }.average()
                        val longAvg = candles.subList((i - 14).coerceAtLeast(0), i + 1).map { it.close }.average()
                        val hist = ((shortAvg - longAvg) / priceRange).toFloat().coerceIn(-0.45f, 0.45f)
                        val barH = hist * (macdHeight * 0.9f)
                        val x = i * stepX + stepX / 2f
                        val cColor = if (hist >= 0) colors.upColor else colors.downColor
                        drawRect(
                            color = cColor.copy(alpha = 0.75f),
                            topLeft = Offset(x - candleBodyW / 2f, if (barH >= 0) midY - barH else midY),
                            size = Size(candleBodyW, kotlin.math.abs(barH).coerceAtLeast(1.5f))
                        )
                        val difY = midY - barH * 0.85f
                        val deaY = midY - barH * 0.45f
                        if (i == 0) {
                            difPath.moveTo(x, difY)
                            deaPath.moveTo(x, deaY)
                        } else {
                            difPath.lineTo(x, difY)
                            deaPath.lineTo(x, deaY)
                        }
                    }
                    drawPath(difPath, AccentGold, style = Stroke(width = 1.6f))
                    drawPath(deaPath, AccentBlue, style = Stroke(width = 1.6f))
                }
            }

            // Right-edge Price Axis Labels
            Column(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .width(54.dp)
                    .fillMaxHeight()
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End
            ) {
                listOf(maxPrice, (maxPrice + minPrice) / 2.0, minPrice).forEach { p ->
                    Text(
                        text = CoinGlassFormatters.formatPrice(p, currencyUnit, vndRate, eurRate)
                            .replace(" ₫", ""),
                        style = TabularTextStyles.dataMicro.copy(fontSize = 9.sp),
                        color = colors.textSecondary,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun TradingViewChartWebView(
    symbol: String,
    timeframe: String,
    isDark: Boolean,
    modifier: Modifier = Modifier
) {
    val tvInterval = when (timeframe) {
        "1p" -> "1"
        "5p" -> "5"
        "15p" -> "15"
        "1H" -> "60"
        "4H" -> "240"
        else -> "D"
    }
    val tvTheme = if (isDark) "dark" else "light"
    val bgHex = if (isDark) "#0B0E11" else "#FFFFFF"
    val gridColor = if (isDark) "rgba(43,49,57,0.6)" else "rgba(230,232,234,0.8)"
    val chartSymbol = "BINANCE:${symbol.uppercase(Locale.ROOT)}USDT"

    val htmlData = remember(chartSymbol, tvInterval, tvTheme) {
        """
        <!DOCTYPE html><html><head>
        <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no"/>
        <style>html, body { margin:0; padding:0; width:100%; height:100%; overflow:hidden; background-color:$bgHex; }</style>
        </head><body>
        <div class="tradingview-widget-container" style="height:100%;width:100%">
        <div id="tradingview_chart" style="height:100%;width:100%"></div>
        <script type="text/javascript" src="https://s3.tradingview.com/tv.js"></script>
        <script type="text/javascript">
        new TradingView.widget({
          "autosize": true,
          "symbol": "$chartSymbol",
          "interval": "$tvInterval",
          "timezone": "Asia/Ho_Chi_Minh",
          "theme": "$tvTheme",
          "style": "1",
          "locale": "vi",
          "enable_publishing": false,
          "hide_top_toolbar": true,
          "hide_legend": true,
          "save_image": false,
          "backgroundColor": "$bgHex",
          "gridColor": "$gridColor",
          "container_id": "tradingview_chart"
        });
        </script></div></body></html>
        """.trimIndent()
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            WebView(ctx).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.loadWithOverviewMode = true
                settings.useWideViewPort = true
                setBackgroundColor(if (isDark) AndroidColor.parseColor("#0B0E11") else AndroidColor.WHITE)
                webViewClient = WebViewClient()
                loadDataWithBaseURL("https://www.tradingview.com", htmlData, "text/html", "UTF-8", null)
            }
        },
        update = { webView ->
            webView.setBackgroundColor(if (isDark) AndroidColor.parseColor("#0B0E11") else AndroidColor.WHITE)
            webView.loadDataWithBaseURL("https://www.tradingview.com", htmlData, "text/html", "UTF-8", null)
        }
    )
}

@Composable
private fun ConsolidatedOrderBookSection(
    bids: List<com.example.cryptotracker.ui.data.OrderBookLevel>,
    asks: List<com.example.cryptotracker.ui.data.OrderBookLevel>,
    selectedFilter: String,
    onFilterChange: (String) -> Unit,
    uiState: CoinGlassUiState
) {
    val colors = CoinGlassTheme.colors
    val filteredBids = if (selectedFilter == "Hợp nhất") bids else bids.filter { it.exchange == selectedFilter }.ifEmpty { bids }
    val filteredAsks = if (selectedFilter == "Hợp nhất") asks else asks.filter { it.exchange == selectedFilter }.ifEmpty { asks }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(12.dp)
    ) {
        // Multi-exchange filter row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Sổ lệnh hợp nhất nhiều sàn",
                style = TabularTextStyles.dataCompact.copy(fontWeight = FontWeight.Bold),
                color = colors.textPrimary
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("Hợp nhất", "Binance", "Bybit", "OKX").forEach { ex ->
                    val sel = selectedFilter == ex
                    Text(
                        text = ex,
                        style = TabularTextStyles.dataMicro.copy(fontSize = 10.sp),
                        color = if (sel) colors.accentBlue else colors.textSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (sel) colors.accentBlue.copy(alpha = 0.14f) else colors.surface)
                            .clickable { onFilterChange(ex) }
                            .padding(horizontal = 6.dp, vertical = 3.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Column headers
        Row(modifier = Modifier.fillMaxWidth()) {
            Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("KL Mua", style = TabularTextStyles.dataMicro, color = colors.textSecondary)
                Text("Giá Mua", style = TabularTextStyles.dataMicro, color = colors.textSecondary)
            }
            Spacer(modifier = Modifier.width(8.dp))
            Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Giá Bán", style = TabularTextStyles.dataMicro, color = colors.textSecondary)
                Text("KL Bán", style = TabularTextStyles.dataMicro, color = colors.textSecondary)
            }
        }
        Spacer(modifier = Modifier.height(6.dp))

        val rows = minOf(filteredBids.size, filteredAsks.size)
        for (i in 0 until rows) {
            val bid = filteredBids[i]
            val ask = filteredAsks[i]
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Bid Side (Green Depth Bar)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(24.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .fillMaxHeight()
                            .fillMaxWidth(bid.depthFraction)
                            .background(colors.upBackground)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = CoinGlassFormatters.formatCompactCurrency(bid.totalUsd, uiState.currencyUnit, uiState.vndPerUsd, uiState.eurPerUsd),
                            style = TabularTextStyles.dataMicro,
                            color = colors.textPrimary
                        )
                        Text(
                            text = CoinGlassFormatters.formatPrice(bid.price, uiState.currencyUnit, uiState.vndPerUsd, uiState.eurPerUsd),
                            style = TabularTextStyles.dataMicro.copy(fontWeight = FontWeight.Bold),
                            color = colors.upColor
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                // Ask Side (Red Depth Bar)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(24.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .fillMaxHeight()
                            .fillMaxWidth(ask.depthFraction)
                            .background(colors.downBackground)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = CoinGlassFormatters.formatPrice(ask.price, uiState.currencyUnit, uiState.vndPerUsd, uiState.eurPerUsd),
                            style = TabularTextStyles.dataMicro.copy(fontWeight = FontWeight.Bold),
                            color = colors.downColor
                        )
                        Text(
                            text = CoinGlassFormatters.formatCompactCurrency(ask.totalUsd, uiState.currencyUnit, uiState.vndPerUsd, uiState.eurPerUsd),
                            style = TabularTextStyles.dataMicro,
                            color = colors.textPrimary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveLiquidationsSection(
    events: List<com.example.cryptotracker.ui.data.LiquidationEvent>,
    uiState: CoinGlassUiState
) {
    val colors = CoinGlassTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Thời gian / Sàn", style = TabularTextStyles.dataMicro, color = colors.textSecondary, modifier = Modifier.weight(1.1f))
            Text("Vị thế", style = TabularTextStyles.dataMicro, color = colors.textSecondary, modifier = Modifier.weight(0.7f))
            Text("Giá thanh lý", style = TabularTextStyles.dataMicro, color = colors.textSecondary, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
            Text("Giá trị", style = TabularTextStyles.dataMicro, color = colors.textSecondary, textAlign = TextAlign.End, modifier = Modifier.weight(0.9f))
        }
        CoinGlassDivider()
        events.forEach { ev ->
            val sideColor = if (ev.isLong) colors.downColor else colors.upColor
            val sideBg = if (ev.isLong) colors.downBackground else colors.upBackground
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1.1f)) {
                    Text(ev.exchange, style = TabularTextStyles.dataCompact.copy(fontWeight = FontWeight.Bold), color = colors.textPrimary)
                    Text(ev.time, style = TabularTextStyles.dataMicro.copy(fontSize = 10.sp), color = colors.textSecondary)
                }
                Box(modifier = Modifier.weight(0.7f)) {
                    Text(
                        text = if (ev.isLong) "Cháy Long" else "Cháy Short",
                        style = TabularTextStyles.dataMicro.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                        color = sideColor,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(sideBg)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Text(
                    text = CoinGlassFormatters.formatPrice(ev.price, uiState.currencyUnit, uiState.vndPerUsd, uiState.eurPerUsd),
                    style = TabularTextStyles.dataMicro,
                    color = colors.textPrimary,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = CoinGlassFormatters.formatCompactCurrency(ev.valueUsd, uiState.currencyUnit, uiState.vndPerUsd, uiState.eurPerUsd),
                    style = TabularTextStyles.dataCompact.copy(fontWeight = FontWeight.Bold),
                    color = sideColor,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(0.9f)
                )
            }
            CoinGlassDivider()
        }
    }
}

@Composable
private fun MultiExchangeFundingSection(
    items: List<com.example.cryptotracker.ui.data.ExchangeFundingItem>,
    uiState: CoinGlassUiState
) {
    val colors = CoinGlassTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Sàn giao dịch", style = TabularTextStyles.dataMicro, color = colors.textSecondary, modifier = Modifier.weight(1f))
            Text("Funding hiện tại", style = TabularTextStyles.dataMicro, color = colors.textSecondary, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
            Text("Dự kiến 8h", style = TabularTextStyles.dataMicro, color = colors.textSecondary, textAlign = TextAlign.End, modifier = Modifier.weight(0.9f))
            Text("Đếm ngược", style = TabularTextStyles.dataMicro, color = colors.textSecondary, textAlign = TextAlign.End, modifier = Modifier.weight(0.85f))
        }
        CoinGlassDivider()
        items.forEach { item ->
            val rateColor = if (item.ratePercent >= 0) colors.upColor else colors.downColor
            val predColor = if (item.predictedPercent >= 0) colors.upColor else colors.downColor
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(item.exchange, style = TabularTextStyles.dataCompact.copy(fontWeight = FontWeight.Bold), color = colors.textPrimary)
                    Text(
                        text = "OI ${CoinGlassFormatters.formatCompactCurrency(item.openInterestUsd, uiState.currencyUnit, uiState.vndPerUsd, uiState.eurPerUsd)}",
                        style = TabularTextStyles.dataMicro.copy(fontSize = 10.sp),
                        color = colors.textSecondary
                    )
                }
                Text(
                    text = CoinGlassFormatters.formatFundingRate(item.ratePercent),
                    style = TabularTextStyles.dataCompact.copy(fontWeight = FontWeight.Bold),
                    color = rateColor,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = CoinGlassFormatters.formatFundingRate(item.predictedPercent),
                    style = TabularTextStyles.dataCompact,
                    color = predColor,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(0.9f)
                )
                Text(
                    text = item.nextFundingCountdown,
                    style = TabularTextStyles.dataMicro,
                    color = colors.textSecondary,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(0.85f)
                )
            }
            CoinGlassDivider()
        }
    }
}
