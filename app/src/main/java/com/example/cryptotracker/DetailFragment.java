package com.example.cryptotracker;

import android.annotation.SuppressLint;
import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.Navigation;
import com.bumptech.glide.Glide;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.github.mikephil.charting.charts.BarChart;
import com.github.mikephil.charting.charts.CombinedChart;
import com.github.mikephil.charting.components.LimitLine;
import com.github.mikephil.charting.components.XAxis;
import com.github.mikephil.charting.components.YAxis;
import com.github.mikephil.charting.data.BarData;
import com.github.mikephil.charting.data.BarDataSet;
import com.github.mikephil.charting.data.BarEntry;
import com.github.mikephil.charting.data.CandleData;
import com.github.mikephil.charting.data.CandleDataSet;
import com.github.mikephil.charting.data.CandleEntry;
import com.github.mikephil.charting.data.CombinedData;
import com.github.mikephil.charting.data.Entry;
import com.github.mikephil.charting.data.LineData;
import com.github.mikephil.charting.data.LineDataSet;
import com.github.mikephil.charting.formatter.ValueFormatter;
import com.github.mikephil.charting.highlight.Highlight;
import com.github.mikephil.charting.listener.ChartTouchListener;
import com.github.mikephil.charting.listener.OnChartGestureListener;
import com.github.mikephil.charting.listener.OnChartValueSelectedListener;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;

public class DetailFragment extends Fragment {

    private static final String TAG = "DetailFragment";
    private static final int COLOR_UP = Color.parseColor("#26B070");
    private static final int COLOR_DOWN = Color.parseColor("#E23C59");
    private static final int COLOR_TEXT_PRIMARY = Color.parseColor("#14171F");
    private static final int COLOR_TEXT_SECONDARY = Color.parseColor("#7E8696");
    private static final int COLOR_GRID = Color.parseColor("#F1F3F6");
    private static final int COLOR_GOLD = Color.parseColor("#D4A017");
    private static final int COLOR_MA5 = Color.parseColor("#EAB308");
    private static final int COLOR_MA10 = Color.parseColor("#14B8A6");
    private static final int COLOR_MA30 = Color.parseColor("#7C3AED");

    // 5-tier cascade: Binance -> OKX -> Bybit -> Gate.io -> CoinGecko
    private static final int SOURCE_BINANCE = 1;
    private static final int SOURCE_OKX = 2;
    private static final int SOURCE_BYBIT = 3;
    private static final int SOURCE_GATEIO = 4;
    private static final int SOURCE_COINGECKO = 5;

    private static final int INITIAL_CANDLE_LIMIT = 150;
    private static final int HISTORY_BATCH_LIMIT = 150;
    private static final int MAX_CANDLES_LIMIT = 1000;
    private static final long COINGECKO_POLL_MS = 18_000L;

    private static class OhlcBar {
        final long timestamp;
        final float open;
        float high;
        float low;
        float close;
        float volume;

        OhlcBar(long timestamp, float open, float high, float low, float close, float volume) {
            this.timestamp = timestamp;
            this.open = open;
            this.high = high;
            this.low = low;
            this.close = close;
            this.volume = volume;
        }
    }

    private SharedViewModel sharedViewModel;
    private OkHttpClient exchangeClient;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private long lastLiveChartRedrawMs = 0L;

    // Arguments / Coin State
    private String coinId = "";
    private String coinName = "";
    private String coinSymbol = "";
    private String coinImage = "";
    private double lastPrice = 0.0;
    private double change24h = 0.0;
    private double high24h = 0.0;
    private double low24h = 0.0;
    private double volume24h = 0.0;
    private double marketCap = 0.0;
    private int marketCapRank = 0;

    // Active Source, History & Modes
    private int activeSource = SOURCE_BINANCE;
    private int selectedTfIndex = 3; // Mặc định 1ngày
    private boolean isTradingViewMode = false;
    private boolean isTradingViewLoaded = false;
    private String resolvedTradingViewSymbol = null;
    private boolean isLoadingHistory = false;
    private boolean hasMoreHistory = true;

    // UI References
    private ImageView ivDetailLogo, btnWatchlistStar;
    private TextView tvDetailSymbol, tvDetailSource, tvTabPrice, tvTabOverview, btnToggleTradingView;
    private View indicatorPrice, indicatorOverview;
    private LinearLayout layoutPriceTab, layoutNativeChart, layoutTradingView, layoutVolumeSection;
    private ScrollView layoutOverviewTab;
    private TextView tvDetailPrice, tvDetailPriceUsd, tvDetailChange, tvLiveStatus;
    private TextView tvHigh24h, tvLow24h, tvVol24h;
    private TextView tvChartMetrics, tvVolumeLabel, tvTradingViewSource, tvLoadingHistory;
    private TextView tvOverviewName, tvOverviewRank, tvOverviewMarketCap, tvOverviewVolume, tvOverviewSource;
    private final TextView[] tfViews = new TextView[5];
    private CombinedChart combinedCandleChart;
    private BarChart volumeBarChart;
    private ProgressBar progressChart, progressTradingView;
    private FrameLayout webViewContainer;
    private WebView wvChart;

    // Data & Networking
    private List<OhlcBar> currentBars = new ArrayList<>();
    private Call activeChartCall;
    private Call activeHistoryCall;
    private Call activePollCall;
    private Call activeTradingViewCall;
    private WebSocket activeWebSocket;
    private boolean isPollingActive = false;
    private final Runnable coinGeckoPollRunnable = new Runnable() {
        @Override
        public void run() {
            if (!isPollingActive || !isAdded()) return;
            pollCoinGeckoPrice();
            mainHandler.postDelayed(this, COINGECKO_POLL_MS);
        }
    };

    // Timeframe mappings across exchanges
    private final String[] exchangeTfLabels = {"15Phút", "1h", "4h", "1ngày", "1tuần"};
    private final String[] binanceIntervals = {"15m", "1h", "4h", "1d", "1w"};
    private final String[] okxIntervals = {"15m", "1H", "4H", "1D", "1W"};
    private final String[] bybitIntervals = {"15", "60", "240", "D", "W"};
    private final String[] gateIntervals = {"15m", "1h", "4h", "1d", "7d"};

    private final String[] cgTfLabels = {"1ngày", "7ngày", "30ngày", "90ngày", "1năm"};
    private final String[] cgDaysValues = {"1", "7", "30", "90", "365"};

    @SuppressLint("SetJavaScriptEnabled")
    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_detail, container, false);

        sharedViewModel = new ViewModelProvider(requireActivity()).get(SharedViewModel.class);
        exchangeClient = RetrofitClient.getSharedHttpClient();

        bindViews(view);
        readArguments();
        populateInitialInfo();
        setupChartsAppearance();
        setupListeners(view);
        observeWatchlistState();

        determineInitialSource();
        loadCandlesForSelectedTimeframe();
        startRealtimeFeed();

        return view;
    }

    private void bindViews(View view) {
        ImageView btnBack = view.findViewById(R.id.btnBack);
        btnWatchlistStar = view.findViewById(R.id.btnWatchlistStar);
        ivDetailLogo = view.findViewById(R.id.ivDetailLogo);
        tvDetailSymbol = view.findViewById(R.id.tvDetailSymbol);
        tvDetailSource = view.findViewById(R.id.tvDetailSource);

        tvTabPrice = view.findViewById(R.id.tvTabPrice);
        tvTabOverview = view.findViewById(R.id.tvTabOverview);
        indicatorPrice = view.findViewById(R.id.indicatorPrice);
        indicatorOverview = view.findViewById(R.id.indicatorOverview);
        btnToggleTradingView = view.findViewById(R.id.btnToggleTradingView);

        layoutPriceTab = view.findViewById(R.id.layoutPriceTab);
        layoutOverviewTab = view.findViewById(R.id.layoutOverviewTab);
        layoutNativeChart = view.findViewById(R.id.layoutNativeChart);
        layoutTradingView = view.findViewById(R.id.layoutTradingView);
        layoutVolumeSection = view.findViewById(R.id.layoutVolumeSection);

        tvDetailPrice = view.findViewById(R.id.tvDetailPrice);
        tvDetailPriceUsd = view.findViewById(R.id.tvDetailPriceUsd);
        tvDetailChange = view.findViewById(R.id.tvDetailChange);
        tvLiveStatus = view.findViewById(R.id.tvLiveStatus);
        tvHigh24h = view.findViewById(R.id.tvHigh24h);
        tvLow24h = view.findViewById(R.id.tvLow24h);
        tvVol24h = view.findViewById(R.id.tvVol24h);

        tfViews[0] = view.findViewById(R.id.tvTf1);
        tfViews[1] = view.findViewById(R.id.tvTf2);
        tfViews[2] = view.findViewById(R.id.tvTf3);
        tfViews[3] = view.findViewById(R.id.tvTf4);
        tfViews[4] = view.findViewById(R.id.tvTf5);

        tvChartMetrics = view.findViewById(R.id.tvChartMetrics);
        tvVolumeLabel = view.findViewById(R.id.tvVolumeLabel);
        tvTradingViewSource = view.findViewById(R.id.tvTradingViewSource);
        tvLoadingHistory = view.findViewById(R.id.tvLoadingHistory);

        combinedCandleChart = view.findViewById(R.id.combinedCandleChart);
        volumeBarChart = view.findViewById(R.id.volumeBarChart);
        progressChart = view.findViewById(R.id.progressChart);
        progressTradingView = view.findViewById(R.id.progressTradingView);
        webViewContainer = view.findViewById(R.id.webViewContainer);

        tvOverviewName = view.findViewById(R.id.tvOverviewName);
        tvOverviewRank = view.findViewById(R.id.tvOverviewRank);
        tvOverviewMarketCap = view.findViewById(R.id.tvOverviewMarketCap);
        tvOverviewVolume = view.findViewById(R.id.tvOverviewVolume);
        tvOverviewSource = view.findViewById(R.id.tvOverviewSource);

        btnBack.setOnClickListener(v -> Navigation.findNavController(v).navigateUp());
        btnWatchlistStar.setOnClickListener(this::onWatchlistStarClicked);
    }

    private void observeWatchlistState() {
        sharedViewModel.syncWatchlistIfLoggedIn(false);
        sharedViewModel.getWatchlistCoinIds().observe(getViewLifecycleOwner(), ids -> updateWatchlistStarUi());
        sharedViewModel.getSessionExpiredEvent().observe(getViewLifecycleOwner(), expired -> {
            if (Boolean.TRUE.equals(expired)) {
                updateWatchlistStarUi();
            }
        });
        sharedViewModel.getStatusMessage().observe(getViewLifecycleOwner(), msg -> {
            if (msg != null && !msg.isEmpty() && getContext() != null) {
                Toast.makeText(getContext(), msg, Toast.LENGTH_SHORT).show();
                sharedViewModel.clearStatusMessage();
            }
        });
        updateWatchlistStarUi();
    }

    private void updateWatchlistStarUi() {
        if (btnWatchlistStar == null) return;
        boolean saved = sharedViewModel.isUserLoggedIn() && sharedViewModel.isInWatchlist(coinId);
        btnWatchlistStar.setImageResource(saved ? R.drawable.ic_star_filled : R.drawable.ic_star_outline);
        btnWatchlistStar.setContentDescription(saved ? "Bỏ theo dõi" : "Thêm vào danh sách theo dõi");
    }

    private void onWatchlistStarClicked(View anchor) {
        if (!sharedViewModel.isUserLoggedIn()) {
            new AlertDialog.Builder(requireContext())
                    .setTitle("Lưu vào Watchlist")
                    .setMessage("Đăng nhập để lưu và đồng bộ danh sách theo dõi trên tài khoản của bạn.")
                    .setNegativeButton("Để sau", null)
                    .setPositiveButton("Đăng nhập ngay", (dialog, which) -> navigateToProfileLogin(anchor))
                    .show();
            return;
        }

        if (coinId == null || coinId.trim().isEmpty()) {
            Toast.makeText(getContext(), "Không xác định được mã coin để lưu", Toast.LENGTH_SHORT).show();
            return;
        }

        sharedViewModel.toggleWatchlist(
                coinId,
                coinSymbol,
                coinName,
                coinImage,
                (nowInWatchlist, message) -> {
                    if (!isAdded()) return;
                    updateWatchlistStarUi();
                    if (message != null && !message.isEmpty()) {
                        Toast.makeText(getContext(), message, Toast.LENGTH_SHORT).show();
                    }
                }
        );
    }

    private void navigateToProfileLogin(View anchor) {
        sharedViewModel.requestOpenLoginForm();
        if (getActivity() == null) return;
        BottomNavigationView bottomNav = getActivity().findViewById(R.id.bottom_navigation);
        if (bottomNav != null && bottomNav.getSelectedItemId() != R.id.profileFragment) {
            bottomNav.setSelectedItemId(R.id.profileFragment);
        } else {
            try {
                Navigation.findNavController(anchor).popBackStack(R.id.profileFragment, false);
            } catch (Exception ignored) {
                Navigation.findNavController(anchor).navigateUp();
            }
        }
    }

    private void readArguments() {
        Bundle args = getArguments();
        if (args == null) return;
        coinId = args.getString("coinId", "");
        coinName = args.getString("coinName", "");
        coinSymbol = args.getString("coinSymbol", "").toUpperCase(Locale.US);
        lastPrice = args.getDouble("coinPrice", 0.0);
        coinImage = args.getString("coinImage", "");
        change24h = args.getDouble("coinChange24h", 0.0);
        high24h = args.getDouble("coinHigh24h", 0.0);
        low24h = args.getDouble("coinLow24h", 0.0);
        volume24h = args.getDouble("coinVolume24h", 0.0);
        marketCap = args.getDouble("coinMarketCap", 0.0);
        marketCapRank = args.getInt("coinRank", 0);

        // Xử lý edge case khi mở từ FundingFragment với coin chưa có coinId từ CoinGecko
        if ((coinId == null || coinId.trim().isEmpty()) && !coinSymbol.isEmpty()) {
            CryptoCoin matched = sharedViewModel.findCoinBySymbol(coinSymbol);
            if (matched != null && matched.getId() != null && !matched.getId().isEmpty()) {
                coinId = matched.getId();
                if (coinName == null || coinName.trim().isEmpty()) {
                    coinName = matched.getName() != null ? matched.getName() : coinSymbol;
                }
                if (coinImage == null || coinImage.trim().isEmpty()) {
                    coinImage = matched.getImageUrl() != null ? matched.getImageUrl() : "";
                }
            } else {
                coinId = "sym:" + coinSymbol.toLowerCase(Locale.US);
            }
        }
        if (coinName == null || coinName.trim().isEmpty()) {
            coinName = coinSymbol;
        }
    }

    private void populateInitialInfo() {
        if (ivDetailLogo != null && coinImage != null && !coinImage.isEmpty()) {
            Glide.with(this).load(coinImage).circleCrop().into(ivDetailLogo);
        }

        tvDetailSymbol.setText(coinSymbol + "/USDT");
        updatePriceUi(lastPrice, change24h, false);
        update24hStatsUi();

        tvOverviewName.setText(coinName + " (" + coinSymbol + ")");
        tvOverviewRank.setText(marketCapRank > 0 ? "#" + marketCapRank : "--");
        tvOverviewMarketCap.setText(marketCap > 0 ? formatCompactMoney(marketCap) : "--");
        tvOverviewVolume.setText(volume24h > 0 ? formatCompactMoney(volume24h) : "--");
    }

    private void setupListeners(View view) {
        view.findViewById(R.id.tabDetailPrice).setOnClickListener(v -> switchMainTab(true));
        view.findViewById(R.id.tabDetailOverview).setOnClickListener(v -> switchMainTab(false));

        btnToggleTradingView.setOnClickListener(v -> {
            switchMainTab(true);
            isTradingViewMode = !isTradingViewMode;
            updateChartModeUi();
        });

        for (int i = 0; i < tfViews.length; i++) {
            final int index = i;
            tfViews[i].setOnClickListener(v -> {
                if (selectedTfIndex == index) return;
                selectedTfIndex = index;
                updateTimeframeUi();
                loadCandlesForSelectedTimeframe();
            });
        }
    }

    private void switchMainTab(boolean showPriceTab) {
        layoutPriceTab.setVisibility(showPriceTab ? View.VISIBLE : View.GONE);
        layoutOverviewTab.setVisibility(showPriceTab ? View.GONE : View.VISIBLE);

        tvTabPrice.setTextColor(showPriceTab ? COLOR_TEXT_PRIMARY : COLOR_TEXT_SECONDARY);
        tvTabPrice.setTypeface(null, showPriceTab ? Typeface.BOLD : Typeface.NORMAL);
        indicatorPrice.setVisibility(showPriceTab ? View.VISIBLE : View.INVISIBLE);

        tvTabOverview.setTextColor(!showPriceTab ? COLOR_TEXT_PRIMARY : COLOR_TEXT_SECONDARY);
        tvTabOverview.setTypeface(null, !showPriceTab ? Typeface.BOLD : Typeface.NORMAL);
        indicatorOverview.setVisibility(!showPriceTab ? View.VISIBLE : View.INVISIBLE);
    }

    private void updateChartModeUi() {
        if (isTradingViewMode) {
            layoutNativeChart.setVisibility(View.GONE);
            layoutTradingView.setVisibility(View.VISIBLE);
            btnToggleTradingView.setText("Biểu đồ Nến");
            if (!isTradingViewLoaded) {
                resolveAndLoadTradingView();
            }
        } else {
            layoutTradingView.setVisibility(View.GONE);
            layoutNativeChart.setVisibility(View.VISIBLE);
            btnToggleTradingView.setText("TradingView");
        }
    }

    private void determineInitialSource() {
        if ("USDT".equals(coinSymbol)) {
            setActiveSource(SOURCE_COINGECKO);
            return;
        }
        if (sharedViewModel.isListedOnBinance(coinSymbol)) {
            setActiveSource(SOURCE_BINANCE);
        } else if (sharedViewModel.isListedOnOkx(coinSymbol)) {
            setActiveSource(SOURCE_OKX);
        } else if (sharedViewModel.isListedOnBybit(coinSymbol)) {
            setActiveSource(SOURCE_BYBIT);
        } else if (!sharedViewModel.isExchangeCacheReady()) {
            setActiveSource(SOURCE_BINANCE);
        } else {
            // Chưa nằm trong cache Binance/OKX/Bybit -> thử Gate.io Spot trước khi rơi về CoinGecko
            setActiveSource(SOURCE_GATEIO);
        }
    }

    private void setActiveSource(int source) {
        this.activeSource = source;
        if (source == SOURCE_BINANCE) {
            tvDetailSymbol.setText(coinSymbol + "/USDT");
            tvDetailSource.setText("Binance Spot");
            tvOverviewSource.setText("Binance Spot (Realtime WebSocket)");
            tvLiveStatus.setText("● Live · Binance");
            tvLiveStatus.setTextColor(COLOR_UP);
            layoutVolumeSection.setVisibility(View.VISIBLE);
        } else if (source == SOURCE_OKX) {
            tvDetailSymbol.setText(coinSymbol + "/USDT");
            tvDetailSource.setText("OKX Spot");
            tvOverviewSource.setText("OKX Spot (Realtime WebSocket)");
            tvLiveStatus.setText("● Live · OKX");
            tvLiveStatus.setTextColor(COLOR_UP);
            layoutVolumeSection.setVisibility(View.VISIBLE);
        } else if (source == SOURCE_BYBIT) {
            tvDetailSymbol.setText(coinSymbol + "/USDT");
            tvDetailSource.setText("Bybit Spot");
            tvOverviewSource.setText("Bybit Spot (Realtime WebSocket)");
            tvLiveStatus.setText("● Live · Bybit");
            tvLiveStatus.setTextColor(COLOR_UP);
            layoutVolumeSection.setVisibility(View.VISIBLE);
        } else if (source == SOURCE_GATEIO) {
            tvDetailSymbol.setText(coinSymbol + "/USDT");
            tvDetailSource.setText("Gate.io Spot");
            tvOverviewSource.setText("Gate.io Spot (Realtime WebSocket)");
            tvLiveStatus.setText("● Live · Gate.io");
            tvLiveStatus.setTextColor(COLOR_UP);
            layoutVolumeSection.setVisibility(View.VISIBLE);
        } else {
            tvDetailSymbol.setText(coinSymbol + "/USD");
            tvDetailSource.setText("CoinGecko");
            tvOverviewSource.setText("CoinGecko Market Data (Auto-refresh 18s)");
            tvLiveStatus.setText("● Tự động cập nhật · CoinGecko");
            tvLiveStatus.setTextColor(COLOR_TEXT_SECONDARY);
            layoutVolumeSection.setVisibility(View.GONE);
            if (selectedTfIndex >= cgTfLabels.length) selectedTfIndex = 1;
        }
        updateTimeframeUi();
    }

    private void updateTimeframeUi() {
        boolean isCg = (activeSource == SOURCE_COINGECKO);
        String[] labels = isCg ? cgTfLabels : exchangeTfLabels;

        for (int i = 0; i < tfViews.length; i++) {
            if (i < labels.length) {
                tfViews[i].setVisibility(View.VISIBLE);
                tfViews[i].setText(labels[i]);
                boolean selected = (i == selectedTfIndex);
                tfViews[i].setTextColor(selected ? COLOR_GOLD : COLOR_TEXT_SECONDARY);
                tfViews[i].setTypeface(null, selected ? Typeface.BOLD : Typeface.NORMAL);
            } else {
                tfViews[i].setVisibility(View.GONE);
            }
        }
    }

    // ==================== CHART APPEARANCE & GESTURES ====================

    private void setupChartsAppearance() {
        float rightOffset = computeRightAxisOffset(lastPrice);

        combinedCandleChart.getDescription().setEnabled(false);
        combinedCandleChart.getLegend().setEnabled(false);
        combinedCandleChart.setBackgroundColor(Color.WHITE);
        combinedCandleChart.setDrawGridBackground(false);
        combinedCandleChart.setDrawBorders(false);
        combinedCandleChart.setPinchZoom(true);
        combinedCandleChart.setScaleYEnabled(false);
        combinedCandleChart.setScaleXEnabled(true);
        combinedCandleChart.setAutoScaleMinMaxEnabled(true);
        combinedCandleChart.setDoubleTapToZoomEnabled(false);
        combinedCandleChart.setNoDataText("");
        combinedCandleChart.setDrawOrder(new CombinedChart.DrawOrder[]{
                CombinedChart.DrawOrder.CANDLE,
                CombinedChart.DrawOrder.LINE
        });
        combinedCandleChart.setViewPortOffsets(10f, 14f, rightOffset, 42f);

        combinedCandleChart.getAxisLeft().setEnabled(false);

        YAxis rightAxis = combinedCandleChart.getAxisRight();
        rightAxis.setEnabled(true);
        rightAxis.setDrawAxisLine(false);
        rightAxis.setGridColor(COLOR_GRID);
        rightAxis.setGridLineWidth(0.8f);
        rightAxis.setTextColor(COLOR_TEXT_SECONDARY);
        rightAxis.setTextSize(9.5f);
        rightAxis.setLabelCount(5, false);
        rightAxis.setPosition(YAxis.YAxisLabelPosition.OUTSIDE_CHART);
        rightAxis.setValueFormatter(new ValueFormatter() {
            @Override
            public String getFormattedValue(float value) {
                return formatPlainPrice(value);
            }
        });

        XAxis xAxis = combinedCandleChart.getXAxis();
        xAxis.setPosition(XAxis.XAxisPosition.BOTTOM);
        xAxis.setDrawGridLines(false);
        xAxis.setDrawAxisLine(false);
        xAxis.setTextColor(COLOR_TEXT_SECONDARY);
        xAxis.setTextSize(10f);
        xAxis.setLabelCount(4, true);
        xAxis.setAvoidFirstLastClipping(true);
        xAxis.setValueFormatter(new ValueFormatter() {
            @Override
            public String getFormattedValue(float value) {
                int idx = Math.round(value);
                if (idx < 0 || idx >= currentBars.size()) return "";
                return formatChartDate(currentBars.get(idx).timestamp);
            }
        });

        combinedCandleChart.setOnChartValueSelectedListener(new OnChartValueSelectedListener() {
            @Override
            public void onValueSelected(Entry e, Highlight h) {
                int idx = Math.round(e.getX());
                if (idx >= 0 && idx < currentBars.size()) {
                    showOhlcStripForBar(currentBars.get(idx));
                }
            }

            @Override
            public void onNothingSelected() {
                showLatestMaStrip();
                if (!currentBars.isEmpty() && activeSource != SOURCE_COINGECKO) {
                    tvVolumeLabel.setText("VOL: " + formatShortVolume(currentBars.get(currentBars.size() - 1).volume));
                }
            }
        });

        combinedCandleChart.setOnChartGestureListener(new OnChartGestureListener() {
            @Override
            public void onChartGestureStart(MotionEvent me, ChartTouchListener.ChartGesture lastPerformedGesture) {}
            @Override
            public void onChartGestureEnd(MotionEvent me, ChartTouchListener.ChartGesture lastPerformedGesture) {
                syncVolumeViewport();
                maybeLoadOlderHistory();
            }
            @Override
            public void onChartLongPressed(MotionEvent me) {}
            @Override
            public void onChartDoubleTapped(MotionEvent me) {}
            @Override
            public void onChartSingleTapped(MotionEvent me) {}
            @Override
            public void onChartFling(MotionEvent me1, MotionEvent me2, float velocityX, float velocityY) {
                syncVolumeViewport();
                maybeLoadOlderHistory();
            }
            @Override
            public void onChartScale(MotionEvent me, float scaleX, float scaleY) {
                syncVolumeViewport();
            }
            @Override
            public void onChartTranslate(MotionEvent me, float dX, float dY) {
                syncVolumeViewport();
                maybeLoadOlderHistory();
            }
        });

        // Volume BarChart
        volumeBarChart.getDescription().setEnabled(false);
        volumeBarChart.getLegend().setEnabled(false);
        volumeBarChart.setBackgroundColor(Color.WHITE);
        volumeBarChart.setDrawGridBackground(false);
        volumeBarChart.setDrawBorders(false);
        volumeBarChart.setTouchEnabled(false);
        volumeBarChart.setAutoScaleMinMaxEnabled(true);
        volumeBarChart.setNoDataText("");
        volumeBarChart.setViewPortOffsets(10f, 8f, rightOffset, 10f);

        volumeBarChart.getAxisLeft().setEnabled(false);
        volumeBarChart.getXAxis().setEnabled(false);

        YAxis volRight = volumeBarChart.getAxisRight();
        volRight.setEnabled(true);
        volRight.setDrawAxisLine(false);
        volRight.setDrawGridLines(false);
        volRight.setAxisMinimum(0f);
        volRight.setLabelCount(2, true);
        volRight.setTextColor(COLOR_TEXT_SECONDARY);
        volRight.setTextSize(9.5f);
        volRight.setValueFormatter(new ValueFormatter() {
            @Override
            public String getFormattedValue(float value) {
                return formatShortVolume(value);
            }
        });
    }

    private float computeRightAxisOffset(double samplePrice) {
        if (samplePrice > 0 && samplePrice < 0.0001) return 188f;
        if (samplePrice > 0 && samplePrice < 0.01) return 168f;
        return 150f;
    }

    private void syncVolumeViewport() {
        if (volumeBarChart == null || volumeBarChart.getVisibility() != View.VISIBLE
                || volumeBarChart.getData() == null || combinedCandleChart == null) return;
        float[] srcVals = new float[9];
        float[] dstVals = new float[9];
        combinedCandleChart.getViewPortHandler().getMatrixTouch().getValues(srcVals);
        Matrix dstMatrix = volumeBarChart.getViewPortHandler().getMatrixTouch();
        dstMatrix.getValues(dstVals);
        dstVals[Matrix.MSCALE_X] = srcVals[Matrix.MSCALE_X];
        dstVals[Matrix.MTRANS_X] = srcVals[Matrix.MTRANS_X];
        dstMatrix.setValues(dstVals);
        volumeBarChart.getViewPortHandler().refresh(dstMatrix, volumeBarChart, true);
    }

    // ==================== INITIAL CANDLES (5-TIER CASCADE) ====================

    private void cancelChartRequests() {
        if (activeChartCall != null) {
            activeChartCall.cancel();
            activeChartCall = null;
        }
        if (activeHistoryCall != null) {
            activeHistoryCall.cancel();
            activeHistoryCall = null;
        }
        isLoadingHistory = false;
        if (tvLoadingHistory != null) {
            tvLoadingHistory.setVisibility(View.GONE);
        }
    }

    private void loadCandlesForSelectedTimeframe() {
        cancelChartRequests();
        hasMoreHistory = (activeSource != SOURCE_COINGECKO);
        combinedCandleChart.highlightValues(null);
        progressChart.setVisibility(View.VISIBLE);

        if (activeSource == SOURCE_BINANCE) {
            fetchBinanceKlines(binanceIntervals[Math.min(selectedTfIndex, binanceIntervals.length - 1)], null);
        } else if (activeSource == SOURCE_OKX) {
            fetchOkxCandles(okxIntervals[Math.min(selectedTfIndex, okxIntervals.length - 1)], null);
        } else if (activeSource == SOURCE_BYBIT) {
            fetchBybitKlines(bybitIntervals[Math.min(selectedTfIndex, bybitIntervals.length - 1)], null);
        } else if (activeSource == SOURCE_GATEIO) {
            fetchGateCandles(gateIntervals[Math.min(selectedTfIndex, gateIntervals.length - 1)], null);
        } else {
            fetchCoinGeckoOhlc(cgDaysValues[Math.min(selectedTfIndex, cgDaysValues.length - 1)]);
        }
    }

    // ==================== HISTORY PAGINATION (SWIPE LEFT) ====================

    private void maybeLoadOlderHistory() {
        if (activeSource == SOURCE_COINGECKO) return;
        if (isLoadingHistory || !hasMoreHistory) return;
        if (currentBars == null || currentBars.isEmpty()) return;
        if (currentBars.size() >= MAX_CANDLES_LIMIT) {
            hasMoreHistory = false;
            return;
        }
        if (combinedCandleChart.getLowestVisibleX() > 6f) return;

        isLoadingHistory = true;
        tvLoadingHistory.setVisibility(View.VISIBLE);

        long oldestTs = currentBars.get(0).timestamp;
        if (activeSource == SOURCE_BINANCE) {
            fetchBinanceKlines(binanceIntervals[Math.min(selectedTfIndex, binanceIntervals.length - 1)], oldestTs - 1L);
        } else if (activeSource == SOURCE_OKX) {
            fetchOkxCandles(okxIntervals[Math.min(selectedTfIndex, okxIntervals.length - 1)], oldestTs);
        } else if (activeSource == SOURCE_BYBIT) {
            fetchBybitKlines(bybitIntervals[Math.min(selectedTfIndex, bybitIntervals.length - 1)], oldestTs - 1L);
        } else if (activeSource == SOURCE_GATEIO) {
            fetchGateCandles(gateIntervals[Math.min(selectedTfIndex, gateIntervals.length - 1)], (oldestTs / 1000L) - 1L);
        }
    }

    private void handleOlderHistoryLoaded(List<OhlcBar> olderBars) {
        isLoadingHistory = false;
        if (tvLoadingHistory != null) {
            tvLoadingHistory.setVisibility(View.GONE);
        }
        if (olderBars == null || olderBars.isEmpty() || currentBars.isEmpty()) {
            hasMoreHistory = false;
            return;
        }

        long oldestExistingTs = currentBars.get(0).timestamp;
        List<OhlcBar> filteredOlder = new ArrayList<>();
        for (OhlcBar bar : olderBars) {
            if (bar.timestamp < oldestExistingTs) {
                filteredOlder.add(bar);
            }
        }

        if (filteredOlder.isEmpty()) {
            hasMoreHistory = false;
            return;
        }

        // Tôn trọng trần MAX_CANDLES_LIMIT để giữ 60fps & RAM nhẹ
        int roomLeft = MAX_CANDLES_LIMIT - currentBars.size();
        if (roomLeft <= 0) {
            hasMoreHistory = false;
            return;
        }
        if (filteredOlder.size() > roomLeft) {
            filteredOlder = new ArrayList<>(filteredOlder.subList(filteredOlder.size() - roomLeft, filteredOlder.size()));
            hasMoreHistory = false;
        }

        float prevLowestX = combinedCandleChart.getLowestVisibleX();
        float prevVisibleRange = combinedCandleChart.getVisibleXRange();
        int addedCount = filteredOlder.size();

        List<OhlcBar> merged = new ArrayList<>(addedCount + currentBars.size());
        merged.addAll(filteredOlder);
        merged.addAll(currentBars);

        renderCandlestickData(merged, true, true, prevLowestX + addedCount, prevVisibleRange);
    }

    // ---------- 1. Binance ----------

    private void fetchBinanceKlines(String interval, @Nullable Long endTimeMs) {
        boolean isHistory = (endTimeMs != null);
        int limit = isHistory ? HISTORY_BATCH_LIMIT : INITIAL_CANDLE_LIMIT;
        String url = "https://api.binance.com/api/v3/klines?symbol=" + coinSymbol
                + "USDT&interval=" + interval + "&limit=" + limit
                + (isHistory ? ("&endTime=" + endTimeMs) : "");

        Call call = exchangeClient.newCall(new Request.Builder().url(url).build());
        if (isHistory) activeHistoryCall = call;
        else activeChartCall = call;

        call.enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call c, @NonNull IOException e) {
                if (c.isCanceled()) return;
                if (isHistory) {
                    runOnUi(() -> {
                        isLoadingHistory = false;
                        tvLoadingHistory.setVisibility(View.GONE);
                    });
                } else {
                    cascadeFallbackTo(SOURCE_OKX);
                }
            }

            @Override
            public void onResponse(@NonNull Call c, @NonNull Response response) throws IOException {
                if (c.isCanceled()) return;
                if (!response.isSuccessful() || response.body() == null) {
                    if (isHistory) runOnUi(() -> handleOlderHistoryLoaded(null));
                    else cascadeFallbackTo(SOURCE_OKX);
                    return;
                }
                try {
                    JSONArray arr = new JSONArray(response.body().string());
                    List<OhlcBar> bars = new ArrayList<>();
                    for (int i = 0; i < arr.length(); i++) {
                        JSONArray item = arr.getJSONArray(i);
                        long ts = item.getLong(0);
                        float o = (float) item.getDouble(1);
                        float h = (float) item.getDouble(2);
                        float l = (float) item.getDouble(3);
                        float cl = (float) item.getDouble(4);
                        float quoteVol = (float) item.optDouble(7, item.optDouble(5, 0));
                        bars.add(new OhlcBar(ts, o, h, l, cl, quoteVol));
                    }
                    if (!isHistory && bars.isEmpty()) {
                        cascadeFallbackTo(SOURCE_OKX);
                        return;
                    }
                    runOnUi(() -> {
                        if (isHistory) {
                            handleOlderHistoryLoaded(bars);
                        } else {
                            progressChart.setVisibility(View.GONE);
                            renderCandlestickData(bars, true, false, 0f, 0f);
                        }
                    });
                } catch (Exception e) {
                    if (isHistory) runOnUi(() -> handleOlderHistoryLoaded(null));
                    else cascadeFallbackTo(SOURCE_OKX);
                }
            }
        });
    }

    // ---------- 2. OKX ----------

    private void fetchOkxCandles(String bar, @Nullable Long afterTsMs) {
        boolean isHistory = (afterTsMs != null);
        // OKX dùng /market/history-candles cho lịch sử sâu (limit tối đa 100/lần)
        String endpoint = isHistory ? "history-candles" : "candles";
        String url = "https://www.okx.com/api/v5/market/" + endpoint
                + "?instId=" + coinSymbol + "-USDT&bar=" + bar + "&limit=100"
                + (isHistory ? ("&after=" + afterTsMs) : "");

        Call call = exchangeClient.newCall(new Request.Builder().url(url).build());
        if (isHistory) activeHistoryCall = call;
        else activeChartCall = call;

        call.enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call c, @NonNull IOException e) {
                if (c.isCanceled()) return;
                if (isHistory) {
                    runOnUi(() -> {
                        isLoadingHistory = false;
                        tvLoadingHistory.setVisibility(View.GONE);
                    });
                } else {
                    cascadeFallbackTo(SOURCE_BYBIT);
                }
            }

            @Override
            public void onResponse(@NonNull Call c, @NonNull Response response) throws IOException {
                if (c.isCanceled()) return;
                if (!response.isSuccessful() || response.body() == null) {
                    if (isHistory) runOnUi(() -> handleOlderHistoryLoaded(null));
                    else cascadeFallbackTo(SOURCE_BYBIT);
                    return;
                }
                try {
                    JSONObject root = new JSONObject(response.body().string());
                    JSONArray data = root.optJSONArray("data");
                    if (data == null || data.length() == 0) {
                        if (isHistory) runOnUi(() -> handleOlderHistoryLoaded(null));
                        else cascadeFallbackTo(SOURCE_BYBIT);
                        return;
                    }
                    List<OhlcBar> bars = new ArrayList<>();
                    for (int i = 0; i < data.length(); i++) {
                        JSONArray item = data.getJSONArray(i);
                        long ts = Long.parseLong(item.getString(0));
                        float o = Float.parseFloat(item.getString(1));
                        float h = Float.parseFloat(item.getString(2));
                        float l = Float.parseFloat(item.getString(3));
                        float cl = Float.parseFloat(item.getString(4));
                        float volQuote = Float.parseFloat(item.optString(7, item.optString(5, "0")));
                        bars.add(new OhlcBar(ts, o, h, l, cl, volQuote));
                    }
                    Collections.reverse(bars);
                    runOnUi(() -> {
                        if (isHistory) {
                            handleOlderHistoryLoaded(bars);
                        } else {
                            progressChart.setVisibility(View.GONE);
                            renderCandlestickData(bars, true, false, 0f, 0f);
                        }
                    });
                } catch (Exception e) {
                    if (isHistory) runOnUi(() -> handleOlderHistoryLoaded(null));
                    else cascadeFallbackTo(SOURCE_BYBIT);
                }
            }
        });
    }

    // ---------- 3. Bybit ----------

    private void fetchBybitKlines(String interval, @Nullable Long endTsMs) {
        boolean isHistory = (endTsMs != null);
        int limit = isHistory ? HISTORY_BATCH_LIMIT : INITIAL_CANDLE_LIMIT;
        String url = "https://api.bybit.com/v5/market/kline?category=spot&symbol=" + coinSymbol
                + "USDT&interval=" + interval + "&limit=" + limit
                + (isHistory ? ("&end=" + endTsMs) : "");

        Call call = exchangeClient.newCall(new Request.Builder().url(url).build());
        if (isHistory) activeHistoryCall = call;
        else activeChartCall = call;

        call.enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call c, @NonNull IOException e) {
                if (c.isCanceled()) return;
                if (isHistory) {
                    runOnUi(() -> {
                        isLoadingHistory = false;
                        tvLoadingHistory.setVisibility(View.GONE);
                    });
                } else {
                    cascadeFallbackTo(SOURCE_GATEIO);
                }
            }

            @Override
            public void onResponse(@NonNull Call c, @NonNull Response response) throws IOException {
                if (c.isCanceled()) return;
                if (!response.isSuccessful() || response.body() == null) {
                    if (isHistory) runOnUi(() -> handleOlderHistoryLoaded(null));
                    else cascadeFallbackTo(SOURCE_GATEIO);
                    return;
                }
                try {
                    JSONObject root = new JSONObject(response.body().string());
                    if (root.optInt("retCode", -1) != 0) {
                        if (isHistory) runOnUi(() -> handleOlderHistoryLoaded(null));
                        else cascadeFallbackTo(SOURCE_GATEIO);
                        return;
                    }
                    JSONObject result = root.optJSONObject("result");
                    JSONArray list = result != null ? result.optJSONArray("list") : null;
                    if (list == null || list.length() == 0) {
                        if (isHistory) runOnUi(() -> handleOlderHistoryLoaded(null));
                        else cascadeFallbackTo(SOURCE_GATEIO);
                        return;
                    }
                    List<OhlcBar> bars = new ArrayList<>();
                    for (int i = 0; i < list.length(); i++) {
                        JSONArray item = list.getJSONArray(i);
                        long ts = Long.parseLong(item.getString(0));
                        float o = Float.parseFloat(item.getString(1));
                        float h = Float.parseFloat(item.getString(2));
                        float l = Float.parseFloat(item.getString(3));
                        float cl = Float.parseFloat(item.getString(4));
                        float turnover = Float.parseFloat(item.optString(6, item.optString(5, "0")));
                        bars.add(new OhlcBar(ts, o, h, l, cl, turnover));
                    }
                    Collections.reverse(bars);
                    runOnUi(() -> {
                        if (isHistory) {
                            handleOlderHistoryLoaded(bars);
                        } else {
                            progressChart.setVisibility(View.GONE);
                            renderCandlestickData(bars, true, false, 0f, 0f);
                        }
                    });
                } catch (Exception e) {
                    if (isHistory) runOnUi(() -> handleOlderHistoryLoaded(null));
                    else cascadeFallbackTo(SOURCE_GATEIO);
                }
            }
        });
    }

    // ---------- 4. Gate.io ----------

    private void fetchGateCandles(String interval, @Nullable Long toSec) {
        boolean isHistory = (toSec != null);
        int limit = isHistory ? HISTORY_BATCH_LIMIT : INITIAL_CANDLE_LIMIT;
        String url = "https://api.gateio.ws/api/v4/spot/candlesticks?currency_pair=" + coinSymbol
                + "_USDT&interval=" + interval + "&limit=" + limit
                + (isHistory ? ("&to=" + toSec) : "");

        Call call = exchangeClient.newCall(new Request.Builder().url(url).build());
        if (isHistory) activeHistoryCall = call;
        else activeChartCall = call;

        call.enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call c, @NonNull IOException e) {
                if (c.isCanceled()) return;
                if (isHistory) {
                    runOnUi(() -> {
                        isLoadingHistory = false;
                        tvLoadingHistory.setVisibility(View.GONE);
                    });
                } else {
                    cascadeFallbackTo(SOURCE_COINGECKO);
                }
            }

            @Override
            public void onResponse(@NonNull Call c, @NonNull Response response) throws IOException {
                if (c.isCanceled()) return;
                if (!response.isSuccessful() || response.body() == null) {
                    if (isHistory) runOnUi(() -> handleOlderHistoryLoaded(null));
                    else cascadeFallbackTo(SOURCE_COINGECKO);
                    return;
                }
                try {
                    JSONArray arr = new JSONArray(response.body().string());
                    if (arr.length() == 0) {
                        if (isHistory) runOnUi(() -> handleOlderHistoryLoaded(null));
                        else cascadeFallbackTo(SOURCE_COINGECKO);
                        return;
                    }
                    // Gate.io trả mảng: [ts_sec, quote_vol, close, high, low, open, base_vol, is_closed]
                    List<OhlcBar> bars = new ArrayList<>();
                    for (int i = 0; i < arr.length(); i++) {
                        JSONArray item = arr.getJSONArray(i);
                        long tsMs = Long.parseLong(item.getString(0)) * 1000L;
                        float quoteVol = Float.parseFloat(item.getString(1));
                        float cl = Float.parseFloat(item.getString(2));
                        float h = Float.parseFloat(item.getString(3));
                        float l = Float.parseFloat(item.getString(4));
                        float o = Float.parseFloat(item.getString(5));
                        bars.add(new OhlcBar(tsMs, o, h, l, cl, quoteVol));
                    }
                    runOnUi(() -> {
                        if (isHistory) {
                            handleOlderHistoryLoaded(bars);
                        } else {
                            progressChart.setVisibility(View.GONE);
                            renderCandlestickData(bars, true, false, 0f, 0f);
                        }
                    });
                } catch (Exception e) {
                    if (isHistory) runOnUi(() -> handleOlderHistoryLoaded(null));
                    else cascadeFallbackTo(SOURCE_COINGECKO);
                }
            }
        });
    }

    // ---------- 5. CoinGecko OHLC (Final Fallback) ----------

    private boolean hasValidCoinGeckoId() {
        return coinId != null && !coinId.isEmpty() && !coinId.startsWith("sym:");
    }

    private void fetchCoinGeckoOhlc(String days) {
        if (!hasValidCoinGeckoId()) {
            runOnUi(() -> {
                progressChart.setVisibility(View.GONE);
                tvChartMetrics.setText("Không có dữ liệu biểu đồ cho token này");
            });
            return;
        }

        String url = ApiConfig.COINGECKO_BASE_URL + "coins/" + coinId + "/ohlc?vs_currency=usd&days=" + days;
        activeChartCall = RetrofitClient.getCoinGeckoHttpClient().newCall(new Request.Builder().url(url).build());
        activeChartCall.enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                if (call.isCanceled()) return;
                runOnUi(() -> {
                    progressChart.setVisibility(View.GONE);
                    tvChartMetrics.setText("Không thể tải dữ liệu biểu đồ");
                });
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                if (call.isCanceled()) return;
                if (!response.isSuccessful() || response.body() == null) {
                    runOnUi(() -> {
                        progressChart.setVisibility(View.GONE);
                        tvChartMetrics.setText("Tạm chưa tải được biểu đồ (HTTP " + response.code() + ")");
                    });
                    return;
                }
                try {
                    JSONArray arr = new JSONArray(response.body().string());
                    List<OhlcBar> bars = new ArrayList<>();
                    for (int i = 0; i < arr.length(); i++) {
                        JSONArray item = arr.getJSONArray(i);
                        long ts = item.getLong(0);
                        float o = (float) item.getDouble(1);
                        float h = (float) item.getDouble(2);
                        float l = (float) item.getDouble(3);
                        float c = (float) item.getDouble(4);
                        bars.add(new OhlcBar(ts, o, h, l, c, 0f));
                    }
                    runOnUi(() -> {
                        progressChart.setVisibility(View.GONE);
                        renderCandlestickData(bars, false, false, 0f, 0f);
                    });
                } catch (Exception e) {
                    runOnUi(() -> {
                        progressChart.setVisibility(View.GONE);
                        tvChartMetrics.setText("Lỗi phân tích dữ liệu biểu đồ");
                    });
                }
            }
        });
    }

    private void cascadeFallbackTo(int nextSource) {
        runOnUi(() -> {
            setActiveSource(nextSource);
            startRealtimeFeed();
            loadCandlesForSelectedTimeframe();
        });
    }

    // ==================== CHART RENDERING ====================

    private void renderCandlestickData(List<OhlcBar> bars, boolean hasVolume,
                                       boolean preserveViewport, float targetLeftX, float prevVisibleRange) {
        if (!isAdded() || bars == null || bars.isEmpty()) return;
        currentBars = bars;

        double samplePrice = lastPrice > 0 ? lastPrice : bars.get(bars.size() - 1).close;
        float rightOffset = computeRightAxisOffset(samplePrice);
        combinedCandleChart.setViewPortOffsets(10f, 14f, rightOffset, 42f);
        volumeBarChart.setViewPortOffsets(10f, 8f, rightOffset, 10f);

        List<CandleEntry> candleEntries = new ArrayList<>(bars.size());
        List<BarEntry> volumeEntries = new ArrayList<>(hasVolume ? bars.size() : 0);
        List<Integer> volumeColors = new ArrayList<>(hasVolume ? bars.size() : 0);

        for (int i = 0; i < bars.size(); i++) {
            OhlcBar b = bars.get(i);
            candleEntries.add(new CandleEntry(i, b.high, b.low, b.open, b.close));
            if (hasVolume) {
                volumeEntries.add(new BarEntry(i, b.volume));
                volumeColors.add(b.close >= b.open ? COLOR_UP : COLOR_DOWN);
            }
        }

        // Thân nến dày, khoảng cách khít (barSpace 0.11f), bóng nến sắc nét chuẩn Coinglass
        CandleDataSet candleSet = new CandleDataSet(candleEntries, "Price");
        candleSet.setAxisDependency(YAxis.AxisDependency.RIGHT);
        candleSet.setDrawValues(false);
        candleSet.setShadowColorSameAsCandle(true);
        candleSet.setShadowWidth(1.25f);
        candleSet.setDecreasingColor(COLOR_DOWN);
        candleSet.setDecreasingPaintStyle(Paint.Style.FILL);
        candleSet.setIncreasingColor(COLOR_UP);
        candleSet.setIncreasingPaintStyle(Paint.Style.FILL);
        candleSet.setNeutralColor(COLOR_UP);
        candleSet.setBarSpace(0.11f);
        candleSet.setHighLightColor(Color.parseColor("#8A94A6"));
        candleSet.setHighlightLineWidth(0.9f);

        CombinedData combinedData = new CombinedData();
        combinedData.setData(new CandleData(candleSet));

        LineData maLineData = buildMaLines(bars);
        if (maLineData != null) {
            combinedData.setData(maLineData);
        }

        combinedCandleChart.getXAxis().setAxisMinimum(-0.6f);
        combinedCandleChart.getXAxis().setAxisMaximum(bars.size() - 0.4f);
        combinedCandleChart.setData(combinedData);
        updateCurrentPriceLimitLine((float) samplePrice);

        float maxRange = Math.max(12f, Math.min(90f, bars.size()));
        float minRange = Math.min(12f, Math.max(5f, bars.size() * 0.4f));
        combinedCandleChart.setVisibleXRangeMaximum(maxRange);
        combinedCandleChart.setVisibleXRangeMinimum(minRange);

        if (preserveViewport) {
            float desiredRange = Math.max(minRange, Math.min(maxRange, prevVisibleRange));
            combinedCandleChart.fitScreen();
            if (bars.size() > desiredRange) {
                float scaleX = bars.size() / desiredRange;
                combinedCandleChart.zoom(scaleX, 1f, targetLeftX, 0f, YAxis.AxisDependency.RIGHT);
            }
            combinedCandleChart.moveViewToX(targetLeftX);
        } else {
            combinedCandleChart.fitScreen();
            // Hiển thị mặc định ~46 cây nến khít đẹp giống Coinglass (nếu tổng ít hơn thì trải vừa khung)
            if (bars.size() > 46) {
                float scaleX = bars.size() / 46f;
                combinedCandleChart.zoom(scaleX, 1f, bars.size(), 0f, YAxis.AxisDependency.RIGHT);
            }
            combinedCandleChart.moveViewToX(bars.size());
        }
        combinedCandleChart.invalidate();

        showLatestMaStrip();

        if (hasVolume && !volumeEntries.isEmpty()) {
            layoutVolumeSection.setVisibility(View.VISIBLE);
            BarDataSet volSet = new BarDataSet(volumeEntries, "VOL");
            volSet.setAxisDependency(YAxis.AxisDependency.RIGHT);
            volSet.setColors(volumeColors);
            volSet.setDrawValues(false);

            BarData volData = new BarData(volSet);
            volData.setBarWidth(0.78f);

            volumeBarChart.getXAxis().setAxisMinimum(-0.6f);
            volumeBarChart.getXAxis().setAxisMaximum(bars.size() - 0.4f);
            volumeBarChart.setData(volData);
            volumeBarChart.setVisibleXRangeMaximum(maxRange);
            volumeBarChart.setVisibleXRangeMinimum(minRange);
            volumeBarChart.fitScreen();
            volumeBarChart.invalidate();
            syncVolumeViewport();

            float lastVol = bars.get(bars.size() - 1).volume;
            tvVolumeLabel.setText("VOL: " + formatShortVolume(lastVol));
        } else {
            layoutVolumeSection.setVisibility(View.GONE);
        }
    }

    private LineData buildMaLines(List<OhlcBar> bars) {
        LineData lineData = new LineData();
        addMaSet(lineData, bars, 5, COLOR_MA5);
        addMaSet(lineData, bars, 10, COLOR_MA10);
        addMaSet(lineData, bars, 30, COLOR_MA30);
        return lineData.getDataSetCount() > 0 ? lineData : null;
    }

    private void addMaSet(LineData lineData, List<OhlcBar> bars, int period, int color) {
        if (bars.size() < period) return;
        List<Entry> entries = new ArrayList<>();
        float sum = 0f;
        for (int i = 0; i < bars.size(); i++) {
            sum += bars.get(i).close;
            if (i >= period) {
                sum -= bars.get(i - period).close;
            }
            if (i >= period - 1) {
                entries.add(new Entry(i, sum / period));
            }
        }
        LineDataSet set = new LineDataSet(entries, "MA" + period);
        set.setAxisDependency(YAxis.AxisDependency.RIGHT);
        set.setColor(color);
        set.setLineWidth(1.1f);
        set.setDrawCircles(false);
        set.setDrawValues(false);
        set.setHighlightEnabled(false);
        set.setMode(LineDataSet.Mode.LINEAR);
        lineData.addDataSet(set);
    }

    private void updateCurrentPriceLimitLine(float price) {
        if (price <= 0f || combinedCandleChart == null) return;
        YAxis rightAxis = combinedCandleChart.getAxisRight();
        rightAxis.removeAllLimitLines();
        LimitLine line = new LimitLine(price, "");
        line.setLineColor(Color.parseColor("#D4A017"));
        line.setLineWidth(0.9f);
        line.enableDashedLine(8f, 6f, 0f);
        rightAxis.addLimitLine(line);
    }

    private void showLatestMaStrip() {
        if (currentBars == null || currentBars.isEmpty()) return;
        SpannableStringBuilder sb = new SpannableStringBuilder();
        appendColoredMetric(sb, "MA(5):", calculateLatestMa(5), COLOR_MA5);
        sb.append("   ");
        appendColoredMetric(sb, "MA(10):", calculateLatestMa(10), COLOR_MA10);
        sb.append("   ");
        appendColoredMetric(sb, "MA(30):", calculateLatestMa(30), COLOR_MA30);
        tvChartMetrics.setText(sb);
    }

    private void showOhlcStripForBar(OhlcBar bar) {
        double pct = bar.open > 0f ? ((bar.close - bar.open) / (double) bar.open) * 100.0 : 0.0;
        int trendColor = pct >= 0 ? COLOR_UP : COLOR_DOWN;
        String pctStr = String.format(Locale.US, "%s%.2f%%", pct >= 0 ? "+" : "", pct);

        SpannableStringBuilder sb = new SpannableStringBuilder();
        appendStyledPart(sb, formatChartDate(bar.timestamp) + "  ", COLOR_TEXT_SECONDARY, false);
        appendStyledPart(sb, "Mở:", COLOR_TEXT_SECONDARY, false);
        appendStyledPart(sb, formatPlainPrice(bar.open) + " ", COLOR_TEXT_PRIMARY, false);
        appendStyledPart(sb, "Cao:", COLOR_TEXT_SECONDARY, false);
        appendStyledPart(sb, formatPlainPrice(bar.high) + " ", COLOR_TEXT_PRIMARY, false);
        appendStyledPart(sb, "Thấp:", COLOR_TEXT_SECONDARY, false);
        appendStyledPart(sb, formatPlainPrice(bar.low) + " ", COLOR_TEXT_PRIMARY, false);
        appendStyledPart(sb, "Đóng:", COLOR_TEXT_SECONDARY, false);
        appendStyledPart(sb, formatPlainPrice(bar.close) + " ", COLOR_TEXT_PRIMARY, false);
        appendStyledPart(sb, "(" + pctStr + ")", trendColor, true);

        tvChartMetrics.setText(sb);
        if (bar.volume > 0f) {
            tvVolumeLabel.setText("VOL: " + formatShortVolume(bar.volume));
        }
    }

    private void appendStyledPart(SpannableStringBuilder sb, String text, int color, boolean bold) {
        int start = sb.length();
        sb.append(text);
        sb.setSpan(new ForegroundColorSpan(color), start, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        if (bold) {
            sb.setSpan(new StyleSpan(Typeface.BOLD), start, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
    }

    private void appendColoredMetric(SpannableStringBuilder sb, String label, Float value, int color) {
        int start = sb.length();
        sb.append(label).append(value != null ? formatPlainPrice(value) : "--");
        sb.setSpan(new ForegroundColorSpan(color), start, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    private Float calculateLatestMa(int period) {
        if (currentBars.size() < period) return null;
        float sum = 0f;
        for (int i = currentBars.size() - period; i < currentBars.size(); i++) {
            sum += currentBars.get(i).close;
        }
        return sum / period;
    }

    private void updateLiveLastCandle(double newPrice) {
        if (currentBars == null || currentBars.isEmpty()
                || combinedCandleChart == null || combinedCandleChart.getData() == null) return;
        long now = System.currentTimeMillis();
        if (now - lastLiveChartRedrawMs < 500L) return;
        lastLiveChartRedrawMs = now;

        try {
            int lastIdx = currentBars.size() - 1;
            OhlcBar last = currentBars.get(lastIdx);
            float p = (float) newPrice;
            last.close = p;
            if (p > last.high) last.high = p;
            if (p < last.low) last.low = p;

            CandleData candleData = combinedCandleChart.getCandleData();
            if (candleData != null && candleData.getDataSetCount() > 0) {
                if (lastIdx < candleData.getDataSetByIndex(0).getEntryCount()) {
                    CandleEntry entry = candleData.getDataSetByIndex(0).getEntryForIndex(lastIdx);
                    if (entry != null) {
                        entry.setClose(last.close);
                        entry.setHigh(last.high);
                        entry.setLow(last.low);
                        candleData.notifyDataChanged();
                        combinedCandleChart.getData().notifyDataChanged();
                        combinedCandleChart.notifyDataSetChanged();
                        updateCurrentPriceLimitLine(p);
                        combinedCandleChart.invalidate();
                    }
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "Bỏ qua cập nhật nến live: " + e.getMessage());
        }
    }

    // ==================== REALTIME PRICE (5-TIER: BINANCE / OKX / BYBIT / GATE / COINGECKO) ====================

    private void startRealtimeFeed() {
        stopRealtimeFeed();
        if (activeSource == SOURCE_BINANCE) {
            startBinanceWebSocket();
        } else if (activeSource == SOURCE_OKX) {
            startOkxWebSocket();
        } else if (activeSource == SOURCE_BYBIT) {
            startBybitWebSocket();
        } else if (activeSource == SOURCE_GATEIO) {
            startGateWebSocket();
        } else {
            startCoinGeckoPolling();
        }
    }

    private void stopRealtimeFeed() {
        if (activeWebSocket != null) {
            activeWebSocket.cancel();
            activeWebSocket = null;
        }
        if (activePollCall != null) {
            activePollCall.cancel();
            activePollCall = null;
        }
        isPollingActive = false;
        mainHandler.removeCallbacks(coinGeckoPollRunnable);
    }

    private void startBinanceWebSocket() {
        String streamSymbol = coinSymbol.toLowerCase(Locale.US) + "usdt";
        String wsUrl = "wss://stream.binance.com:9443/ws/" + streamSymbol + "@ticker";
        activeWebSocket = exchangeClient.newWebSocket(new Request.Builder().url(wsUrl).build(), new WebSocketListener() {
            @Override
            public void onMessage(@NonNull WebSocket webSocket, @NonNull String text) {
                try {
                    JSONObject obj = new JSONObject(text);
                    double newPrice = obj.getDouble("c");
                    double newChange = obj.optDouble("P", change24h);
                    double newHigh = obj.optDouble("h", high24h);
                    double newLow = obj.optDouble("l", low24h);
                    double newVol = obj.optDouble("q", volume24h);
                    applyRealtimeTicker(newPrice, newChange, newHigh, newLow, newVol);
                } catch (Exception ignored) {}
            }
        });
    }

    private void startOkxWebSocket() {
        String instId = coinSymbol + "-USDT";
        activeWebSocket = exchangeClient.newWebSocket(
                new Request.Builder().url("wss://ws.okx.com:8443/ws/v5/public").build(),
                new WebSocketListener() {
                    @Override
                    public void onOpen(@NonNull WebSocket webSocket, @NonNull Response response) {
                        webSocket.send("{\"op\":\"subscribe\",\"args\":[{\"channel\":\"tickers\",\"instId\":\"" + instId + "\"}]}");
                    }

                    @Override
                    public void onMessage(@NonNull WebSocket webSocket, @NonNull String text) {
                        try {
                            JSONObject root = new JSONObject(text);
                            JSONArray data = root.optJSONArray("data");
                            if (data == null || data.length() == 0) return;
                            JSONObject item = data.getJSONObject(0);
                            double newPrice = Double.parseDouble(item.getString("last"));
                            double open24 = Double.parseDouble(item.optString("open24h", "0"));
                            double newChange = open24 > 0 ? ((newPrice - open24) / open24) * 100.0 : change24h;
                            double newHigh = Double.parseDouble(item.optString("high24h", "0"));
                            double newLow = Double.parseDouble(item.optString("low24h", "0"));
                            double newVol = Double.parseDouble(item.optString("volCcy24h", "0"));
                            applyRealtimeTicker(newPrice, newChange, newHigh, newLow, newVol);
                        } catch (Exception ignored) {}
                    }
                });
    }

    private void startBybitWebSocket() {
        String topic = "tickers." + coinSymbol + "USDT";
        activeWebSocket = exchangeClient.newWebSocket(
                new Request.Builder().url("wss://stream.bybit.com/v5/public/spot").build(),
                new WebSocketListener() {
                    @Override
                    public void onOpen(@NonNull WebSocket webSocket, @NonNull Response response) {
                        webSocket.send("{\"op\":\"subscribe\",\"args\":[\"" + topic + "\"]}");
                    }

                    @Override
                    public void onMessage(@NonNull WebSocket webSocket, @NonNull String text) {
                        try {
                            JSONObject root = new JSONObject(text);
                            JSONObject data = root.optJSONObject("data");
                            if (data == null || !data.has("lastPrice")) return;
                            double newPrice = Double.parseDouble(data.getString("lastPrice"));
                            double newChange = data.has("price24hPcnt")
                                    ? Double.parseDouble(data.getString("price24hPcnt")) * 100.0
                                    : change24h;
                            double newHigh = Double.parseDouble(data.optString("highPrice24h", "0"));
                            double newLow = Double.parseDouble(data.optString("lowPrice24h", "0"));
                            double newVol = Double.parseDouble(data.optString("turnover24h", "0"));
                            applyRealtimeTicker(newPrice, newChange, newHigh, newLow, newVol);
                        } catch (Exception ignored) {}
                    }
                });
    }

    private void startGateWebSocket() {
        String pair = coinSymbol + "_USDT";
        activeWebSocket = exchangeClient.newWebSocket(
                new Request.Builder().url("wss://api.gateio.ws/ws/v4/").build(),
                new WebSocketListener() {
                    @Override
                    public void onOpen(@NonNull WebSocket webSocket, @NonNull Response response) {
                        long nowSec = System.currentTimeMillis() / 1000L;
                        webSocket.send("{\"time\":" + nowSec + ",\"channel\":\"spot.tickers\",\"event\":\"subscribe\",\"payload\":[\"" + pair + "\"]}");
                    }

                    @Override
                    public void onMessage(@NonNull WebSocket webSocket, @NonNull String text) {
                        try {
                            JSONObject root = new JSONObject(text);
                            if (!"update".equals(root.optString("event"))) return;
                            JSONObject result = root.optJSONObject("result");
                            if (result == null || !result.has("last")) return;
                            double newPrice = Double.parseDouble(result.getString("last"));
                            double newChange = Double.parseDouble(result.optString("change_percentage", String.valueOf(change24h)));
                            double newHigh = Double.parseDouble(result.optString("high_24h", "0"));
                            double newLow = Double.parseDouble(result.optString("low_24h", "0"));
                            double newVol = Double.parseDouble(result.optString("quote_volume", "0"));
                            applyRealtimeTicker(newPrice, newChange, newHigh, newLow, newVol);
                        } catch (Exception ignored) {}
                    }
                });
    }

    private void applyRealtimeTicker(double newPrice, double newChange, double newHigh, double newLow, double newVol) {
        runOnUi(() -> {
            boolean flash = (newPrice != lastPrice);
            if (newHigh > 0) high24h = newHigh;
            if (newLow > 0) low24h = newLow;
            if (newVol > 0) volume24h = newVol;
            updatePriceUi(newPrice, newChange, flash);
            update24hStatsUi();
            updateLiveLastCandle(newPrice);
        });
    }

    private void startCoinGeckoPolling() {
        if (!hasValidCoinGeckoId()) return;
        isPollingActive = true;
        mainHandler.removeCallbacks(coinGeckoPollRunnable);
        mainHandler.postDelayed(coinGeckoPollRunnable, COINGECKO_POLL_MS);
    }

    private void pollCoinGeckoPrice() {
        if (!hasValidCoinGeckoId()) return;
        if (activePollCall != null) activePollCall.cancel();
        String url = ApiConfig.COINGECKO_BASE_URL + "simple/price?ids=" + coinId
                + "&vs_currencies=usd&include_24hr_change=true&include_24hr_vol=true";
        activePollCall = RetrofitClient.getCoinGeckoHttpClient().newCall(new Request.Builder().url(url).build());
        activePollCall.enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {}

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                if (call.isCanceled() || !response.isSuccessful() || response.body() == null) return;
                try {
                    JSONObject root = new JSONObject(response.body().string());
                    JSONObject coinObj = root.optJSONObject(coinId);
                    if (coinObj == null) return;
                    double newPrice = coinObj.optDouble("usd", lastPrice);
                    double newChange = coinObj.optDouble("usd_24h_change", change24h);
                    double newVol = coinObj.optDouble("usd_24h_vol", volume24h);

                    runOnUi(() -> {
                        boolean flash = (newPrice != lastPrice);
                        if (newVol > 0) volume24h = newVol;
                        updatePriceUi(newPrice, newChange, flash);
                        update24hStatsUi();
                    });
                } catch (Exception ignored) {}
            }
        });
    }

    // ==================== TRADINGVIEW MULTI-EXCHANGE RESOLUTION ====================

    private void resolveAndLoadTradingView() {
        if (resolvedTradingViewSymbol != null) {
            loadTradingViewHtml(resolvedTradingViewSymbol);
            return;
        }

        // Ưu tiên khớp đúng cùng sàn với biểu đồ Nến Native để đồng bộ dữ liệu tối đa
        if (activeSource == SOURCE_BINANCE) {
            resolvedTradingViewSymbol = "BINANCE:" + coinSymbol + "USDT";
            loadTradingViewHtml(resolvedTradingViewSymbol);
            return;
        }
        if (activeSource == SOURCE_OKX) {
            resolvedTradingViewSymbol = "OKX:" + coinSymbol + "USDT";
            loadTradingViewHtml(resolvedTradingViewSymbol);
            return;
        }
        if (activeSource == SOURCE_BYBIT) {
            resolvedTradingViewSymbol = "BYBIT:" + coinSymbol + "USDT";
            loadTradingViewHtml(resolvedTradingViewSymbol);
            return;
        }
        if (activeSource == SOURCE_GATEIO) {
            resolvedTradingViewSymbol = "GATEIO:" + coinSymbol + "USDT";
            loadTradingViewHtml(resolvedTradingViewSymbol);
            return;
        }
        if ("USDT".equals(coinSymbol)) {
            resolvedTradingViewSymbol = "CRYPTOCAP:USDT";
            loadTradingViewHtml(resolvedTradingViewSymbol);
            return;
        }

        progressTradingView.setVisibility(View.VISIBLE);
        tvTradingViewSource.setText("TradingView · Đang dò sàn giao dịch phù hợp...");

        if (!hasValidCoinGeckoId()) {
            resolvedTradingViewSymbol = "CRYPTO:" + coinSymbol + "USD";
            loadTradingViewHtml(resolvedTradingViewSymbol);
            return;
        }

        if (activeTradingViewCall != null) activeTradingViewCall.cancel();
        String url = ApiConfig.COINGECKO_BASE_URL + "coins/" + coinId + "/tickers";
        activeTradingViewCall = RetrofitClient.getCoinGeckoHttpClient().newCall(new Request.Builder().url(url).build());
        activeTradingViewCall.enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                if (call.isCanceled()) return;
                runOnUi(() -> {
                    resolvedTradingViewSymbol = "CRYPTO:" + coinSymbol + "USD";
                    loadTradingViewHtml(resolvedTradingViewSymbol);
                });
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                String matched = null;
                try (Response res = response) {
                    if (call.isCanceled()) return;
                    if (res.isSuccessful() && res.body() != null) {
                        try {
                            JSONObject root = new JSONObject(res.body().string());
                            JSONArray tickers = root.optJSONArray("tickers");
                            if (tickers != null) {
                                matched = findBestTradingViewSymbol(tickers);
                            }
                        } catch (Exception ignored) {}
                    }
                }
                final String finalSymbol = matched != null ? matched : ("CRYPTO:" + coinSymbol + "USD");
                runOnUi(() -> {
                    resolvedTradingViewSymbol = finalSymbol;
                    loadTradingViewHtml(finalSymbol);
                });
            }
        });
    }

    private String findBestTradingViewSymbol(JSONArray tickers) {
        Map<String, String> exchangeMap = new HashMap<>();
        exchangeMap.put("binance", "BINANCE");
        exchangeMap.put("okex", "OKX");
        exchangeMap.put("bybit_spot", "BYBIT");
        exchangeMap.put("gate", "GATEIO");
        exchangeMap.put("gdax", "COINBASE");
        exchangeMap.put("kucoin", "KUCOIN");
        exchangeMap.put("mxc", "MEXC");
        exchangeMap.put("kraken", "KRAKEN");
        exchangeMap.put("bitget", "BITGET");

        String[] priorityOrder = {"BINANCE", "OKX", "BYBIT", "GATEIO", "COINBASE", "KUCOIN", "BITGET", "MEXC", "KRAKEN"};
        Map<String, String> foundByExchange = new HashMap<>();

        for (int i = 0; i < tickers.length(); i++) {
            JSONObject t = tickers.optJSONObject(i);
            if (t == null) continue;
            JSONObject market = t.optJSONObject("market");
            if (market == null) continue;

            String id = market.optString("identifier", "").toLowerCase(Locale.US);
            String tvExchange = exchangeMap.get(id);
            if (tvExchange == null) continue;

            String base = t.optString("base", "").toUpperCase(Locale.US);
            String target = t.optString("target", "").toUpperCase(Locale.US);
            if (!base.equals(coinSymbol)) continue;

            if ("USDT".equals(target) || "USD".equals(target)) {
                if (!foundByExchange.containsKey(tvExchange) || "USDT".equals(target)) {
                    foundByExchange.put(tvExchange, tvExchange + ":" + base + target);
                }
            }
        }

        for (String ex : priorityOrder) {
            if (foundByExchange.containsKey(ex)) {
                return foundByExchange.get(ex);
            }
        }
        return null;
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void loadTradingViewHtml(String chartSymbol) {
        if (!isAdded() || getContext() == null || webViewContainer == null) return;
        progressTradingView.setVisibility(View.GONE);
        tvTradingViewSource.setText("TradingView · " + chartSymbol);
        isTradingViewLoaded = true;

        if (wvChart == null) {
            wvChart = new WebView(requireContext());
            wvChart.setLayoutParams(new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
            ));
            webViewContainer.removeAllViews();
            webViewContainer.addView(wvChart);
        }

        WebSettings webSettings = wvChart.getSettings();
        webSettings.setJavaScriptEnabled(true);
        webSettings.setDomStorageEnabled(true);
        wvChart.setWebViewClient(new WebViewClient());

        String htmlData = "<!DOCTYPE html><html><head><meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no\"/>"
                + "<style>body, html { margin: 0; padding: 0; height: 100%; overflow: hidden; background-color: #FFFFFF; }</style></head>"
                + "<body><div class=\"tradingview-widget-container\" style=\"height:100%;width:100%\">"
                + "<div id=\"tradingview_chart\" style=\"height:100%;width:100%\"></div>"
                + "<script type=\"text/javascript\" src=\"https://s3.tradingview.com/tv.js\"></script>"
                + "<script type=\"text/javascript\">"
                + "new TradingView.widget({"
                + "\"autosize\": true,"
                + "\"symbol\": \"" + chartSymbol + "\","
                + "\"interval\": \"60\","
                + "\"timezone\": \"Asia/Ho_Chi_Minh\","
                + "\"theme\": \"light\","
                + "\"style\": \"1\","
                + "\"locale\": \"vi\","
                + "\"enable_publishing\": false,"
                + "\"hide_top_toolbar\": false,"
                + "\"hide_legend\": false,"
                + "\"save_image\": false,"
                + "\"container_id\": \"tradingview_chart\""
                + "});"
                + "</script></div></body></html>";

        wvChart.loadDataWithBaseURL("https://s3.tradingview.com", htmlData, "text/html", "UTF-8", null);
    }

    // ==================== UI & FORMATTERS ====================

    private void updatePriceUi(double newPrice, double newChange, boolean flash) {
        double prevPrice = lastPrice;
        lastPrice = newPrice;
        change24h = newChange;

        String plain = formatPlainPrice(newPrice);
        tvDetailPrice.setText(plain);
        tvDetailPriceUsd.setText("$" + plain);

        int trendColor = newChange >= 0 ? COLOR_UP : COLOR_DOWN;
        tvDetailChange.setText(String.format(Locale.US, "%s%.2f%%", newChange >= 0 ? "+" : "", newChange));
        tvDetailChange.setTextColor(trendColor);

        if (flash && prevPrice > 0) {
            tvDetailPrice.setTextColor(newPrice >= prevPrice ? COLOR_UP : COLOR_DOWN);
            tvDetailPrice.postDelayed(() -> {
                if (isAdded() && tvDetailPrice != null) {
                    tvDetailPrice.setTextColor(change24h >= 0 ? COLOR_UP : COLOR_DOWN);
                }
            }, 450);
        } else {
            tvDetailPrice.setTextColor(trendColor);
        }
    }

    private void update24hStatsUi() {
        tvHigh24h.setText(high24h > 0 ? formatPlainPrice(high24h) : "--");
        tvLow24h.setText(low24h > 0 ? formatPlainPrice(low24h) : "--");
        tvVol24h.setText(volume24h > 0 ? formatShortVolume(volume24h) : "--");
        if (tvOverviewVolume != null && volume24h > 0) {
            tvOverviewVolume.setText(formatCompactMoney(volume24h));
        }
    }

    private String formatPlainPrice(double price) {
        if (price <= 0) return "0.00";
        if (price < 0.000001) return String.format(Locale.US, "%.9f", price);
        if (price < 0.00001) return String.format(Locale.US, "%.8f", price);
        if (price < 0.0001) return String.format(Locale.US, "%.7f", price);
        if (price < 0.001) return String.format(Locale.US, "%.6f", price);
        if (price < 0.01) return String.format(Locale.US, "%.5f", price);
        if (price < 1.0) return String.format(Locale.US, "%.4f", price);
        if (price >= 1000.0) return String.format(Locale.US, "%,.1f", price);
        return String.format(Locale.US, "%,.2f", price);
    }

    private String formatShortVolume(double val) {
        if (val >= 1_000_000_000.0) return String.format(Locale.US, "%.2fB", val / 1_000_000_000.0);
        if (val >= 1_000_000.0) return String.format(Locale.US, "%.2fM", val / 1_000_000.0);
        if (val >= 1_000.0) return String.format(Locale.US, "%.1fK", val / 1_000.0);
        return String.format(Locale.US, "%.0f", val);
    }

    private String formatCompactMoney(double val) {
        if (val >= 1_000_000_000_000.0) return String.format(Locale.US, "$%.2fT", val / 1_000_000_000_000.0);
        if (val >= 1_000_000_000.0) return String.format(Locale.US, "$%.2fB", val / 1_000_000_000.0);
        if (val >= 1_000_000.0) return String.format(Locale.US, "$%.2fM", val / 1_000_000.0);
        return String.format(Locale.US, "$%,.0f", val);
    }

    private String formatChartDate(long timestampMs) {
        String pattern;
        if (activeSource == SOURCE_COINGECKO) {
            pattern = (selectedTfIndex == 0) ? "HH:mm" : "MM/dd";
        } else {
            pattern = (selectedTfIndex <= 2) ? "MM/dd HH:mm" : "yyyy/MM/dd";
        }
        return new SimpleDateFormat(pattern, Locale.US).format(new Date(timestampMs));
    }

    private void runOnUi(Runnable action) {
        if (getActivity() != null && isAdded()) {
            getActivity().runOnUiThread(() -> {
                if (isAdded()) action.run();
            });
        }
    }

    @Override
    public void onStart() {
        super.onStart();
        if (activeSource >= SOURCE_BINANCE && activeSource <= SOURCE_GATEIO && activeWebSocket == null) {
            startRealtimeFeed();
        }
        if (wvChart != null) {
            wvChart.onResume();
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (activeSource == SOURCE_COINGECKO && !isPollingActive) {
            startCoinGeckoPolling();
        }
    }

    @Override
    public void onPause() {
        super.onPause();
        isPollingActive = false;
        mainHandler.removeCallbacks(coinGeckoPollRunnable);
    }

    @Override
    public void onStop() {
        super.onStop();
        stopRealtimeFeed();
        if (wvChart != null) {
            wvChart.onPause();
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mainHandler.removeCallbacksAndMessages(null);
        cancelChartRequests();
        stopRealtimeFeed();
        if (activeTradingViewCall != null) {
            activeTradingViewCall.cancel();
            activeTradingViewCall = null;
        }
        if (combinedCandleChart != null) {
            combinedCandleChart.clear();
        }
        if (volumeBarChart != null) {
            volumeBarChart.clear();
        }
        if (wvChart != null) {
            try {
                wvChart.stopLoading();
                wvChart.loadUrl("about:blank");
                if (webViewContainer != null) {
                    webViewContainer.removeAllViews();
                }
                wvChart.destroy();
            } catch (Exception ignored) {}
            wvChart = null;
            isTradingViewLoaded = false;
        }
    }
}
