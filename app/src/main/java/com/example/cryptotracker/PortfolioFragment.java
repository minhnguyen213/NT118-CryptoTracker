package com.example.cryptotracker;

import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.widget.NestedScrollView;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.github.mikephil.charting.charts.BarChart;
import com.github.mikephil.charting.charts.LineChart;
import com.github.mikephil.charting.charts.PieChart;
import com.github.mikephil.charting.components.LimitLine;
import com.github.mikephil.charting.components.XAxis;
import com.github.mikephil.charting.components.YAxis;
import com.github.mikephil.charting.data.BarData;
import com.github.mikephil.charting.data.BarDataSet;
import com.github.mikephil.charting.data.BarEntry;
import com.github.mikephil.charting.data.Entry;
import com.github.mikephil.charting.data.LineData;
import com.github.mikephil.charting.data.LineDataSet;
import com.github.mikephil.charting.data.PieData;
import com.github.mikephil.charting.data.PieDataSet;
import com.github.mikephil.charting.data.PieEntry;
import com.github.mikephil.charting.formatter.ValueFormatter;
import com.github.mikephil.charting.highlight.Highlight;
import com.github.mikephil.charting.listener.OnChartValueSelectedListener;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import org.json.JSONArray;
import org.json.JSONObject;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;

public class PortfolioFragment extends Fragment {

    private static final String TAG = "PortfolioFragment";
    private static final String UI_PREFS = "PortfolioUiPrefs";
    private static final String KEY_PRIVACY_HIDDEN = "privacy_hidden";

    private static final int MODE_HOLDINGS = 0;
    private static final int MODE_ALLOCATION = 1;
    private static final int MODE_ANALYTICS = 2;
    private static final int MODE_HISTORY = 3;

    private static final int HISTORY_FILTER_ALL = 0;
    private static final int HISTORY_FILTER_BUY = 1;
    private static final int HISTORY_FILTER_SELL = 2;

    private static final int COLOR_PRIMARY = Color.parseColor("#14171F");
    private static final int COLOR_SECONDARY = Color.parseColor("#7E8696");
    private static final int COLOR_GRID = Color.parseColor("#EEF0F3");
    private static final int COLOR_UP = Color.parseColor("#26B070");
    private static final int COLOR_DOWN = Color.parseColor("#E23C59");

    // Bảng màu Fintech tối giản cho Donut PieChart (đồng nhất phong cách Coinglass)
    private static final int[] ALLOCATION_PALETTE = new int[]{
            Color.parseColor("#14171F"),
            Color.parseColor("#26B070"),
            Color.parseColor("#D4A017"),
            Color.parseColor("#4B5563"),
            Color.parseColor("#E23C59"),
            Color.parseColor("#14B8A6"),
            Color.parseColor("#7C3AED"),
            Color.parseColor("#9AA2B1")
    };

    private SharedViewModel sharedViewModel;
    private SharedPreferences uiPrefs;
    private PortfolioHistoryLoader historyLoader;

    private LinearLayout layoutPortfolioSelector;
    private TextView tvSelectedPortfolioName;
    private ImageView ivPortfolioSelectorChevron;
    private ImageView btnPortfolioAddTop, btnTogglePrivacy;
    private ProgressBar progressPortfolioSync, progressLineChart;
    private LinearLayout layoutPortfolioGuest, layoutPortfolioEmpty;
    private NestedScrollView scrollPortfolioContent;

    private TextView tvPortfolioTotalValue, tvPortfolioChange24h, tvPortfolioTotalPnl;
    private TextView chipModeHoldings, chipModeAllocation, chipModeAnalytics, chipModeHistory;
    private LinearLayout layoutModeHoldings, layoutModeAllocation, layoutModeAnalytics, layoutModeHistory;

    private TextView chipRange24h, chipRange7d, chipRange30d, tvChartScrubInfo;
    private LineChart portfolioLineChart;
    private PieChart portfolioPieChart;
    private BarChart portfolioPnlBarChart;
    private TextView tvAnalyticsCostBasis, tvAnalyticsCurrentValue, tvAnalyticsTotalPnl, tvAnalytics24h;
    private TextView tvAnalyticsBestAsset, tvAnalyticsWorstAsset, tvAnalyticsRealizedPnl, tvPnlBarSelected;
    private TextView chipHistoryAll, chipHistoryBuy, chipHistorySell, tvHistoryCount, tvHistoryEmpty;

    private PortfolioAdapter holdingsAdapter;
    private AllocationAdapter allocationAdapter;
    private PortfolioTransactionAdapter transactionAdapter;

    private List<PortfolioAsset> currentAssets = new ArrayList<>();
    private List<PortfolioTransaction> currentTransactions = new ArrayList<>();
    private final List<PortfolioHistoryLoader.HistoryPoint> currentHistoryPoints = new ArrayList<>();
    private final List<PortfolioAsset> pnlBarAssets = new ArrayList<>();
    private double latestChartCostBasis = 0.0;

    private int currentMode = MODE_HOLDINGS;
    private int historyFilter = HISTORY_FILTER_ALL;
    private int selectedRange = PortfolioHistoryLoader.RANGE_24H;
    private boolean privacyHidden = false;
    private String lastLoadedHistorySignature = "";

    private WebSocket binanceWebSocket;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_portfolio, container, false);

        sharedViewModel = new ViewModelProvider(requireActivity()).get(SharedViewModel.class);
        uiPrefs = requireContext().getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE);
        privacyHidden = uiPrefs.getBoolean(KEY_PRIVACY_HIDDEN, false);
        historyLoader = new PortfolioHistoryLoader();

        bindViews(view);
        setupCharts();
        setupListeners(view);
        observeViewModel();

        updatePrivacyIcon();
        updateModeUi();
        updateRangeChipStyles();
        refreshVisibleState();

        return view;
    }

    private void bindViews(View view) {
        layoutPortfolioSelector = view.findViewById(R.id.layoutPortfolioSelector);
        tvSelectedPortfolioName = view.findViewById(R.id.tvSelectedPortfolioName);
        ivPortfolioSelectorChevron = view.findViewById(R.id.ivPortfolioSelectorChevron);
        btnPortfolioAddTop = view.findViewById(R.id.btnPortfolioAddTop);
        btnTogglePrivacy = view.findViewById(R.id.btnTogglePrivacy);
        progressPortfolioSync = view.findViewById(R.id.progressPortfolioSync);
        progressLineChart = view.findViewById(R.id.progressLineChart);

        layoutPortfolioGuest = view.findViewById(R.id.layoutPortfolioGuest);
        layoutPortfolioEmpty = view.findViewById(R.id.layoutPortfolioEmpty);
        scrollPortfolioContent = view.findViewById(R.id.scrollPortfolioContent);

        tvPortfolioTotalValue = view.findViewById(R.id.tvPortfolioTotalValue);
        tvPortfolioChange24h = view.findViewById(R.id.tvPortfolioChange24h);
        tvPortfolioTotalPnl = view.findViewById(R.id.tvPortfolioTotalPnl);

        chipModeHoldings = view.findViewById(R.id.chipModeHoldings);
        chipModeAllocation = view.findViewById(R.id.chipModeAllocation);
        chipModeAnalytics = view.findViewById(R.id.chipModeAnalytics);
        chipModeHistory = view.findViewById(R.id.chipModeHistory);

        layoutModeHoldings = view.findViewById(R.id.layoutModeHoldings);
        layoutModeAllocation = view.findViewById(R.id.layoutModeAllocation);
        layoutModeAnalytics = view.findViewById(R.id.layoutModeAnalytics);
        layoutModeHistory = view.findViewById(R.id.layoutModeHistory);

        chipRange24h = view.findViewById(R.id.chipRange24h);
        chipRange7d = view.findViewById(R.id.chipRange7d);
        chipRange30d = view.findViewById(R.id.chipRange30d);
        tvChartScrubInfo = view.findViewById(R.id.tvChartScrubInfo);

        portfolioLineChart = view.findViewById(R.id.portfolioLineChart);
        portfolioPieChart = view.findViewById(R.id.portfolioPieChart);
        portfolioPnlBarChart = view.findViewById(R.id.portfolioPnlBarChart);

        tvAnalyticsCostBasis = view.findViewById(R.id.tvAnalyticsCostBasis);
        tvAnalyticsCurrentValue = view.findViewById(R.id.tvAnalyticsCurrentValue);
        tvAnalyticsTotalPnl = view.findViewById(R.id.tvAnalyticsTotalPnl);
        tvAnalytics24h = view.findViewById(R.id.tvAnalytics24h);
        tvAnalyticsBestAsset = view.findViewById(R.id.tvAnalyticsBestAsset);
        tvAnalyticsWorstAsset = view.findViewById(R.id.tvAnalyticsWorstAsset);
        tvAnalyticsRealizedPnl = view.findViewById(R.id.tvAnalyticsRealizedPnl);
        tvPnlBarSelected = view.findViewById(R.id.tvPnlBarSelected);

        chipHistoryAll = view.findViewById(R.id.chipHistoryAll);
        chipHistoryBuy = view.findViewById(R.id.chipHistoryBuy);
        chipHistorySell = view.findViewById(R.id.chipHistorySell);
        tvHistoryCount = view.findViewById(R.id.tvHistoryCount);
        tvHistoryEmpty = view.findViewById(R.id.tvHistoryEmpty);

        RecyclerView rvHoldings = view.findViewById(R.id.rvPortfolioHoldings);
        rvHoldings.setLayoutManager(new LinearLayoutManager(getContext()));
        holdingsAdapter = new PortfolioAdapter(this::handleEditAssetClick);
        holdingsAdapter.setPrivacyHidden(privacyHidden);
        rvHoldings.setAdapter(holdingsAdapter);

        RecyclerView rvAllocation = view.findViewById(R.id.rvPortfolioAllocation);
        rvAllocation.setLayoutManager(new LinearLayoutManager(getContext()));
        allocationAdapter = new AllocationAdapter();
        rvAllocation.setAdapter(allocationAdapter);

        RecyclerView rvTransactions = view.findViewById(R.id.rvPortfolioTransactions);
        rvTransactions.setLayoutManager(new LinearLayoutManager(getContext()));
        transactionAdapter = new PortfolioTransactionAdapter(
                tx -> new AlertDialog.Builder(requireContext())
                        .setTitle("Xóa bản ghi lịch sử?")
                        .setMessage("Thao tác này chỉ xóa dòng lịch sử giao dịch này và không làm thay đổi số dư nắm giữ hiện tại.")
                        .setNegativeButton("Hủy", null)
                        .setPositiveButton("Xóa", (d, which) ->
                                sharedViewModel.deletePortfolioTransaction(tx.getId(), (ok, msg) -> {
                                    if (isAdded() && msg != null && !msg.isEmpty()) {
                                        Toast.makeText(getContext(), msg, Toast.LENGTH_SHORT).show();
                                    }
                                })
                        )
                        .show(),
                sharedViewModel::getPortfolioNameById
        );
        rvTransactions.setAdapter(transactionAdapter);
    }

    private void handleEditAssetClick(@NonNull PortfolioAsset asset) {
        if (asset.getPortfolioId() != Portfolio.ALL_PORTFOLIOS_ID) {
            PortfolioEditDialog.showForCoin(
                    requireContext(),
                    sharedViewModel,
                    asset.getPortfolioId(),
                    asset.getCoinId(),
                    asset.getCoinSymbol(),
                    asset.getCoinName(),
                    asset.getImageUrl(),
                    asset.getCurrentPrice(),
                    true
            );
            return;
        }

        // Đang ở chế độ "Tất cả danh mục": tìm danh mục chứa coin này
        List<PortfolioHolding> matches = sharedViewModel.findHoldingsAcrossPortfolios(asset.getCoinId());
        if (matches.isEmpty()) return;
        if (matches.size() == 1) {
            PortfolioEditDialog.showForCoin(
                    requireContext(),
                    sharedViewModel,
                    matches.get(0).getPortfolioId(),
                    asset.getCoinId(),
                    asset.getCoinSymbol(),
                    asset.getCoinName(),
                    asset.getImageUrl(),
                    asset.getCurrentPrice(),
                    true
            );
            return;
        }

        String[] labels = new String[matches.size()];
        for (int i = 0; i < matches.size(); i++) {
            PortfolioHolding h = matches.get(i);
            labels[i] = sharedViewModel.getPortfolioNameById(h.getPortfolioId())
                    + " (" + PortfolioAdapter.formatQuantity(h.getQuantity()) + " " + h.getCoinSymbol() + ")";
        }
        new AlertDialog.Builder(requireContext())
                .setTitle("Chọn danh mục chứa " + asset.getCoinSymbol())
                .setItems(labels, (d, which) -> PortfolioEditDialog.showForCoin(
                        requireContext(),
                        sharedViewModel,
                        matches.get(which).getPortfolioId(),
                        asset.getCoinId(),
                        asset.getCoinSymbol(),
                        asset.getCoinName(),
                        asset.getImageUrl(),
                        asset.getCurrentPrice(),
                        true
                ))
                .show();
    }

    private void setupListeners(View view) {
        layoutPortfolioSelector.setOnClickListener(v -> {
            if (!sharedViewModel.isUserLoggedIn()) return;
            PortfolioSelectorDialog.show(requireContext(), sharedViewModel, privacyHidden);
        });

        View.OnClickListener openAddCoinFlow = v -> {
            if (!sharedViewModel.isUserLoggedIn()) {
                navigateToProfileLogin();
                return;
            }
            PortfolioCoinPickerDialog.show(requireContext(), sharedViewModel, coin ->
                    PortfolioEditDialog.showForCoin(
                            requireContext(),
                            sharedViewModel,
                            sharedViewModel.getTargetPortfolioIdForNewTrade(),
                            coin.getId() != null ? coin.getId() : "",
                            coin.getSymbol() != null ? coin.getSymbol() : "",
                            coin.getName() != null ? coin.getName() : "",
                            coin.getImageUrl(),
                            coin.getCurrentPrice(),
                            false
                    )
            );
        };

        btnPortfolioAddTop.setOnClickListener(openAddCoinFlow);
        view.findViewById(R.id.btnPortfolioAddFirst).setOnClickListener(openAddCoinFlow);
        view.findViewById(R.id.btnPortfolioAddBottom).setOnClickListener(openAddCoinFlow);
        view.findViewById(R.id.btnPortfolioGuestLogin).setOnClickListener(v -> navigateToProfileLogin());

        btnTogglePrivacy.setOnClickListener(v -> {
            privacyHidden = !privacyHidden;
            uiPrefs.edit().putBoolean(KEY_PRIVACY_HIDDEN, privacyHidden).apply();
            updatePrivacyIcon();
            holdingsAdapter.setPrivacyHidden(privacyHidden);
            renderHeroSummary();
            showDefaultScrubInfo();
            if (currentMode == MODE_ALLOCATION) renderAllocationView();
            if (currentMode == MODE_ANALYTICS) renderAnalyticsView();
            if (currentMode == MODE_HISTORY) renderHistoryView();
        });

        chipModeHoldings.setOnClickListener(v -> selectMode(MODE_HOLDINGS));
        chipModeAllocation.setOnClickListener(v -> selectMode(MODE_ALLOCATION));
        chipModeAnalytics.setOnClickListener(v -> selectMode(MODE_ANALYTICS));
        chipModeHistory.setOnClickListener(v -> selectMode(MODE_HISTORY));

        chipHistoryAll.setOnClickListener(v -> selectHistoryFilter(HISTORY_FILTER_ALL));
        chipHistoryBuy.setOnClickListener(v -> selectHistoryFilter(HISTORY_FILTER_BUY));
        chipHistorySell.setOnClickListener(v -> selectHistoryFilter(HISTORY_FILTER_SELL));

        chipRange24h.setOnClickListener(v -> selectRange(PortfolioHistoryLoader.RANGE_24H));
        chipRange7d.setOnClickListener(v -> selectRange(PortfolioHistoryLoader.RANGE_7D));
        chipRange30d.setOnClickListener(v -> selectRange(PortfolioHistoryLoader.RANGE_30D));
    }

    private void observeViewModel() {
        sharedViewModel.getPortfolioList().observe(getViewLifecycleOwner(), portfolios -> updatePortfolioHeaderTitle());
        sharedViewModel.getSelectedPortfolioId().observe(getViewLifecycleOwner(), id -> {
            updatePortfolioHeaderTitle();
            lastLoadedHistorySignature = "";
        });

        sharedViewModel.getPortfolioAssets().observe(getViewLifecycleOwner(), assets -> {
            currentAssets = assets != null ? new ArrayList<>(assets) : new ArrayList<>();
            refreshVisibleState();
        });

        sharedViewModel.getPortfolioTransactions().observe(getViewLifecycleOwner(), txs -> {
            currentTransactions = txs != null ? new ArrayList<>(txs) : new ArrayList<>();
            if (currentMode == MODE_HISTORY) {
                renderHistoryView();
            } else if (currentMode == MODE_ANALYTICS) {
                renderAnalyticsView();
            }
            refreshVisibleState();
        });

        sharedViewModel.getIsPortfolioLoading().observe(getViewLifecycleOwner(), loading -> {
            if (progressPortfolioSync != null) {
                progressPortfolioSync.setVisibility(Boolean.TRUE.equals(loading) ? View.VISIBLE : View.GONE);
            }
        });

        sharedViewModel.getSessionExpiredEvent().observe(getViewLifecycleOwner(), expired -> {
            if (Boolean.TRUE.equals(expired)) {
                currentAssets.clear();
                currentTransactions.clear();
                lastLoadedHistorySignature = "";
                refreshVisibleState();
            }
        });

        sharedViewModel.getStatusMessage().observe(getViewLifecycleOwner(), msg -> {
            if (msg != null && !msg.isEmpty() && getContext() != null) {
                Toast.makeText(getContext(), msg, Toast.LENGTH_SHORT).show();
                sharedViewModel.clearStatusMessage();
            }
        });
    }

    private void updatePortfolioHeaderTitle() {
        if (!sharedViewModel.isUserLoggedIn()) {
            tvSelectedPortfolioName.setText("Danh mục đầu tư");
            ivPortfolioSelectorChevron.setVisibility(View.GONE);
            return;
        }
        tvSelectedPortfolioName.setText(sharedViewModel.getSelectedPortfolioDisplayName());
        ivPortfolioSelectorChevron.setVisibility(View.VISIBLE);
    }

    @Override
    public void onResume() {
        super.onResume();
        if (sharedViewModel.isUserLoggedIn()) {
            sharedViewModel.syncPortfolioIfLoggedIn(false);
        }
        refreshVisibleState();
    }

    private void refreshVisibleState() {
        updatePortfolioHeaderTitle();

        if (!sharedViewModel.isUserLoggedIn()) {
            btnPortfolioAddTop.setVisibility(View.GONE);
            layoutPortfolioGuest.setVisibility(View.VISIBLE);
            layoutPortfolioEmpty.setVisibility(View.GONE);
            scrollPortfolioContent.setVisibility(View.GONE);
            stopBinanceWebSocket();
            return;
        }

        btnPortfolioAddTop.setVisibility(View.VISIBLE);
        layoutPortfolioGuest.setVisibility(View.GONE);

        // Nếu không còn coin nắm giữ NHƯNG vẫn có lịch sử giao dịch (ví dụ vừa bán hết 100%), vẫn cho xem tab Lịch sử!
        if (currentAssets.isEmpty() && currentTransactions.isEmpty()) {
            layoutPortfolioEmpty.setVisibility(View.VISIBLE);
            scrollPortfolioContent.setVisibility(View.GONE);
            stopBinanceWebSocket();
            return;
        }

        layoutPortfolioEmpty.setVisibility(View.GONE);
        scrollPortfolioContent.setVisibility(View.VISIBLE);

        holdingsAdapter.submitList(currentAssets);
        renderHeroSummary();

        if (currentMode == MODE_ALLOCATION) {
            renderAllocationView();
        } else if (currentMode == MODE_ANALYTICS) {
            renderAnalyticsView();
        } else if (currentMode == MODE_HISTORY) {
            renderHistoryView();
        }

        if (!currentAssets.isEmpty()) {
            loadHistoryChartIfNeeded(false);
            if (binanceWebSocket == null
                    && getLifecycle().getCurrentState().isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) {
                startBinanceWebSocket();
            }
        } else {
            latestChartCostBasis = 0.0;
            portfolioLineChart.clear();
            currentHistoryPoints.clear();
            showDefaultScrubInfo();
            stopBinanceWebSocket();
        }
    }

    private void selectMode(int mode) {
        if (currentMode == mode) return;
        currentMode = mode;
        updateModeUi();
        if (mode == MODE_ALLOCATION) {
            renderAllocationView();
        } else if (mode == MODE_ANALYTICS) {
            renderAnalyticsView();
        } else if (mode == MODE_HISTORY) {
            renderHistoryView();
        } else {
            loadHistoryChartIfNeeded(false);
        }
    }

    private void updateModeUi() {
        styleModeChip(chipModeHoldings, currentMode == MODE_HOLDINGS);
        styleModeChip(chipModeAllocation, currentMode == MODE_ALLOCATION);
        styleModeChip(chipModeAnalytics, currentMode == MODE_ANALYTICS);
        styleModeChip(chipModeHistory, currentMode == MODE_HISTORY);

        layoutModeHoldings.setVisibility(currentMode == MODE_HOLDINGS ? View.VISIBLE : View.GONE);
        layoutModeAllocation.setVisibility(currentMode == MODE_ALLOCATION ? View.VISIBLE : View.GONE);
        layoutModeAnalytics.setVisibility(currentMode == MODE_ANALYTICS ? View.VISIBLE : View.GONE);
        layoutModeHistory.setVisibility(currentMode == MODE_HISTORY ? View.VISIBLE : View.GONE);
    }

    private void selectHistoryFilter(int filter) {
        if (historyFilter == filter) return;
        historyFilter = filter;
        styleModeChip(chipHistoryAll, filter == HISTORY_FILTER_ALL);
        styleModeChip(chipHistoryBuy, filter == HISTORY_FILTER_BUY);
        styleModeChip(chipHistorySell, filter == HISTORY_FILTER_SELL);
        renderHistoryView();
    }

    private void renderHistoryView() {
        List<PortfolioTransaction> filtered = new ArrayList<>();
        for (PortfolioTransaction tx : currentTransactions) {
            if (historyFilter == HISTORY_FILTER_BUY && tx.isSell()) continue;
            if (historyFilter == HISTORY_FILTER_SELL && !tx.isSell()) continue;
            filtered.add(tx);
        }

        tvHistoryCount.setText(filtered.size() + " giao dịch");
        boolean isEmpty = filtered.isEmpty();
        tvHistoryEmpty.setVisibility(isEmpty ? View.VISIBLE : View.GONE);
        transactionAdapter.submitList(
                filtered,
                sharedViewModel.isAllPortfoliosSelected(),
                privacyHidden
        );
    }

    private void styleModeChip(TextView chip, boolean active) {
        chip.setBackgroundResource(active ? R.drawable.bg_pill_chip_active : R.drawable.bg_pill_chip);
        chip.setTextColor(active ? Color.WHITE : COLOR_SECONDARY);
    }

    private void selectRange(int range) {
        if (selectedRange == range) return;
        selectedRange = range;
        updateRangeChipStyles();
        loadHistoryChartIfNeeded(true);
    }

    private void updateRangeChipStyles() {
        styleRangeChip(chipRange24h, selectedRange == PortfolioHistoryLoader.RANGE_24H);
        styleRangeChip(chipRange7d, selectedRange == PortfolioHistoryLoader.RANGE_7D);
        styleRangeChip(chipRange30d, selectedRange == PortfolioHistoryLoader.RANGE_30D);
    }

    private void styleRangeChip(TextView chip, boolean active) {
        chip.setBackgroundResource(active ? R.drawable.bg_pill_chip_active : 0);
        chip.setTextColor(active ? Color.WHITE : COLOR_SECONDARY);
    }

    private void updatePrivacyIcon() {
        btnTogglePrivacy.setImageResource(privacyHidden ? R.drawable.ic_eye_off : R.drawable.ic_eye_open);
    }

    // ==================== HERO SUMMARY ====================

    private void renderHeroSummary() {
        List<PortfolioAsset> list = holdingsAdapter != null && !holdingsAdapter.getAssets().isEmpty()
                ? holdingsAdapter.getAssets()
                : currentAssets;

        double totalValue = 0.0;
        double totalCost = 0.0;
        double totalChange24hUsd = 0.0;

        for (PortfolioAsset a : list) {
            totalValue += a.getCurrentValue();
            totalCost += a.getCostBasis();
            totalChange24hUsd += a.getChange24hUsd();
        }

        double prev24hValue = totalValue - totalChange24hUsd;
        double change24hPct = prev24hValue > 0.0001 ? (totalChange24hUsd / prev24hValue) * 100.0 : 0.0;

        double totalPnlUsd = totalValue - totalCost;
        double totalPnlPct = totalCost > 0.0001 ? (totalPnlUsd / totalCost) * 100.0 : 0.0;

        tvPortfolioChange24h.setTextColor(totalChange24hUsd >= 0 ? COLOR_UP : COLOR_DOWN);
        tvPortfolioTotalPnl.setTextColor(totalPnlUsd >= 0 ? COLOR_UP : COLOR_DOWN);

        if (privacyHidden) {
            tvPortfolioTotalValue.setText("••••••");
            tvPortfolioChange24h.setText(String.format(Locale.US, "%s%.2f%%", change24hPct >= 0 ? "+" : "", change24hPct));
            tvPortfolioTotalPnl.setText(String.format(Locale.US, "%s%.2f%%", totalPnlPct >= 0 ? "+" : "", totalPnlPct));
        } else {
            tvPortfolioTotalValue.setText(PortfolioAdapter.formatMoney(totalValue));
            tvPortfolioChange24h.setText(String.format(
                    Locale.US,
                    "%s (%s%.2f%%)",
                    PortfolioAdapter.formatSignedMoney(totalChange24hUsd),
                    change24hPct >= 0 ? "+" : "",
                    change24hPct
            ));
            tvPortfolioTotalPnl.setText(String.format(
                    Locale.US,
                    "%s (%s%.2f%%)",
                    PortfolioAdapter.formatSignedMoney(totalPnlUsd),
                    totalPnlPct >= 0 ? "+" : "",
                    totalPnlPct
            ));
        }
    }

    // ==================== CHARTS SETUP ====================

    private void setupCharts() {
        // 1. Portfolio Equity / Valuation LineChart (24h / 7d / 30d)
        portfolioLineChart.getDescription().setEnabled(false);
        portfolioLineChart.getLegend().setEnabled(false);
        portfolioLineChart.setDrawGridBackground(false);
        portfolioLineChart.setDrawBorders(false);
        portfolioLineChart.setTouchEnabled(true);
        portfolioLineChart.setDragEnabled(false);
        portfolioLineChart.setScaleEnabled(false);
        portfolioLineChart.setHighlightPerTapEnabled(true);
        portfolioLineChart.setHighlightPerDragEnabled(true);
        portfolioLineChart.setNoDataText("");
        portfolioLineChart.getAxisLeft().setEnabled(false);

        YAxis lineRight = portfolioLineChart.getAxisRight();
        lineRight.setEnabled(true);
        lineRight.setDrawAxisLine(false);
        lineRight.setGridColor(COLOR_GRID);
        lineRight.setTextColor(COLOR_SECONDARY);
        lineRight.setTextSize(9.5f);
        lineRight.setLabelCount(4, false);
        lineRight.setValueFormatter(new ValueFormatter() {
            @Override
            public String getFormattedValue(float value) {
                if (privacyHidden) return "•••";
                return formatCompactMoney(value);
            }
        });

        XAxis lineX = portfolioLineChart.getXAxis();
        lineX.setPosition(XAxis.XAxisPosition.BOTTOM);
        lineX.setDrawGridLines(false);
        lineX.setDrawAxisLine(false);
        lineX.setTextColor(COLOR_SECONDARY);
        lineX.setTextSize(9.5f);
        lineX.setLabelCount(4, true);
        lineX.setAvoidFirstLastClipping(true);
        lineX.setValueFormatter(new ValueFormatter() {
            @Override
            public String getFormattedValue(float value) {
                int idx = Math.round(value);
                if (idx < 0 || idx >= currentHistoryPoints.size()) return "";
                String pattern = (selectedRange == PortfolioHistoryLoader.RANGE_24H) ? "HH:mm" : "dd/MM";
                return new SimpleDateFormat(pattern, Locale.US)
                        .format(new Date(currentHistoryPoints.get(idx).timestampMs));
            }
        });

        portfolioLineChart.setOnChartValueSelectedListener(new OnChartValueSelectedListener() {
            @Override
            public void onValueSelected(Entry e, Highlight h) {
                int idx = Math.round(e.getX());
                if (idx >= 0 && idx < currentHistoryPoints.size()) {
                    PortfolioHistoryLoader.HistoryPoint pt = currentHistoryPoints.get(idx);
                    double pnl = pt.totalValueUsd - latestChartCostBasis;
                    double pnlPct = latestChartCostBasis > 0.0001 ? (pnl / latestChartCostBasis) * 100.0 : 0.0;
                    String timeStr = new SimpleDateFormat("dd/MM HH:mm", Locale.US).format(new Date(pt.timestampMs));
                    if (privacyHidden) {
                        tvChartScrubInfo.setText(String.format(
                                Locale.US,
                                "%s  ·  Lời/Lỗ: %s%.2f%%",
                                timeStr, pnlPct >= 0 ? "+" : "", pnlPct
                        ));
                    } else {
                        tvChartScrubInfo.setText(String.format(
                                Locale.US,
                                "%s  ·  %s  ·  Lời/Lỗ: %s (%s%.2f%%)",
                                timeStr,
                                PortfolioAdapter.formatMoney(pt.totalValueUsd),
                                PortfolioAdapter.formatSignedMoney(pnl),
                                pnlPct >= 0 ? "+" : "",
                                pnlPct
                        ));
                    }
                    tvChartScrubInfo.setTextColor(pnl >= 0 ? COLOR_UP : COLOR_DOWN);
                }
            }

            @Override
            public void onNothingSelected() {
                showDefaultScrubInfo();
            }
        });

        // 2. Donut PieChart (Phân bổ)
        portfolioPieChart.getDescription().setEnabled(false);
        portfolioPieChart.getLegend().setEnabled(false);
        portfolioPieChart.setDrawHoleEnabled(true);
        portfolioPieChart.setHoleRadius(64f);
        portfolioPieChart.setTransparentCircleRadius(68f);
        portfolioPieChart.setHoleColor(Color.parseColor("#F5F7FA"));
        portfolioPieChart.setDrawEntryLabels(false);
        portfolioPieChart.setCenterTextColor(COLOR_PRIMARY);
        portfolioPieChart.setCenterTextSize(13f);
        portfolioPieChart.setRotationEnabled(false);
        portfolioPieChart.setNoDataText("");

        // 3. Per-coin PnL BarChart (Phân tích)
        portfolioPnlBarChart.getDescription().setEnabled(false);
        portfolioPnlBarChart.getLegend().setEnabled(false);
        portfolioPnlBarChart.setDrawGridBackground(false);
        portfolioPnlBarChart.setDrawBorders(false);
        portfolioPnlBarChart.setTouchEnabled(true);
        portfolioPnlBarChart.setDragEnabled(false);
        portfolioPnlBarChart.setScaleEnabled(false);
        portfolioPnlBarChart.setHighlightPerTapEnabled(true);
        portfolioPnlBarChart.setNoDataText("");
        portfolioPnlBarChart.getAxisLeft().setEnabled(false);

        YAxis barRight = portfolioPnlBarChart.getAxisRight();
        barRight.setEnabled(true);
        barRight.setDrawAxisLine(false);
        barRight.setGridColor(Color.parseColor("#E6EAF0"));
        barRight.setTextColor(COLOR_SECONDARY);
        barRight.setTextSize(9.5f);
        barRight.setLabelCount(4, false);
        barRight.setDrawZeroLine(true);
        barRight.setZeroLineColor(Color.parseColor("#9AA2B1"));
        barRight.setZeroLineWidth(0.9f);
        barRight.setValueFormatter(new ValueFormatter() {
            @Override
            public String getFormattedValue(float value) {
                if (privacyHidden) return "••";
                return formatCompactMoney(value);
            }
        });

        XAxis barX = portfolioPnlBarChart.getXAxis();
        barX.setPosition(XAxis.XAxisPosition.BOTTOM);
        barX.setDrawGridLines(false);
        barX.setDrawAxisLine(false);
        barX.setGranularity(1f);
        barX.setTextColor(COLOR_PRIMARY);
        barX.setTextSize(10f);
        barX.setValueFormatter(new ValueFormatter() {
            @Override
            public String getFormattedValue(float value) {
                int idx = Math.round(value);
                if (idx < 0 || idx >= pnlBarAssets.size()) return "";
                return pnlBarAssets.get(idx).getCoinSymbol();
            }
        });

        portfolioPnlBarChart.setOnChartValueSelectedListener(new OnChartValueSelectedListener() {
            @Override
            public void onValueSelected(Entry e, Highlight h) {
                int idx = Math.round(e.getX());
                if (idx >= 0 && idx < pnlBarAssets.size()) {
                    PortfolioAsset a = pnlBarAssets.get(idx);
                    double pnl = a.getPnlUsd();
                    double pct = a.getPnlPct();
                    tvPnlBarSelected.setTextColor(pnl >= 0 ? COLOR_UP : COLOR_DOWN);
                    if (privacyHidden) {
                        tvPnlBarSelected.setText(String.format(
                                Locale.US, "%s: %s%.2f%%", a.getCoinSymbol(), pct >= 0 ? "+" : "", pct
                        ));
                    } else {
                        tvPnlBarSelected.setText(String.format(
                                Locale.US, "%s: %s (%s%.2f%%)",
                                a.getCoinSymbol(),
                                PortfolioAdapter.formatSignedMoney(pnl),
                                pct >= 0 ? "+" : "",
                                pct
                        ));
                    }
                }
            }

            @Override
            public void onNothingSelected() {
                tvPnlBarSelected.setTextColor(COLOR_SECONDARY);
                tvPnlBarSelected.setText("Chạm vào cột để xem chi tiết từng coin");
            }
        });
    }

    private void showDefaultScrubInfo() {
        tvChartScrubInfo.setTextColor(COLOR_SECONDARY);
        if (latestChartCostBasis > 0 && !privacyHidden) {
            tvChartScrubInfo.setText("Vạch đứt là mốc vốn ("
                    + PortfolioAdapter.formatMoney(latestChartCostBasis)
                    + ") · Chạm biểu đồ để xem chi tiết");
        } else {
            tvChartScrubInfo.setText("Chạm vào biểu đồ để xem giá trị & lời/lỗ từng mốc thời gian");
        }
    }

    // ==================== LOAD EQUITY LINE CHART ====================

    private void loadHistoryChartIfNeeded(boolean force) {
        if (currentAssets.isEmpty()) return;
        String sig = buildAssetsSignature(currentAssets) + "|" + selectedRange;
        if (!force && sig.equals(lastLoadedHistorySignature) && !currentHistoryPoints.isEmpty()) {
            return;
        }
        lastLoadedHistorySignature = sig;
        progressLineChart.setVisibility(View.VISIBLE);
        portfolioLineChart.highlightValues(null);

        historyLoader.loadHistory(currentAssets, selectedRange, sharedViewModel, result -> {
            if (!isAdded()) return;
            progressLineChart.setVisibility(View.GONE);
            renderHistoryLineChart(result);
        });
    }

    private void renderHistoryLineChart(PortfolioHistoryLoader.HistoryResult result) {
        currentHistoryPoints.clear();
        currentHistoryPoints.addAll(result.points);
        latestChartCostBasis = result.totalCostBasis;
        showDefaultScrubInfo();

        if (currentHistoryPoints.size() < 2) {
            portfolioLineChart.clear();
            return;
        }

        List<Entry> entries = new ArrayList<>(currentHistoryPoints.size());
        double minVal = Double.MAX_VALUE;
        double maxVal = 0.0;
        for (int i = 0; i < currentHistoryPoints.size(); i++) {
            double v = currentHistoryPoints.get(i).totalValueUsd;
            entries.add(new Entry(i, (float) v));
            if (v < minVal) minVal = v;
            if (v > maxVal) maxVal = v;
        }

        double firstVal = currentHistoryPoints.get(0).totalValueUsd;
        double lastVal = currentHistoryPoints.get(currentHistoryPoints.size() - 1).totalValueUsd;
        int lineColor = (lastVal >= firstVal) ? COLOR_UP : COLOR_DOWN;

        LineDataSet set = new LineDataSet(entries, "Portfolio");
        set.setAxisDependency(YAxis.AxisDependency.RIGHT);
        set.setColor(lineColor);
        set.setLineWidth(2.0f);
        set.setDrawCircles(false);
        set.setDrawValues(false);
        set.setMode(LineDataSet.Mode.CUBIC_BEZIER);
        set.setCubicIntensity(0.15f);
        set.setDrawFilled(true);
        set.setFillColor(lineColor);
        set.setFillAlpha(34);
        set.setHighLightColor(COLOR_PRIMARY);
        set.setHighlightLineWidth(1f);
        set.setDrawHorizontalHighlightIndicator(false);

        YAxis right = portfolioLineChart.getAxisRight();
        right.removeAllLimitLines();

        if (latestChartCostBasis > 0) {
            LimitLine costLine = new LimitLine((float) latestChartCostBasis, "Vốn");
            costLine.setLineColor(COLOR_SECONDARY);
            costLine.setLineWidth(1.0f);
            costLine.enableDashedLine(8f, 6f, 0f);
            costLine.setTextColor(COLOR_SECONDARY);
            costLine.setTextSize(9f);
            costLine.setLabelPosition(LimitLine.LimitLabelPosition.LEFT_TOP);
            right.addLimitLine(costLine);

            // Chỉ mở rộng trục Y chạm mốc vốn nếu mốc vốn không quá lệch so với biên độ giá trị
            if (latestChartCostBasis >= minVal * 0.5 && latestChartCostBasis <= maxVal * 1.5) {
                minVal = Math.min(minVal, latestChartCostBasis);
                maxVal = Math.max(maxVal, latestChartCostBasis);
            }
        }

        double pad = Math.max((maxVal - minVal) * 0.12, maxVal * 0.01);
        right.setAxisMinimum((float) Math.max(0.0, minVal - pad));
        right.setAxisMaximum((float) (maxVal + pad));

        portfolioLineChart.setData(new LineData(set));
        portfolioLineChart.invalidate();
    }

    // ==================== MODE 2: ALLOCATION (PIE CHART) ====================

    private void renderAllocationView() {
        List<PortfolioAsset> list = holdingsAdapter != null && !holdingsAdapter.getAssets().isEmpty()
                ? new ArrayList<>(holdingsAdapter.getAssets())
                : new ArrayList<>(currentAssets);

        Collections.sort(list, (a, b) -> Double.compare(b.getCurrentValue(), a.getCurrentValue()));

        double totalValue = 0.0;
        for (PortfolioAsset a : list) totalValue += a.getCurrentValue();

        List<PieEntry> entries = new ArrayList<>();
        List<Integer> colors = new ArrayList<>();
        List<AllocationRow> rows = new ArrayList<>();

        for (int i = 0; i < list.size(); i++) {
            PortfolioAsset a = list.get(i);
            double val = a.getCurrentValue();
            double pct = totalValue > 0 ? (val / totalValue) * 100.0 : 0.0;
            int color = ALLOCATION_PALETTE[i % ALLOCATION_PALETTE.length];
            if (val > 0) {
                entries.add(new PieEntry((float) val, a.getCoinSymbol()));
                colors.add(color);
            }
            rows.add(new AllocationRow(a, pct, color));
        }

        if (!entries.isEmpty()) {
            PieDataSet dataSet = new PieDataSet(entries, "");
            dataSet.setColors(colors);
            dataSet.setSliceSpace(2f);
            dataSet.setDrawValues(false);
            portfolioPieChart.setData(new PieData(dataSet));
            String centerText = privacyHidden
                    ? (list.size() + " tài sản")
                    : (PortfolioAdapter.formatMoney(totalValue) + "\n" + list.size() + " tài sản");
            portfolioPieChart.setCenterText(centerText);
            portfolioPieChart.invalidate();
        } else {
            portfolioPieChart.clear();
        }

        allocationAdapter.submitList(rows, privacyHidden);
    }

    // ==================== MODE 3: ANALYTICS (SUMMARY + PNL BAR CHART) ====================

    private void renderAnalyticsView() {
        List<PortfolioAsset> list = holdingsAdapter != null && !holdingsAdapter.getAssets().isEmpty()
                ? new ArrayList<>(holdingsAdapter.getAssets())
                : new ArrayList<>(currentAssets);

        double totalCost = 0.0;
        double totalValue = 0.0;
        double total24hUsd = 0.0;
        PortfolioAsset best = null;
        PortfolioAsset worst = null;

        for (PortfolioAsset a : list) {
            totalCost += a.getCostBasis();
            totalValue += a.getCurrentValue();
            total24hUsd += a.getChange24hUsd();
            if (best == null || a.getPnlPct() > best.getPnlPct()) best = a;
            if (worst == null || a.getPnlPct() < worst.getPnlPct()) worst = a;
        }

        double totalPnl = totalValue - totalCost;
        double totalPnlPct = totalCost > 0.0001 ? (totalPnl / totalCost) * 100.0 : 0.0;
        double prev24h = totalValue - total24hUsd;
        double pct24h = prev24h > 0.0001 ? (total24hUsd / prev24h) * 100.0 : 0.0;

        tvAnalyticsTotalPnl.setTextColor(totalPnl >= 0 ? COLOR_UP : COLOR_DOWN);
        tvAnalytics24h.setTextColor(total24hUsd >= 0 ? COLOR_UP : COLOR_DOWN);

        if (privacyHidden) {
            tvAnalyticsCostBasis.setText("••••••");
            tvAnalyticsCurrentValue.setText("••••••");
            tvAnalyticsTotalPnl.setText(String.format(Locale.US, "%s%.2f%%", totalPnlPct >= 0 ? "+" : "", totalPnlPct));
            tvAnalytics24h.setText(String.format(Locale.US, "%s%.2f%%", pct24h >= 0 ? "+" : "", pct24h));
        } else {
            tvAnalyticsCostBasis.setText(PortfolioAdapter.formatMoney(totalCost));
            tvAnalyticsCurrentValue.setText(PortfolioAdapter.formatMoney(totalValue));
            tvAnalyticsTotalPnl.setText(String.format(
                    Locale.US, "%s (%s%.1f%%)",
                    PortfolioAdapter.formatSignedMoney(totalPnl),
                    totalPnlPct >= 0 ? "+" : "", totalPnlPct
            ));
            tvAnalytics24h.setText(String.format(
                    Locale.US, "%s (%s%.1f%%)",
                    PortfolioAdapter.formatSignedMoney(total24hUsd),
                    pct24h >= 0 ? "+" : "", pct24h
            ));
        }

        if (best != null) {
            tvAnalyticsBestAsset.setTextColor(best.getPnlPct() >= 0 ? COLOR_UP : COLOR_DOWN);
            tvAnalyticsBestAsset.setText(String.format(
                    Locale.US, "%s (%s%.2f%%)",
                    best.getCoinSymbol(), best.getPnlPct() >= 0 ? "+" : "", best.getPnlPct()
            ));
        } else {
            tvAnalyticsBestAsset.setText("--");
        }

        if (worst != null) {
            tvAnalyticsWorstAsset.setTextColor(worst.getPnlPct() >= 0 ? COLOR_UP : COLOR_DOWN);
            tvAnalyticsWorstAsset.setText(String.format(
                    Locale.US, "%s (%s%.2f%%)",
                    worst.getCoinSymbol(), worst.getPnlPct() >= 0 ? "+" : "", worst.getPnlPct()
            ));
        } else {
            tvAnalyticsWorstAsset.setText("--");
        }

        double realizedPnl = sharedViewModel.getRealizedPnlForCurrentSelection();
        if (privacyHidden) {
            tvAnalyticsRealizedPnl.setTextColor(COLOR_PRIMARY);
            tvAnalyticsRealizedPnl.setText("••••");
        } else if (Math.abs(realizedPnl) < 0.0001) {
            tvAnalyticsRealizedPnl.setTextColor(COLOR_SECONDARY);
            tvAnalyticsRealizedPnl.setText("$0.00");
        } else {
            tvAnalyticsRealizedPnl.setTextColor(realizedPnl >= 0 ? COLOR_UP : COLOR_DOWN);
            tvAnalyticsRealizedPnl.setText(PortfolioAdapter.formatSignedMoney(realizedPnl));
        }

        // Per-coin PnL BarChart (Top 8 theo độ lớn lời/lỗ)
        Collections.sort(list, (a, b) -> Double.compare(Math.abs(b.getPnlUsd()), Math.abs(a.getPnlUsd())));
        pnlBarAssets.clear();
        int barCount = Math.min(8, list.size());
        List<BarEntry> entries = new ArrayList<>(barCount);
        List<Integer> barColors = new ArrayList<>(barCount);

        for (int i = 0; i < barCount; i++) {
            PortfolioAsset a = list.get(i);
            pnlBarAssets.add(a);
            float val = (float) a.getPnlUsd();
            entries.add(new BarEntry(i, val));
            barColors.add(val >= 0 ? COLOR_UP : COLOR_DOWN);
        }

        if (!entries.isEmpty()) {
            BarDataSet set = new BarDataSet(entries, "PnL");
            set.setAxisDependency(YAxis.AxisDependency.RIGHT);
            set.setColors(barColors);
            set.setDrawValues(false);
            BarData data = new BarData(set);
            data.setBarWidth(0.52f);
            portfolioPnlBarChart.getXAxis().setLabelCount(barCount, false);
            portfolioPnlBarChart.setData(data);
            portfolioPnlBarChart.invalidate();
        } else {
            portfolioPnlBarChart.clear();
        }
    }

    // ==================== BINANCE WEBSOCKET REALTIME ====================

    private void startBinanceWebSocket() {
        OkHttpClient sharedClient = RetrofitClient.getSharedHttpClient();
        Request request = new Request.Builder()
                .url("wss://stream.binance.com:9443/ws/!miniTicker@arr")
                .build();

        binanceWebSocket = sharedClient.newWebSocket(request, new WebSocketListener() {
            @Override
            public void onMessage(@NonNull WebSocket webSocket, @NonNull String text) {
                try {
                    JSONArray jsonArray = new JSONArray(text);
                    Map<String, Double> batchUpdates = new HashMap<>();
                    for (int i = 0; i < jsonArray.length(); i++) {
                        JSONObject obj = jsonArray.getJSONObject(i);
                        String symbol = obj.getString("s");
                        if (!symbol.endsWith("USDT")) continue;
                        double price = obj.getDouble("c");
                        batchUpdates.put(symbol, price);
                    }
                    if (!batchUpdates.isEmpty() && getActivity() != null && isAdded()) {
                        getActivity().runOnUiThread(() -> {
                            if (!isAdded() || holdingsAdapter == null) return;
                            boolean changed = holdingsAdapter.updatePricesBatch(batchUpdates);
                            if (changed) {
                                renderHeroSummary();
                                if (currentMode == MODE_ALLOCATION) renderAllocationView();
                                else if (currentMode == MODE_ANALYTICS) renderAnalyticsView();
                            }
                        });
                    }
                } catch (Exception e) {
                    Log.w(TAG, "Portfolio WS parse error: " + e.getMessage());
                }
            }

            @Override
            public void onFailure(@NonNull WebSocket webSocket, @NonNull Throwable t, @Nullable okhttp3.Response response) {
                Log.w(TAG, "Portfolio WS error: " + t.getMessage());
            }
        });
    }

    private void stopBinanceWebSocket() {
        if (binanceWebSocket != null) {
            binanceWebSocket.cancel();
            binanceWebSocket = null;
        }
    }

    private void navigateToProfileLogin() {
        sharedViewModel.requestOpenLoginForm();
        if (getActivity() != null) {
            BottomNavigationView bottomNav = getActivity().findViewById(R.id.bottom_navigation);
            if (bottomNav != null) {
                bottomNav.setSelectedItemId(R.id.profileFragment);
            }
        }
    }

    private String buildAssetsSignature(List<PortfolioAsset> assets) {
        StringBuilder sb = new StringBuilder();
        for (PortfolioAsset a : assets) {
            sb.append(a.getCoinId()).append(":")
                    .append(String.format(Locale.US, "%.6f", a.getQuantity())).append(":")
                    .append(String.format(Locale.US, "%.6f", a.getAvgBuyPrice())).append(";");
        }
        return sb.toString();
    }

    private String formatCompactMoney(double val) {
        double abs = Math.abs(val);
        String prefix = val < 0 ? "-$" : "$";
        if (abs >= 1_000_000.0) return prefix + String.format(Locale.US, "%.1fM", abs / 1_000_000.0);
        if (abs >= 1_000.0) return prefix + String.format(Locale.US, "%.1fK", abs / 1_000.0);
        if (abs >= 10.0) return prefix + String.format(Locale.US, "%.0f", abs);
        return prefix + String.format(Locale.US, "%.2f", abs);
    }

    @Override
    public void onStart() {
        super.onStart();
        if (binanceWebSocket == null && sharedViewModel != null
                && sharedViewModel.isUserLoggedIn() && !currentAssets.isEmpty()) {
            startBinanceWebSocket();
        }
    }

    @Override
    public void onStop() {
        super.onStop();
        stopBinanceWebSocket();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        stopBinanceWebSocket();
        if (historyLoader != null) {
            historyLoader.shutdown();
            historyLoader = null;
        }
        if (portfolioLineChart != null) portfolioLineChart.clear();
        if (portfolioPieChart != null) portfolioPieChart.clear();
        if (portfolioPnlBarChart != null) portfolioPnlBarChart.clear();
    }

    // ==================== ALLOCATION BREAKDOWN ADAPTER ====================

    private static class AllocationRow {
        final PortfolioAsset asset;
        final double sharePct;
        final int dotColor;

        AllocationRow(PortfolioAsset asset, double sharePct, int dotColor) {
            this.asset = asset;
            this.sharePct = sharePct;
            this.dotColor = dotColor;
        }
    }

    private static class AllocationAdapter extends RecyclerView.Adapter<AllocationAdapter.VH> {
        private List<AllocationRow> rows = new ArrayList<>();
        private boolean privacyHidden = false;

        void submitList(List<AllocationRow> list, boolean privacyHidden) {
            this.rows = list != null ? list : new ArrayList<>();
            this.privacyHidden = privacyHidden;
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_portfolio_allocation, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH holder, int position) {
            AllocationRow row = rows.get(position);
            GradientDrawable dot = new GradientDrawable();
            dot.setShape(GradientDrawable.OVAL);
            dot.setColor(row.dotColor);
            holder.dotView.setBackground(dot);

            holder.tvSymbol.setText(row.asset.getCoinSymbol());
            holder.tvName.setText(row.asset.getCoinName());
            holder.tvPct.setText(String.format(Locale.US, "%.1f%%", row.sharePct));
            holder.tvValue.setText(privacyHidden ? "••••" : PortfolioAdapter.formatMoney(row.asset.getCurrentValue()));

            CoinLogoHelper.bindLogo(
                    holder.logoBox,
                    holder.ivLogo,
                    holder.tvFallback,
                    row.asset.getCoinSymbol(),
                    row.asset.getImageUrl()
            );
        }

        @Override
        public int getItemCount() {
            return rows.size();
        }

        static class VH extends RecyclerView.ViewHolder {
            View dotView, logoBox;
            ImageView ivLogo;
            TextView tvFallback, tvSymbol, tvName, tvPct, tvValue;

            VH(@NonNull View itemView) {
                super(itemView);
                dotView = itemView.findViewById(R.id.viewAllocColorDot);
                logoBox = itemView.findViewById(R.id.layoutAllocLogoBox);
                ivLogo = itemView.findViewById(R.id.ivAllocLogo);
                tvFallback = itemView.findViewById(R.id.tvAllocLogoFallback);
                tvSymbol = itemView.findViewById(R.id.tvAllocSymbol);
                tvName = itemView.findViewById(R.id.tvAllocName);
                tvPct = itemView.findViewById(R.id.tvAllocPct);
                tvValue = itemView.findViewById(R.id.tvAllocValue);
            }
        }
    }
}
