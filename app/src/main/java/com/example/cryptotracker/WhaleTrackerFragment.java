package com.example.cryptotracker;

import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;

public class WhaleTrackerFragment extends Fragment {

    private static final String TAG = "WhaleTrackerFragment";
    private static final String BINANCE_WHALE_WS =
            "wss://stream.binance.com:9443/stream?streams=btcusdt@aggTrade/ethusdt@aggTrade/solusdt@aggTrade/bnbusdt@aggTrade/xrpusdt@aggTrade/dogeusdt@aggTrade";
    private static final int MAX_ITEMS = 60;

    private TextView tvLiveStatus, tvBuyTotal, tvSellTotal, tvEmpty;
    private View viewBuyBar, viewSellBar;
    private TextView chip10k, chip50k, chip100k, chip500k;
    private RecyclerView rvWhaleTrades;
    private WhaleAdapter adapter;

    private final List<WhaleAdapter.WhaleTrade> allCapturedTrades = new ArrayList<>();
    private final SimpleDateFormat timeFormat = new SimpleDateFormat("HH:mm:ss", Locale.US);

    private double minThresholdUsd = 10_000.0;
    private double totalBuyUsd = 0.0;
    private double totalSellUsd = 0.0;

    private OkHttpClient wsClient;
    private WebSocket whaleWebSocket;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_whale_tracker, container, false);

        tvLiveStatus = view.findViewById(R.id.tvWhaleLiveStatus);
        tvBuyTotal = view.findViewById(R.id.tvWhaleBuyTotal);
        tvSellTotal = view.findViewById(R.id.tvWhaleSellTotal);
        tvEmpty = view.findViewById(R.id.tvWhaleEmpty);
        viewBuyBar = view.findViewById(R.id.viewWhaleBuyBar);
        viewSellBar = view.findViewById(R.id.viewWhaleSellBar);

        chip10k = view.findViewById(R.id.chipWhale10k);
        chip50k = view.findViewById(R.id.chipWhale50k);
        chip100k = view.findViewById(R.id.chipWhale100k);
        chip500k = view.findViewById(R.id.chipWhale500k);

        rvWhaleTrades = view.findViewById(R.id.rvWhaleTrades);
        rvWhaleTrades.setLayoutManager(new LinearLayoutManager(requireContext()));
        rvWhaleTrades.setItemAnimator(null);
        adapter = new WhaleAdapter(new ArrayList<>());
        rvWhaleTrades.setAdapter(adapter);

        setupThresholdChips();
        startWhaleWebSocket();

        return view;
    }

    private void setupThresholdChips() {
        chip10k.setOnClickListener(v -> setThreshold(10_000.0));
        chip50k.setOnClickListener(v -> setThreshold(50_000.0));
        chip100k.setOnClickListener(v -> setThreshold(100_000.0));
        chip500k.setOnClickListener(v -> setThreshold(500_000.0));
    }

    private void setThreshold(double threshold) {
        minThresholdUsd = threshold;
        styleChip(chip10k, threshold == 10_000.0);
        styleChip(chip50k, threshold == 50_000.0);
        styleChip(chip100k, threshold == 100_000.0);
        styleChip(chip500k, threshold == 500_000.0);
        refreshFilteredList();
    }

    private void styleChip(TextView chip, boolean active) {
        if (!isAdded()) return;
        chip.setBackgroundResource(active ? R.drawable.bg_pill_chip_active : R.drawable.bg_pill_chip);
        chip.setTextColor(ContextCompat.getColor(
                requireContext(),
                active ? R.color.white : R.color.cg_text_secondary
        ));
    }

    private void startWhaleWebSocket() {
        wsClient = new OkHttpClient();
        Request request = new Request.Builder().url(BINANCE_WHALE_WS).build();
        whaleWebSocket = wsClient.newWebSocket(request, new WebSocketListener() {
            @Override
            public void onOpen(@NonNull WebSocket webSocket, @NonNull Response response) {
                if (isAdded()) {
                    requireActivity().runOnUiThread(() -> {
                        if (!isAdded()) return;
                        tvLiveStatus.setText("● Trực tiếp");
                        tvLiveStatus.setBackgroundResource(R.drawable.bg_badge_up_soft);
                        tvLiveStatus.setTextColor(ContextCompat.getColor(requireContext(), R.color.cg_green));
                    });
                }
            }

            @Override
            public void onMessage(@NonNull WebSocket webSocket, @NonNull String text) {
                try {
                    JSONObject wrapper = new JSONObject(text);
                    JSONObject data = wrapper.optJSONObject("data");
                    if (data == null) return;

                    String rawSymbol = data.optString("s", "");
                    double price = Double.parseDouble(data.optString("p", "0"));
                    double qty = Double.parseDouble(data.optString("q", "0"));
                    boolean isBuyerMaker = data.optBoolean("m", false);
                    long tradeTime = data.optLong("T", System.currentTimeMillis());

                    double valueUsd = price * qty;
                    // Capture trades >= $10,000 so user can switch threshold smoothly
                    if (valueUsd < 10_000.0 || !Double.isFinite(valueUsd)) return;

                    String baseSymbol = rawSymbol.endsWith("USDT")
                            ? rawSymbol.substring(0, rawSymbol.length() - 4)
                            : rawSymbol;
                    boolean isAggressiveBuy = !isBuyerMaker;
                    String timeLabel = timeFormat.format(new Date(tradeTime));

                    WhaleAdapter.WhaleTrade trade = new WhaleAdapter.WhaleTrade(
                            baseSymbol, isAggressiveBuy, price, qty, valueUsd, timeLabel
                    );

                    if (isAdded()) {
                        requireActivity().runOnUiThread(() -> {
                            if (!isAdded()) return;
                            allCapturedTrades.add(0, trade);
                            if (allCapturedTrades.size() > MAX_ITEMS) {
                                allCapturedTrades.remove(allCapturedTrades.size() - 1);
                            }
                            if (trade.isBuy) totalBuyUsd += trade.valueUsd;
                            else totalSellUsd += trade.valueUsd;
                            updatePressureCard();
                            refreshFilteredList();
                        });
                    }
                } catch (Exception e) {
                    Log.w(TAG, "Whale WS parse warning: " + e.getMessage());
                }
            }

            @Override
            public void onFailure(@NonNull WebSocket webSocket, @NonNull Throwable t, @Nullable Response response) {
                if (isAdded()) {
                    requireActivity().runOnUiThread(() -> {
                        if (!isAdded()) return;
                        tvLiveStatus.setText("● Mất kết nối");
                        tvLiveStatus.setBackgroundResource(R.drawable.bg_badge_down_soft);
                        tvLiveStatus.setTextColor(ContextCompat.getColor(requireContext(), R.color.cg_red));
                    });
                }
            }
        });
    }

    private void updatePressureCard() {
        tvBuyTotal.setText("Mua: " + formatCompact(totalBuyUsd));
        tvSellTotal.setText("Bán: " + formatCompact(totalSellUsd));

        double total = totalBuyUsd + totalSellUsd;
        float buyWeight = total > 0 ? (float) ((totalBuyUsd / total) * 100.0) : 50f;
        buyWeight = Math.max(5f, Math.min(95f, buyWeight));
        float sellWeight = 100f - buyWeight;

        LinearLayout.LayoutParams buyParams = (LinearLayout.LayoutParams) viewBuyBar.getLayoutParams();
        buyParams.weight = buyWeight;
        viewBuyBar.setLayoutParams(buyParams);

        LinearLayout.LayoutParams sellParams = (LinearLayout.LayoutParams) viewSellBar.getLayoutParams();
        sellParams.weight = sellWeight;
        viewSellBar.setLayoutParams(sellParams);
    }

    private void refreshFilteredList() {
        List<WhaleAdapter.WhaleTrade> filtered = new ArrayList<>();
        for (WhaleAdapter.WhaleTrade t : allCapturedTrades) {
            if (t.valueUsd >= minThresholdUsd) {
                filtered.add(t);
            }
        }
        adapter.updateData(filtered);
        tvEmpty.setVisibility(filtered.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private String formatCompact(double v) {
        if (v >= 1_000_000) return String.format(Locale.US, "$%.2fM", v / 1_000_000.0);
        if (v >= 1_000) return String.format(Locale.US, "$%.1fK", v / 1_000.0);
        return String.format(Locale.US, "$%.0f", v);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (whaleWebSocket != null) {
            whaleWebSocket.cancel();
            whaleWebSocket = null;
        }
        if (wsClient != null) {
            wsClient.dispatcher().cancelAll();
            wsClient = null;
        }
    }
}
