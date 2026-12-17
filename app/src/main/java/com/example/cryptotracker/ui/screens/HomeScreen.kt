package com.example.cryptotracker.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.cryptotracker.ui.components.CoinAvatar
import com.example.cryptotracker.ui.components.CoinGlassDivider
import com.example.cryptotracker.ui.components.LongShortRatioBar
import com.example.cryptotracker.ui.components.OpenInterestDonutCard
import com.example.cryptotracker.ui.components.SectionTitleRow
import com.example.cryptotracker.ui.data.CoinGlassFormatters
import com.example.cryptotracker.ui.data.CoinGlassMockProvider
import com.example.cryptotracker.ui.data.CoinGlassUiState
import com.example.cryptotracker.ui.data.MarketAsset
import com.example.cryptotracker.ui.theme.CoinGlassTheme
import com.example.cryptotracker.ui.theme.TabularTextStyles
import kotlin.math.abs

@Composable
fun HomeScreen(
    uiState: CoinGlassUiState,
    onSearchClick: () -> Unit,
    onNotificationClick: () -> Unit,
    onOpenDataCenter: () -> Unit,
    onCoinClick: (MarketAsset) -> Unit
) {
    val colors = CoinGlassTheme.colors
    val stats = uiState.globalStats
    val exchangeOiList = remember { CoinGlassMockProvider.exchangeOpenInterestList() }
    val tableHorizontalScroll = rememberScrollState()
    var selectedTableTab by remember { mutableIntStateOf(0) } // 0 = Top Coin biến động, 1 = Tỷ lệ Funding

    val tableCoins = remember(uiState.cryptoAssets, selectedTableTab) {
        if (selectedTableTab == 0) {
            uiState.cryptoAssets.sortedByDescending { abs(it.change24h) }.take(15)
        } else {
            uiState.cryptoAssets.sortedByDescending { abs(it.fundingRate) }.take(15)
        }
    }

    val activeAlertsCount = uiState.alerts.count { it.isEnabled }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
        contentPadding = PaddingValues(bottom = 16.dp)
    ) {
        // Top Header: Search Pill + Bell
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.background)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Pill Search Bar
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(colors.surface)
                        .border(1.dp, colors.border, RoundedCornerShape(18.dp))
                        .clickable(onClick = onSearchClick)
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = "Tìm kiếm",
                        tint = colors.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Tìm kiếm coin, VD: BTC",
                        style = TabularTextStyles.dataCompact,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                // Notification Bell
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(colors.surface)
                        .border(1.dp, colors.border, CircleShape)
                        .clickable(onClick = onNotificationClick),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Notifications,
                        contentDescription = "Thông báo cảnh báo",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                    if (activeAlertsCount > 0) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 6.dp, end = 6.dp)
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(colors.downColor)
                        )
                    }
                }
            }
            CoinGlassDivider()
        }

        // 2x2 Market Overview Cards Grid
        item {
            Spacer(modifier = Modifier.height(10.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OverviewMetricCard(
                        title = "Tổng hợp đồng mở (OI)",
                        value = CoinGlassFormatters.formatCompactCurrency(
                            stats.totalOpenInterestUsd,
                            uiState.currencyUnit,
                            uiState.vndPerUsd,
                            uiState.eurPerUsd
                        ),
                        changeText = CoinGlassFormatters.formatPercent(stats.openInterestChange24h),
                        isPositive = stats.openInterestChange24h >= 0,
                        subInfo = "Toàn bộ sàn phái sinh",
                        modifier = Modifier.weight(1f),
                        onClick = onOpenDataCenter
                    )
                    OverviewMetricCard(
                        title = "Thanh lý 24h",
                        value = CoinGlassFormatters.formatCompactCurrency(
                            stats.totalLiquidation24hUsd,
                            uiState.currencyUnit,
                            uiState.vndPerUsd,
                            uiState.eurPerUsd
                        ),
                        changeText = "Long 60,1%",
                        isPositive = false,
                        subInfo = "Short ${
                            CoinGlassFormatters.formatCompactCurrency(
                                stats.shortLiquidation24hUsd,
                                uiState.currencyUnit,
                                uiState.vndPerUsd,
                                uiState.eurPerUsd
                            )
                        }",
                        modifier = Modifier.weight(1f),
                        onClick = onOpenDataCenter
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OverviewMetricCard(
                        title = "Khối lượng 24h",
                        value = CoinGlassFormatters.formatCompactCurrency(
                            stats.totalVolume24hUsd,
                            uiState.currencyUnit,
                            uiState.vndPerUsd,
                            uiState.eurPerUsd
                        ),
                        changeText = CoinGlassFormatters.formatPercent(stats.volumeChange24h),
                        isPositive = stats.volumeChange24h >= 0,
                        subInfo = "Vốn hóa: ${
                            CoinGlassFormatters.formatCompactCurrency(
                                stats.totalMarketCapUsd,
                                uiState.currencyUnit,
                                uiState.vndPerUsd,
                                uiState.eurPerUsd
                            )
                        }",
                        modifier = Modifier.weight(1f),
                        onClick = onOpenDataCenter
                    )

                    // Long / Short Ratio Card
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.surface)
                            .border(1.dp, colors.border, RoundedCornerShape(8.dp))
                            .clickable(onClick = onOpenDataCenter)
                            .padding(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Tỷ lệ Long/Short",
                                style = TabularTextStyles.dataMicro,
                                color = colors.textSecondary,
                                maxLines = 1
                            )
                            Text(
                                text = "24H",
                                style = TabularTextStyles.dataMicro.copy(fontSize = 10.sp),
                                color = colors.accentBlue
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        LongShortRatioBar(
                            longPercent = stats.longRatioPercent,
                            shortPercent = stats.shortRatioPercent,
                            barHeight = 8.dp
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Tỷ số L/S: ${String.format("%.2f", stats.longRatioPercent / stats.shortRatioPercent)}",
                            style = TabularTextStyles.dataMicro,
                            color = colors.textSecondary
                        )
                    }
                }
            }
        }

        // Preserved live Sentiment & Global Pulse Strip (Fear & Greed + Altcoin Season)
        item {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.surface)
                    .border(1.dp, colors.border, RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Sợ hãi & Tham lam:",
                        style = TabularTextStyles.dataCompact,
                        color = colors.textSecondary
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    val fgColor = when {
                        stats.fearGreedValue <= 40 -> colors.downColor
                        stats.fearGreedValue >= 56 -> colors.upColor
                        else -> colors.accentGold
                    }
                    Text(
                        text = "${stats.fearGreedValue} · ${stats.fearGreedLabelVi}",
                        style = TabularTextStyles.dataCompact.copy(fontWeight = FontWeight.Bold),
                        color = fgColor
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Mùa Altcoin:",
                        style = TabularTextStyles.dataMicro,
                        color = colors.textSecondary
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "${stats.altcoinSeasonIndex}/100",
                        style = TabularTextStyles.dataCompact.copy(fontWeight = FontWeight.Bold),
                        color = colors.accentBlue
                    )
                }
            }
        }

        // Section 1: Donut Chart - Tổng hợp đồng mở theo sàn
        item {
            Spacer(modifier = Modifier.height(10.dp))
            OpenInterestDonutCard(
                exchanges = exchangeOiList,
                totalOpenInterestUsd = stats.totalOpenInterestUsd,
                currencyUnit = uiState.currencyUnit,
                vndRate = uiState.vndPerUsd,
                eurRate = uiState.eurPerUsd
            )
        }

        // Section 2: Quick Data Table with Frozen Left Column
        item {
            Spacer(modifier = Modifier.height(10.dp))
            SectionTitleRow(
                title = "Bảng dữ liệu thị trường nhanh",
                subtitle = "Vuốt ngang bên phải để xem Hợp đồng mở & Funding",
                actionText = "Bản đồ nhiệt ›",
                onActionClick = onOpenDataCenter
            )

            // Segmented Tabs: Top Coin biến động & Tỷ lệ Funding
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.surface)
                    .border(1.dp, colors.border, RoundedCornerShape(8.dp))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf("Top Coin biến động", "Tỷ lệ Funding").forEachIndexed { idx, label ->
                    val selected = selectedTableTab == idx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (selected) colors.background else Color.Transparent)
                            .then(
                                if (selected) Modifier.border(1.dp, colors.border, RoundedCornerShape(6.dp))
                                else Modifier
                            )
                            .clickable { selectedTableTab = idx }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = TabularTextStyles.dataCompact.copy(
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (selected) colors.accentBlue else colors.textSecondary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Table Card with Frozen Left Coin Column + Scrollable Right Metrics Columns
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.background)
                    .border(1.dp, colors.border, RoundedCornerShape(10.dp))
            ) {
                // Header Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.surface)
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Đồng coin",
                        style = TabularTextStyles.dataMicro.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textSecondary,
                        modifier = Modifier
                            .width(114.dp)
                            .padding(start = 10.dp)
                    )
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(14.dp)
                            .background(colors.border)
                    )
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(tableHorizontalScroll)
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TableHeaderCell("Giá", 88.dp)
                        TableHeaderCell("Biến động 24h", 82.dp)
                        TableHeaderCell("Hợp đồng mở", 86.dp)
                        TableHeaderCell("Funding Rate", 88.dp)
                        TableHeaderCell("Thanh lý 24h", 84.dp)
                    }
                }
                CoinGlassDivider()

                // Data Rows
                tableCoins.forEachIndexed { index, asset ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onCoinClick(asset) }
                            .padding(vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Frozen Left Column
                        Row(
                            modifier = Modifier
                                .width(114.dp)
                                .padding(start = 10.dp, end = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CoinAvatar(
                                symbol = asset.symbol,
                                imageUrl = asset.imageUrl,
                                size = 24.dp
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = asset.symbol,
                                    style = TabularTextStyles.dataCompact.copy(fontWeight = FontWeight.Bold),
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = asset.name,
                                    style = TabularTextStyles.dataMicro.copy(fontSize = 10.sp),
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(26.dp)
                                .background(colors.border)
                        )

                        // Scrollable Right Columns
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(tableHorizontalScroll)
                                .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Price
                            val priceColor = when (asset.tickDirection) {
                                1 -> colors.upColor
                                -1 -> colors.downColor
                                else -> colors.textPrimary
                            }
                            Text(
                                text = CoinGlassFormatters.formatPrice(
                                    asset.priceUsd,
                                    uiState.currencyUnit,
                                    uiState.vndPerUsd,
                                    uiState.eurPerUsd
                                ),
                                style = TabularTextStyles.dataCompact.copy(fontWeight = FontWeight.SemiBold),
                                color = priceColor,
                                textAlign = TextAlign.End,
                                maxLines = 1,
                                modifier = Modifier.width(88.dp)
                            )

                            // 24h %
                            val changeColor = if (asset.change24h >= 0) colors.upColor else colors.downColor
                            Text(
                                text = CoinGlassFormatters.formatPercent(asset.change24h),
                                style = TabularTextStyles.dataCompact.copy(fontWeight = FontWeight.Bold),
                                color = changeColor,
                                textAlign = TextAlign.End,
                                maxLines = 1,
                                modifier = Modifier.width(82.dp)
                            )

                            // Open Interest
                            Text(
                                text = CoinGlassFormatters.formatCompactCurrency(
                                    asset.openInterestUsd,
                                    uiState.currencyUnit,
                                    uiState.vndPerUsd,
                                    uiState.eurPerUsd
                                ),
                                style = TabularTextStyles.dataCompact,
                                color = colors.textPrimary,
                                textAlign = TextAlign.End,
                                maxLines = 1,
                                modifier = Modifier.width(86.dp)
                            )

                            // Funding Rate tinted green/red
                            val fundingPositive = asset.fundingRate >= 0
                            val fundingColor = if (fundingPositive) colors.upColor else colors.downColor
                            val fundingBg = if (fundingPositive) colors.upBackground else colors.downBackground
                            Box(
                                modifier = Modifier
                                    .width(88.dp)
                                    .padding(start = 6.dp),
                                contentAlignment = Alignment.CenterEnd
                            ) {
                                Text(
                                    text = CoinGlassFormatters.formatFundingRate(asset.fundingRate),
                                    style = TabularTextStyles.dataMicro.copy(fontWeight = FontWeight.Bold),
                                    color = fundingColor,
                                    maxLines = 1,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(fundingBg)
                                        .padding(horizontal = 5.dp, vertical = 2.dp)
                                )
                            }

                            // 24h Liquidation
                            Text(
                                text = CoinGlassFormatters.formatCompactCurrency(
                                    asset.liquidation24hUsd,
                                    uiState.currencyUnit,
                                    uiState.vndPerUsd,
                                    uiState.eurPerUsd
                                ),
                                style = TabularTextStyles.dataCompact,
                                color = colors.textSecondary,
                                textAlign = TextAlign.End,
                                maxLines = 1,
                                modifier = Modifier.width(84.dp)
                            )
                        }
                    }
                    if (index < tableCoins.lastIndex) {
                        CoinGlassDivider()
                    }
                }
            }
        }
    }
}

@Composable
private fun OverviewMetricCard(
    title: String,
    value: String,
    changeText: String,
    isPositive: Boolean,
    subInfo: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val colors = CoinGlassTheme.colors
    val badgeColor = if (isPositive) colors.upColor else colors.downColor
    val badgeBg = if (isPositive) colors.upBackground else colors.downBackground

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(colors.surface)
            .border(1.dp, colors.border, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(10.dp)
    ) {
        Text(
            text = title,
            style = TabularTextStyles.dataMicro,
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = value,
                style = TabularTextStyles.metricLarge,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = changeText,
                style = TabularTextStyles.dataMicro.copy(fontWeight = FontWeight.Bold, fontSize = 10.sp),
                color = badgeColor,
                modifier = Modifier
                    .clip(RoundedCornerShape(3.dp))
                    .background(badgeBg)
                    .padding(horizontal = 4.dp, vertical = 1.dp)
            )
            Text(
                text = subInfo,
                style = TabularTextStyles.dataMicro.copy(fontSize = 10.sp),
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TableHeaderCell(label: String, width: androidx.compose.ui.unit.Dp) {
    Text(
        text = label,
        style = TabularTextStyles.dataMicro.copy(fontWeight = FontWeight.SemiBold),
        color = CoinGlassTheme.colors.textSecondary,
        textAlign = TextAlign.End,
        maxLines = 1,
        modifier = Modifier.width(width)
    )
}
