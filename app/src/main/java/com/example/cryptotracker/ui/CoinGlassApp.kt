package com.example.cryptotracker.ui

import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.CandlestickChart
import androidx.compose.material.icons.filled.CurrencyExchange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.CandlestickChart
import androidx.compose.material.icons.outlined.CurrencyExchange
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.cryptotracker.SharedViewModel
import com.example.cryptotracker.ui.components.CoinGlassDivider
import com.example.cryptotracker.ui.data.CoinGlassViewModel
import com.example.cryptotracker.ui.screens.AlertsScreen
import com.example.cryptotracker.ui.screens.ConvertScreen
import com.example.cryptotracker.ui.screens.DataCenterScreen
import com.example.cryptotracker.ui.screens.HomeScreen
import com.example.cryptotracker.ui.screens.MarketScreen
import com.example.cryptotracker.ui.screens.SettingsScreen
import com.example.cryptotracker.ui.screens.SuperchartDetailScreen
import com.example.cryptotracker.ui.theme.CoinGlassTheme
import com.example.cryptotracker.ui.theme.TabularTextStyles

enum class CoinGlassTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME("Trang chủ", Icons.Filled.Home, Icons.Outlined.Home),
    MARKET("Thị trường", Icons.Filled.CandlestickChart, Icons.Outlined.CandlestickChart),
    DATA("Dữ liệu", Icons.Filled.Analytics, Icons.Outlined.Analytics),
    CONVERT("Quy đổi", Icons.Filled.CurrencyExchange, Icons.Outlined.CurrencyExchange),
    SETTINGS("Cài đặt", Icons.Filled.Settings, Icons.Outlined.Settings)
}

object CoinGlassComposeBridge {
    @JvmStatic
    fun mount(activity: ComponentActivity, sharedViewModel: SharedViewModel) {
        activity.setContent {
            CoinGlassApp(sharedViewModel = sharedViewModel)
        }
    }
}

@Composable
fun CoinGlassApp(
    sharedViewModel: SharedViewModel,
    coinGlassViewModel: CoinGlassViewModel = viewModel()
) {
    val uiState by coinGlassViewModel.uiState.collectAsState()
    val sharedCoins by sharedViewModel.coinList.observeAsState()

    // Bind existing SharedViewModel (CoinGecko API) into the new Compose UI layer
    LaunchedEffect(sharedCoins) {
        if (!sharedCoins.isNullOrEmpty()) {
            coinGlassViewModel.bindCoinsFromSharedViewModel(sharedCoins)
        }
    }

    var currentTab by remember { mutableStateOf(CoinGlassTab.HOME) }
    var selectedDetailSymbol by remember { mutableStateOf<String?>(null) }
    var showAlertsScreen by remember { mutableStateOf(false) }
    var prefillAlertPair by remember { mutableStateOf<String?>(null) }

    CoinGlassTheme(
        chartColorMode = uiState.chartColorMode
    ) {
        val colors = CoinGlassTheme.colors

        when {
            selectedDetailSymbol != null -> {
                BackHandler {
                    selectedDetailSymbol = null
                }
                val asset = remember(selectedDetailSymbol, uiState.cryptoAssets, uiState.usStockAssets, uiState.commodityAssets, uiState.etfAssets) {
                    coinGlassViewModel.findAssetBySymbol(selectedDetailSymbol ?: "BTC")
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(colors.background)
                        .statusBarsPadding()
                        .navigationBarsPadding()
                ) {
                    SuperchartDetailScreen(
                        asset = asset,
                        uiState = uiState,
                        onBack = { selectedDetailSymbol = null },
                        onToggleFavorite = { coinGlassViewModel.toggleFavorite(it) },
                        onQuickCreateAlert = { pair ->
                            selectedDetailSymbol = null
                            prefillAlertPair = pair
                            showAlertsScreen = true
                        }
                    )
                }
            }
            showAlertsScreen -> {
                BackHandler {
                    showAlertsScreen = false
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(colors.background)
                        .statusBarsPadding()
                        .navigationBarsPadding()
                ) {
                    AlertsScreen(
                        uiState = uiState,
                        prefillPair = prefillAlertPair,
                        onClearPrefill = { prefillAlertPair = null },
                        onBack = { showAlertsScreen = false },
                        onToggleAlert = { id, enabled -> coinGlassViewModel.toggleAlert(id, enabled) },
                        onDeleteAlert = { id -> coinGlassViewModel.deleteAlert(id) },
                        onCreateAlert = { type, ex, pair, cond, target, note ->
                            coinGlassViewModel.addAlert(type, ex, pair, cond, target, note)
                        }
                    )
                }
            }
            else -> {
                Scaffold(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(colors.background)
                        .statusBarsPadding(),
                    containerColor = colors.background,
                    bottomBar = {
                        CoinGlassBottomNavigationBar(
                            currentTab = currentTab,
                            onSelectTab = { currentTab = it }
                        )
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        Crossfade(
                            targetState = currentTab,
                            animationSpec = tween(durationMillis = 150),
                            label = "tab_crossfade"
                        ) { tab ->
                            when (tab) {
                                CoinGlassTab.HOME -> HomeScreen(
                                    uiState = uiState,
                                    onSearchClick = { currentTab = CoinGlassTab.MARKET },
                                    onNotificationClick = { showAlertsScreen = true },
                                    onOpenDataCenter = { currentTab = CoinGlassTab.DATA },
                                    onCoinClick = { asset -> selectedDetailSymbol = asset.symbol }
                                )
                                CoinGlassTab.MARKET -> MarketScreen(
                                    uiState = uiState,
                                    onToggleFavorite = { coinGlassViewModel.toggleFavorite(it) },
                                    onCoinClick = { asset -> selectedDetailSymbol = asset.symbol }
                                )
                                CoinGlassTab.DATA -> DataCenterScreen(uiState = uiState)
                                CoinGlassTab.CONVERT -> ConvertScreen(uiState = uiState)
                                CoinGlassTab.SETTINGS -> SettingsScreen(
                                    uiState = uiState,
                                    onOpenAlerts = { showAlertsScreen = true },
                                    onSelectChartColorMode = { coinGlassViewModel.setChartColorMode(it) },
                                    onSelectCurrencyUnit = { coinGlassViewModel.setCurrencyUnit(it) },
                                    onSelectLanguage = { coinGlassViewModel.setLanguage(it) },
                                    onLoginSupabase = { email, pass -> coinGlassViewModel.loginSupabase(email, pass) },
                                    onRegisterSupabase = { email, pass, confirm -> coinGlassViewModel.registerSupabase(email, pass, confirm) },
                                    onLogoutSupabase = { coinGlassViewModel.logoutSupabase() },
                                    onClearAuthMessage = { coinGlassViewModel.clearAuthMessage() }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CoinGlassBottomNavigationBar(
    currentTab: CoinGlassTab,
    onSelectTab: (CoinGlassTab) -> Unit
) {
    val colors = CoinGlassTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.background)
            .navigationBarsPadding()
    ) {
        CoinGlassDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically
        ) {
            CoinGlassTab.entries.forEach { tab ->
                val selected = currentTab == tab
                val contentColor = if (selected) colors.accentBlue else colors.textSecondary
                val interactionSource = remember { MutableInteractionSource() }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null
                        ) { onSelectTab(tab) }
                        .padding(vertical = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Icon(
                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                        contentDescription = tab.label,
                        tint = contentColor,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = tab.label,
                        style = TabularTextStyles.dataMicro.copy(
                            fontSize = 10.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = contentColor,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
