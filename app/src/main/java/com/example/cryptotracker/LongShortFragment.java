package com.example.cryptotracker;

import android.graphics.Color;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import com.github.mikephil.charting.charts.LineChart;
import com.github.mikephil.charting.components.LimitLine;
import com.github.mikephil.charting.components.XAxis;
import com.github.mikephil.charting.components.YAxis;
import com.github.mikephil.charting.data.Entry;
import com.github.mikephil.charting.data.LineData;
import com.github.mikephil.charting.data.LineDataSet;
import com.github.mikephil.charting.formatter.ValueFormatter;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

public class LongShortFragment extends Fragment {

    private static final int COLOR_UP = Color.parseColor("#26B070");
    private static final int COLOR_DOWN = Color.parseColor("#E23C59");
    private static final int COLOR_PRIMARY = Color.parseColor("#14171F");
    private static final int COLOR_SECONDARY = Color.parseColor("#7E8696");

    private final String[] coins = {"BTC", "ETH", "SOL", "BNB", "XRP", "DOGE", "SUI", "PEPE"};
    private final List<TextView> coinChipViews = new ArrayList<>();
    private final List<Long> chartTimestamps = new ArrayList<>();
    private final List<Call> activeCalls = new ArrayList<>();

    private String selectedSymbol = "BTC";
    private String selectedPeriod = "1h";

    private TextView chipLs15m, chipLs1h, chipLs4h, chipLs1d;
    private TextView tvGlobalRatio, tvGlobalLongPct, tvGlobalShortPct;
    private View barGlobalLong, barGlobalShort;
    private TextView tvTopPosRatio, tvTopLongPct, tvTopShortPct;
    private View barTopLong, barTopShort;
    private TextView tvTakerRatio, tvTakerBuyPct, tvTakerSellPct;
    private View barTakerBuy, barTakerSell;
    private TextView tvLsChartHeader;
    private LineChart lsHistoryLineChart;
    private ProgressBar progressLsChart;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_long_short, container, false);

        chipLs15m = view.findViewById(R.id.chipLs15m);
        chipLs1h = view.findViewById(R.id.chipLs1h);
        chipLs4h = view.findViewById(R.id.chipLs4h);
        chipLs1d = view.findViewById(R.id.chipLs1d);

        tvGlobalRatio = view.findViewById(R.id.tvGlobalRatio);
        tvGlobalLongPct = view.findViewById(R.id.tvGlobalLongPct);
        tvGlobalShortPct = view.findViewById(R.id.tvGlobalShortPct);
        barGlobalLong = view.findViewById(R.id.barGlobalLong);
        barGlobalShort = view.findViewById(R.id.barGlobalShort);

        tvTopPosRatio = view.findViewById(R.id.tvTopPosRatio);
        tvTopLongPct = view.findViewById(R.id.tvTopLongPct);
        tvTopShortPct = view.findViewById(R.id.tvTopShortPct);
        barTopLong = view.findViewById(R.id.barTopLong);
        barTopShort = view.findViewById(R.id.barTopShort);

        tvTakerRatio = view.findViewById(R.id.tvTakerRatio);
        tvTakerBuyPct = view.findViewById(R.id.tvTakerBuyPct);
        tvTakerSellPct = view.findViewById(R.id.tvTakerSellPct);
        barTakerBuy = view.findViewById(R.id.barTakerBuy);
        barTakerSell = view.findViewById(R.id.barTakerSell);

        tvLsChartHeader = view.findViewById(R.id.tvLsChartHeader);
        lsHistoryLineChart = view.findViewById(R.id.lsHistoryLineChart);
        progressLsChart = view.findViewById(R.id.progressLsChart);

        setupCoinChips(view.findViewById(R.id.layoutLsCoinChips));
        setupPeriodChips();
        setupLineChart();
        loadAllRatios();

        return view;
    }

    private void setupCoinChips(LinearLayout container) {
        coinChipViews.clear();
        container.removeAllViews();
        float density = getResources().getDisplayMetrics().density;

        for (int i = 0; i < coins.length; i++) {
            final String coin = coins[i];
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
                loadAllRatios();
            });
            coinChipViews.add(tv);
            container.addView(tv);
        }
        updateCoinChipStyles();
    }

    private void updateCoinChipStyles() {
        for (int i = 0; i < coinChipViews.size(); i++) {
            TextView tv = coinChipViews.get(i);
            boolean active = coins[i].equals(selectedSymbol);
            tv.setBackgroundResource(active ? R.drawable.bg_pill_chip_active : R.drawable.bg_pill_chip);
            tv.setTextColor(active ? Color.WHITE : COLOR_SECONDARY);
        }
    }

    private void setupPeriodChips() {
        chipLs15m.setOnClickListener(v -> selectPeriod("15m"));
        chipLs1h.setOnClickListener(v -> selectPeriod("1h"));
        chipLs4h.setOnClickListener(v -> selectPeriod("4h"));
        chipLs1d.setOnClickListener(v -> selectPeriod("1d"));
    }

    private void selectPeriod(String period) {
        if (selectedPeriod.equals(period)) return;
        selectedPeriod = period;
        styleChip(chipLs15m, "15m".equals(period));
        styleChip(chipLs1h, "1h".equals(period));
        styleChip(chipLs4h, "4h".equals(period));
        styleChip(chipLs1d, "1d".equals(period));
        loadAllRatios();
    }

    private void styleChip(TextView chip, boolean active) {
        chip.setBackgroundResource(active ? R.drawable.bg_pill_chip_active : R.drawable.bg_pill_chip);
        chip.setTextColor(active ? Color.WHITE : COLOR_SECONDARY);
    }

    private void setupLineChart() {
        lsHistoryLineChart.getDescription().setEnabled(false);
        lsHistoryLineChart.getLegend().setEnabled(false);
        lsHistoryLineChart.setDrawGridBackground(false);
        lsHistoryLineChart.setDrawBorders(false);
        lsHistoryLineChart.setTouchEnabled(false);
        lsHistoryLineChart.setNoDataText("");
        lsHistoryLineChart.getAxisLeft().setEnabled(false);

        YAxis right = lsHistoryLineChart.getAxisRight();
        right.setEnabled(true);
        right.setDrawAxisLine(false);
        right.setGridColor(Color.parseColor("#E6EAF0"));
        right.setTextColor(COLOR_SECONDARY);
        right.setTextSize(9.5f);
        right.setLabelCount(4, false);

        LimitLine neutralLine = new LimitLine(1.0f, "1.0");
        neutralLine.setLineColor(Color.parseColor("#9AA2B1"));
        neutralLine.setLineWidth(0.9f);
        neutralLine.enableDashedLine(8f, 6f, 0f);
        neutralLine.setTextColor(COLOR_SECONDARY);
        neutralLine.setTextSize(9f);
        right.addLimitLine(neutralLine);

        XAxis xAxis = lsHistoryLineChart.getXAxis();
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
    }

    private String getBinanceFuturesPair() {
        // PEPE trên Binance Futures dùng mã 1000PEPEUSDT
        if ("PEPE".equals(selectedSymbol)) return "1000PEPEUSDT";
        return selectedSymbol + "USDT";
    }

    private void cancelActiveCalls() {
        for (Call c : activeCalls) c.cancel();
        activeCalls.clear();
    }

    private void loadAllRatios() {
        cancelActiveCalls();
        String pair = getBinanceFuturesPair();
        tvLsChartHeader.setText(selectedSymbol + " Biến động Long/Short · Khung " + selectedPeriod);
        progressLsChart.setVisibility(View.VISIBLE);

        OkHttpClient client = RetrofitClient.getSharedHttpClient();

        // 1. Global Long/Short Accounts (+ vẽ LineChart lịch sử 24 kỳ)
        Call globalCall = client.newCall(new Request.Builder()
                .url("https://fapi.binance.com/futures/data/globalLongShortAccountRatio?symbol="
                        + pair + "&period=" + selectedPeriod + "&limit=24")
                .build());
        activeCalls.add(globalCall);
        globalCall.enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                if (!call.isCanceled()) runOnUi(() -> progressLsChart.setVisibility(View.GONE));
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                if (call.isCanceled()) return;
                if (!response.isSuccessful() || response.body() == null) {
                    runOnUi(() -> progressLsChart.setVisibility(View.GONE));
                    return;
                }
                try {
                    JSONArray arr = new JSONArray(response.body().string());
                    if (arr.length() == 0) {
                        runOnUi(() -> progressLsChart.setVisibility(View.GONE));
                        return;
                    }
                    List<Entry> entries = new ArrayList<>();
                    List<Long> timestamps = new ArrayList<>();
                    double lastLong = 0.5, lastShort = 0.5, lastRatio = 1.0;

                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject item = arr.getJSONObject(i);
                        double ratio = Double.parseDouble(item.optString("longShortRatio", "1"));
                        lastLong = Double.parseDouble(item.optString("longAccount", "0.5"));
                        lastShort = Double.parseDouble(item.optString("shortAccount", "0.5"));
                        lastRatio = ratio;
                        long ts = item.optLong("timestamp", 0L);
                        entries.add(new Entry(i, (float) ratio));
                        timestamps.add(ts);
                    }

                    final double fLong = lastLong * 100.0;
                    final double fShort = lastShort * 100.0;
                    final double fRatio = lastRatio;

                    runOnUi(() -> {
                        progressLsChart.setVisibility(View.GONE);
                        bindRatioCard(tvGlobalRatio, tvGlobalLongPct, tvGlobalShortPct, barGlobalLong, barGlobalShort,
                                fRatio, fLong, fShort, "Long", "Short");

                        chartTimestamps.clear();
                        chartTimestamps.addAll(timestamps);
                        LineDataSet set = new LineDataSet(entries, "L/S");
                        set.setAxisDependency(YAxis.AxisDependency.RIGHT);
                        set.setColor(fRatio >= 1.0 ? COLOR_UP : COLOR_DOWN);
                        set.setLineWidth(2.0f);
                        set.setDrawCircles(false);
                        set.setDrawValues(false);
                        set.setMode(LineDataSet.Mode.CUBIC_BEZIER);
                        set.setDrawFilled(true);
                        set.setFillAlpha(32);
                        set.setFillColor(fRatio >= 1.0 ? COLOR_UP : COLOR_DOWN);

                        lsHistoryLineChart.setData(new LineData(set));
                        lsHistoryLineChart.invalidate();
                    });
                } catch (Exception e) {
                    runOnUi(() -> progressLsChart.setVisibility(View.GONE));
                }
            }
        });

        // 2. Top Trader Positions Ratio
        Call topCall = client.newCall(new Request.Builder()
                .url("https://fapi.binance.com/futures/data/topLongShortPositionRatio?symbol="
                        + pair + "&period=" + selectedPeriod + "&limit=1")
                .build());
        activeCalls.add(topCall);
        topCall.enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {}

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                if (call.isCanceled() || !response.isSuccessful() || response.body() == null) return;
                try {
                    JSONArray arr = new JSONArray(response.body().string());
                    if (arr.length() == 0) return;
                    JSONObject item = arr.getJSONObject(arr.length() - 1);
                    double ratio = Double.parseDouble(item.optString("longShortRatio", "1"));
                    double longPct = Double.parseDouble(item.optString("longAccount", "0.5")) * 100.0;
                    double shortPct = Double.parseDouble(item.optString("shortAccount", "0.5")) * 100.0;
                    runOnUi(() -> bindRatioCard(tvTopPosRatio, tvTopLongPct, tvTopShortPct, barTopLong, barTopShort,
                            ratio, longPct, shortPct, "Long", "Short"));
                } catch (Exception ignored) {}
            }
        });

        // 3. Taker Buy/Sell Volume Ratio
        Call takerCall = client.newCall(new Request.Builder()
                .url("https://fapi.binance.com/futures/data/takerlongshortRatio?symbol="
                        + pair + "&period=" + selectedPeriod + "&limit=1")
                .build());
        activeCalls.add(takerCall);
        takerCall.enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {}

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                if (call.isCanceled() || !response.isSuccessful() || response.body() == null) return;
                try {
                    JSONArray arr = new JSONArray(response.body().string());
                    if (arr.length() == 0) return;
                    JSONObject item = arr.getJSONObject(arr.length() - 1);
                    double ratio = Double.parseDouble(item.optString("buySellRatio", "1"));
                    double buyVol = Double.parseDouble(item.optString("buyVol", "1"));
                    double sellVol = Double.parseDouble(item.optString("sellVol", "1"));
                    double sum = buyVol + sellVol;
                    double buyPct = sum > 0 ? (buyVol / sum) * 100.0 : 50.0;
                    double sellPct = 100.0 - buyPct;
                    runOnUi(() -> bindRatioCard(tvTakerRatio, tvTakerBuyPct, tvTakerSellPct, barTakerBuy, barTakerSell,
                            ratio, buyPct, sellPct, "Mua", "Bán"));
                } catch (Exception ignored) {}
            }
        });
    }

    private void bindRatioCard(TextView tvRatio, TextView tvLeftPct, TextView tvRightPct,
                               View barLeft, View barRight,
                               double ratio, double leftPct, double rightPct,
                               String leftLabel, String rightLabel) {
        tvRatio.setText(String.format(Locale.US, "%.2f", ratio));
        tvRatio.setTextColor(ratio >= 1.0 ? COLOR_UP : COLOR_DOWN);
        tvLeftPct.setText(String.format(Locale.US, "%s %.2f%%", leftLabel, leftPct));
        tvRightPct.setText(String.format(Locale.US, "%s %.2f%%", rightLabel, rightPct));

        LinearLayout.LayoutParams lpL = (LinearLayout.LayoutParams) barLeft.getLayoutParams();
        lpL.weight = (float) Math.max(4.0, leftPct);
        barLeft.setLayoutParams(lpL);

        LinearLayout.LayoutParams lpR = (LinearLayout.LayoutParams) barRight.getLayoutParams();
        lpR.weight = (float) Math.max(4.0, rightPct);
        barRight.setLayoutParams(lpR);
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
        cancelActiveCalls();
        if (lsHistoryLineChart != null) lsHistoryLineChart.clear();
    }
}
