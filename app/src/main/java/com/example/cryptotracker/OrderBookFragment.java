package com.example.cryptotracker;

import android.graphics.Color;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;

public class OrderBookFragment extends Fragment {

    private static final String TAG = "OrderBookFragment";
    private static final int MAX_LEVELS = 20;
    private static final int MODE_BOTH = 0;
    private static final int MODE_BIDS_ONLY = 1;
    private static final int MODE_ASKS_ONLY = 2;

    private static final int COLOR_UP = Color.parseColor("#26B070");
    private static final int COLOR_DOWN = Color.parseColor("#E23C59");
    private static final int COLOR_PRIMARY = Color.parseColor("#14171F");
    private static final int COLOR_SECONDARY = Color.parseColor("#7E8696");

    private static class RowViews {
        final View root;
        final View dot;
        final TextView tvPrice;
        final TextView tvSize;
        final TextView tvTotal;
        final View barSpacer;
        final View barFill;

        RowViews(View root) {
            this.root = root;
            this.dot = root.findViewById(R.id.viewObDot);
            this.tvPrice = root.findViewById(R.id.tvObRowPrice);
            this.tvSize = root.findViewById(R.id.tvObRowSize);
            this.tvTotal = root.findViewById(R.id.tvObRowTotal);
            this.barSpacer = root.findViewById(R.id.viewObBarSpacer);
            this.barFill = root.findViewById(R.id.viewObBarFill);
        }
    }

    private final String[] supportedCoins = {
            "BTC", "ETH", "SOL", "BNB", "XRP", "DOGE", "SUI", "ADA", "LINK", "PEPE"
    };

    private String selectedBase = "BTC";
    private boolean isSpotMode = true; // Mặc định SPOT (giống ảnh Coinglass)
    private int displayLevels = 10;
    private int viewMode = MODE_BOTH;
    private double prevMidPrice = 0.0;

    private TextView tvObPair, tvObLevels, tvObSectionTitle, tvObColSize, tvObColTotal;
    private TextView btnObFutures, btnObSpot, btnObModeBoth, btnObModeBids, btnObModeAsks;
    private TextView tvObMidPrice, tvObMidUsd, tvObSpread, tvObBinancePriceBadge, tvObPressurePct;
    private LinearLayout containerAsks, containerBids;

    private final List<RowViews> askRowPool = new ArrayList<>();
    private final List<RowViews> bidRowPool = new ArrayList<>();

    private double[][] latestAsks = new double[0][2];
    private double[][] latestBids = new double[0][2];

    private Call snapshotCall;
    private WebSocket depthSocket;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_order_book, container, false);

        tvObPair = view.findViewById(R.id.tvObPair);
        tvObLevels = view.findViewById(R.id.tvObLevels);
        tvObSectionTitle = view.findViewById(R.id.tvObSectionTitle);
        tvObColSize = view.findViewById(R.id.tvObColSize);
        tvObColTotal = view.findViewById(R.id.tvObColTotal);

        btnObFutures = view.findViewById(R.id.btnObFutures);
        btnObSpot = view.findViewById(R.id.btnObSpot);
        btnObModeBoth = view.findViewById(R.id.btnObModeBoth);
        btnObModeBids = view.findViewById(R.id.btnObModeBids);
        btnObModeAsks = view.findViewById(R.id.btnObModeAsks);

        tvObMidPrice = view.findViewById(R.id.tvObMidPrice);
        tvObMidUsd = view.findViewById(R.id.tvObMidUsd);
        tvObSpread = view.findViewById(R.id.tvObSpread);
        tvObBinancePriceBadge = view.findViewById(R.id.tvObBinancePriceBadge);
        tvObPressurePct = view.findViewById(R.id.tvObPressurePct);

        containerAsks = view.findViewById(R.id.containerAsks);
        containerBids = view.findViewById(R.id.containerBids);

        buildRowPools(inflater);
        setupControls(view);
        updateHeaderLabels();

        return view;
    }

    /**
     * Khởi tạo sẵn 20 hàng Ask + 20 hàng Bid cố định để cập nhật trực tiếp mỗi giây,
     * tránh tạo View/GC rác gây giật màn hình.
     */
    private void buildRowPools(LayoutInflater inflater) {
        askRowPool.clear();
        bidRowPool.clear();
        containerAsks.removeAllViews();
        containerBids.removeAllViews();

        for (int i = 0; i < MAX_LEVELS; i++) {
            View askView = inflater.inflate(R.layout.item_order_book_row, containerAsks, false);
            RowViews askRow = new RowViews(askView);
            askRow.dot.setBackgroundResource(R.drawable.bg_change_down);
            askRow.tvPrice.setTextColor(COLOR_DOWN);
            askView.setVisibility(View.GONE);
            containerAsks.addView(askView);
            askRowPool.add(askRow);

            View bidView = inflater.inflate(R.layout.item_order_book_row, containerBids, false);
            RowViews bidRow = new RowViews(bidView);
            bidRow.dot.setBackgroundResource(R.drawable.bg_change_up);
            bidRow.tvPrice.setTextColor(COLOR_UP);
            bidView.setVisibility(View.GONE);
            containerBids.addView(bidView);
            bidRowPool.add(bidRow);
        }
    }

    private void setupControls(View view) {
        view.findViewById(R.id.chipObPair).setOnClickListener(v -> {
            PopupMenu popup = new PopupMenu(requireContext(), v);
            for (int i = 0; i < supportedCoins.length; i++) {
                popup.getMenu().add(0, i, i, supportedCoins[i] + "-USDT");
            }
            popup.setOnMenuItemClickListener(item -> {
                selectedBase = supportedCoins[item.getItemId()];
                prevMidPrice = 0.0;
                updateHeaderLabels();
                connectOrderBookFeed();
                return true;
            });
            popup.show();
        });

        btnObSpot.setOnClickListener(v -> {
            if (isSpotMode) return;
            isSpotMode = true;
            prevMidPrice = 0.0;
            updateMarketTypeUi();
            connectOrderBookFeed();
        });

        btnObFutures.setOnClickListener(v -> {
            if (!isSpotMode) return;
            isSpotMode = false;
            prevMidPrice = 0.0;
            updateMarketTypeUi();
            connectOrderBookFeed();
        });

        view.findViewById(R.id.chipObLevels).setOnClickListener(v -> {
            PopupMenu popup = new PopupMenu(requireContext(), v);
            popup.getMenu().add(0, 8, 0, "8 mức mỗi bên");
            popup.getMenu().add(0, 10, 1, "10 mức mỗi bên");
            popup.getMenu().add(0, 15, 2, "15 mức mỗi bên");
            popup.setOnMenuItemClickListener(item -> {
                displayLevels = item.getItemId();
                tvObLevels.setText(displayLevels + " mức");
                renderOrderBook();
                return true;
            });
            popup.show();
        });

        btnObModeBoth.setOnClickListener(v -> selectViewMode(MODE_BOTH));
        btnObModeBids.setOnClickListener(v -> selectViewMode(MODE_BIDS_ONLY));
        btnObModeAsks.setOnClickListener(v -> selectViewMode(MODE_ASKS_ONLY));
    }

    private void updateMarketTypeUi() {
        btnObSpot.setBackgroundResource(isSpotMode ? R.drawable.bg_pill_chip_active : 0);
        btnObSpot.setTextColor(isSpotMode ? Color.WHITE : COLOR_SECONDARY);

        btnObFutures.setBackgroundResource(!isSpotMode ? R.drawable.bg_pill_chip_active : 0);
        btnObFutures.setTextColor(!isSpotMode ? Color.WHITE : COLOR_SECONDARY);

        updateHeaderLabels();
    }

    private void selectViewMode(int mode) {
        viewMode = mode;
        btnObModeBoth.setBackgroundResource(mode == MODE_BOTH ? R.drawable.bg_pill_chip_active : R.drawable.bg_pill_chip);
        btnObModeBoth.setTextColor(mode == MODE_BOTH ? Color.WHITE : COLOR_SECONDARY);

        btnObModeBids.setBackgroundResource(mode == MODE_BIDS_ONLY ? R.drawable.bg_badge_up_soft : R.drawable.bg_pill_chip);
        btnObModeAsks.setBackgroundResource(mode == MODE_ASKS_ONLY ? R.drawable.bg_badge_down_soft : R.drawable.bg_pill_chip);

        renderOrderBook();
    }

    private void updateHeaderLabels() {
        tvObPair.setText(selectedBase + "-USDT");
        tvObSectionTitle.setText((isSpotMode ? "SPOT" : "Vĩnh viễn") + " Lệnh thời gian thực");
        tvObColSize.setText("Kích cỡ(" + selectedBase + ")");
        tvObColTotal.setText("Tổng(" + selectedBase + ")");
    }

    private String getBinancePairUpper() {
        if (!isSpotMode && "PEPE".equals(selectedBase)) {
            return "1000PEPEUSDT";
        }
        return selectedBase + "USDT";
    }

    private void stopFeed() {
        if (snapshotCall != null) {
            snapshotCall.cancel();
            snapshotCall = null;
        }
        if (depthSocket != null) {
            depthSocket.cancel();
            depthSocket = null;
        }
    }

    private void connectOrderBookFeed() {
        stopFeed();
        OkHttpClient client = RetrofitClient.getSharedHttpClient();
        String pairUpper = getBinancePairUpper();
        String pairLower = pairUpper.toLowerCase(Locale.US);

        // 1. Nạp snapshot tức thì qua REST (0 giây chờ)
        String restUrl = isSpotMode
                ? ("https://api.binance.com/api/v3/depth?symbol=" + pairUpper + "&limit=20")
                : ("https://fapi.binance.com/fapi/v1/depth?symbol=" + pairUpper + "&limit=20");

        snapshotCall = client.newCall(new Request.Builder().url(restUrl).build());
        snapshotCall.enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {}

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                try (Response res = response) {
                    if (call.isCanceled() || !res.isSuccessful() || res.body() == null) return;
                    parseDepthJson(res.body().string());
                }
            }
        });

        // 2. Mở WebSocket Binance @depth20 cập nhật realtime từng giây
        String wsUrl = isSpotMode
                ? ("wss://stream.binance.com:9443/ws/" + pairLower + "@depth20@1000ms")
                : ("wss://fstream.binance.com/ws/" + pairLower + "@depth20@500ms");

        depthSocket = client.newWebSocket(new Request.Builder().url(wsUrl).build(), new WebSocketListener() {
            @Override
            public void onMessage(@NonNull WebSocket webSocket, @NonNull String text) {
                parseDepthJson(text);
            }

            @Override
            public void onFailure(@NonNull WebSocket webSocket, @NonNull Throwable t, @Nullable Response response) {
                Log.w(TAG, "OrderBook WS error: " + t.getMessage());
            }
        });
    }

    private void parseDepthJson(String json) {
        try {
            JSONObject obj = new JSONObject(json);
            // Spot WS dùng "bids"/"asks"; Futures WS dùng "b"/"a"
            JSONArray bidsArr = obj.has("bids") ? obj.optJSONArray("bids") : obj.optJSONArray("b");
            JSONArray asksArr = obj.has("asks") ? obj.optJSONArray("asks") : obj.optJSONArray("a");
            if (bidsArr == null || asksArr == null) return;

            int bidLen = Math.min(MAX_LEVELS, bidsArr.length());
            int askLen = Math.min(MAX_LEVELS, asksArr.length());

            double[][] bids = new double[bidLen][2];
            double[][] asks = new double[askLen][2];

            for (int i = 0; i < bidLen; i++) {
                JSONArray row = bidsArr.getJSONArray(i);
                bids[i][0] = Double.parseDouble(row.getString(0));
                bids[i][1] = Double.parseDouble(row.getString(1));
            }
            for (int i = 0; i < askLen; i++) {
                JSONArray row = asksArr.getJSONArray(i);
                asks[i][0] = Double.parseDouble(row.getString(0));
                asks[i][1] = Double.parseDouble(row.getString(1));
            }

            runOnUi(() -> {
                latestBids = bids;
                latestAsks = asks;
                renderOrderBook();
            });
        } catch (Exception e) {
            Log.w(TAG, "Parse depth error: " + e.getMessage());
        }
    }

    private void renderOrderBook() {
        if (!isAdded()) return;
        if (latestBids.length == 0 || latestAsks.length == 0) return;

        int askLimit = (viewMode == MODE_BIDS_ONLY) ? 0
                : (viewMode == MODE_ASKS_ONLY ? Math.min(MAX_LEVELS, latestAsks.length) : Math.min(displayLevels, latestAsks.length));
        int bidLimit = (viewMode == MODE_ASKS_ONLY) ? 0
                : (viewMode == MODE_BIDS_ONLY ? Math.min(MAX_LEVELS, latestBids.length) : Math.min(displayLevels, latestBids.length));

        // Tính tổng tích lũy (cumulative) từ mức giá sát thị trường nhất ra xa
        double[] askCum = new double[askLimit];
        double runningAsk = 0.0;
        for (int i = 0; i < askLimit; i++) {
            runningAsk += latestAsks[i][1];
            askCum[i] = runningAsk;
        }

        double[] bidCum = new double[bidLimit];
        double runningBid = 0.0;
        for (int i = 0; i < bidLimit; i++) {
            runningBid += latestBids[i][1];
            bidCum[i] = runningBid;
        }

        double maxCum = Math.max(1e-9, Math.max(runningAsk, runningBid));

        // Render Asks từ trên xuống dưới (giá cao nhất ở trên, bestAsk ở sát phần giữa)
        for (int i = 0; i < MAX_LEVELS; i++) {
            RowViews rv = askRowPool.get(i);
            if (i < askLimit) {
                int dataIdx = askLimit - 1 - i;
                rv.root.setVisibility(View.VISIBLE);
                rv.tvPrice.setText(formatPrice(latestAsks[dataIdx][0]));
                rv.tvSize.setText(formatSize(latestAsks[dataIdx][1]));
                rv.tvTotal.setText(formatSize(askCum[dataIdx]));
                setBarWeight(rv, (float) (askCum[dataIdx] / maxCum));
            } else {
                rv.root.setVisibility(View.GONE);
            }
        }

        // Render Bids từ trên xuống dưới (bestBid sát phần giữa, giá thấp dần xuống dưới)
        for (int i = 0; i < MAX_LEVELS; i++) {
            RowViews rv = bidRowPool.get(i);
            if (i < bidLimit) {
                rv.root.setVisibility(View.VISIBLE);
                rv.tvPrice.setText(formatPrice(latestBids[i][0]));
                rv.tvSize.setText(formatSize(latestBids[i][1]));
                rv.tvTotal.setText(formatSize(bidCum[i]));
                setBarWeight(rv, (float) (bidCum[i] / maxCum));
            } else {
                rv.root.setVisibility(View.GONE);
            }
        }

        // Cập nhật khối Mid Price + Spread + Tỷ lệ áp lực Mua/Bán
        double bestAsk = latestAsks[0][0];
        double bestBid = latestBids[0][0];
        double midPrice = (bestAsk + bestBid) / 2.0;
        double spread = Math.max(0.0, bestAsk - bestBid);

        boolean isUp = (prevMidPrice == 0.0 || midPrice >= prevMidPrice);
        String arrow = isUp ? " ↑" : " ↓";
        String priceStr = formatPrice(midPrice);

        tvObMidPrice.setText(priceStr + arrow);
        tvObMidPrice.setTextColor(isUp ? COLOR_UP : COLOR_DOWN);
        tvObMidUsd.setText("≈ $" + priceStr);
        tvObSpread.setText("Chênh lệch " + formatPrice(spread));
        tvObBinancePriceBadge.setText(priceStr);
        prevMidPrice = midPrice;

        // Tính tỷ lệ khối lượng đặt Mua / Bán trong Top 20 mức
        double totalBid20 = 0.0;
        for (double[] b : latestBids) totalBid20 += b[1];
        double totalAsk20 = 0.0;
        for (double[] a : latestAsks) totalAsk20 += a[1];
        double sumAll = totalBid20 + totalAsk20;
        if (sumAll > 0) {
            double buyPct = (totalBid20 / sumAll) * 100.0;
            double sellPct = 100.0 - buyPct;
            tvObPressurePct.setText(String.format(Locale.US, "Mua %.1f%% · Bán %.1f%%", buyPct, sellPct));
        }
    }

    private void setBarWeight(RowViews rv, float ratio) {
        float fill = Math.max(0.06f, Math.min(1.0f, ratio));
        float spacer = Math.max(0.001f, 1.0f - fill);

        LinearLayout.LayoutParams lpSpacer = (LinearLayout.LayoutParams) rv.barSpacer.getLayoutParams();
        lpSpacer.weight = spacer;
        rv.barSpacer.setLayoutParams(lpSpacer);

        LinearLayout.LayoutParams lpFill = (LinearLayout.LayoutParams) rv.barFill.getLayoutParams();
        lpFill.weight = fill;
        rv.barFill.setLayoutParams(lpFill);
    }

    private String formatPrice(double price) {
        if (price <= 0) return "0.00";
        if (price < 0.0001) return String.format(Locale.US, "%.8f", price);
        if (price < 0.01) return String.format(Locale.US, "%.5f", price);
        if (price < 1.0) return String.format(Locale.US, "%.4f", price);
        if (price >= 1000.0) return String.format(Locale.US, "%,.1f", price);
        return String.format(Locale.US, "%,.2f", price);
    }

    private String formatSize(double size) {
        if (size >= 1_000_000.0) return String.format(Locale.US, "%.2fM", size / 1_000_000.0);
        if (size >= 10_000.0) return String.format(Locale.US, "%.1fK", size / 1_000.0);
        if (size >= 100.0) return String.format(Locale.US, "%,.1f", size);
        return String.format(Locale.US, "%,.2f", size);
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
        if (depthSocket == null) {
            connectOrderBookFeed();
        }
    }

    @Override
    public void onStop() {
        super.onStop();
        stopFeed();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        stopFeed();
    }
}
