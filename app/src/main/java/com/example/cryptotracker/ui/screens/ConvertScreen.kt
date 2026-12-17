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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.cryptotracker.ui.components.CoinGlassDivider
import com.example.cryptotracker.ui.data.CoinGlassUiState
import com.example.cryptotracker.ui.theme.CoinGlassTheme
import com.example.cryptotracker.ui.theme.TabularTextStyles
import java.util.Locale

@Composable
fun ConvertScreen(
    uiState: CoinGlassUiState
) {
    val colors = CoinGlassTheme.colors
    var fromSymbol by remember { mutableStateOf("BTC") }
    var toSymbol by remember { mutableStateOf("VND") }
    var amountInput by remember { mutableStateOf("1") }

    // Map every currency symbol -> USD value of 1 unit (preserved ConvertFragment logic)
    val ratesInUsd = remember(uiState.cryptoAssets, uiState.fiatRatesPerUsd) {
        val map = linkedMapOf<String, Double>()
        uiState.fiatRatesPerUsd.forEach { (code, perUsd) ->
            if (perUsd > 0) map[code] = 1.0 / perUsd
        }
        uiState.cryptoAssets.take(25).forEach { asset ->
            if (asset.priceUsd > 0) {
                map[asset.symbol.uppercase(Locale.ROOT)] = asset.priceUsd
            }
        }
        map
    }

    val selectableCodes = remember(ratesInUsd) {
        val priority = listOf("BTC", "ETH", "SOL", "BNB", "XRP", "DOGE", "USD", "VND", "EUR", "GBP", "JPY", "AUD", "SGD", "CAD")
        (priority.filter { ratesInUsd.containsKey(it) } + ratesInUsd.keys).distinct()
    }

    val amountVal = amountInput.replace(",", "").toDoubleOrNull() ?: 0.0
    val fromUsd = ratesInUsd[fromSymbol] ?: 1.0
    val toUsd = ratesInUsd[toSymbol] ?: 1.0
    val convertedValue = if (toUsd > 0) (amountVal * fromUsd) / toUsd else 0.0
    val rate1To1 = if (toUsd > 0) fromUsd / toUsd else 0.0

    val vndPerUsd = uiState.fiatRatesPerUsd["VND"] ?: uiState.vndPerUsd
    val fiatRows = remember(uiState.fiatRatesPerUsd, vndPerUsd) {
        listOf(
            Triple("USD", "Đô la Mỹ", vndPerUsd),
            Triple("EUR", "Euro", vndPerUsd / (uiState.fiatRatesPerUsd["EUR"] ?: 0.92)),
            Triple("GBP", "Bảng Anh", vndPerUsd / (uiState.fiatRatesPerUsd["GBP"] ?: 0.79)),
            Triple("JPY", "Yên Nhật", vndPerUsd / (uiState.fiatRatesPerUsd["JPY"] ?: 153.5)),
            Triple("AUD", "Đô la Úc", vndPerUsd / (uiState.fiatRatesPerUsd["AUD"] ?: 1.54)),
            Triple("SGD", "Đô la Singapore", vndPerUsd / (uiState.fiatRatesPerUsd["SGD"] ?: 1.34)),
            Triple("CAD", "Đô la Canada", vndPerUsd / (uiState.fiatRatesPerUsd["CAD"] ?: 1.40))
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header
        item {
            Column {
                Text(
                    text = "Quy đổi tiền tệ",
                    style = TabularTextStyles.metricLarge.copy(fontSize = 18.sp),
                    color = colors.textPrimary
                )
                Text(
                    text = "Chuyển đổi tức thì Tiền điện tử & Ngoại tệ theo tỷ giá thời gian thực",
                    style = TabularTextStyles.dataMicro,
                    color = colors.textSecondary
                )
            }
        }

        // Main Converter Card
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.surface)
                    .border(1.dp, colors.border, RoundedCornerShape(10.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // From Section
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Từ đơn vị",
                        style = TabularTextStyles.dataMicro.copy(fontWeight = FontWeight.Bold),
                        color = colors.textSecondary
                    )
                    Text(
                        text = fromSymbol,
                        style = TabularTextStyles.dataCompact.copy(fontWeight = FontWeight.Bold),
                        color = colors.accentBlue
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    selectableCodes.forEach { code ->
                        CurrencyPill(code = code, selected = fromSymbol == code) {
                            fromSymbol = code
                        }
                    }
                }

                OutlinedTextField(
                    value = amountInput,
                    onValueChange = { amountInput = it },
                    label = { Text("Nhập số lượng ($fromSymbol)") },
                    singleLine = true,
                    textStyle = TabularTextStyles.metricLarge.copy(color = colors.textPrimary),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.accentBlue,
                        unfocusedBorderColor = colors.border,
                        focusedContainerColor = colors.background,
                        unfocusedContainerColor = colors.background,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                // Quick Amount Presets
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("0.1", "0.5", "1", "10", "100").forEach { preset ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(6.dp))
                                .background(colors.background)
                                .border(1.dp, colors.border, RoundedCornerShape(6.dp))
                                .clickable { amountInput = preset }
                                .padding(vertical = 5.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = preset,
                                style = TabularTextStyles.dataMicro.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.textPrimary
                            )
                        }
                    }
                }

                // Swap Divider Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.weight(1f).height(1.dp).background(colors.border))
                    Spacer(modifier = Modifier.width(8.dp))
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colors.background)
                            .border(1.dp, colors.accentBlue, CircleShape)
                            .clickable {
                                val temp = fromSymbol
                                fromSymbol = toSymbol
                                toSymbol = temp
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.SwapVert,
                            contentDescription = "Đảo chiều quy đổi",
                            tint = colors.accentBlue,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Đảo chiều",
                            style = TabularTextStyles.dataMicro.copy(fontWeight = FontWeight.Bold),
                            color = colors.accentBlue
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(modifier = Modifier.weight(1f).height(1.dp).background(colors.border))
                }

                // To Section
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Sang đơn vị",
                        style = TabularTextStyles.dataMicro.copy(fontWeight = FontWeight.Bold),
                        color = colors.textSecondary
                    )
                    Text(
                        text = toSymbol,
                        style = TabularTextStyles.dataCompact.copy(fontWeight = FontWeight.Bold),
                        color = colors.upColor
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    selectableCodes.forEach { code ->
                        CurrencyPill(code = code, selected = toSymbol == code) {
                            toSymbol = code
                        }
                    }
                }

                // Result Box
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.background)
                        .border(1.dp, colors.border, RoundedCornerShape(8.dp))
                        .padding(12.dp)
                ) {
                    Text(
                        text = "Kết quả quy đổi ước tính",
                        style = TabularTextStyles.dataMicro,
                        color = colors.textSecondary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = formatConvertedAmount(convertedValue, toSymbol),
                        style = TabularTextStyles.priceHero.copy(fontSize = 22.sp),
                        color = colors.upColor
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = String.format(
                            Locale.US,
                            "Tỷ giá: 1 %s ≈ %s",
                            fromSymbol,
                            formatConvertedAmount(rate1To1, toSymbol)
                        ),
                        style = TabularTextStyles.dataMicro.copy(fontWeight = FontWeight.Medium),
                        color = colors.textSecondary
                    )
                }
            }
        }

        // Fiat Exchange Rates Table (Preserved ConvertFragment.java VND reference table)
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.background)
                    .border(1.dp, colors.border, RoundedCornerShape(10.dp))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.surface)
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Bảng tỷ giá ngoại tệ (VND)",
                        style = TabularTextStyles.dataRegular.copy(fontWeight = FontWeight.Bold),
                        color = colors.textPrimary
                    )
                    Text(
                        text = "Chạm để quy đổi",
                        style = TabularTextStyles.dataMicro,
                        color = colors.textSecondary
                    )
                }
                CoinGlassDivider()

                fiatRows.forEachIndexed { idx, (code, vnName, rateInVnd) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                fromSymbol = code
                                toSymbol = "VND"
                                amountInput = "1"
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = code,
                                style = TabularTextStyles.dataRegular.copy(fontWeight = FontWeight.Bold),
                                color = colors.textPrimary
                            )
                            Text(
                                text = vnName,
                                style = TabularTextStyles.dataMicro,
                                color = colors.textSecondary
                            )
                        }
                        Text(
                            text = String.format(Locale.US, "%,.0f ₫", rateInVnd),
                            style = TabularTextStyles.dataRegular.copy(fontWeight = FontWeight.Bold),
                            color = colors.upColor,
                            textAlign = TextAlign.End
                        )
                    }
                    if (idx < fiatRows.lastIndex) {
                        CoinGlassDivider()
                    }
                }
            }
        }
    }
}

@Composable
private fun CurrencyPill(
    code: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = CoinGlassTheme.colors
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) colors.accentBlue.copy(alpha = 0.14f) else colors.background)
            .border(1.dp, if (selected) colors.accentBlue else colors.border, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Text(
            text = code,
            style = TabularTextStyles.dataMicro.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = if (selected) colors.accentBlue else colors.textPrimary
        )
    }
}

private fun formatConvertedAmount(value: Double, symbol: String): String {
    return when {
        symbol == "VND" -> String.format(Locale.US, "%,.0f ₫", value)
        value == 0.0 -> "0.00 $symbol"
        value < 0.01 -> String.format(Locale.US, "%.6f %s", value, symbol)
        else -> String.format(Locale.US, "%,.2f %s", value, symbol)
    }
}
