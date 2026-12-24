package com.example.cryptotracker;

import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.IOException;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class SharedViewModel extends AndroidViewModel {

    private static final String TAG = "SharedViewModel";
    private static final String CACHE_PREFS = "CoinCachePrefs";
    private static final String KEY_CACHED_COINS = "cached_coins_page1";
    private static final int PAGE_SIZE = 100;
    private static final int MAX_PAGES = 10;

    public interface RemoteSearchCallback {
        void onResults(List<CryptoCoin> results, String query);
        void onError(String message, String query);
    }

    private final MutableLiveData<List<CryptoCoin>> coinList = new MutableLiveData<>();
    private final MutableLiveData<Boolean> isLoadingMore = new MutableLiveData<>(false);
    private final MutableLiveData<String> statusMessage = new MutableLiveData<>(null);

    private final List<CryptoCoin> accumulatedCoins = new ArrayList<>();
    private final Set<String> loadedCoinIds = new HashSet<>();
    private final Set<String> binanceUsdtSymbols = ConcurrentHashMap.newKeySet();
    private final Set<String> okxUsdtSymbols = ConcurrentHashMap.newKeySet();
    private final Set<String> bybitUsdtSymbols = ConcurrentHashMap.newKeySet();

    private final SharedPreferences cachePrefs;
    private final Gson gson = new Gson();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private boolean isInitialRequested = false;
    private boolean hasMorePages = true;
    private int currentPage = 0;
    private long lastLoadMoreTime = 0L;

    private okhttp3.Call activeSearchCall;
    private Call<List<CryptoCoin>> activeSearchMarketCall;

    public SharedViewModel(@NonNull Application application) {
        super(application);
        cachePrefs = application.getSharedPreferences(CACHE_PREFS, Context.MODE_PRIVATE);
        restoreDiskCache();
        fetchSupportedExchangeSymbols();
    }

    public LiveData<List<CryptoCoin>> getCoinList() {
        if (!isInitialRequested) {
            isInitialRequested = true;
            loadPage(1, true);
        }
        return coinList;
    }

    public LiveData<Boolean> getIsLoadingMore() {
        return isLoadingMore;
    }

    public LiveData<String> getStatusMessage() {
        return statusMessage;
    }

    public void clearStatusMessage() {
        statusMessage.setValue(null);
    }

    public boolean canLoadMore() {
        return hasMorePages && !Boolean.TRUE.equals(isLoadingMore.getValue()) && currentPage < MAX_PAGES;
    }

    public void loadNextPage() {
        if (!canLoadMore()) return;
        long now = System.currentTimeMillis();
        if (now - lastLoadMoreTime < 1500L) return;
        lastLoadMoreTime = now;
        loadPage(currentPage + 1, false);
    }

    private void loadPage(int page, boolean replaceAll) {
        if (!replaceAll) {
            isLoadingMore.setValue(true);
        }

        ApiService apiService = RetrofitClient.getClient().create(ApiService.class);
        Call<List<CryptoCoin>> call = apiService.getCoins("usd", "market_cap_desc", PAGE_SIZE, page, false);

        call.enqueue(new Callback<List<CryptoCoin>>() {
            @Override
            public void onResponse(@NonNull Call<List<CryptoCoin>> call, @NonNull Response<List<CryptoCoin>> response) {
                isLoadingMore.setValue(false);

                if (response.isSuccessful() && response.body() != null) {
                    List<CryptoCoin> newCoins = response.body();
                    if (replaceAll) {
                        accumulatedCoins.clear();
                        loadedCoinIds.clear();
                        currentPage = 1;
                        hasMorePages = newCoins.size() >= PAGE_SIZE;
                        saveDiskCache(newCoins);
                    } else {
                        currentPage = page;
                        if (newCoins.size() < PAGE_SIZE) {
                            hasMorePages = false;
                        }
                    }

                    for (CryptoCoin coin : newCoins) {
                        if (coin.getId() != null && loadedCoinIds.add(coin.getId())) {
                            accumulatedCoins.add(coin);
                        }
                    }
                    coinList.setValue(new ArrayList<>(accumulatedCoins));
                } else if (response.code() == 429) {
                    statusMessage.setValue("API tạm giới hạn tần suất (429), đang dùng dữ liệu bộ nhớ đệm");
                } else {
                    statusMessage.setValue("Không thể tải thêm dữ liệu (HTTP " + response.code() + ")");
                }
            }

            @Override
            public void onFailure(@NonNull Call<List<CryptoCoin>> call, @NonNull Throwable t) {
                isLoadingMore.setValue(false);
                Log.e(TAG, "Lỗi tải danh sách coin trang " + page + ": " + t.getMessage());
                if (accumulatedCoins.isEmpty()) {
                    statusMessage.setValue("Lỗi kết nối mạng, vui lòng thử lại");
                }
            }
        });
    }

    private void restoreDiskCache() {
        String cachedJson = cachePrefs.getString(KEY_CACHED_COINS, null);
        if (cachedJson == null || cachedJson.isEmpty()) return;
        try {
            Type listType = new TypeToken<List<CryptoCoin>>() {}.getType();
            List<CryptoCoin> cachedList = gson.fromJson(cachedJson, listType);
            if (cachedList != null && !cachedList.isEmpty()) {
                accumulatedCoins.clear();
                loadedCoinIds.clear();
                for (CryptoCoin coin : cachedList) {
                    if (coin.getId() != null && loadedCoinIds.add(coin.getId())) {
                        accumulatedCoins.add(coin);
                    }
                }
                currentPage = 1;
                coinList.setValue(new ArrayList<>(accumulatedCoins));
            }
        } catch (Exception e) {
            Log.e(TAG, "Không thể đọc Disk Cache: " + e.getMessage());
        }
    }

    private void saveDiskCache(List<CryptoCoin> coins) {
        try {
            String json = gson.toJson(coins);
            cachePrefs.edit().putString(KEY_CACHED_COINS, json).apply();
        } catch (Exception e) {
            Log.e(TAG, "Không thể lưu Disk Cache: " + e.getMessage());
        }
    }

    public void cancelRemoteSearch() {
        if (activeSearchCall != null) {
            activeSearchCall.cancel();
            activeSearchCall = null;
        }
        if (activeSearchMarketCall != null) {
            activeSearchMarketCall.cancel();
            activeSearchMarketCall = null;
        }
    }

    public void searchRemoteCoins(String query, RemoteSearchCallback callback) {
        cancelRemoteSearch();
        if (query == null || query.trim().length() < 2) {
            return;
        }

        String trimmed = query.trim();
        String url = ApiConfig.COINGECKO_BASE_URL + "search?query=" + Uri.encode(trimmed);
        OkHttpClient client = RetrofitClient.getCoinGeckoHttpClient();
        Request request = new Request.Builder().url(url).build();

        activeSearchCall = client.newCall(request);
        activeSearchCall.enqueue(new okhttp3.Callback() {
            @Override
            public void onFailure(@NonNull okhttp3.Call call, @NonNull IOException e) {
                if (call.isCanceled()) return;
                mainHandler.post(() -> callback.onError("Lỗi kết nối khi tìm kiếm", trimmed));
            }

            @Override
            public void onResponse(@NonNull okhttp3.Call call, @NonNull okhttp3.Response response) throws IOException {
                if (call.isCanceled()) return;
                if (!response.isSuccessful() || response.body() == null) {
                    int code = response.code();
                    mainHandler.post(() -> callback.onError(
                            code == 429 ? "Tìm kiếm tạm giới hạn (429)" : "Lỗi tìm kiếm (HTTP " + code + ")",
                            trimmed
                    ));
                    return;
                }

                try {
                    JSONObject root = new JSONObject(response.body().string());
                    JSONArray coinsArr = root.optJSONArray("coins");
                    if (coinsArr == null || coinsArr.length() == 0) {
                        mainHandler.post(() -> callback.onResults(new ArrayList<>(), trimmed));
                        return;
                    }

                    StringBuilder idsBuilder = new StringBuilder();
                    int limit = Math.min(15, coinsArr.length());
                    for (int i = 0; i < limit; i++) {
                        JSONObject item = coinsArr.getJSONObject(i);
                        String id = item.optString("id", "");
                        if (!id.isEmpty()) {
                            if (idsBuilder.length() > 0) idsBuilder.append(",");
                            idsBuilder.append(id);
                        }
                    }

                    if (idsBuilder.length() == 0) {
                        mainHandler.post(() -> callback.onResults(new ArrayList<>(), trimmed));
                        return;
                    }

                    ApiService apiService = RetrofitClient.getClient().create(ApiService.class);
                    activeSearchMarketCall = apiService.getCoinsByIds("usd", idsBuilder.toString(), "market_cap_desc", false);
                    activeSearchMarketCall.enqueue(new Callback<List<CryptoCoin>>() {
                        @Override
                        public void onResponse(@NonNull Call<List<CryptoCoin>> c, @NonNull Response<List<CryptoCoin>> marketRes) {
                            if (c.isCanceled()) return;
                            if (marketRes.isSuccessful() && marketRes.body() != null) {
                                callback.onResults(marketRes.body(), trimmed);
                            } else {
                                callback.onError("Không thể tải giá cho kết quả tìm kiếm", trimmed);
                            }
                        }

                        @Override
                        public void onFailure(@NonNull Call<List<CryptoCoin>> c, @NonNull Throwable t) {
                            if (c.isCanceled()) return;
                            callback.onError("Lỗi mạng khi tải kết quả tìm kiếm", trimmed);
                        }
                    });
                } catch (Exception e) {
                    mainHandler.post(() -> callback.onError("Lỗi phân tích kết quả tìm kiếm", trimmed));
                }
            }
        });
    }

    private void fetchSupportedExchangeSymbols() {
        OkHttpClient client = RetrofitClient.getSharedHttpClient();

        // 1. Tải 1 lần danh sách cặp Spot USDT trên Binance (miễn phí, không cần key)
        Request binanceReq = new Request.Builder()
                .url("https://api.binance.com/api/v3/ticker/price")
                .build();
        client.newCall(binanceReq).enqueue(new okhttp3.Callback() {
            @Override
            public void onFailure(@NonNull okhttp3.Call call, @NonNull IOException e) {
                Log.w(TAG, "Không tải được danh sách cặp Binance: " + e.getMessage());
            }

            @Override
            public void onResponse(@NonNull okhttp3.Call call, @NonNull okhttp3.Response response) throws IOException {
                if (!response.isSuccessful() || response.body() == null) return;
                try {
                    JSONArray arr = new JSONArray(response.body().string());
                    for (int i = 0; i < arr.length(); i++) {
                        String sym = arr.getJSONObject(i).optString("symbol", "");
                        if (sym.endsWith("USDT") && sym.length() > 4) {
                            String base = sym.substring(0, sym.length() - 4).toUpperCase();
                            if (!"USDT".equals(base)) {
                                binanceUsdtSymbols.add(base);
                            }
                        }
                    }
                    Log.d(TAG, "Đã cache " + binanceUsdtSymbols.size() + " cặp Spot USDT từ Binance");
                } catch (Exception e) {
                    Log.w(TAG, "Lỗi parse Binance symbols: " + e.getMessage());
                }
            }
        });

        // 2. Tải 1 lần danh sách cặp Spot USDT trên OKX (miễn phí, không cần key)
        Request okxReq = new Request.Builder()
                .url("https://www.okx.com/api/v5/market/tickers?instType=SPOT")
                .build();
        client.newCall(okxReq).enqueue(new okhttp3.Callback() {
            @Override
            public void onFailure(@NonNull okhttp3.Call call, @NonNull IOException e) {
                Log.w(TAG, "Không tải được danh sách cặp OKX: " + e.getMessage());
            }

            @Override
            public void onResponse(@NonNull okhttp3.Call call, @NonNull okhttp3.Response response) throws IOException {
                if (!response.isSuccessful() || response.body() == null) return;
                try {
                    JSONObject root = new JSONObject(response.body().string());
                    JSONArray data = root.optJSONArray("data");
                    if (data == null) return;
                    for (int i = 0; i < data.length(); i++) {
                        String instId = data.getJSONObject(i).optString("instId", "");
                        if (instId.endsWith("-USDT") && instId.length() > 5) {
                            String base = instId.substring(0, instId.length() - 5).toUpperCase();
                            if (!"USDT".equals(base)) {
                                okxUsdtSymbols.add(base);
                            }
                        }
                    }
                    Log.d(TAG, "Đã cache " + okxUsdtSymbols.size() + " cặp Spot USDT từ OKX");
                } catch (Exception e) {
                    Log.w(TAG, "Lỗi parse OKX symbols: " + e.getMessage());
                }
            }
        });

        // 3. Tải 1 lần danh sách cặp Spot USDT trên Bybit (phủ thêm nhiều altcoin vốn hóa nhỏ)
        Request bybitReq = new Request.Builder()
                .url("https://api.bybit.com/v5/market/tickers?category=spot")
                .build();
        client.newCall(bybitReq).enqueue(new okhttp3.Callback() {
            @Override
            public void onFailure(@NonNull okhttp3.Call call, @NonNull IOException e) {
                Log.w(TAG, "Không tải được danh sách cặp Bybit: " + e.getMessage());
            }

            @Override
            public void onResponse(@NonNull okhttp3.Call call, @NonNull okhttp3.Response response) throws IOException {
                if (!response.isSuccessful() || response.body() == null) return;
                try {
                    JSONObject root = new JSONObject(response.body().string());
                    JSONObject result = root.optJSONObject("result");
                    if (result == null) return;
                    JSONArray list = result.optJSONArray("list");
                    if (list == null) return;
                    for (int i = 0; i < list.length(); i++) {
                        String sym = list.getJSONObject(i).optString("symbol", "");
                        if (sym.endsWith("USDT") && sym.length() > 4) {
                            String base = sym.substring(0, sym.length() - 4).toUpperCase();
                            if (!"USDT".equals(base)) {
                                bybitUsdtSymbols.add(base);
                            }
                        }
                    }
                    Log.d(TAG, "Đã cache " + bybitUsdtSymbols.size() + " cặp Spot USDT từ Bybit");
                } catch (Exception e) {
                    Log.w(TAG, "Lỗi parse Bybit symbols: " + e.getMessage());
                }
            }
        });
    }

    public void registerBinanceSymbol(String binancePairSymbol) {
        if (binancePairSymbol != null && binancePairSymbol.endsWith("USDT") && binancePairSymbol.length() > 4) {
            String base = binancePairSymbol.substring(0, binancePairSymbol.length() - 4).toUpperCase();
            if (!"USDT".equals(base)) {
                binanceUsdtSymbols.add(base);
            }
        }
    }

    public boolean isListedOnBinance(String symbol) {
        if (symbol == null) return false;
        String upper = symbol.trim().toUpperCase();
        if ("USDT".equals(upper)) return false;
        return binanceUsdtSymbols.contains(upper);
    }

    public boolean isListedOnOkx(String symbol) {
        if (symbol == null) return false;
        String upper = symbol.trim().toUpperCase();
        if ("USDT".equals(upper)) return false;
        return okxUsdtSymbols.contains(upper);
    }

    public boolean isListedOnBybit(String symbol) {
        if (symbol == null) return false;
        String upper = symbol.trim().toUpperCase();
        if ("USDT".equals(upper)) return false;
        return bybitUsdtSymbols.contains(upper);
    }

    public boolean isExchangeCacheReady() {
        return !binanceUsdtSymbols.isEmpty() || !okxUsdtSymbols.isEmpty() || !bybitUsdtSymbols.isEmpty();
    }
}
