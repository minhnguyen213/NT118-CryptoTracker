package com.example.cryptotracker.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.cryptotracker.ui.data.CoinGlassFormatters
import com.example.cryptotracker.ui.data.CurrencyUnit
import com.example.cryptotracker.ui.data.ExchangeOpenInterest
import com.example.cryptotracker.ui.theme.AccentBlue
import com.example.cryptotracker.ui.theme.AccentGold
import com.example.cryptotracker.ui.theme.CoinGlassTheme
import com.example.cryptotracker.ui.theme.TabularTextStyles
import kotlin.math.abs

@Composable
fun CoinGlassDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier = modifier.fillMaxWidth(),
        thickness = 1.dp,
        color = CoinGlassTheme.colors.border
    )
}

@Composable
fun CoinAvatar(
    symbol: String,
    imageUrl: String,
    size: Dp = 28.dp
) {
    val colors = CoinGlassTheme.colors
    val palette = listOf(
        AccentBlue,
        AccentGold,
        Color(0xFF0ECB81),
        Color(0xFF8B5CF6),
        Color(0xFF00B8D9),
        Color(0xFFF6465D)
    )
    val badgeColor = palette[abs(symbol.hashCode()) % palette.size]

    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(badgeColor.copy(alpha = 0.14f))
            .border(0.75.dp, colors.border, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = symbol.take(3).uppercase(),
            style = TabularTextStyles.dataMicro.copy(
                fontSize = if (size >= 30.dp) 10.sp else 9.sp,
                fontWeight = FontWeight.Bold
            ),
            color = badgeColor,
            maxLines = 1
        )
        if (imageUrl.isNotBlank()) {
            AsyncImage(
                model = imageUrl,
                contentDescription = symbol,
                modifier = Modifier
                    .size(size)
                    .clip(CircleShape),
                contentScale = ContentScale.Crop
            )
        }
    }
}

@Composable
fun PercentBadge(
    changePercent: Double,
    modifier: Modifier = Modifier,
    minWidth: Dp = 70.dp
) {
    val colors = CoinGlassTheme.colors
    val bgColor = if (changePercent >= 0) colors.upColor else colors.downColor
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(bgColor)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = CoinGlassFormatters.formatPercent(changePercent),
            style = TabularTextStyles.dataCompact.copy(fontWeight = FontWeight.Bold),
            color = Color.White,
            maxLines = 1
        )
    }
}

@Composable
fun SectionTitleRow(
    title: String,
    subtitle: String? = null,
    actionText: String? = null,
    onActionClick: (() -> Unit)? = null
) {
    val colors = CoinGlassTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = TabularTextStyles.metricLarge.copy(fontSize = 16.sp),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = TabularTextStyles.dataMicro,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (actionText != null && onActionClick != null) {
            Text(
                text = actionText,
                style = TabularTextStyles.dataCompact.copy(fontWeight = FontWeight.SemiBold),
                color = colors.accentBlue,
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .clickable(onClick = onActionClick)
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
fun LongShortRatioBar(
    longPercent: Float,
    shortPercent: Float,
    modifier: Modifier = Modifier,
    barHeight: Dp = 8.dp
) {
    val colors = CoinGlassTheme.colors
    val safeLong = longPercent.coerceIn(5f, 95f)
    val safeShort = (100f - safeLong).coerceAtLeast(5f)

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Long ${String.format("%.2f%%", longPercent)}",
                style = TabularTextStyles.dataMicro.copy(fontWeight = FontWeight.Bold),
                color = colors.upColor
            )
            Text(
                text = "Short ${String.format("%.2f%%", shortPercent)}",
                style = TabularTextStyles.dataMicro.copy(fontWeight = FontWeight.Bold),
                color = colors.downColor
            )
        }
        Spacer(modifier = Modifier.height(5.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(barHeight)
                .clip(RoundedCornerShape(4.dp))
        ) {
            Box(
                modifier = Modifier
                    .weight(safeLong)
                    .fillMaxHeight()
                    .background(colors.upColor)
            )
            Spacer(modifier = Modifier.width(2.dp))
            Box(
                modifier = Modifier
                    .weight(safeShort)
                    .fillMaxHeight()
                    .background(colors.downColor)
            )
        }
    }
}

@Composable
fun OpenInterestDonutCard(
    exchanges: List<ExchangeOpenInterest>,
    totalOpenInterestUsd: Double,
    currencyUnit: CurrencyUnit,
    vndRate: Double,
    eurRate: Double,
    modifier: Modifier = Modifier
) {
    val colors = CoinGlassTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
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
            Text(
                text = "Tổng hợp đồng mở theo sàn",
                style = TabularTextStyles.metricLarge.copy(fontSize = 15.sp),
                color = colors.textPrimary
            )
            Text(
                text = "24H",
                style = TabularTextStyles.dataMicro,
                color = colors.textSecondary,
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(colors.background)
                    .border(1.dp, colors.border, RoundedCornerShape(4.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Donut Chart Canvas
            Box(
                modifier = Modifier.size(132.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.size(124.dp)) {
                    val strokeWidth = 20.dp.toPx()
                    val diameter = size.minDimension - strokeWidth
                    val topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f)
                    val arcSize = Size(diameter, diameter)
                    var startAngle = -90f
                    val gapDegrees = 2.2f

                    exchanges.forEach { ex ->
                        val sweep = (ex.sharePercent / 100f) * 360f - gapDegrees
                        if (sweep > 0f) {
                            drawArc(
                                color = ex.color,
                                startAngle = startAngle,
                                sweepAngle = sweep,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                            )
                        }
                        startAngle += (ex.sharePercent / 100f) * 360f
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "Tổng OI",
                        style = TabularTextStyles.dataMicro,
                        color = colors.textSecondary
                    )
                    Text(
                        text = CoinGlassFormatters.formatCompactCurrency(
                            totalOpenInterestUsd,
                            currencyUnit,
                            vndRate,
                            eurRate
                        ),
                        style = TabularTextStyles.dataRegular.copy(fontWeight = FontWeight.Bold),
                        color = colors.textPrimary
                    )
                }
            }

            Spacer(modifier = Modifier.width(14.dp))

            // Legend List
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                exchanges.forEach { ex ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(ex.color)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = ex.name,
                                style = TabularTextStyles.dataCompact.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = CoinGlassFormatters.formatCompactCurrency(
                                ex.openInterestUsd,
                                currencyUnit,
                                vndRate,
                                eurRate
                            ),
                            style = TabularTextStyles.dataMicro,
                            color = colors.textSecondary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = String.format("%.1f%%", ex.sharePercent),
                            style = TabularTextStyles.dataMicro.copy(fontWeight = FontWeight.Bold),
                            color = colors.textPrimary,
                            modifier = Modifier.width(38.dp)
                        )
                    }
                }
            }
        }
    }
}
