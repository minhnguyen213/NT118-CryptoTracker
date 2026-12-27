package com.example.cryptotracker;

import android.graphics.Color;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.github.mikephil.charting.charts.BarChart;
import com.github.mikephil.charting.components.XAxis;
import com.github.mikephil.charting.components.YAxis;
import com.github.mikephil.charting.data.BarData;
import com.github.mikephil.charting.data.BarDataSet;
import com.github.mikephil.charting.data.BarEntry;
import com.github.mikephil.charting.data.Entry;
import com.github.mikephil.charting.formatter.ValueFormatter;
import com.github.mikephil.charting.highlight.Highlight;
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

public class OpenInterestFragment extends Fragment {

    private static final int COLOR_UP = Color.parseColor("#26B070");
    private static final int COLOR_DOWN = Color.parseColor("#E23C59");
    private static final int COLOR_SECONDARY = Color.parseColor("#7E8696");
    private static final int COLOR_BAR = Color.parseColor("#26B070");
    private static final int COLOR_BAR_HIGHLIGHT = Color.parseColor("#14171F");

    private static class OiRankItem {
        final String baseSymbol;
        final double oiUsd;
        final double change24hPct;
        final double sharePct;

        OiRankItem(String baseSymbol, double oiUsd, double change24hPct, double sharePct) {
            this.baseSymbol = baseSymbol;
            this.oiUsd = oiUsd;
            this.change24hPct = change24hPct;
            this.sharePct = sharePct;
        }
    }

    private final String[] quickCoins = {"BTC", "ETH", "SOL", "XRP", "BNB", "DOGE", "SUI", "ADA"};
    private final List<TextView> coinChipViews = new ArrayList<>();
    private final Map<String, String> logoBySymbol = new HashMap<>();
    private final List<Long> chartTimestamps = new ArrayList<>();
    private final List<Double> chartOiUsdValues = new ArrayList<>();
    private final List<Double> chartOiCoinValues = new ArrayList<>();

    private String selectedSymbol = "BTC";
    private String selectedPeriod = "1h";
    private double latestOiUsdCache = 0.0;
    private double latestOiCoinCache = 0.0;

    private TextView tvOiChartTitle, tvOiSelectedValue, tvOiSelectedDetail, tvOiMarketTotal;
    private TextView chipOi1h, chipOi4h, chipOi1d;
    private BarChart oiHistoryBarChart;
    private ProgressBar progressOiChart;
    private OiAdapter adapter;

    private Call rankingCall, historyCall;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_open_interest, container, false);

        tvOiChartTitle = view.findViewById(R.id.tvOiChartTitle);
        tvOiSelectedValue = view.findViewById(R.id.tvOiSelectedValue);
        tvOiSelectedDetail = view.findViewById(R.id.tvOiSelectedDetail);
        tvOiMarketTotal = view.findViewById(R.id.tvOiMarketTotal);
        chipOi1h = view.findViewById(R.id.chipOi1h);
        chipOi4h = view.findViewById(R.id.chipOi4h);
        chipOi1d = view.findViewById(R.id.chipOi1d);
        oiHistoryBarChart = view.findViewById(R.id.oiHistoryBarChart);
        progressOiChart = view.findViewById(R.id.progressOiChart);

        RecyclerView rvOpenInterest = view.findViewById(R.id.rvOpenInterest);
        rvOpenInterest.setLayoutManager(new LinearLayoutManager(getContext()));
        adapter = new OiAdapter();
        rvOpenInterest.setAdapter(adapter);

        setupCoinChips(view.findViewById(R.id.layoutOiCoinChips));
        setupPeriodChips();
        setupBarChart();
        observeLogos();

        fetchTopOpenInterestRanking();
        fetchOiHistoryChart();

        return view;
    }

    private void observeLogos() {
        SharedViewModel vm = new ViewModelProvider(requireActivity()).get(SharedViewModel.class);
        vm.getCoinList().observe(getViewLifecycleOwner(), coins -> {
            if (coins == null) return;
            logoBySymbol.clear();
            for (CryptoCoin c : coins) {
                if (c.getSymbol() != null && c.getImageUrl() != null) {
                    String sym = c.getSymbol().toUpperCase(Locale.US);
                    if (!logoBySymbol.containsKey(sym)) {
                        logoBySymbol.put(sym, c.getImageUrl());
                    }
                }
            }
            adapter.notifyDataSetChanged();
        });
    }

    private void setupCoinChips(LinearLayout container) {
        coinChipViews.clear();
        container.removeAllViews();
        float density = getResources().getDisplayMetrics().density;

        for (int i = 0; i < quickCoins.length; i++) {
            final String coin = quickCoins[i];
            TextView tv = new TextView(requireContext());
            tv.setText(coin);
            tv.setTextSize(13f);
            tv.setPadding((int) (14 * density), (int) (6 * density), (int) (14 * density), (int) (6 * density));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) lp.setMarginStart((int) (8 * density));
            tv.setLayoutParams(lp);
            tv.setOnClickListener(v -> {
                selectedSymbol = coin;
                updateCoinChipStyles();
                fetchOiHistoryChart();
            });
            coinChipViews.add(tv);
            container.addView(tv);
        }
        updateCoinChipStyles();
    }

    private void updateCoinChipStyles() {
        for (int i = 0; i < coinChipViews.size(); i++) {
            TextView tv = coinChipViews.get(i);
            boolean active = quickCoins[i].equals(selectedSymbol);
            tv.setBackgroundResource(active ? R.drawable.bg_pill_chip_active : R.drawable.bg_pill_chip);
            tv.setTextColor(active ? Color.WHITE : COLOR_SECONDARY);
        }
    }

    private void setupPeriodChips() {
        chipOi1h.setOnClickListener(v -> selectPeriod("1h"));
        chipOi4h.setOnClickListener(v -> selectPeriod("4h"));
        chipOi1d.setOnClickListener(v -> selectPeriod("1d"));
    }

    private void selectPeriod(String period) {
        if (selectedPeriod.equals(period)) return;
        selectedPeriod = period;
        stylePeriodChip(chipOi1h, "1h".equals(period));
        stylePeriodChip(chipOi4h, "4h".equals(period));
        stylePeriodChip(chipOi1d, "1d".equals(period));
        fetchOiHistoryChart();
    }

    private void stylePeriodChip(TextView chip, boolean active) {
        chip.setBackgroundResource(active ? R.drawable.bg_pill_chip_active : R.drawable.bg_pill_chip);
        chip.setTextColor(active ? Color.WHITE : COLOR_SECONDARY);
    }

    private void setupBarChart() {
        oiHistoryBarChart.getDescription().setEnabled(false);
        oiHistoryBarChart.getLegend().setEnabled(false);
        oiHistoryBarChart.setDrawGridBackground(false);
        oiHistoryBarChart.setDrawBorders(false);
        // Bật chạm & dí kéo qua từng cột để xem con số chính xác, tắt scale/drag để không đụng cuộn dọc
        oiHistoryBarChart.setTouchEnabled(true);
        oiHistoryBarChart.setDragEnabled(false);
        oiHistoryBarChart.setScaleEnabled(false);
        oiHistoryBarChart.setHighlightPerTapEnabled(true);
        oiHistoryBarChart.setHighlightPerDragEnabled(true);
        oiHistoryBarChart.setNoDataText("");
        oiHistoryBarChart.getAxisLeft().setEnabled(false);

        YAxis right = oiHistoryBarChart.getAxisRight();
        right.setEnabled(true);
        right.setDrawAxisLine(false);
        right.setGridColor(Color.parseColor("#E6EAF0"));
        right.setTextColor(COLOR_SECONDARY);
        right.setTextSize(9.5f);
        right.setLabelCount(4, false);
        right.setValueFormatter(new ValueFormatter() {
            @Override
            public String getFormattedValue(float value) {
                return formatCompactUsd(value);
            }
        });

        XAxis xAxis = oiHistoryBarChart.getXAxis();
        xAxis.setPosition(XAxis.XAxisPosition.BOTTOM);
        xAxis.setDrawGridLines(false);
        xAxis.setDrawAxisLine(false);
        xAxis.setTextColor(COLOR_SECONDARY);
        xAxis.setTextSize(9.5f);
        xAxis.setLabelCount(4, true);
        xAxis.setValueFormatter(new ValueFormatter() {
            @Override
            public String getFormattedValue(float value) {
                int idx = Math.round(value);
                if (idx < 0 || idx >= chartTimestamps.size()) return "";
                String pattern = "1d".equals(selectedPeriod) ? "MM/dd" : "HH:mm";
                return new SimpleDateFormat(pattern, Locale.US).format(new Date(chartTimestamps.get(idx)));
            }
        });

        oiHistoryBarChart.setOnChartValueSelectedListener(new OnChartValueSelectedListener() {
            @Override
            public void onValueSelected(Entry e, Highlight h) {
                int idx = Math.round(e.getX());
                if (idx >= 0 && idx < chartOiUsdValues.size()) {
                    double usd = chartOiUsdValues.get(idx);
                    double coins = chartOiCoinValues.get(idx);
                    long ts = chartTimestamps.get(idx);
                    String timeStr = new SimpleDateFormat("dd/MM HH:mm", Locale.US).format(new Date(ts));
                    tvOiSelectedValue.setText(String.format(Locale.US, "$%,.0f", usd));
                    tvOiSelectedDetail.setText(String.format(Locale.US, "%,.0f %s  ·  %s", coins, selectedSymbol, timeStr));
                }
            }

            @Override
            public void onNothingSelected() {
                showLatestSummaryText();
            }
        });
    }

    private void showLatestSummaryText() {
        tvOiSelectedValue.setText(latestOiUsdCache > 0 ? formatCompactUsd(latestOiUsdCache) : "--");
        if (latestOiCoinCache > 0) {
            tvOiSelectedDetail.setText(String.format(Locale.US, "%,.0f %s", latestOiCoinCache, selectedSymbol));
        } else {
            tvOiSelectedDetail.setText("Chạm vào cột để xem chi tiết");
        }
    }

    private String normalizeBaseSymbol(String rawSym) {
        if (rawSym == null) return "";
        String s = rawSym.toUpperCase(Locale.US);
        if (s.startsWith("1000000") && s.length() > 7) return s.substring(7);
        if (s.startsWith("10000") && s.length() > 5) return s.substring(5);
        if (s.startsWith("1000") && s.length() > 4) return s.substring(4);
        if (s.endsWith("1000") && s.length() > 4) return s.substring(0, s.length() - 4);
        return s;
    }

    private String resolveBinanceFuturesPair(String sym) {
        String clean = normalizeBaseSymbol(sym);
        if ("PEPE".equals(clean) || "SHIB".equals(clean) || "BONK".equals(clean)
                || "FLOKI".equals(clean) || "SATS".equals(clean) || "LUNC".equals(clean)) {
            return "1000" + clean + "USDT";
        }
        return sym + "USDT";
    }

    private void fetchOiHistoryChart() {
        if (historyCall != null) historyCall.cancel();
        tvOiChartTitle.setText(selectedSymbol + " Hợp đồng mở · Khung " + selectedPeriod + " (Binance)");
        progressOiChart.setVisibility(View.VISIBLE);
        oiHistoryBarChart.highlightValues(null);

        String pair = resolveBinanceFuturesPair(selectedSymbol);
        String url = "https://fapi.binance.com/futures/data/openInterestHist?symbol="
                + pair + "&period=" + selectedPeriod + "&limit=24";
        OkHttpClient client = RetrofitClient.getSharedHttpClient();
        historyCall = client.newCall(new Request.Builder().url(url).build());
        historyCall.enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                if (call.isCanceled()) return;
                runOnUi(() -> progressOiChart.setVisibility(View.GONE));
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                String rawBody;
                boolean ok;
                try (Response res = response) {
                    if (call.isCanceled()) return;
                    ok = res.isSuccessful();
                    rawBody = res.body() != null ? res.body().string() : "";
                }
                if (!ok || rawBody.isEmpty()) {
                    runOnUi(() -> {
                        progressOiChart.setVisibility(View.GONE);
                        latestOiUsdCache = 0;
                        latestOiCoinCache = 0;
                        chartOiUsdValues.clear();
                        chartOiCoinValues.clear();
                        chartTimestamps.clear();
                        oiHistoryBarChart.clear();
                        oiHistoryBarChart.setNoDataText("Mã " + selectedSymbol + " chưa niêm yết trên Binance Futures");
                        oiHistoryBarChart.invalidate();
                        showLatestSummaryText();
                    });
                    return;
                }
                try {
                    JSONArray arr = new JSONArray(rawBody);
                    List<BarEntry> entries = new ArrayList<>();
                    List<Long> timestamps = new ArrayList<>();
                    List<Double> usdVals = new ArrayList<>();
                    List<Double> coinVals = new ArrayList<>();
                    double latestUsd = 0.0;
                    double latestCoin = 0.0;
                    double minVal = Double.MAX_VALUE;
                    double maxVal = 0.0;

                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject item = arr.getJSONObject(i);
                        double oiVal = Double.parseDouble(item.optString("sumOpenInterestValue", "0"));
                        double oiCoin = Double.parseDouble(item.optString("sumOpenInterest", "0"));
                        long ts = item.optLong("timestamp", 0L);
                        entries.add(new BarEntry(i, (float) oiVal));
                        timestamps.add(ts);
                        usdVals.add(oiVal);
                        coinVals.add(oiCoin);
                        latestUsd = oiVal;
                        latestCoin = oiCoin;
                        if (oiVal < minVal) minVal = oiVal;
                        if (oiVal > maxVal) maxVal = oiVal;
                    }

                    final double finalLatestUsd = latestUsd;
                    final double finalLatestCoin = latestCoin;
                    final float axisMin = (minVal < Double.MAX_VALUE && maxVal > minVal)
                            ? (float) Math.max(0.0, minVal - (maxVal - minVal) * 0.25)
                            : 0f;

                    runOnUi(() -> {
                        progressOiChart.setVisibility(View.GONE);
                        chartTimestamps.clear();
                        chartTimestamps.addAll(timestamps);
                        chartOiUsdValues.clear();
                        chartOiUsdValues.addAll(usdVals);
                        chartOiCoinValues.clear();
                        chartOiCoinValues.addAll(coinVals);
                        latestOiUsdCache = finalLatestUsd;
                        latestOiCoinCache = finalLatestCoin;
                        showLatestSummaryText();

                        if (!entries.isEmpty()) {
                            BarDataSet set = new BarDataSet(entries, "OI");
                            set.setAxisDependency(YAxis.AxisDependency.RIGHT);
                            set.setColor(COLOR_BAR);
                            set.setHighLightColor(COLOR_BAR_HIGHLIGHT);
                            set.setHighLightAlpha(220);
                            set.setDrawValues(false);

                            BarData barData = new BarData(set);
                            barData.setBarWidth(0.58f);
                            oiHistoryBarChart.getAxisRight().setAxisMinimum(axisMin);
                            oiHistoryBarChart.setData(barData);
                            oiHistoryBarChart.invalidate();
                        }
                    });
                } catch (Exception e) {
                    runOnUi(() -> progressOiChart.setVisibility(View.GONE));
                }
            }
        });
    }

    private void fetchTopOpenInterestRanking() {
        OkHttpClient client = RetrofitClient.getSharedHttpClient();
        rankingCall = client.newCall(new Request.Builder()
                .url("https://api.bybit.com/v5/market/tickers?category=linear")
                .build());
        rankingCall.enqueue(new Callback() {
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

                    List<double[]> rawMetrics = new ArrayList<>();
                    List<String> rawSymbols = new ArrayList<>();
                    double grandTotalOi = 0.0;

                    for (int i = 0; i < list.length(); i++) {
                        JSONObject item = list.getJSONObject(i);
                        String sym = item.optString("symbol", "");
                        if (!sym.endsWith("USDT") || sym.contains("-")) continue;
                        double oiVal = Double.parseDouble(item.optString("openInterestValue", "0"));
                        if (oiVal <= 0) continue;
                        double pcnt = Double.parseDouble(item.optString("price24hPcnt", "0")) * 100.0;
                        String base = sym.substring(0, sym.length() - 4).toUpperCase(Locale.US);
                        grandTotalOi += oiVal;
                        rawSymbols.add(base);
                        rawMetrics.add(new double[]{oiVal, pcnt});
                    }

                    List<OiRankItem> items = new ArrayList<>();
                    for (int i = 0; i < rawSymbols.size(); i++) {
                        double oi = rawMetrics.get(i)[0];
                        double chg = rawMetrics.get(i)[1];
                        double share = grandTotalOi > 0 ? (oi / grandTotalOi) * 100.0 : 0.0;
                        items.add(new OiRankItem(rawSymbols.get(i), oi, chg, share));
                    }

                    Collections.sort(items, (a, b) -> Double.compare(b.oiUsd, a.oiUsd));
                    List<OiRankItem> top30 = new ArrayList<>(items.subList(0, Math.min(30, items.size())));
                    final double finalTotal = grandTotalOi;

                    runOnUi(() -> {
                        tvOiMarketTotal.setText("Tổng: " + formatCompactUsd(finalTotal));
                        adapter.submitList(top30);
                    });
                } catch (Exception ignored) {}
            }
        });
    }

    private String formatCompactUsd(double val) {
        if (val >= 1_000_000_000.0) return String.format(Locale.US, "$%.2fB", val / 1_000_000_000.0);
        if (val >= 1_000_000.0) return String.format(Locale.US, "$%.1fM", val / 1_000_000.0);
        if (val >= 1_000.0) return String.format(Locale.US, "$%.1fK", val / 1_000.0);
        return String.format(Locale.US, "$%.0f", val);
    }

    private void runOnUi(Runnable action) {
        if (getActivity() != null && isAdded()) {
            getActivity().runOnUiThread(() -> {
                if (isAdded()) action.run();
            });
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (rankingCall != null) rankingCall.cancel();
        if (historyCall != null) historyCall.cancel();
        if (oiHistoryBarChart != null) oiHistoryBarChart.clear();
    }

    private class OiAdapter extends RecyclerView.Adapter<OiAdapter.VH> {
        private List<OiRankItem> list = new ArrayList<>();

        void submitList(List<OiRankItem> newList) {
            this.list = newList;
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_open_interest, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH holder, int position) {
            OiRankItem item = list.get(position);
            holder.tvSymbol.setText(item.baseSymbol);
            holder.tvShare.setText(String.format(Locale.US, "%.1f%% thị phần", item.sharePct));
            holder.tvValue.setText(formatCompactUsd(item.oiUsd));

            String logoUrl = logoBySymbol.get(item.baseSymbol);
            if (logoUrl == null) {
                logoUrl = logoBySymbol.get(normalizeBaseSymbol(item.baseSymbol));
            }
            CoinLogoHelper.bindLogo(
                    holder.logoBox,
                    holder.ivLogo,
                    holder.tvFallback,
                    normalizeBaseSymbol(item.baseSymbol),
                    logoUrl
            );

            holder.tvChange.setText(String.format(Locale.US, "%s%.2f%%", item.change24hPct >= 0 ? "+" : "", item.change24hPct));
            holder.tvChange.setTextColor(item.change24hPct >= 0 ? COLOR_UP : COLOR_DOWN);

            holder.itemView.setOnClickListener(v -> {
                selectedSymbol = item.baseSymbol;
                updateCoinChipStyles();
                fetchOiHistoryChart();
            });
        }

        @Override
        public int getItemCount() {
            return list.size();
        }

        class VH extends RecyclerView.ViewHolder {
            View logoBox;
            ImageView ivLogo;
            TextView tvFallback, tvSymbol, tvShare, tvValue, tvChange;

            VH(@NonNull View itemView) {
                super(itemView);
                logoBox = itemView.findViewById(R.id.layoutOiLogoBox);
                ivLogo = itemView.findViewById(R.id.ivOiLogo);
                tvFallback = itemView.findViewById(R.id.tvOiLogoFallback);
                tvSymbol = itemView.findViewById(R.id.tvOiSymbol);
                tvShare = itemView.findViewById(R.id.tvOiShare);
                tvValue = itemView.findViewById(R.id.tvOiValueUsd);
                tvChange = itemView.findViewById(R.id.tvOiChange24h);
            }
        }
    }
}
