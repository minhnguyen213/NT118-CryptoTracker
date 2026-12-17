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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.cryptotracker.ui.components.CoinAvatar
import com.example.cryptotracker.ui.components.CoinGlassDivider
import com.example.cryptotracker.ui.components.PercentBadge
import com.example.cryptotracker.ui.data.CoinGlassFormatters
import com.example.cryptotracker.ui.data.CoinGlassUiState
import com.example.cryptotracker.ui.data.CryptoSector
import com.example.cryptotracker.ui.data.MarketAsset
import com.example.cryptotracker.ui.data.MarketCategory
import com.example.cryptotracker.ui.theme.CoinGlassTheme
import com.example.cryptotracker.ui.theme.TabularTextStyles
import java.util.Locale

private enum class MarketSortColumn { VOLUME, PRICE, CHANGE }

@Composable
fun MarketScreen(
    uiState: CoinGlassUiState,
    initialSearchQuery: String = "",
    onToggleFavorite: (String) -> Unit,
    onCoinClick: (MarketAsset) -> Unit
) {
    val colors = CoinGlassTheme.colors
    var selectedCategory by remember { mutableStateOf(MarketCategory.CRYPTO) }
    var selectedSector by remember { mutableStateOf(CryptoSector.ALL) }
    var searchQuery by remember(initialSearchQuery) { mutableStateOf(initialSearchQuery) }
    var sortColumn by remember { mutableStateOf(MarketSortColumn.VOLUME) }
    var sortDescending by remember { mutableStateOf(true) }

    val baseAssets = remember(uiState, selectedCategory, selectedSector) {
        when (selectedCategory) {
            MarketCategory.FAVORITES -> {
                val all = uiState.cryptoAssets + uiState.usStockAssets + uiState.commodityAssets + uiState.etfAssets
                all.filter { uiState.favoriteSymbols.contains(it.symbol.uppercase(Locale.ROOT)) }
            }
            MarketCategory.CRYPTO -> {
                if (selectedSector == CryptoSector.ALL) uiState.cryptoAssets
                else uiState.cryptoAssets.filter { it.sector == selectedSector }
            }
            MarketCategory.US_STOCKS -> uiState.usStockAssets
            MarketCategory.COMMODITIES -> uiState.commodityAssets
            MarketCategory.ETF -> uiState.etfAssets
        }
    }

    val filteredSortedAssets = remember(baseAssets, searchQuery, sortColumn, sortDescending) {
        val q = searchQuery.trim().lowercase(Locale.ROOT)
        val filtered = if (q.isEmpty()) {
            baseAssets
        } else {
            baseAssets.filter {
                it.symbol.lowercase(Locale.ROOT).contains(q) ||
                    it.name.lowercase(Locale.ROOT).contains(q)
            }
        }
        when (sortColumn) {
            MarketSortColumn.VOLUME ->
                if (sortDescending) filtered.sortedByDescending { it.volume24hUsd }
                else filtered.sortedBy { it.volume24hUsd }
            MarketSortColumn.PRICE ->
                if (sortDescending) filtered.sortedByDescending { it.priceUsd }
                else filtered.sortedBy { it.priceUsd }
            MarketSortColumn.CHANGE ->
                if (sortDescending) filtered.sortedByDescending { it.change24h }
                else filtered.sortedBy { it.change24h }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        // Header + Search Input
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Thị trường",
                    style = TabularTextStyles.metricLarge.copy(fontSize = 18.sp),
                    color = colors.textPrimary
                )
                Text(
                    text = "${filteredSortedAssets.size} tài sản",
                    style = TabularTextStyles.dataMicro,
                    color = colors.textSecondary
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(38.dp)
                    .clip(RoundedCornerShape(19.dp))
                    .background(colors.surface)
                    .border(1.dp, colors.border, RoundedCornerShape(19.dp))
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = "Tìm kiếm",
                    tint = colors.textSecondary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = "Tìm kiếm coin, mã chứng khoán, ETF...",
                            style = TabularTextStyles.dataCompact,
                            color = colors.textSecondary
                        )
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        textStyle = TabularTextStyles.dataCompact.copy(color = colors.textPrimary),
                        cursorBrush = SolidColor(colors.accentBlue),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (searchQuery.isNotEmpty()) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Xóa",
                        tint = colors.textSecondary,
                        modifier = Modifier
                            .size(16.dp)
                            .clickable { searchQuery = "" }
                    )
                }
            }
        }

        // Top Category Tabs: Yêu thích, Tiền điện tử, Chứng khoán Mỹ, Hàng hóa (Vàng/Bạc), Quỹ ETF
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            MarketCategory.entries.forEach { category ->
                val selected = selectedCategory == category
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clickable { selectedCategory = category }
                        .padding(vertical = 6.dp)
                ) {
                    Text(
                        text = category.label,
                        style = TabularTextStyles.dataRegular.copy(
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (selected) colors.textPrimary else colors.textSecondary
                    )
                    Spacer(modifier = Modifier.height(5.dp))
                    Box(
                        modifier = Modifier
                            .width(24.dp)
                            .height(2.5.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(if (selected) colors.accentBlue else colors.background)
                    )
                }
            }
        }
        CoinGlassDivider()

        // Quick Sector Filter Chips (for Crypto)
        if (selectedCategory == MarketCategory.CRYPTO) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CryptoSector.entries.forEach { sector ->
                    val selected = selectedSector == sector
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (selected) colors.accentBlue.copy(alpha = 0.14f) else colors.surface)
                            .border(
                                width = 1.dp,
                                color = if (selected) colors.accentBlue else colors.border,
                                shape = RoundedCornerShape(6.dp)
                            )
                            .clickable { selectedSector = sector }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = sector.label,
                            style = TabularTextStyles.dataMicro.copy(
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (selected) colors.accentBlue else colors.textSecondary
                        )
                    }
                }
            }
        }

        // Sortable Column Header Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.surface)
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SortableHeaderLabel(
                text = "Tên / Khối lượng",
                isActive = sortColumn == MarketSortColumn.VOLUME,
                descending = sortDescending,
                alignment = Alignment.CenterStart,
                modifier = Modifier.weight(1.35f),
                onClick = {
                    if (sortColumn == MarketSortColumn.VOLUME) sortDescending = !sortDescending
                    else {
                        sortColumn = MarketSortColumn.VOLUME
                        sortDescending = true
                    }
                }
            )
            SortableHeaderLabel(
                text = "Giá gần nhất",
                isActive = sortColumn == MarketSortColumn.PRICE,
                descending = sortDescending,
                alignment = Alignment.CenterEnd,
                modifier = Modifier.weight(1f),
                onClick = {
                    if (sortColumn == MarketSortColumn.PRICE) sortDescending = !sortDescending
                    else {
                        sortColumn = MarketSortColumn.PRICE
                        sortDescending = true
                    }
                }
            )
            SortableHeaderLabel(
                text = "Biến động 24h",
                isActive = sortColumn == MarketSortColumn.CHANGE,
                descending = sortDescending,
                alignment = Alignment.CenterEnd,
                modifier = Modifier.width(86.dp),
                onClick = {
                    if (sortColumn == MarketSortColumn.CHANGE) sortDescending = !sortDescending
                    else {
                        sortColumn = MarketSortColumn.CHANGE
                        sortDescending = true
                    }
                }
            )
        }
        CoinGlassDivider()

        // High-Density Coin List
        if (filteredSortedAssets.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (selectedCategory == MarketCategory.FAVORITES)
                        "Chưa có tài sản yêu thích nào.\nNhấn vào biểu tượng ngôi sao để thêm."
                    else
                        "Không tìm thấy mã tài sản phù hợp.",
                    style = TabularTextStyles.dataRegular,
                    color = colors.textSecondary,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(
                    items = filteredSortedAssets,
                    key = { "${it.category.name}_${it.id}" }
                ) { asset ->
                    val isFav = uiState.favoriteSymbols.contains(asset.symbol.uppercase(Locale.ROOT))
                    MarketAssetRow(
                        asset = asset,
                        isFavorite = isFav,
                        uiState = uiState,
                        onToggleFavorite = { onToggleFavorite(asset.symbol) },
                        onClick = { onCoinClick(asset) }
                    )
                    CoinGlassDivider()
                }
            }
        }
    }
}

@Composable
private fun SortableHeaderLabel(
    text: String,
    isActive: Boolean,
    descending: Boolean,
    alignment: Alignment,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val colors = CoinGlassTheme.colors
    val arrow = when {
        !isActive -> "⇅"
        descending -> "↓"
        else -> "↑"
    }
    Box(
        modifier = modifier.clickable(onClick = onClick),
        contentAlignment = alignment
    ) {
        Text(
            text = "$text $arrow",
            style = TabularTextStyles.dataMicro.copy(
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium
            ),
            color = if (isActive) colors.accentBlue else colors.textSecondary,
            maxLines = 1
        )
    }
}

@Composable
private fun MarketAssetRow(
    asset: MarketAsset,
    isFavorite: Boolean,
    uiState: CoinGlassUiState,
    onToggleFavorite: () -> Unit,
    onClick: () -> Unit
) {
    val colors = CoinGlassTheme.colors
    val priceColor = when (asset.tickDirection) {
        1 -> colors.upColor
        -1 -> colors.downColor
        else -> colors.textPrimary
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Favorite Star + Coin Info
        Row(
            modifier = Modifier.weight(1.35f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                contentDescription = "Yêu thích",
                tint = if (isFavorite) colors.accentGold else colors.textSecondary,
                modifier = Modifier
                    .size(18.dp)
                    .clickable(onClick = onToggleFavorite)
            )
            Spacer(modifier = Modifier.width(6.dp))
            CoinAvatar(
                symbol = asset.symbol,
                imageUrl = asset.imageUrl,
                size = 28.dp
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = asset.symbol,
                        style = TabularTextStyles.dataRegular.copy(fontWeight = FontWeight.Bold),
                        color = colors.textPrimary,
                        maxLines = 1
                    )
                    Text(
                        text = "/${asset.pairSuffix}",
                        style = TabularTextStyles.dataMicro.copy(fontSize = 10.sp),
                        color = colors.textSecondary,
                        maxLines = 1
                    )
                }
                Text(
                    text = "KL ${
                        CoinGlassFormatters.formatCompactCurrency(
                            asset.volume24hUsd,
                            uiState.currencyUnit,
                            uiState.vndPerUsd,
                            uiState.eurPerUsd
                        )
                    }",
                    style = TabularTextStyles.dataMicro,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Last Price + Secondary OI/Name
        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.End
        ) {
            Text(
                text = CoinGlassFormatters.formatPrice(
                    asset.priceUsd,
                    uiState.currencyUnit,
                    uiState.vndPerUsd,
                    uiState.eurPerUsd
                ),
                style = TabularTextStyles.dataRegular.copy(fontWeight = FontWeight.Bold),
                color = priceColor,
                maxLines = 1
            )
            if (asset.openInterestUsd > 0) {
                Text(
                    text = "OI ${
                        CoinGlassFormatters.formatCompactCurrency(
                            asset.openInterestUsd,
                            uiState.currencyUnit,
                            uiState.vndPerUsd,
                            uiState.eurPerUsd
                        )
                    }",
                    style = TabularTextStyles.dataMicro.copy(fontSize = 10.sp),
                    color = colors.textSecondary,
                    maxLines = 1
                )
            } else {
                Text(
                    text = asset.name,
                    style = TabularTextStyles.dataMicro.copy(fontSize = 10.sp),
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.width(10.dp))

        // 24h Change Pill (#0ECB81 or #F6465D)
        Box(
            modifier = Modifier.width(76.dp),
            contentAlignment = Alignment.CenterEnd
        ) {
            PercentBadge(
                changePercent = asset.change24h,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
