package com.example.cryptotracker;

import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.Navigation;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

public class FundingFragment extends Fragment {

    private static final int MODE_DEFAULT = 0;
    private static final int MODE_HIGHEST = 1;
    private static final int MODE_LOWEST = 2;
    private static final long OKX_QUEUE_INTERVAL_MS = 150L; // ~6.6 req/s (dưới xa ngưỡng 10 req/s của OKX)

    private static final int COLOR_PRIMARY = Color.parseColor("#14171F");
    private static final int COLOR_SECONDARY = Color.parseColor("#7E8696");
    private static final int COLOR_UP = Color.parseColor("#26B070");
    private static final int COLOR_DOWN = Color.parseColor("#E23C59");

    private static class FundingItem {
        final String baseSymbol;
        final double markPrice;
        final double binanceRate;
        final long nextFundingTime;
        int rankPriority;

        FundingItem(String baseSymbol, double markPrice, double binanceRate, long nextFundingTime, int rankPriority) {
            this.baseSymbol = baseSymbol;
            this.markPrice = markPrice;
            this.binanceRate = binanceRate;
            this.nextFundingTime = nextFundingTime;
            this.rankPriority = rankPriority;
        }
    }

    private SharedViewModel sharedViewModel;
    private final Map<String, CryptoCoin> coinInfoBySymbol = new java.util.concurrent.ConcurrentHashMap<>();
    private final Map<String, Double> bybitRatesMap = new HashMap<>();
    private final Map<String, Double> okxRatesMap = new HashMap<>();
    private final Map<String, String> okxSwapInstIdByBase = new HashMap<>();
    private final Set<String> okxEnqueuedSymbols = new HashSet<>();
    private final ArrayDeque<String> okxQueue = new ArrayDeque<>();
    private final List<FundingItem> allItems = new ArrayList<>();
    private final List<Call> okxCalls = new ArrayList<>();

    private LinearLayoutManager layoutManager;
    private FundingAdapter adapter;
    private ProgressBar progressFunding;
    private TextView tvFundingCountdown, btnToggleAprMode;
    private TextView chipFundingDefault, chipFundingHigh, chipFundingLow;
    private LinearLayout layoutFundingSearchBar;
    private EditText etFundingSearch;

    private int sortMode = MODE_DEFAULT;
    private boolean showAprMode = false;
    private boolean isOkxInstrumentsLoaded = false;
    private boolean isOkxQueueRunning = false;
    private long nextFundingTimestamp = 0L;
    private Call binanceCall, bybitCall, okxInstrumentsCall;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Runnable countdownRunnable = new Runnable() {
        @Override
        public void run() {
            if (!isAdded()) return;
            updateCountdownText();
            mainHandler.postDelayed(this, 1000L);
        }
    };

    private final Runnable okxQueueDrainer = new Runnable() {
        @Override
        public void run() {
            if (!isAdded()) {
                isOkxQueueRunning = false;
                return;
            }
            String nextBase = okxQueue.pollFirst();
            if (nextBase == null) {
                isOkxQueueRunning = false;
                return;
            }
            fetchSingleOkxFunding(nextBase);
            mainHandler.postDelayed(this, OKX_QUEUE_INTERVAL_MS);
        }
    };

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_funding, container, false);

        sharedViewModel = new ViewModelProvider(requireActivity()).get(SharedViewModel.class);

        progressFunding = view.findViewById(R.id.progressFunding);
        tvFundingCountdown = view.findViewById(R.id.tvFundingCountdown);
        btnToggleAprMode = view.findViewById(R.id.btnToggleAprMode);
        chipFundingDefault = view.findViewById(R.id.chipFundingDefault);
        chipFundingHigh = view.findViewById(R.id.chipFundingHigh);
        chipFundingLow = view.findViewById(R.id.chipFundingLow);
        layoutFundingSearchBar = view.findViewById(R.id.layoutFundingSearchBar);
        etFundingSearch = view.findViewById(R.id.etFundingSearch);

        RecyclerView rvFunding = view.findViewById(R.id.rvFunding);
        layoutManager = new LinearLayoutManager(getContext());
        rvFunding.setLayoutManager(layoutManager);
        adapter = new FundingAdapter();
        rvFunding.setAdapter(adapter);

        // Khi người dùng cuộn xuống, tự động đẩy các coin đang hiện trên màn hình vào hàng đợi OKX
        rvFunding.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrollStateChanged(@NonNull RecyclerView recyclerView, int newState) {
                if (newState == RecyclerView.SCROLL_STATE_IDLE) {
                    enqueueOkxForVisibleRange();
                }
            }
        });

        setupControls(view);
        observeCoinMetadata();
        fetchFundingData();

        return view;
    }

    private void setupControls(View view) {
        view.findViewById(R.id.btnFundingSearch).setOnClickListener(v -> {
            if (layoutFundingSearchBar.getVisibility() == View.VISIBLE) {
                etFundingSearch.setText("");
                layoutFundingSearchBar.setVisibility(View.GONE);
            } else {
                layoutFundingSearchBar.setVisibility(View.VISIBLE);
                etFundingSearch.requestFocus();
            }
        });

        view.findViewById(R.id.btnClearFundingSearch).setOnClickListener(v -> {
            if (etFundingSearch.getText().length() > 0) {
                etFundingSearch.setText("");
            } else {
                layoutFundingSearchBar.setVisibility(View.GONE);
            }
        });

        etFundingSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                applyFilterAndSort();
            }
        });

        btnToggleAprMode.setOnClickListener(v -> {
            showAprMode = !showAprMode;
            btnToggleAprMode.setText(showAprMode ? "Chế độ: APR/năm" : "Chế độ: 8h (%)");
            btnToggleAprMode.setBackgroundResource(showAprMode ? R.drawable.bg_pill_chip_active : R.drawable.bg_pill_chip);
            btnToggleAprMode.setTextColor(showAprMode ? Color.WHITE : COLOR_PRIMARY);
            adapter.notifyDataSetChanged();
        });

        chipFundingDefault.setOnClickListener(v -> selectSortMode(MODE_DEFAULT));
        chipFundingHigh.setOnClickListener(v -> selectSortMode(MODE_HIGHEST));
        chipFundingLow.setOnClickListener(v -> selectSortMode(MODE_LOWEST));
    }

    private void selectSortMode(int mode) {
        sortMode = mode;
        styleChip(chipFundingDefault, mode == MODE_DEFAULT);
        styleChip(chipFundingHigh, mode == MODE_HIGHEST);
        styleChip(chipFundingLow, mode == MODE_LOWEST);
        applyFilterAndSort();
    }

    private void styleChip(TextView chip, boolean active) {
        chip.setBackgroundResource(active ? R.drawable.bg_pill_chip_active : R.drawable.bg_pill_chip);
        chip.setTextColor(active ? Color.WHITE : COLOR_SECONDARY);
    }

    private void observeCoinMetadata() {
        sharedViewModel.getCoinList().observe(getViewLifecycleOwner(), coins -> {
            if (coins == null) return;
            coinInfoBySymbol.clear();
            for (CryptoCoin c : coins) {
                if (c.getSymbol() != null) {
                    String sym = c.getSymbol().toUpperCase(Locale.US);
                    if (!coinInfoBySymbol.containsKey(sym)) {
                        coinInfoBySymbol.put(sym, c);
                    }
                }
            }
            // Đồng bộ lại thứ hạng vốn hóa nếu Binance trả về trước SharedViewModel
            if (!allItems.isEmpty()) {
                for (FundingItem item : allItems) {
                    CryptoCoin meta = coinInfoBySymbol.get(item.baseSymbol);
                    item.rankPriority = (meta != null && meta.getMarketCapRank() > 0) ? meta.getMarketCapRank() : 9999;
                }
                applyFilterAndSort();
            }
        });
    }

    private void fetchFundingData() {
        progressFunding.setVisibility(View.VISIBLE);
        OkHttpClient client = RetrofitClient.getSharedHttpClient();

        // 1. Lấy danh sách cặp -USDT-SWAP thực sự có trên OKX (1 request duy nhất)
        okxInstrumentsCall = client.newCall(new Request.Builder()
                .url("https://www.okx.com/api/v5/public/instruments?instType=SWAP")
                .build());
        okxInstrumentsCall.enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {}

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                if (call.isCanceled() || !response.isSuccessful() || response.body() == null) return;
                try {
                    JSONObject root = new JSONObject(response.body().string());
                    JSONArray data = root.optJSONArray("data");
                    if (data == null) return;
                    Map<String, String> parsed = new HashMap<>();
                    for (int i = 0; i < data.length(); i++) {
                        JSONObject item = data.getJSONObject(i);
                        String instId = item.optString("instId", "");
                        if (instId.endsWith("-USDT-SWAP")) {
                            String rawBase = instId.substring(0, instId.length() - "-USDT-SWAP".length());
                            parsed.put(normalizeBase(rawBase), instId);
                        }
                    }
                    runOnUi(() -> {
                        okxSwapInstIdByBase.clear();
                        okxSwapInstIdByBase.putAll(parsed);
                        isOkxInstrumentsLoaded = true;
                        enqueueOkxForCurrentList();
                    });
                } catch (Exception ignored) {}
            }
        });

        // 2. Bybit Linear bulk Funding Rate (1 request)
        bybitCall = client.newCall(new Request.Builder()
                .url("https://api.bybit.com/v5/market/tickers?category=linear")
                .build());
        bybitCall.enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {}

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                if (call.isCanceled() || !response.isSuccessful() || response.body() == null) return;
                try {
                    JSONObject root = new JSONObject(response.body().string());
                    JSONObject result = root.optJSONObject("result");
                    JSONArray list = result != null ? result.optJSONArray("list") : null;
                    if (list == null) return;
                    Map<String, Double> parsed = new HashMap<>();
                    for (int i = 0; i < list.length(); i++) {
                        JSONObject item = list.getJSONObject(i);
                        String sym = item.optString("symbol", "");
                        String rateStr = item.optString("fundingRate", "");
                        if (sym.endsWith("USDT") && !rateStr.isEmpty()) {
                            String base = normalizeBase(sym.substring(0, sym.length() - 4));
                            parsed.put(base, Double.parseDouble(rateStr));
                        }
                    }
                    runOnUi(() -> {
                        bybitRatesMap.clear();
                        bybitRatesMap.putAll(parsed);
                        adapter.notifyDataSetChanged();
                    });
                } catch (Exception ignored) {}
            }
        });

        // 3. Binance Futures bulk Funding Rate (1 request)
        binanceCall = client.newCall(new Request.Builder()
                .url("https://fapi.binance.com/fapi/v1/premiumIndex")
                .build());
        binanceCall.enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                if (call.isCanceled()) return;
                runOnUi(() -> progressFunding.setVisibility(View.GONE));
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                if (call.isCanceled() || !response.isSuccessful() || response.body() == null) {
                    runOnUi(() -> progressFunding.setVisibility(View.GONE));
                    return;
                }
                try {
                    JSONArray arr = new JSONArray(response.body().string());
                    List<FundingItem> parsed = new ArrayList<>();
                    long sampleNextTime = 0L;

                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject obj = arr.getJSONObject(i);
                        String sym = obj.optString("symbol", "");
                        if (!sym.endsWith("USDT") || sym.contains("_")) continue;
                        String base = normalizeBase(sym.substring(0, sym.length() - 4));
                        double markPrice = Double.parseDouble(obj.optString("markPrice", "0"));
                        double fundingRate = Double.parseDouble(obj.optString("lastFundingRate", "0"));
                        long nextTime = obj.optLong("nextFundingTime", 0L);

                        if ("BTC".equals(base) && nextTime > 0) {
                            sampleNextTime = nextTime;
                        } else if (sampleNextTime == 0 && nextTime > 0) {
                            sampleNextTime = nextTime;
                        }

                        CryptoCoin meta = coinInfoBySymbol.get(base);
                        int rank = (meta != null && meta.getMarketCapRank() > 0) ? meta.getMarketCapRank() : 9999;
                        parsed.add(new FundingItem(base, markPrice, fundingRate, nextTime, rank));
                    }

                    final long finalNextTime = sampleNextTime;
                    runOnUi(() -> {
                        progressFunding.setVisibility(View.GONE);
                        allItems.clear();
                        allItems.addAll(parsed);
                        nextFundingTimestamp = finalNextTime;
                        applyFilterAndSort();
                        startCountdown();
                    });
                } catch (Exception e) {
                    runOnUi(() -> progressFunding.setVisibility(View.GONE));
                }
            }
        });
    }

    private void enqueueOkxForCurrentList() {
        if (!isOkxInstrumentsLoaded || adapter == null) return;
        List<FundingItem> displayed = adapter.getItems();
        if (displayed.isEmpty()) return;
        int count = Math.min(25, displayed.size());
        for (int i = 0; i < count; i++) {
            enqueueOkxSymbol(displayed.get(i).baseSymbol, false);
        }
        startOkxQueueIfNeeded();
    }

    private void enqueueOkxForVisibleRange() {
        if (!isOkxInstrumentsLoaded || layoutManager == null || adapter == null) return;
        List<FundingItem> displayed = adapter.getItems();
        if (displayed.isEmpty()) return;
        int first = Math.max(0, layoutManager.findFirstVisibleItemPosition());
        int last = Math.min(displayed.size() - 1, layoutManager.findLastVisibleItemPosition() + 5);
        for (int i = last; i >= first; i--) {
            enqueueOkxSymbol(displayed.get(i).baseSymbol, true);
        }
        startOkxQueueIfNeeded();
    }

    private void enqueueOkxSymbol(String baseSymbol, boolean highPriority) {
        if (!okxSwapInstIdByBase.containsKey(baseSymbol)) return;
        if (okxRatesMap.containsKey(baseSymbol) || okxEnqueuedSymbols.contains(baseSymbol)) return;
        okxEnqueuedSymbols.add(baseSymbol);
        if (highPriority) {
            okxQueue.addFirst(baseSymbol);
        } else {
            okxQueue.addLast(baseSymbol);
        }
    }

    private void startOkxQueueIfNeeded() {
        if (isOkxQueueRunning || okxQueue.isEmpty()) return;
        isOkxQueueRunning = true;
        mainHandler.post(okxQueueDrainer);
    }

    private void fetchSingleOkxFunding(String baseSymbol) {
        String instId = okxSwapInstIdByBase.get(baseSymbol);
        if (instId == null) return;

        OkHttpClient client = RetrofitClient.getSharedHttpClient();
        String url = "https://www.okx.com/api/v5/public/funding-rate?instId=" + instId;
        Call call = client.newCall(new Request.Builder().url(url).build());
        okxCalls.add(call);

        call.enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call c, @NonNull IOException e) {
                if (!c.isCanceled()) {
                    // Cho phép thử lại nếu cuộn lại sau
                    runOnUi(() -> okxEnqueuedSymbols.remove(baseSymbol));
                }
            }

            @Override
            public void onResponse(@NonNull Call c, @NonNull Response response) throws IOException {
                if (c.isCanceled()) return;
                if (!response.isSuccessful() || response.body() == null) {
                    if (response.code() == 429) {
                        runOnUi(() -> okxEnqueuedSymbols.remove(baseSymbol));
                    }
                    return;
                }
                try {
                    JSONObject root = new JSONObject(response.body().string());
                    JSONArray data = root.optJSONArray("data");
                    if (data == null || data.length() == 0) return;
                    String rateStr = data.getJSONObject(0).optString("fundingRate", "");
                    if (rateStr.isEmpty()) return;
                    double rate = Double.parseDouble(rateStr);
                    runOnUi(() -> {
                        okxRatesMap.put(baseSymbol, rate);
                        adapter.notifySymbolChanged(baseSymbol);
                    });
                } catch (Exception ignored) {}
            }
        });
    }

    private String normalizeBase(String raw) {
        String upper = raw.toUpperCase(Locale.US);
        if (upper.startsWith("1000") && upper.length() > 4) {
            return upper.substring(4);
        }
        return upper;
    }

    private void applyFilterAndSort() {
        String query = etFundingSearch != null ? etFundingSearch.getText().toString().trim().toUpperCase(Locale.US) : "";
        List<FundingItem> result = new ArrayList<>();

        for (FundingItem item : allItems) {
            if (!query.isEmpty() && !item.baseSymbol.contains(query)) continue;
            result.add(item);
        }

        if (sortMode == MODE_HIGHEST) {
            Collections.sort(result, (a, b) -> Double.compare(b.binanceRate, a.binanceRate));
        } else if (sortMode == MODE_LOWEST) {
            Collections.sort(result, (a, b) -> Double.compare(a.binanceRate, b.binanceRate));
        } else {
            Collections.sort(result, (a, b) -> {
                int r = Integer.compare(a.rankPriority, b.rankPriority);
                if (r != 0) return r;
                return a.baseSymbol.compareTo(b.baseSymbol);
            });
        }

        adapter.submitList(result);
        enqueueOkxForCurrentList();
    }

    private void startCountdown() {
        mainHandler.removeCallbacks(countdownRunnable);
        if (nextFundingTimestamp > 0) {
            mainHandler.post(countdownRunnable);
        }
    }

    private void updateCountdownText() {
        if (nextFundingTimestamp <= 0 || tvFundingCountdown == null) return;
        long now = System.currentTimeMillis();
        long remainMs = nextFundingTimestamp - now;
        if (remainMs <= 0) {
            if (remainMs > -5_000L) {
                tvFundingCountdown.setText("Đang thanh toán...");
                return;
            }
            // Tự cuộn sang kỳ 8 giờ kế tiếp để đồng hồ không bị kẹt sau mốc thanh toán
            while (nextFundingTimestamp <= now) {
                nextFundingTimestamp += 8L * 3600_000L;
            }
            remainMs = nextFundingTimestamp - now;
        }
        long totalSec = remainMs / 1000L;
        long hours = totalSec / 3600L;
        long mins = (totalSec % 3600L) / 60L;
        long secs = totalSec % 60L;
        tvFundingCountdown.setText(String.format(Locale.US, "Kỳ kế: %02d:%02d:%02d", hours, mins, secs));
    }

    private void runOnUi(Runnable action) {
        if (getActivity() != null && isAdded()) {
            getActivity().runOnUiThread(() -> {
                if (isAdded()) action.run();
            });
        }
    }

    @Override
    public void onPause() {
        super.onPause();
        mainHandler.removeCallbacks(countdownRunnable);
    }

    @Override
    public void onResume() {
        super.onResume();
        if (nextFundingTimestamp > 0) {
            startCountdown();
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        isOkxQueueRunning = false;
        mainHandler.removeCallbacksAndMessages(null);
        if (binanceCall != null) binanceCall.cancel();
        if (bybitCall != null) bybitCall.cancel();
        if (okxInstrumentsCall != null) okxInstrumentsCall.cancel();
        for (Call c : okxCalls) c.cancel();
        okxCalls.clear();
        okxQueue.clear();
    }

    private class FundingAdapter extends RecyclerView.Adapter<FundingAdapter.VH> {
        private List<FundingItem> list = new ArrayList<>();

        void submitList(List<FundingItem> newList) {
            this.list = newList;
            notifyDataSetChanged();
        }

        List<FundingItem> getItems() {
            return list;
        }

        void notifySymbolChanged(String baseSymbol) {
            for (int i = 0; i < list.size(); i++) {
                if (list.get(i).baseSymbol.equals(baseSymbol)) {
                    notifyItemChanged(i);
                    return;
                }
            }
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_funding, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH holder, int position) {
            FundingItem item = list.get(position);
            holder.tvSymbol.setText(item.baseSymbol);
            holder.tvPrice.setText(formatMarkPrice(item.markPrice));

            CryptoCoin meta = coinInfoBySymbol.get(item.baseSymbol);
            CoinLogoHelper.bindLogo(
                    holder.logoBox,
                    holder.ivLogo,
                    holder.tvFallback,
                    item.baseSymbol,
                    meta != null ? meta.getImageUrl() : null
            );

            bindRateView(holder.tvBinanceRate, item.binanceRate);
            bindNullableRateView(holder.tvOkxRate, okxRatesMap.get(item.baseSymbol));
            bindNullableRateView(holder.tvBybitRate, bybitRatesMap.get(item.baseSymbol));

            holder.itemView.setOnClickListener(v -> {
                Bundle bundle = new Bundle();
                if (meta != null) {
                    bundle.putString("coinId", meta.getId());
                    bundle.putString("coinName", meta.getName());
                    bundle.putString("coinSymbol", item.baseSymbol);
                    bundle.putDouble("coinPrice", item.markPrice > 0 ? item.markPrice : meta.getCurrentPrice());
                    bundle.putString("coinImage", meta.getImageUrl());
                    bundle.putDouble("coinChange24h", meta.getPriceChangePercentage24h());
                    bundle.putDouble("coinHigh24h", meta.getHigh24h());
                    bundle.putDouble("coinLow24h", meta.getLow24h());
                    bundle.putDouble("coinVolume24h", meta.getTotalVolume());
                    bundle.putDouble("coinMarketCap", meta.getMarketCap());
                    bundle.putInt("coinRank", meta.getMarketCapRank());
                } else {
                    bundle.putString("coinId", "");
                    bundle.putString("coinName", item.baseSymbol);
                    bundle.putString("coinSymbol", item.baseSymbol);
                    bundle.putDouble("coinPrice", item.markPrice);
                }
                Navigation.findNavController(requireActivity(), R.id.nav_host_fragment).navigate(R.id.detailFragment, bundle);
            });
        }

        private void bindNullableRateView(TextView tv, @Nullable Double rateDecimal) {
            if (rateDecimal == null) {
                tv.setText("--");
                tv.setTextColor(COLOR_SECONDARY);
            } else {
                bindRateView(tv, rateDecimal);
            }
        }

        private void bindRateView(TextView tv, double rateDecimal) {
            if (showAprMode) {
                double apr = rateDecimal * 3.0 * 365.0 * 100.0;
                tv.setText(String.format(Locale.US, "%s%.1f%%", apr >= 0 ? "+" : "", apr));
                tv.setTextColor(apr > 0 ? COLOR_UP : (apr < 0 ? COLOR_DOWN : COLOR_SECONDARY));
            } else {
                double pct = rateDecimal * 100.0;
                tv.setText(String.format(Locale.US, "%.4f%%", pct));
                if (pct < 0) {
                    tv.setTextColor(COLOR_DOWN);
                } else if (pct > 0.015) {
                    tv.setTextColor(COLOR_UP);
                } else {
                    tv.setTextColor(COLOR_PRIMARY);
                }
            }
        }

        private String formatMarkPrice(double price) {
            if (price <= 0) return "--";
            if (price < 0.001) return String.format(Locale.US, "$%.6f", price);
            if (price < 1.0) return String.format(Locale.US, "$%.4f", price);
            if (price >= 1000.0) return String.format(Locale.US, "$%,.1f", price);
            return String.format(Locale.US, "$%,.2f", price);
        }

        @Override
        public int getItemCount() {
            return list.size();
        }

        class VH extends RecyclerView.ViewHolder {
            View logoBox;
            ImageView ivLogo;
            TextView tvFallback, tvSymbol, tvPrice, tvBinanceRate, tvOkxRate, tvBybitRate;

            VH(@NonNull View itemView) {
                super(itemView);
                logoBox = itemView.findViewById(R.id.layoutFundingLogoBox);
                ivLogo = itemView.findViewById(R.id.ivFundingLogo);
                tvFallback = itemView.findViewById(R.id.tvFundingLogoFallback);
                tvSymbol = itemView.findViewById(R.id.tvFundingSymbol);
                tvPrice = itemView.findViewById(R.id.tvFundingPrice);
                tvBinanceRate = itemView.findViewById(R.id.tvBinanceRate);
                tvOkxRate = itemView.findViewById(R.id.tvOkxRate);
                tvBybitRate = itemView.findViewById(R.id.tvBybitRate);
            }
        }
    }
}
