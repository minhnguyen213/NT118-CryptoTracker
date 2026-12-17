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
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CurrencyExchange
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.SettingsBrightness
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.cryptotracker.ui.components.CoinGlassDivider
import com.example.cryptotracker.ui.data.AppLanguage
import com.example.cryptotracker.ui.data.CoinGlassUiState
import com.example.cryptotracker.ui.data.CurrencyUnit
import com.example.cryptotracker.ui.theme.ChartColorMode
import com.example.cryptotracker.ui.theme.CoinGlassTheme
import com.example.cryptotracker.ui.theme.TabularTextStyles
import com.example.cryptotracker.ui.theme.ThemeMode
import com.example.cryptotracker.ui.theme.TradingGreen
import com.example.cryptotracker.ui.theme.TradingRed
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    uiState: CoinGlassUiState,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onSelectChartColorMode: (ChartColorMode) -> Unit,
    onSelectCurrencyUnit: (CurrencyUnit) -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
    onLoginSupabase: (String, String) -> Unit,
    onRegisterSupabase: (String, String, String) -> Unit,
    onLogoutSupabase: () -> Unit,
    onClearAuthMessage: () -> Unit
) {
    val colors = CoinGlassTheme.colors
    var showAuthSheet by remember { mutableStateOf(false) }
    var isRegisterMode by remember { mutableStateOf(false) }
    var showConverterSheet by remember { mutableStateOf(false) }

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
                    text = "Cài đặt",
                    style = TabularTextStyles.metricLarge.copy(fontSize = 18.sp),
                    color = colors.textPrimary
                )
                Text(
                    text = "Tùy chỉnh giao diện, biểu đồ, tiền tệ và tài khoản đồng bộ",
                    style = TabularTextStyles.dataMicro,
                    color = colors.textSecondary
                )
            }
        }

        // Group 1: Tài khoản (Preserved Supabase Auth from ProfileFragment & RegisterFragment)
        item {
            SettingsGroupCard(title = "Tài khoản & Đồng bộ đám mây") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(colors.accentBlue.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AccountCircle,
                                contentDescription = "Tài khoản",
                                tint = colors.accentBlue,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = if (uiState.authState.isLoggedIn)
                                    uiState.authState.email ?: "Người dùng"
                                else
                                    "Chế độ khách (Chưa đăng nhập)",
                                style = TabularTextStyles.dataRegular.copy(fontWeight = FontWeight.Bold),
                                color = colors.textPrimary
                            )
                            Text(
                                text = if (uiState.authState.isLoggedIn)
                                    "Đã kết nối Supabase · Đồng bộ danh sách yêu thích"
                                else
                                    "Đăng nhập hoặc đăng ký để lưu dữ liệu cá nhân",
                                style = TabularTextStyles.dataMicro,
                                color = colors.textSecondary
                            )
                        }
                    }

                    if (uiState.authState.isLoggedIn) {
                        OutlinedButton(
                            onClick = onLogoutSupabase,
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text("Đăng xuất", style = TabularTextStyles.dataMicro, color = colors.downColor)
                        }
                    } else {
                        Button(
                            onClick = {
                                isRegisterMode = false
                                onClearAuthMessage()
                                showAuthSheet = true
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = colors.accentBlue, contentColor = Color.White),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text("Đăng nhập", style = TabularTextStyles.dataMicro.copy(fontWeight = FontWeight.Bold))
                        }
                    }
                }
            }
        }

        // Group 2: Giao diện (Chế độ sáng mặc định, Chế độ tối, Theo hệ thống)
        item {
            SettingsGroupCard(title = "Giao diện") {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Chọn chế độ hiển thị (mặc định Chế độ sáng khi mở ứng dụng)",
                        style = TabularTextStyles.dataMicro,
                        color = colors.textSecondary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ThemeOptionTile(
                            label = "Chế độ sáng",
                            icon = Icons.Outlined.LightMode,
                            selected = uiState.themeMode == ThemeMode.LIGHT,
                            modifier = Modifier.weight(1f),
                            onClick = { onSelectThemeMode(ThemeMode.LIGHT) }
                        )
                        ThemeOptionTile(
                            label = "Chế độ tối",
                            icon = Icons.Outlined.DarkMode,
                            selected = uiState.themeMode == ThemeMode.DARK,
                            modifier = Modifier.weight(1f),
                            onClick = { onSelectThemeMode(ThemeMode.DARK) }
                        )
                        ThemeOptionTile(
                            label = "Theo hệ thống",
                            icon = Icons.Outlined.SettingsBrightness,
                            selected = uiState.themeMode == ThemeMode.SYSTEM,
                            modifier = Modifier.weight(1f),
                            onClick = { onSelectThemeMode(ThemeMode.SYSTEM) }
                        )
                    }
                }
            }
        }

        // Group 3: Màu sắc biểu đồ
        item {
            SettingsGroupCard(title = "Màu sắc biểu đồ") {
                Column {
                    ChartColorOptionRow(
                        title = "Xanh tăng / Đỏ giảm",
                        subtitle = "Tiêu chuẩn quốc tế (#0ECB81 / #F6465D)",
                        upPreview = TradingGreen,
                        downPreview = TradingRed,
                        selected = uiState.chartColorMode == ChartColorMode.GREEN_UP_RED_DOWN,
                        onClick = { onSelectChartColorMode(ChartColorMode.GREEN_UP_RED_DOWN) }
                    )
                    CoinGlassDivider()
                    ChartColorOptionRow(
                        title = "Đỏ tăng / Xanh giảm",
                        subtitle = "Phong cách thị trường châu Á (#F6465D / #0ECB81)",
                        upPreview = TradingRed,
                        downPreview = TradingGreen,
                        selected = uiState.chartColorMode == ChartColorMode.RED_UP_GREEN_DOWN,
                        onClick = { onSelectChartColorMode(ChartColorMode.RED_UP_GREEN_DOWN) }
                    )
                }
            }
        }

        // Group 4: Đơn vị tiền tệ
        item {
            SettingsGroupCard(title = "Đơn vị tiền tệ") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CurrencyUnit.entries.forEach { unit ->
                        val selected = uiState.currencyUnit == unit
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) colors.accentBlue.copy(alpha = 0.14f) else colors.background)
                                .border(1.dp, if (selected) colors.accentBlue else colors.border, RoundedCornerShape(8.dp))
                                .clickable { onSelectCurrencyUnit(unit) }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = unit.label,
                                style = TabularTextStyles.dataCompact.copy(
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (selected) colors.accentBlue else colors.textPrimary
                            )
                        }
                    }
                }
            }
        }

        // Group 5: Ngôn ngữ
        item {
            SettingsGroupCard(title = "Ngôn ngữ") {
                Column {
                    AppLanguage.entries.forEachIndexed { idx, lang ->
                        val selected = uiState.language == lang
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectLanguage(lang) }
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Outlined.Language,
                                    contentDescription = null,
                                    tint = if (selected) colors.accentBlue else colors.textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = lang.label,
                                        style = TabularTextStyles.dataRegular.copy(
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = if (lang == AppLanguage.VI) "Ngôn ngữ mặc định toàn ứng dụng" else "Secondary display option",
                                        style = TabularTextStyles.dataMicro,
                                        color = colors.textSecondary
                                    )
                                }
                            }
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Outlined.CheckCircle,
                                    contentDescription = "Đang chọn",
                                    tint = colors.accentBlue,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        if (idx == 0) CoinGlassDivider()
                    }
                }
            }
        }

        // Group 6: Công cụ quy đổi (Preserved ConvertFragment feature!)
        item {
            SettingsGroupCard(title = "Công cụ tài chính") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showConverterSheet = true }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.CurrencyExchange,
                            contentDescription = null,
                            tint = colors.accentBlue,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Quy đổi Crypto & Ngoại tệ",
                                style = TabularTextStyles.dataRegular.copy(fontWeight = FontWeight.Bold),
                                color = colors.textPrimary
                            )
                            Text(
                                text = "Tính tỷ giá trực tiếp BTC, ETH, USD, VND, EUR, GBP, JPY...",
                                style = TabularTextStyles.dataMicro,
                                color = colors.textSecondary
                            )
                        }
                    }
                    Text(
                        text = "Mở ›",
                        style = TabularTextStyles.dataCompact.copy(fontWeight = FontWeight.Bold),
                        color = colors.accentBlue
                    )
                }
            }
        }
    }

    // Preserved Supabase Auth Modal Bottom Sheet
    if (showAuthSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var email by remember { mutableStateOf("") }
        var password by remember { mutableStateOf("") }
        var confirmPassword by remember { mutableStateOf("") }

        ModalBottomSheet(
            onDismissRequest = { showAuthSheet = false },
            sheetState = sheetState,
            containerColor = colors.background,
            contentColor = colors.textPrimary
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (isRegisterMode) "Đăng ký tài khoản mới" else "Đăng nhập tài khoản",
                    style = TabularTextStyles.metricLarge.copy(fontSize = 17.sp),
                    color = colors.textPrimary
                )

                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Địa chỉ Email") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.accentBlue,
                        unfocusedBorderColor = colors.border,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Mật khẩu") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.accentBlue,
                        unfocusedBorderColor = colors.border,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                if (isRegisterMode) {
                    OutlinedTextField(
                        value = confirmPassword,
                        onValueChange = { confirmPassword = it },
                        label = { Text("Xác nhận mật khẩu") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.accentBlue,
                            unfocusedBorderColor = colors.border,
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (!uiState.authState.statusMessage.isNullOrBlank()) {
                    Text(
                        text = uiState.authState.statusMessage,
                        style = TabularTextStyles.dataMicro.copy(fontWeight = FontWeight.Bold),
                        color = if (uiState.authState.statusMessage.contains("thành công", true)) colors.upColor else colors.downColor
                    )
                }

                Button(
                    onClick = {
                        if (isRegisterMode) {
                            onRegisterSupabase(email, password, confirmPassword)
                        } else {
                            onLoginSupabase(email, password)
                        }
                    },
                    enabled = !uiState.authState.isLoading,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accentBlue, contentColor = Color.White),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth().height(46.dp)
                ) {
                    Text(
                        text = when {
                            uiState.authState.isLoading -> "Đang xử lý..."
                            isRegisterMode -> "Đăng ký ngay"
                            else -> "Đăng nhập"
                        },
                        style = TabularTextStyles.dataRegular.copy(fontWeight = FontWeight.Bold)
                    )
                }

                Text(
                    text = if (isRegisterMode) "Đã có tài khoản? Chuyển sang Đăng nhập" else "Chưa có tài khoản? Đăng ký ngay",
                    style = TabularTextStyles.dataCompact.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.accentBlue,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .clickable {
                            isRegisterMode = !isRegisterMode
                            onClearAuthMessage()
                        }
                        .padding(vertical = 8.dp)
                )
                Spacer(modifier = Modifier.height(14.dp))
            }
        }
    }

    // Preserved Currency Converter Sheet (ConvertFragment logic bound to real rates)
    if (showConverterSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        CurrencyConverterBottomSheet(
            uiState = uiState,
            sheetState = sheetState,
            onDismiss = { showConverterSheet = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CurrencyConverterBottomSheet(
    uiState: CoinGlassUiState,
    sheetState: androidx.compose.material3.SheetState,
    onDismiss: () -> Unit
) {
    val colors = CoinGlassTheme.colors
    var fromSymbol by remember { mutableStateOf("BTC") }
    var toSymbol by remember { mutableStateOf("VND") }
    var amountInput by remember { mutableStateOf("1") }

    val ratesUsdMap = remember(uiState.cryptoAssets, uiState.fiatRatesPerUsd) {
        val map = mutableMapOf<String, Double>()
        uiState.fiatRatesPerUsd.forEach { (code, perUsd) ->
            if (perUsd > 0) map[code] = 1.0 / perUsd
        }
        uiState.cryptoAssets.take(15).forEach { asset ->
            map[asset.symbol.uppercase(Locale.ROOT)] = asset.priceUsd
        }
        map
    }

    val selectableCodes = remember(ratesUsdMap) {
        (listOf("BTC", "ETH", "SOL", "BNB", "USD", "VND", "EUR", "GBP", "JPY", "AUD", "SGD", "CAD")
            .filter { ratesUsdMap.containsKey(it) }).distinct()
    }

    val amountVal = amountInput.toDoubleOrNull() ?: 0.0
    val fromUsd = ratesUsdMap[fromSymbol] ?: 1.0
    val toUsd = ratesUsdMap[toSymbol] ?: 1.0
    val converted = if (toUsd > 0) (amountVal * fromUsd) / toUsd else 0.0
    val rate1To1 = if (toUsd > 0) fromUsd / toUsd else 0.0

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.background,
        contentColor = colors.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Quy đổi Crypto & Ngoại tệ",
                style = TabularTextStyles.metricLarge.copy(fontSize = 17.sp),
                color = colors.textPrimary
            )

            Text("Từ đơn vị:", style = TabularTextStyles.dataMicro, color = colors.textSecondary)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                selectableCodes.forEach { code ->
                    val sel = fromSymbol == code
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (sel) colors.accentBlue.copy(alpha = 0.14f) else colors.surface)
                            .border(1.dp, if (sel) colors.accentBlue else colors.border, RoundedCornerShape(6.dp))
                            .clickable { fromSymbol = code }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(code, style = TabularTextStyles.dataMicro.copy(fontWeight = FontWeight.Bold), color = if (sel) colors.accentBlue else colors.textPrimary)
                    }
                }
            }

            OutlinedTextField(
                value = amountInput,
                onValueChange = { amountInput = it },
                label = { Text("Số lượng ($fromSymbol)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.accentBlue,
                    unfocusedBorderColor = colors.border,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Sang đơn vị:", style = TabularTextStyles.dataMicro, color = colors.textSecondary)
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(colors.surface)
                        .border(1.dp, colors.border, RoundedCornerShape(6.dp))
                        .clickable {
                            val tmp = fromSymbol
                            fromSymbol = toSymbol
                            toSymbol = tmp
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.SwapVert, contentDescription = "Đảo chiều", tint = colors.accentBlue, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Đảo chiều", style = TabularTextStyles.dataMicro.copy(fontWeight = FontWeight.Bold), color = colors.accentBlue)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                selectableCodes.forEach { code ->
                    val sel = toSymbol == code
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (sel) colors.accentBlue.copy(alpha = 0.14f) else colors.surface)
                            .border(1.dp, if (sel) colors.accentBlue else colors.border, RoundedCornerShape(6.dp))
                            .clickable { toSymbol = code }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(code, style = TabularTextStyles.dataMicro.copy(fontWeight = FontWeight.Bold), color = if (sel) colors.accentBlue else colors.textPrimary)
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.surface)
                    .border(1.dp, colors.border, RoundedCornerShape(8.dp))
                    .padding(12.dp)
            ) {
                Text("Kết quả quy đổi", style = TabularTextStyles.dataMicro, color = colors.textSecondary)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (converted < 0.01 && converted > 0)
                        String.format(Locale.US, "%.6f %s", converted, toSymbol)
                    else
                        String.format(Locale.US, "%,.2f %s", converted, toSymbol),
                    style = TabularTextStyles.priceHero.copy(fontSize = 20.sp),
                    color = colors.upColor
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = String.format(Locale.US, "Tỷ giá tham chiếu: 1 %s ≈ %,.4f %s", fromSymbol, rate1To1, toSymbol),
                    style = TabularTextStyles.dataMicro,
                    color = colors.textSecondary
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

@Composable
private fun SettingsGroupCard(
    title: String,
    content: @Composable () -> Unit
) {
    val colors = CoinGlassTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            style = TabularTextStyles.dataCompact.copy(fontWeight = FontWeight.Bold),
            color = colors.textSecondary,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(colors.surface)
                .border(1.dp, colors.border, RoundedCornerShape(10.dp))
        ) {
            content()
        }
    }
}

@Composable
private fun ThemeOptionTile(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val colors = CoinGlassTheme.colors
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) colors.accentBlue.copy(alpha = 0.14f) else colors.background)
            .border(1.dp, if (selected) colors.accentBlue else colors.border, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) colors.accentBlue else colors.textSecondary,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = label,
            style = TabularTextStyles.dataMicro.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = if (selected) colors.accentBlue else colors.textPrimary,
            maxLines = 1
        )
    }
}

@Composable
private fun ChartColorOptionRow(
    title: String,
    subtitle: String,
    upPreview: Color,
    downPreview: Color,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = CoinGlassTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Icon(
                imageVector = Icons.Outlined.Palette,
                contentDescription = null,
                tint = if (selected) colors.accentBlue else colors.textSecondary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = title,
                    style = TabularTextStyles.dataRegular.copy(
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                    ),
                    color = colors.textPrimary
                )
                Text(
                    text = subtitle,
                    style = TabularTextStyles.dataMicro,
                    color = colors.textSecondary
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(
                modifier = Modifier
                    .size(width = 14.dp, height = 14.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(upPreview)
            )
            Box(
                modifier = Modifier
                    .size(width = 14.dp, height = 14.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(downPreview)
            )
            if (selected) {
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.Outlined.CheckCircle,
                    contentDescription = "Đang chọn",
                    tint = colors.accentBlue,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
