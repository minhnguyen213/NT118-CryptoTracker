package com.example.cryptotracker.ui.screens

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.cryptotracker.ui.components.CoinGlassDivider
import com.example.cryptotracker.ui.components.LongShortRatioBar
import com.example.cryptotracker.ui.data.CoinGlassFormatters
import com.example.cryptotracker.ui.data.CoinGlassMockProvider
import com.example.cryptotracker.ui.data.CoinGlassUiState
import com.example.cryptotracker.ui.theme.AccentBlue
import com.example.cryptotracker.ui.theme.AccentGold
import com.example.cryptotracker.ui.theme.CoinGlassTheme
import com.example.cryptotracker.ui.theme.HeatmapCyan
import com.example.cryptotracker.ui.theme.HeatmapDeepPurple
import com.example.cryptotracker.ui.theme.HeatmapIndigo
import com.example.cryptotracker.ui.theme.HeatmapTeal
import com.example.cryptotracker.ui.theme.HeatmapYellow
import com.example.cryptotracker.ui.theme.TabularTextStyles
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

private enum class DerivativesTab(val label: String) {
    HEATMAP("Bản đồ nhiệt thanh lý"),
    LIQ_MAP("Bản đồ thanh lý"),
    LONG_SHORT("Tỷ lệ Long/Short"),
    ETF_FLOW("Dòng vốn ETF")
}

@Composable
fun DataCenterScreen(
    uiState: CoinGlassUiState
) {
    val colors = CoinGlassTheme.colors
    var selectedTab by remember { mutableStateOf(DerivativesTab.HEATMAP) }
    var selectedCoin by remember { mutableStateOf("BTC") }
    var selectedHeatmapRange by remember { mutableStateOf("24H") }
    var selectedExchange by remember { mutableStateOf("Tất cả sàn") }
    var selectedLsTimeframe by remember { mutableStateOf("1H") }

    val coinAsset = remember(uiState.cryptoAssets, selectedCoin) {
        uiState.cryptoAssets.firstOrNull { it.symbol.equals(selectedCoin, ignoreCase = true) }
            ?: uiState.cryptoAssets.first()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Trung tâm dữ liệu phái sinh",
                    style = TabularTextStyles.metricLarge.copy(fontSize = 18.sp),
                    color = colors.textPrimary
                )
                Text(
                    text = "Phân tích thanh khoản, đòn bẩy và dòng tiền tổ chức",
                    style = TabularTextStyles.dataMicro,
                    color = colors.textSecondary
                )
            }
        }

        // Top Switcher Tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            DerivativesTab.entries.forEach { tab ->
                val selected = selectedTab == tab
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clickable { selectedTab = tab }
                        .padding(vertical = 6.dp)
                ) {
                    Text(
                        text = tab.label,
                        style = TabularTextStyles.dataRegular.copy(
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (selected) colors.textPrimary else colors.textSecondary
                    )
                    Spacer(modifier = Modifier.height(5.dp))
                    Box(
                        modifier = Modifier
                            .width(30.dp)
                            .height(2.5.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(if (selected) colors.accentBlue else Color.Transparent)
                    )
                }
            }
        }
        CoinGlassDivider()

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (selectedTab) {
                DerivativesTab.HEATMAP -> {
                    item {
                        LiquidationHeatmapSection(
                            symbol = coinAsset.symbol,
                            currentPriceUsd = coinAsset.priceUsd,
                            selectedRange = selectedHeatmapRange,
                            selectedExchange = selectedExchange,
                            uiState = uiState,
                            onSelectCoin = { selectedCoin = it },
                            onSelectRange = { selectedHeatmapRange = it },
                            onSelectExchange = { selectedExchange = it }
                        )
                    }
                }
                DerivativesTab.LIQ_MAP -> {
                    item {
                        LiquidationMapSection(
                            symbol = coinAsset.symbol,
                            currentPriceUsd = coinAsset.priceUsd,
                            uiState = uiState,
                            onSelectCoin = { selectedCoin = it }
                        )
                    }
                }
                DerivativesTab.LONG_SHORT -> {
                    item {
                        LongShortRatioSection(
                            selectedTimeframe = selectedLsTimeframe,
                            onSelectTimeframe = { selectedLsTimeframe = it },
                            uiState = uiState
                        )
                    }
                }
                DerivativesTab.ETF_FLOW -> {
                    item {
                        EtfFlowSection(uiState = uiState)
                    }
                }
            }
        }
    }
}

@Composable
private fun LiquidationHeatmapSection(
    symbol: String,
    currentPriceUsd: Double,
    selectedRange: String,
    selectedExchange: String,
    uiState: CoinGlassUiState,
    onSelectCoin: (String) -> Unit,
    onSelectRange: (String) -> Unit,
    onSelectExchange: (String) -> Unit
) {
    val colors = CoinGlassTheme.colors
    val candles = remember(symbol, currentPriceUsd.toInt(), selectedRange) {
        CoinGlassMockProvider.generateCandles(symbol, currentPriceUsd, selectedRange, count = 42)
    }

    val minP = (candles.minOfOrNull { it.low } ?: currentPriceUsd * 0.94) * 0.975
    val maxP = (candles.maxOfOrNull { it.high } ?: currentPriceUsd * 1.06) * 1.025
    val rangeP = (maxP - minP).coerceAtLeast(currentPriceUsd * 0.01)

    // Precompute key liquidation bands (2 high-intensity Short pools above, 2 Long pools below)
    val upperHotLevel1 = currentPriceUsd * 1.024
    val upperHotLevel2 = currentPriceUsd * 1.046
    val lowerHotLevel1 = currentPriceUsd * 0.976
    val lowerHotLevel2 = currentPriceUsd * 0.955

    var inspectedRow by remember { mutableIntStateOf(-1) }
    val heatmapRows = 32

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Filter Bar: Coin + Timeframe + Exchange
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("BTC", "ETH", "SOL", "BNB", "XRP").forEach { sym ->
                FilterPill(label = sym, selected = symbol == sym) { onSelectCoin(sym) }
            }
            Spacer(modifier = Modifier.width(4.dp))
            listOf("12H", "24H", "3N", "7N", "30N").forEach { tf ->
                FilterPill(label = tf, selected = selectedRange == tf) { onSelectRange(tf) }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("Tất cả sàn", "Binance", "Bybit", "OKX").forEach { ex ->
                FilterPill(label = ex, selected = selectedExchange == ex) { onSelectExchange(ex) }
            }
        }

        // Hero Liquidation Heatmap Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(HeatmapDeepPurple)
                .border(1.dp, colors.border, RoundedCornerShape(10.dp))
                .padding(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Bản đồ nhiệt thanh lý $symbol/USDT ($selectedRange)",
                        style = TabularTextStyles.dataRegular.copy(fontWeight = FontWeight.Bold),
                        color = Color.White
                    )
                    Text(
                        text = "$selectedExchange · Đòn bẩy thanh khoản màu Vàng sáng / Xanh lơ",
                        style = TabularTextStyles.dataMicro.copy(fontSize = 10.sp),
                        color = Color(0xFFB5A9D6)
                    )
                }
                Text(
                    text = CoinGlassFormatters.formatPrice(currentPriceUsd, uiState.currencyUnit, uiState.vndPerUsd, uiState.eurPerUsd),
                    style = TabularTextStyles.dataCompact.copy(fontWeight = FontWeight.Bold),
                    color = HeatmapYellow
                )
            }

            if (inspectedRow in 0 until heatmapRows) {
                val inspectedPrice = maxP - (inspectedRow.toDouble() / heatmapRows) * rangeP
                val estLiq = (42.0 + abs(sin(inspectedRow * 0.9)) * 188.0) * 1_000_000.0
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF2B1554))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Mức giá: ${CoinGlassFormatters.formatPrice(inspectedPrice, uiState.currencyUnit, uiState.vndPerUsd, uiState.eurPerUsd)}",
                        style = TabularTextStyles.dataMicro.copy(fontWeight = FontWeight.Bold),
                        color = HeatmapCyan
                    )
                    Text(
                        text = "Thanh khoản ước tính: ${CoinGlassFormatters.formatCompactCurrency(estLiq, uiState.currencyUnit, uiState.vndPerUsd, uiState.eurPerUsd)}",
                        style = TabularTextStyles.dataMicro.copy(fontWeight = FontWeight.Bold),
                        color = HeatmapYellow
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Main Heatmap Canvas + Right Vertical Intensity Scale Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(276.dp)
            ) {
                // Heatmap + Candlestick Overlay Canvas
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(6.dp))
                        .background(HeatmapDeepPurple)
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(heatmapRows) {
                                detectTapGestures { offset ->
                                    val row = ((offset.y / size.height) * heatmapRows)
                                        .toInt()
                                        .coerceIn(0, heatmapRows - 1)
                                    inspectedRow = if (inspectedRow == row) -1 else row
                                }
                            }
                    ) {
                        val cols = candles.size
                        val cellW = size.width / cols
                        val cellH = size.height / heatmapRows

                        // 1. Draw Liquidation Heatmap Matrix (#1A0B2E -> #00F0FF -> #FFE600)
                        for (r in 0 until heatmapRows) {
                            val rowPrice = maxP - ((r + 0.5) / heatmapRows) * rangeP
                            val d1 = abs(rowPrice - upperHotLevel1) / rangeP
                            val d2 = abs(rowPrice - upperHotLevel2) / rangeP
                            val d3 = abs(rowPrice - lowerHotLevel1) / rangeP
                            val d4 = abs(rowPrice - lowerHotLevel2) / rangeP

                            val baseBandHeat = (
                                exp(-(d1 * d1) / 0.0022) * 1.00 +
                                    exp(-(d2 * d2) / 0.0038) * 0.78 +
                                    exp(-(d3 * d3) / 0.0025) * 0.96 +
                                    exp(-(d4 * d4) / 0.0040) * 0.72
                                ).coerceIn(0.0, 1.0)

                            for (c in 0 until cols) {
                                // Liquidity intensifies toward recent candles and fades slightly after price sweeps it
                                val timeWeight = 0.35 + 0.65 * (c.toDouble() / cols)
                                val wave = 0.85 + 0.15 * sin(c * 0.55 + r * 0.4)
                                val intensity = (baseBandHeat * timeWeight * wave).toFloat().coerceIn(0f, 1f)

                                val cellColor = heatmapColorForIntensity(intensity)
                                drawRect(
                                    color = cellColor,
                                    topLeft = Offset(c * cellW, r * cellH),
                                    size = Size(cellW + 0.8f, cellH + 0.8f)
                                )
                            }
                        }

                        // 2. Subtle Horizontal Price Reference Lines
                        for (g in 1..3) {
                            val y = (size.height / 4f) * g
                            drawLine(
                                color = Color.White.copy(alpha = 0.10f),
                                start = Offset(0f, y),
                                end = Offset(size.width, y),
                                strokeWidth = 1f,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f))
                            )
                        }

                        // 3. Draw Crisp Candlesticks Overlaid on Heatmap
                        val bodyW = (cellW * 0.58f).coerceIn(2.5f, 10f)
                        candles.forEachIndexed { idx, candle ->
                            val cx = idx * cellW + cellW / 2f
                            fun yOf(p: Double): Float {
                                val norm = ((maxP - p) / rangeP).toFloat()
                                return (norm * size.height).coerceIn(2f, size.height - 2f)
                            }
                            val highY = yOf(candle.high)
                            val lowY = yOf(candle.low)
                            val openY = yOf(candle.open)
                            val closeY = yOf(candle.close)
                            val isUp = candle.close >= candle.open
                            val candleColor = if (isUp) Color(0xFF0ECB81) else Color(0xFFF6465D)

                            drawLine(
                                color = candleColor,
                                start = Offset(cx, highY),
                                end = Offset(cx, lowY),
                                strokeWidth = 1.5f
                            )
                            val top = minOf(openY, closeY)
                            val h = (maxOf(openY, closeY) - top).coerceAtLeast(2f)
                            drawRect(
                                color = candleColor,
                                topLeft = Offset(cx - bodyW / 2f, top),
                                size = Size(bodyW, h)
                            )
                        }

                        // 4. Inspected Horizontal Crosshair
                        if (inspectedRow in 0 until heatmapRows) {
                            val y = (inspectedRow + 0.5f) * cellH
                            drawLine(
                                color = Color.White.copy(alpha = 0.85f),
                                start = Offset(0f, y),
                                end = Offset(size.width, y),
                                strokeWidth = 1.4f,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f))
                            )
                        }
                    }

                    // Price Labels Overlaid Left Edge
                    Column(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .fillMaxHeight()
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        listOf(maxP, (maxP + minP) / 2.0, minP).forEach { p ->
                            Text(
                                text = CoinGlassFormatters.formatPrice(p, uiState.currencyUnit, uiState.vndPerUsd, uiState.eurPerUsd)
                                    .replace(" ₫", ""),
                                style = TabularTextStyles.dataMicro.copy(fontSize = 9.sp),
                                color = Color.White.copy(alpha = 0.8f),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(Color.Black.copy(alpha = 0.35f))
                                    .padding(horizontal = 3.dp, vertical = 1.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                // Vertical Liquidation Intensity Scale Bar on Right Edge
                Row(
                    modifier = Modifier.fillMaxHeight(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .width(12.dp)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(6.dp))
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        HeatmapYellow,
                                        HeatmapCyan,
                                        HeatmapTeal,
                                        HeatmapIndigo,
                                        HeatmapDeepPurple
                                    )
                                )
                            )
                            .border(0.75.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(6.dp))
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Column(
                        modifier = Modifier.fillMaxHeight(),
                        verticalArrangement = Arrangement.SpaceBetween,
                        horizontalAlignment = Alignment.End
                    ) {
                        Text("250M", style = TabularTextStyles.dataMicro.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold), color = HeatmapYellow)
                        Text("180M", style = TabularTextStyles.dataMicro.copy(fontSize = 9.sp), color = Color(0xFF9DF8FF))
                        Text("110M", style = TabularTextStyles.dataMicro.copy(fontSize = 9.sp), color = HeatmapCyan)
                        Text("45M", style = TabularTextStyles.dataMicro.copy(fontSize = 9.sp), color = Color(0xFF8B84B8))
                        Text("0", style = TabularTextStyles.dataMicro.copy(fontSize = 9.sp), color = Color(0xFF6B6594))
                    }
                }
            }
        }

        // Liquidity Cluster Summary Cards
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LiquidityClusterCard(
                title = "Cụm thanh lý Short lớn nhất",
                priceText = CoinGlassFormatters.formatPrice(upperHotLevel1, uiState.currencyUnit, uiState.vndPerUsd, uiState.eurPerUsd),
                volumeText = CoinGlassFormatters.formatCompactCurrency(218_400_000.0, uiState.currencyUnit, uiState.vndPerUsd, uiState.eurPerUsd),
                accentColor = HeatmapYellow,
                modifier = Modifier.weight(1f)
            )
            LiquidityClusterCard(
                title = "Cụm thanh lý Long lớn nhất",
                priceText = CoinGlassFormatters.formatPrice(lowerHotLevel1, uiState.currencyUnit, uiState.vndPerUsd, uiState.eurPerUsd),
                volumeText = CoinGlassFormatters.formatCompactCurrency(194_600_000.0, uiState.currencyUnit, uiState.vndPerUsd, uiState.eurPerUsd),
                accentColor = HeatmapCyan,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

private fun heatmapColorForIntensity(t: Float): Color {
    return when {
        t < 0.25f -> lerpColor(HeatmapDeepPurple, HeatmapIndigo, t / 0.25f)
        t < 0.55f -> lerpColor(HeatmapIndigo, HeatmapTeal, (t - 0.25f) / 0.30f)
        t < 0.80f -> lerpColor(HeatmapTeal, HeatmapCyan, (t - 0.55f) / 0.25f)
        else -> lerpColor(HeatmapCyan, HeatmapYellow, (t - 0.80f) / 0.20f)
    }
}

private fun lerpColor(start: Color, end: Color, fraction: Float): Color {
    val f = fraction.coerceIn(0f, 1f)
    return Color(
        red = start.red + (end.red - start.red) * f,
        green = start.green + (end.green - start.green) * f,
        blue = start.blue + (end.blue - start.blue) * f,
        alpha = 1f
    )
}

@Composable
private fun LiquidityClusterCard(
    title: String,
    priceText: String,
    volumeText: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val colors = CoinGlassTheme.colors
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(colors.surface)
            .border(1.dp, colors.border, RoundedCornerShape(8.dp))
            .padding(10.dp)
    ) {
        Text(title, style = TabularTextStyles.dataMicro, color = colors.textSecondary, maxLines = 1)
        Spacer(modifier = Modifier.height(4.dp))
        Text(priceText, style = TabularTextStyles.metricLarge, color = colors.textPrimary)
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = "Thanh khoản: $volumeText",
            style = TabularTextStyles.dataMicro.copy(fontWeight = FontWeight.Bold),
            color = if (colors.isDark) accentColor else colors.accentBlue
        )
    }
}

@Composable
private fun LiquidationMapSection(
    symbol: String,
    currentPriceUsd: Double,
    uiState: CoinGlassUiState,
    onSelectCoin: (String) -> Unit
) {
    val colors = CoinGlassTheme.colors
    val leverages = listOf("10x" to AccentBlue, "25x" to Color(0xFF00B8D9), "50x" to AccentGold, "100x" to colors.downColor)

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("BTC", "ETH", "SOL", "BNB", "XRP").forEach { sym ->
                FilterPill(sym, symbol == sym) { onSelectCoin(sym) }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(colors.surface)
                .border(1.dp, colors.border, RoundedCornerShape(10.dp))
                .padding(12.dp)
        ) {
            Text(
                text = "Bản đồ thanh lý tích lũy $symbol/USDT",
                style = TabularTextStyles.metricLarge,
                color = colors.textPrimary
            )
            Text(
                text = "Giá hiện tại: ${CoinGlassFormatters.formatPrice(currentPriceUsd, uiState.currencyUnit, uiState.vndPerUsd, uiState.eurPerUsd)}",
                style = TabularTextStyles.dataMicro,
                color = colors.textSecondary
            )
            Spacer(modifier = Modifier.height(10.dp))

            // Leverage bars + cumulative Long/Short curve
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp)
            ) {
                val barCount = 26
                val midIdx = barCount / 2
                val barW = size.width / barCount
                val longCurve = Path()
                val shortCurve = Path()

                for (i in 0 until barCount) {
                    val dist = abs(i - midIdx)
                    val isLongSide = i < midIdx
                    val levIdx = (dist % 4)
                    val barColor = leverages[levIdx].second
                    val heightFrac = (0.18f + (1f - dist / 14f) * 0.65f * (0.5f + 0.5f * abs(sin(i * 1.3f)))).coerceIn(0.08f, 0.85f)
                    val barH = size.height * heightFrac * 0.72f
                    drawRect(
                        color = barColor.copy(alpha = 0.85f),
                        topLeft = Offset(i * barW + 2f, size.height - barH),
                        size = Size((barW - 4f).coerceAtLeast(3f), barH)
                    )

                    val cx = i * barW + barW / 2f
                    if (isLongSide) {
                        val cumY = size.height * (0.12f + (i.toFloat() / midIdx) * 0.82f)
                        if (i == 0) longCurve.moveTo(cx, cumY) else longCurve.lineTo(cx, cumY)
                    } else {
                        val rel = (i - midIdx).toFloat() / (barCount - midIdx)
                        val cumY = size.height * (0.94f - rel * 0.80f)
                        if (i == midIdx) shortCurve.moveTo(cx, cumY) else shortCurve.lineTo(cx, cumY)
                    }
                }

                // Current Price Vertical Line
                val midX = midIdx * barW
                drawLine(
                    color = colors.textPrimary,
                    start = Offset(midX, 0f),
                    end = Offset(midX, size.height),
                    strokeWidth = 2f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
                )
                drawPath(longCurve, colors.downColor, style = Stroke(width = 3f))
                drawPath(shortCurve, colors.upColor, style = Stroke(width = 3f))
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                leverages.forEach { (label, c) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(modifier = Modifier.width(10.dp).height(10.dp).clip(RoundedCornerShape(2.dp)).background(c))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Đòn bẩy $label", style = TabularTextStyles.dataMicro, color = colors.textSecondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun LongShortRatioSection(
    selectedTimeframe: String,
    onSelectTimeframe: (String) -> Unit,
    uiState: CoinGlassUiState
) {
    val colors = CoinGlassTheme.colors
    val exchanges = remember(selectedTimeframe) { CoinGlassMockProvider.exchangeLongShortList(selectedTimeframe) }
    val avgLong = exchanges.map { it.longPercent }.average().toFloat()

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("5p", "15p", "1H", "4H", "24H").forEach { tf ->
                FilterPill(tf, selectedTimeframe == tf) { onSelectTimeframe(tf) }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(colors.surface)
                .border(1.dp, colors.border, RoundedCornerShape(10.dp))
                .padding(12.dp)
        ) {
            Text(
                text = "Tỷ lệ Long/Short toàn thị trường ($selectedTimeframe)",
                style = TabularTextStyles.metricLarge,
                color = colors.textPrimary
            )
            Spacer(modifier = Modifier.height(10.dp))
            LongShortRatioBar(longPercent = avgLong, shortPercent = 100f - avgLong, barHeight = 14.dp)
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(colors.background)
                .border(1.dp, colors.border, RoundedCornerShape(10.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Chi tiết tỷ lệ Long/Short theo sàn",
                style = TabularTextStyles.dataRegular.copy(fontWeight = FontWeight.Bold),
                color = colors.textPrimary
            )
            exchanges.forEach { item ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(item.exchange, style = TabularTextStyles.dataCompact.copy(fontWeight = FontWeight.Bold), color = colors.textPrimary)
                        Text(
                            text = "Tỷ số: ${String.format("%.2f", item.longShortRatio)}",
                            style = TabularTextStyles.dataMicro,
                            color = colors.textSecondary
                        )
                    }
                    LongShortRatioBar(longPercent = item.longPercent, shortPercent = item.shortPercent, barHeight = 8.dp)
                }
            }
        }
    }
}

@Composable
private fun EtfFlowSection(uiState: CoinGlassUiState) {
    val colors = CoinGlassTheme.colors
    val flows = remember { CoinGlassMockProvider.etfFlowsHistory() }
    val maxAbs = flows.maxOf { abs(it.netFlowMillionUsd) }.coerceAtLeast(100.0)
    val total7d = flows.sumOf { it.netFlowMillionUsd }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(colors.surface)
                .border(1.dp, colors.border, RoundedCornerShape(10.dp))
                .padding(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Dòng vốn ròng Bitcoin Spot ETF", style = TabularTextStyles.metricLarge, color = colors.textPrimary)
                    Text("Tổng 7 ngày gần nhất", style = TabularTextStyles.dataMicro, color = colors.textSecondary)
                }
                Text(
                    text = "+${CoinGlassFormatters.formatCompactCurrency(total7d * 1_000_000.0, uiState.currencyUnit, uiState.vndPerUsd, uiState.eurPerUsd)}",
                    style = TabularTextStyles.metricLarge,
                    color = colors.upColor
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Inflow/Outflow Bar Chart
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp)
            ) {
                val midY = size.height * 0.62f
                drawLine(colors.border, Offset(0f, midY), Offset(size.width, midY), strokeWidth = 1.5f)
                val step = size.width / flows.size
                val barW = step * 0.52f
                flows.forEachIndexed { idx, day ->
                    val frac = (abs(day.netFlowMillionUsd) / maxAbs).toFloat()
                    val h = frac * (if (day.netFlowMillionUsd >= 0) midY * 0.85f else (size.height - midY) * 0.85f)
                    val x = idx * step + (step - barW) / 2f
                    val barColor = if (day.netFlowMillionUsd >= 0) colors.upColor else colors.downColor
                    val topY = if (day.netFlowMillionUsd >= 0) midY - h else midY
                    drawRect(barColor, Offset(x, topY), Size(barW, h.coerceAtLeast(3f)))
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                flows.forEach { day ->
                    Text(day.dateLabel, style = TabularTextStyles.dataMicro.copy(fontSize = 10.sp), color = colors.textSecondary)
                }
            }
        }

        // Daily Table
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(colors.background)
                .border(1.dp, colors.border, RoundedCornerShape(10.dp))
                .padding(12.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
                Text("Ngày", style = TabularTextStyles.dataMicro, color = colors.textSecondary, modifier = Modifier.weight(0.7f))
                Text("Tổng ròng", style = TabularTextStyles.dataMicro, color = colors.textSecondary, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
                Text("IBIT", style = TabularTextStyles.dataMicro, color = colors.textSecondary, textAlign = TextAlign.End, modifier = Modifier.weight(0.9f))
                Text("FBTC", style = TabularTextStyles.dataMicro, color = colors.textSecondary, textAlign = TextAlign.End, modifier = Modifier.weight(0.9f))
                Text("GBTC", style = TabularTextStyles.dataMicro, color = colors.textSecondary, textAlign = TextAlign.End, modifier = Modifier.weight(0.9f))
            }
            CoinGlassDivider()
            flows.reversed().forEach { day ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(day.dateLabel, style = TabularTextStyles.dataCompact, color = colors.textPrimary, modifier = Modifier.weight(0.7f))
                    Text(
                        text = String.format("%+.1fM", day.netFlowMillionUsd),
                        style = TabularTextStyles.dataCompact.copy(fontWeight = FontWeight.Bold),
                        color = if (day.netFlowMillionUsd >= 0) colors.upColor else colors.downColor,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(1f)
                    )
                    Text(String.format("%+.1fM", day.ibitMillion), style = TabularTextStyles.dataMicro, color = colors.upColor, textAlign = TextAlign.End, modifier = Modifier.weight(0.9f))
                    Text(
                        text = String.format("%+.1fM", day.fbtcMillion),
                        style = TabularTextStyles.dataMicro,
                        color = if (day.fbtcMillion >= 0) colors.upColor else colors.downColor,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(0.9f)
                    )
                    Text(String.format("%+.1fM", day.gbtcMillion), style = TabularTextStyles.dataMicro, color = colors.downColor, textAlign = TextAlign.End, modifier = Modifier.weight(0.9f))
                }
                CoinGlassDivider()
            }
        }
    }
}

@Composable
private fun FilterPill(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = CoinGlassTheme.colors
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) colors.accentBlue.copy(alpha = 0.14f) else colors.surface)
            .border(1.dp, if (selected) colors.accentBlue else colors.border, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp)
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
