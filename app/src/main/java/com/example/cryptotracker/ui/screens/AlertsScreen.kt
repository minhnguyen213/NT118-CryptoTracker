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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.cryptotracker.ui.components.CoinGlassDivider
import com.example.cryptotracker.ui.data.AlertItem
import com.example.cryptotracker.ui.data.AlertType
import com.example.cryptotracker.ui.data.CoinGlassUiState
import com.example.cryptotracker.ui.theme.AccentBlue
import com.example.cryptotracker.ui.theme.AccentGold
import com.example.cryptotracker.ui.theme.CoinGlassTheme
import com.example.cryptotracker.ui.theme.TabularTextStyles

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlertsScreen(
    uiState: CoinGlassUiState,
    prefillPair: String? = null,
    onClearPrefill: () -> Unit = {},
    onBack: (() -> Unit)? = null,
    onToggleAlert: (String, Boolean) -> Unit,
    onDeleteAlert: (String) -> Unit,
    onCreateAlert: (AlertType, String, String, String, String, String) -> Unit
) {
    val colors = CoinGlassTheme.colors
    var selectedFilter by remember { mutableStateOf<AlertType?>(null) }
    var showCreateSheet by remember { mutableStateOf(false) }

    // Bottom sheet fields
    var draftType by remember { mutableStateOf(AlertType.PRICE) }
    var draftExchange by remember { mutableStateOf("Binance") }
    var draftPair by remember { mutableStateOf("BTC/USDT") }
    var draftCondition by remember { mutableStateOf("Vượt lên trên") }
    var draftTarget by remember { mutableStateOf("") }
    var draftNote by remember { mutableStateOf("") }

    LaunchedEffect(prefillPair) {
        if (!prefillPair.isNullOrBlank()) {
            draftPair = prefillPair
            showCreateSheet = true
            onClearPrefill()
        }
    }

    val displayedAlerts = remember(uiState.alerts, selectedFilter) {
        if (selectedFilter == null) uiState.alerts
        else uiState.alerts.filter { it.type == selectedFilter }
    }

    val activeCount = uiState.alerts.count { it.isEnabled }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    if (onBack != null) {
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
                    }
                    Column {
                        Text(
                            text = "Cảnh báo thông minh",
                            style = TabularTextStyles.metricLarge.copy(fontSize = 18.sp),
                            color = colors.textPrimary
                        )
                        Text(
                            text = "Đang bật $activeCount / ${uiState.alerts.size} cảnh báo theo thời gian thực",
                            style = TabularTextStyles.dataMicro,
                            color = colors.textSecondary
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(colors.upBackground)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "Đang hoạt động",
                        style = TabularTextStyles.dataMicro.copy(fontWeight = FontWeight.Bold),
                        color = colors.upColor
                    )
                }
            }

            // Filter Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AlertFilterChip("Tất cả", selectedFilter == null) { selectedFilter = null }
                AlertType.entries.forEach { type ->
                    AlertFilterChip(type.label, selectedFilter == type) { selectedFilter = type }
                }
            }
            CoinGlassDivider()

            // Alert Cards List
            if (displayedAlerts.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Chưa có cảnh báo nào trong mục này.\nNhấn \"+ Tạo cảnh báo\" ở góc dưới để thêm mới.",
                        style = TabularTextStyles.dataRegular,
                        color = colors.textSecondary
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 84.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(displayedAlerts, key = { it.id }) { alert ->
                        AlertCardItem(
                            alert = alert,
                            onToggle = { enabled -> onToggleAlert(alert.id, enabled) },
                            onDelete = { onDeleteAlert(alert.id) }
                        )
                    }
                }
            }
        }

        // Extended FAB: + Tạo cảnh báo
        ExtendedFloatingActionButton(
            onClick = { showCreateSheet = true },
            containerColor = colors.accentBlue,
            contentColor = Color.White,
            shape = RoundedCornerShape(12.dp),
            icon = { Icon(Icons.Filled.Add, contentDescription = "Tạo cảnh báo") },
            text = {
                Text(
                    text = "Tạo cảnh báo",
                    style = TabularTextStyles.dataRegular.copy(fontWeight = FontWeight.Bold)
                )
            },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
        )
    }

    // Bottom Sheet to Create Alert
    if (showCreateSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val exchangeOptions = listOf("Binance", "Bybit", "OKX", "Bitget", "Tất cả sàn")
        val pairOptions = listOf("BTC/USDT", "ETH/USDT", "SOL/USDT", "BNB/USDT", "XRP/USDT", "DOGE/USDT")
        val conditionOptions = when (draftType) {
            AlertType.PRICE -> listOf("Vượt lên trên", "Giảm xuống dưới", "Biến động mạnh 5%")
            AlertType.LIQUIDATION -> listOf("Thanh lý lớn vượt", "Cháy Long đột biến", "Cháy Short đột biến")
            AlertType.FUNDING -> listOf("Funding Rate vượt", "Funding Rate giảm dưới", "Đảo chiều Funding")
        }

        ModalBottomSheet(
            onDismissRequest = { showCreateSheet = false },
            sheetState = sheetState,
            containerColor = colors.background,
            contentColor = colors.textPrimary
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Tạo cảnh báo mới",
                    style = TabularTextStyles.metricLarge.copy(fontSize = 17.sp),
                    color = colors.textPrimary
                )

                // Alert Type
                SheetLabel("Loại cảnh báo")
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AlertType.entries.forEach { t ->
                        AlertFilterChip(t.label, draftType == t) {
                            draftType = t
                            draftCondition = when (t) {
                                AlertType.PRICE -> "Vượt lên trên"
                                AlertType.LIQUIDATION -> "Thanh lý lớn vượt"
                                AlertType.FUNDING -> "Funding Rate vượt"
                            }
                        }
                    }
                }

                // Exchange
                SheetLabel("Sàn giao dịch")
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    exchangeOptions.forEach { ex ->
                        AlertFilterChip(ex, draftExchange == ex) { draftExchange = ex }
                    }
                }

                // Coin Pair
                SheetLabel("Cặp coin")
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    pairOptions.forEach { pair ->
                        AlertFilterChip(pair, draftPair == pair) { draftPair = pair }
                    }
                }

                // Condition
                SheetLabel("Điều kiện kích hoạt")
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    conditionOptions.forEach { cond ->
                        AlertFilterChip(cond, draftCondition == cond) { draftCondition = cond }
                    }
                }

                // Target Price / Threshold Input
                val placeholderText = when (draftType) {
                    AlertType.PRICE -> "VD: 98,500"
                    AlertType.LIQUIDATION -> "VD: 20,000,000"
                    AlertType.FUNDING -> "VD: +0.04%"
                }
                OutlinedTextField(
                    value = draftTarget,
                    onValueChange = { draftTarget = it },
                    label = { Text("Mức giá / Ngưỡng mục tiêu") },
                    placeholder = { Text(placeholderText) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.accentBlue,
                        unfocusedBorderColor = colors.border,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = draftNote,
                    onValueChange = { draftNote = it },
                    label = { Text("Ghi chú (tùy chọn)") },
                    placeholder = { Text("VD: Theo dõi vùng kháng cự mạnh") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.accentBlue,
                        unfocusedBorderColor = colors.border,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Button(
                    onClick = {
                        val formattedTarget = draftTarget.trim().ifBlank {
                            when (draftType) {
                                AlertType.PRICE -> "$96,000"
                                AlertType.LIQUIDATION -> "$10,000,000"
                                AlertType.FUNDING -> "+0,0300%"
                            }
                        }.let { raw ->
                            if (draftType != AlertType.FUNDING && !raw.startsWith("$") && !raw.endsWith("%")) "$$raw" else raw
                        }
                        onCreateAlert(draftType, draftExchange, draftPair, draftCondition, formattedTarget, draftNote.trim())
                        draftTarget = ""
                        draftNote = ""
                        showCreateSheet = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accentBlue,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                ) {
                    Text(
                        text = "Lưu cảnh báo",
                        style = TabularTextStyles.dataRegular.copy(fontWeight = FontWeight.Bold)
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun SheetLabel(text: String) {
    Text(
        text = text,
        style = TabularTextStyles.dataMicro.copy(fontWeight = FontWeight.Bold),
        color = CoinGlassTheme.colors.textSecondary
    )
}

@Composable
private fun AlertFilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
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

@Composable
private fun AlertCardItem(
    alert: AlertItem,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit
) {
    val colors = CoinGlassTheme.colors
    val typeAccent = when (alert.type) {
        AlertType.PRICE -> AccentBlue
        AlertType.LIQUIDATION -> colors.downColor
        AlertType.FUNDING -> AccentGold
    }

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
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(
                    imageVector = Icons.Outlined.NotificationsActive,
                    contentDescription = null,
                    tint = typeAccent,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = alert.pair,
                    style = TabularTextStyles.metricLarge.copy(fontSize = 15.sp),
                    color = colors.textPrimary
                )
                Text(
                    text = alert.exchange,
                    style = TabularTextStyles.dataMicro.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                    color = colors.textSecondary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(colors.background)
                        .border(1.dp, colors.border, RoundedCornerShape(4.dp))
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                )
                Text(
                    text = alert.type.label,
                    style = TabularTextStyles.dataMicro.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                    color = typeAccent,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(typeAccent.copy(alpha = 0.14f))
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                )
            }

            Switch(
                checked = alert.isEnabled,
                onCheckedChange = onToggle,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = colors.accentBlue,
                    uncheckedThumbColor = colors.textSecondary,
                    uncheckedTrackColor = colors.background,
                    uncheckedBorderColor = colors.border
                )
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${alert.condition}: ",
                style = TabularTextStyles.dataCompact,
                color = colors.textSecondary
            )
            Text(
                text = alert.targetValue,
                style = TabularTextStyles.metricLarge,
                color = if (alert.isEnabled) colors.textPrimary else colors.textSecondary
            )
        }

        if (alert.note.isNotBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = alert.note,
                style = TabularTextStyles.dataMicro,
                color = colors.textSecondary
            )
        }

        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Tạo lúc: ${alert.createdAt}",
                style = TabularTextStyles.dataMicro.copy(fontSize = 10.sp),
                color = colors.textSecondary
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .clickable(onClick = onDelete)
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = "Xóa cảnh báo",
                    tint = colors.downColor,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(3.dp))
                Text(
                    text = "Xóa",
                    style = TabularTextStyles.dataMicro.copy(fontSize = 10.sp),
                    color = colors.downColor
                )
            }
        }
    }
}
