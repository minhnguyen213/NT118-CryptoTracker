package com.example.cryptotracker;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * Tải chuỗi lịch sử giá trị danh mục (24 giờ / 7 ngày / 30 ngày) từ 4 sàn miễn phí theo thứ tự ưu tiên:
 * Binance -> OKX -> Bybit -> Gate.io (KHÔNG tốn quota CoinGecko), kèm cache RAM 3 phút.
 */
public class PortfolioHistoryLoader {

    private static final String TAG = "PortfolioHistoryLoader";

    public static final int RANGE_24H = 0; // 24 điểm (nến 1h)
    public static final int RANGE_7D = 1;  // 42 điểm (nến 4h)
    public static final int RANGE_30D = 2; // 30 điểm (nến 1d)

    private static final int MAX_CHART_ASSETS = 8;
    private static final long CACHE_TTL_MS = 180_000L; // 3 phút

    private static final Set<String> STABLECOINS = new HashSet<>(Arrays.asList(
            "USDT", "USDC", "DAI", "FDUSD", "TUSD", "USDE", "BUSD", "USDP", "PYUSD"
    ));

    public static class HistoryPoint {
        public final long timestampMs;
        public final double totalValueUsd;

        public HistoryPoint(long timestampMs, double totalValueUsd) {
            this.timestampMs = timestampMs;
            this.totalValueUsd = totalValueUsd;
        }
    }

    public static class HistoryResult {
        public final List<HistoryPoint> points;
        public final double totalCostBasis;
        public final int range;

        public HistoryResult(List<HistoryPoint> points, double totalCostBasis, int range) {
            this.points = points;
            this.totalCostBasis = totalCostBasis;
            this.range = range;
        }
    }

    public interface Callback {
        void onLoaded(@NonNull HistoryResult result);
    }

    private static class CacheEntry {
        final HistoryResult result;
        final long savedAtMs;

        CacheEntry(HistoryResult result, long savedAtMs) {
            this.result = result;
            this.savedAtMs = savedAtMs;
        }
    }

    private static class SeriesData {
        final long[] timestamps;
        final double[] closes;

        SeriesData(long[] timestamps, double[] closes) {
            this.timestamps = timestamps;
            this.closes = closes;
        }
    }

    private final OkHttpClient httpClient = RetrofitClient.getSharedHttpClient();
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Map<String, CacheEntry> memoryCache = new HashMap<>();
    private final AtomicInteger generationCounter = new AtomicInteger(0);

    public void loadHistory(@NonNull List<PortfolioAsset> assets,
                            int range,
                            @NonNull SharedViewModel viewModel,
                            @NonNull Callback callback) {
        if (assets.isEmpty()) {
            callback.onLoaded(new HistoryResult(new ArrayList<>(), 0.0, range));
            return;
        }

        final int requestGen = generationCounter.incrementAndGet();
        final List<PortfolioAsset> snapshot = new ArrayList<>(assets);
        final String cacheKey = buildCacheKey(snapshot, range);

        CacheEntry cached = memoryCache.get(cacheKey);
        if (cached != null && (System.currentTimeMillis() - cached.savedAtMs) < CACHE_TTL_MS) {
            // Cập nhật điểm cuối & tổng vốn trực tiếp từ snapshot hiện tại để khớp tuyệt đối ngay cả khi vừa Sửa giá vốn
            double liveCostBasis = 0.0;
            double liveTotal = 0.0;
            for (PortfolioAsset a : snapshot) {
                liveCostBasis += a.getCostBasis();
                liveTotal += a.getCurrentValue();
            }
            List<HistoryPoint> freshPoints = new ArrayList<>(cached.result.points);
            if (!freshPoints.isEmpty()) {
                HistoryPoint last = freshPoints.get(freshPoints.size() - 1);
                freshPoints.set(freshPoints.size() - 1, new HistoryPoint(last.timestampMs, liveTotal));
            }
            callback.onLoaded(new HistoryResult(freshPoints, liveCostBasis, range));
            return;
        }

        executor.execute(() -> {
            if (requestGen != generationCounter.get()) return;

            int pointCount = getPointCount(range);
            long stepMs = getStepMs(range);

            // Sắp xếp giảm dần theo giá trị để lấy tối đa Top 8 tài sản chính vẽ nến lịch sử
            Collections.sort(snapshot, (a, b) -> Double.compare(b.getCurrentValue(), a.getCurrentValue()));

            double totalCostBasis = 0.0;
            double liveTotalValue = 0.0;
            double tailFlatValue = 0.0;

            for (int i = 0; i < snapshot.size(); i++) {
                PortfolioAsset a = snapshot.get(i);
                totalCostBasis += a.getCostBasis();
                liveTotalValue += a.getCurrentValue();
                if (i >= MAX_CHART_ASSETS) {
                    tailFlatValue += a.getCurrentValue();
                }
            }

            int trackedCount = Math.min(MAX_CHART_ASSETS, snapshot.size());
            double[] summedValues = new double[pointCount];
            Arrays.fill(summedValues, tailFlatValue);

            long[] masterTimestamps = null;

            for (int i = 0; i < trackedCount; i++) {
                if (requestGen != generationCounter.get()) return;

                PortfolioAsset asset = snapshot.get(i);
                double qty = asset.getQuantity();
                double fallbackPrice = asset.getCurrentPrice() > 0 ? asset.getCurrentPrice() : asset.getAvgBuyPrice();

                SeriesData series = fetchSymbolSeries(asset.getCoinSymbol(), range, pointCount, viewModel);
                if (series != null && series.closes.length > 0) {
                    if (masterTimestamps == null && series.timestamps.length == pointCount) {
                        masterTimestamps = series.timestamps;
                    }
                    int len = series.closes.length;
                    for (int p = 0; p < pointCount; p++) {
                        // Canh phải (điểm cuối cùng luôn là nến mới nhất)
                        int srcIdx = p - (pointCount - len);
                        double priceAtP = srcIdx >= 0 ? series.closes[srcIdx] : series.closes[0];
                        summedValues[p] += qty * priceAtP;
                    }
                } else {
                    for (int p = 0; p < pointCount; p++) {
                        summedValues[p] += qty * fallbackPrice;
                    }
                }
            }

            if (masterTimestamps == null) {
                masterTimestamps = new long[pointCount];
                long now = System.currentTimeMillis();
                for (int p = 0; p < pointCount; p++) {
                    masterTimestamps[p] = now - (long) (pointCount - 1 - p) * stepMs;
                }
            }

            // Điểm cuối cùng khớp chính xác với giá trị hiện tại đang hiển thị trên Hero
            summedValues[pointCount - 1] = liveTotalValue;

            List<HistoryPoint> points = new ArrayList<>(pointCount);
            for (int p = 0; p < pointCount; p++) {
                points.add(new HistoryPoint(masterTimestamps[p], summedValues[p]));
            }

            HistoryResult result = new HistoryResult(points, totalCostBasis, range);
            if (requestGen == generationCounter.get()) {
                mainHandler.post(() -> {
                    if (requestGen != generationCounter.get()) return;
                    memoryCache.put(cacheKey, new CacheEntry(result, System.currentTimeMillis()));
                    callback.onLoaded(result);
                });
            }
        });
    }

    public void cancelPending() {
        generationCounter.incrementAndGet();
    }

    public void clearCache() {
        memoryCache.clear();
    }

    public void shutdown() {
        cancelPending();
        executor.shutdownNow();
    }

    private int getPointCount(int range) {
        if (range == RANGE_7D) return 42;
        if (range == RANGE_30D) return 30;
        return 24;
    }

    private long getStepMs(int range) {
        if (range == RANGE_7D) return 4L * 3600_000L;
        if (range == RANGE_30D) return 24L * 3600_000L;
        return 3600_000L;
    }

    private String buildCacheKey(List<PortfolioAsset> assets, int range) {
        List<String> parts = new ArrayList<>(assets.size());
        for (PortfolioAsset a : assets) {
            parts.add(a.getCoinId() + ":" + String.format(Locale.US, "%.6f", a.getQuantity()));
        }
        Collections.sort(parts);
        StringBuilder sb = new StringBuilder();
        sb.append(range).append("|");
        for (String p : parts) sb.append(p).append(";");
        return sb.toString();
    }

    @Nullable
    private SeriesData fetchSymbolSeries(String rawSymbol, int range, int limit, SharedViewModel vm) {
        if (rawSymbol == null || rawSymbol.trim().isEmpty()) return null;
        String symbol = rawSymbol.trim().toUpperCase(Locale.US);

        if (STABLECOINS.contains(symbol)) {
            double[] ones = new double[limit];
            Arrays.fill(ones, 1.0);
            long[] ts = new long[limit];
            long now = System.currentTimeMillis();
            long step = getStepMs(range);
            for (int i = 0; i < limit; i++) {
                ts[i] = now - (long) (limit - 1 - i) * step;
            }
            return new SeriesData(ts, ones);
        }

        // Ưu tiên gọi đúng sàn đã biết có niêm yết từ SharedViewModel trước để tránh gọi thừa
        List<Integer> order = new ArrayList<>();
        if (vm.isListedOnBinance(symbol)) order.add(1);
        if (vm.isListedOnOkx(symbol)) order.add(2);
        if (vm.isListedOnBybit(symbol)) order.add(3);
        if (!order.contains(1)) order.add(1);
        if (!order.contains(2)) order.add(2);
        if (!order.contains(3)) order.add(3);
        order.add(4); // Gate.io fallback cho altcoin/memecoin nhỏ

        for (int source : order) {
            SeriesData data = null;
            if (source == 1) data = fetchBinance(symbol, range, limit);
            else if (source == 2) data = fetchOkx(symbol, range, limit);
            else if (source == 3) data = fetchBybit(symbol, range, limit);
            else data = fetchGate(symbol, range, limit);

            if (data != null && data.closes.length >= 2) {
                return data;
            }
        }
        return null;
    }

    @Nullable
    private SeriesData fetchBinance(String symbol, int range, int limit) {
        String interval = (range == RANGE_7D) ? "4h" : (range == RANGE_30D ? "1d" : "1h");
        String url = "https://api.binance.com/api/v3/klines?symbol=" + symbol
                + "USDT&interval=" + interval + "&limit=" + limit;
        try (Response res = httpClient.newCall(new Request.Builder().url(url).build()).execute()) {
            if (!res.isSuccessful() || res.body() == null) return null;
            JSONArray arr = new JSONArray(res.body().string());
            if (arr.length() < 2) return null;
            long[] ts = new long[arr.length()];
            double[] closes = new double[arr.length()];
            for (int i = 0; i < arr.length(); i++) {
                JSONArray row = arr.getJSONArray(i);
                ts[i] = row.getLong(0);
                closes[i] = row.getDouble(4);
            }
            return new SeriesData(ts, closes);
        } catch (Exception e) {
            Log.d(TAG, "Binance klines miss for " + symbol);
            return null;
        }
    }

    @Nullable
    private SeriesData fetchOkx(String symbol, int range, int limit) {
        String bar = (range == RANGE_7D) ? "4H" : (range == RANGE_30D ? "1D" : "1H");
        String url = "https://www.okx.com/api/v5/market/candles?instId=" + symbol
                + "-USDT&bar=" + bar + "&limit=" + limit;
        try (Response res = httpClient.newCall(new Request.Builder().url(url).build()).execute()) {
            if (!res.isSuccessful() || res.body() == null) return null;
            JSONObject root = new JSONObject(res.body().string());
            JSONArray data = root.optJSONArray("data");
            if (data == null || data.length() < 2) return null;
            int n = data.length();
            long[] ts = new long[n];
            double[] closes = new double[n];
            // OKX trả mới nhất trước -> đảo lại theo thứ tự thời gian tăng dần
            for (int i = 0; i < n; i++) {
                JSONArray row = data.getJSONArray(n - 1 - i);
                ts[i] = Long.parseLong(row.getString(0));
                closes[i] = Double.parseDouble(row.getString(4));
            }
            return new SeriesData(ts, closes);
        } catch (Exception e) {
            Log.d(TAG, "OKX candles miss for " + symbol);
            return null;
        }
    }

    @Nullable
    private SeriesData fetchBybit(String symbol, int range, int limit) {
        String interval = (range == RANGE_7D) ? "240" : (range == RANGE_30D ? "D" : "60");
        String url = "https://api.bybit.com/v5/market/kline?category=spot&symbol=" + symbol
                + "USDT&interval=" + interval + "&limit=" + limit;
        try (Response res = httpClient.newCall(new Request.Builder().url(url).build()).execute()) {
            if (!res.isSuccessful() || res.body() == null) return null;
            JSONObject root = new JSONObject(res.body().string());
            JSONObject result = root.optJSONObject("result");
            JSONArray list = result != null ? result.optJSONArray("list") : null;
            if (list == null || list.length() < 2) return null;
            int n = list.length();
            long[] ts = new long[n];
            double[] closes = new double[n];
            // Bybit trả mới nhất trước -> đảo lại
            for (int i = 0; i < n; i++) {
                JSONArray row = list.getJSONArray(n - 1 - i);
                ts[i] = Long.parseLong(row.getString(0));
                closes[i] = Double.parseDouble(row.getString(4));
            }
            return new SeriesData(ts, closes);
        } catch (Exception e) {
            Log.d(TAG, "Bybit klines miss for " + symbol);
            return null;
        }
    }

    @Nullable
    private SeriesData fetchGate(String symbol, int range, int limit) {
        String interval = (range == RANGE_7D) ? "4h" : (range == RANGE_30D ? "1d" : "1h");
        String url = "https://api.gateio.ws/api/v4/spot/candlesticks?currency_pair=" + symbol
                + "_USDT&interval=" + interval + "&limit=" + limit;
        try (Response res = httpClient.newCall(new Request.Builder().url(url).build()).execute()) {
            if (!res.isSuccessful() || res.body() == null) return null;
            JSONArray arr = new JSONArray(res.body().string());
            if (arr.length() < 2) return null;
            int n = arr.length();
            long[] ts = new long[n];
            double[] closes = new double[n];
            // Gate.io: [0]=unix_sec, [2]=close
            for (int i = 0; i < n; i++) {
                JSONArray row = arr.getJSONArray(i);
                ts[i] = Long.parseLong(row.getString(0)) * 1000L;
                closes[i] = Double.parseDouble(row.getString(2));
            }
            return new SeriesData(ts, closes);
        } catch (Exception e) {
            Log.d(TAG, "Gate.io candlesticks miss for " + symbol);
            return null;
        }
    }
}
