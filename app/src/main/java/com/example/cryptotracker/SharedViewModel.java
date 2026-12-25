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
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import androidx.annotation.Nullable;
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

    public interface WatchlistActionCallback {
        void onResult(boolean nowInWatchlist, String message);
    }

    public interface PortfolioActionCallback {
        void onResult(boolean success, String message);
    }

    private final MutableLiveData<List<CryptoCoin>> coinList = new MutableLiveData<>();
    private final MutableLiveData<Boolean> isLoadingMore = new MutableLiveData<>(false);
    private final MutableLiveData<String> statusMessage = new MutableLiveData<>(null);

    // Watchlist, Portfolio & Auth Session (Single Source of Truth)
    private final AuthSessionManager authSessionManager;
    private final WatchlistRepository watchlistRepository;
    private final PortfolioRepository portfolioRepository;
    private final MutableLiveData<List<WatchlistItem>> watchlistItems = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<Set<String>> watchlistCoinIds = new MutableLiveData<>(new HashSet<>());
    private final MutableLiveData<List<CryptoCoin>> watchlistCoins = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<Boolean> isWatchlistLoading = new MutableLiveData<>(false);
    private final MutableLiveData<List<PortfolioHolding>> portfolioHoldings = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<List<PortfolioAsset>> portfolioAssets = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<Boolean> isPortfolioLoading = new MutableLiveData<>(false);
    private final MutableLiveData<Boolean> sessionExpiredEvent = new MutableLiveData<>(false);
    private final List<WatchlistItem> cachedWatchlistItems = new ArrayList<>();
    private final List<PortfolioHolding> cachedPortfolioHoldings = new ArrayList<>();
    private final Map<String, CryptoCoin> extraWatchlistMarketCoins = new HashMap<>();
    private final Set<String> pendingWatchlistCoinIds = new HashSet<>();
    private final Set<String> pendingPortfolioCoinIds = new HashSet<>();
    private boolean isWatchlistLoaded = false;
    private boolean isPortfolioLoaded = false;
    private boolean pendingOpenLoginForm = false;
    private long lastExtraCoinsFetchMs = 0L;
    private Call<List<CryptoCoin>> activeExtraWatchlistCall;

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
        authSessionManager = new AuthSessionManager(application);
        watchlistRepository = new WatchlistRepository(authSessionManager);
        portfolioRepository = new PortfolioRepository(authSessionManager);
        restoreDiskCache();
        fetchSupportedExchangeSymbols();
        if (authSessionManager.isLoggedIn()) {
            syncWatchlistIfLoggedIn(false);
            syncPortfolioIfLoggedIn(false);
        }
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
                    rebuildWatchlistCryptoCoins();
                    rebuildPortfolioAssets();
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
                rebuildWatchlistCryptoCoins();
                rebuildPortfolioAssets();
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

    // ==================== WATCHLIST & AUTH SESSION ====================

    public AuthSessionManager getAuthSessionManager() {
        return authSessionManager;
    }

    public boolean isUserLoggedIn() {
        return authSessionManager.isLoggedIn();
    }

    public void requestOpenLoginForm() {
        pendingOpenLoginForm = true;
    }

    public boolean consumeOpenLoginFormRequest() {
        boolean requested = pendingOpenLoginForm;
        pendingOpenLoginForm = false;
        return requested;
    }

    public LiveData<List<WatchlistItem>> getWatchlistItems() {
        return watchlistItems;
    }

    public LiveData<Set<String>> getWatchlistCoinIds() {
        return watchlistCoinIds;
    }

    public LiveData<List<CryptoCoin>> getWatchlistCoins() {
        return watchlistCoins;
    }

    public LiveData<Boolean> getIsWatchlistLoading() {
        return isWatchlistLoading;
    }

    public LiveData<Boolean> getSessionExpiredEvent() {
        return sessionExpiredEvent;
    }

    public void clearSessionExpiredEvent() {
        sessionExpiredEvent.setValue(false);
    }

    public boolean isInWatchlist(@Nullable String coinId) {
        if (coinId == null || coinId.trim().isEmpty()) return false;
        Set<String> ids = watchlistCoinIds.getValue();
        return ids != null && ids.contains(coinId.trim());
    }

    @Nullable
    public CryptoCoin findCoinBySymbol(@Nullable String symbol) {
        if (symbol == null || symbol.trim().isEmpty()) return null;
        String upper = symbol.trim().toUpperCase(Locale.US);
        for (CryptoCoin coin : accumulatedCoins) {
            if (coin.getSymbol() != null && upper.equals(coin.getSymbol().toUpperCase(Locale.US))) {
                return coin;
            }
        }
        for (CryptoCoin coin : extraWatchlistMarketCoins.values()) {
            if (coin.getSymbol() != null && upper.equals(coin.getSymbol().toUpperCase(Locale.US))) {
                return coin;
            }
        }
        return null;
    }

    public void syncWatchlistIfLoggedIn(boolean forceRefresh) {
        if (!authSessionManager.isLoggedIn()) {
            resetWatchlistInMemory();
            return;
        }
        if (isWatchlistLoaded && !forceRefresh) {
            return;
        }
        if (Boolean.TRUE.equals(isWatchlistLoading.getValue())) {
            return;
        }

        isWatchlistLoading.setValue(true);
        watchlistRepository.fetchWatchlist(new WatchlistRepository.FetchCallback() {
            @Override
            public void onSuccess(@NonNull List<WatchlistItem> items) {
                isWatchlistLoading.setValue(false);
                isWatchlistLoaded = true;
                cachedWatchlistItems.clear();
                cachedWatchlistItems.addAll(items);
                publishWatchlistState();
                fetchMissingWatchlistMarketData();
            }

            @Override
            public void onSessionExpired() {
                isWatchlistLoading.setValue(false);
                handleWatchlistSessionExpired();
            }

            @Override
            public void onError(@NonNull String message) {
                isWatchlistLoading.setValue(false);
                Log.w(TAG, "Fetch watchlist error: " + message);
                statusMessage.setValue(message);
            }
        });
    }

    public void clearWatchlistOnLogout() {
        authSessionManager.clearSession();
        resetWatchlistInMemory();
        resetPortfolioInMemory();
    }

    private void resetWatchlistInMemory() {
        isWatchlistLoaded = false;
        isWatchlistLoading.setValue(false);
        pendingWatchlistCoinIds.clear();
        cachedWatchlistItems.clear();
        extraWatchlistMarketCoins.clear();
        if (activeExtraWatchlistCall != null) {
            activeExtraWatchlistCall.cancel();
            activeExtraWatchlistCall = null;
        }
        watchlistItems.setValue(new ArrayList<>());
        watchlistCoinIds.setValue(new HashSet<>());
        watchlistCoins.setValue(new ArrayList<>());
    }

    private void resetPortfolioInMemory() {
        isPortfolioLoaded = false;
        isPortfolioLoading.setValue(false);
        pendingPortfolioCoinIds.clear();
        cachedPortfolioHoldings.clear();
        portfolioHoldings.setValue(new ArrayList<>());
        portfolioAssets.setValue(new ArrayList<>());
    }

    private void handleWatchlistSessionExpired() {
        authSessionManager.clearSession();
        resetWatchlistInMemory();
        resetPortfolioInMemory();
        sessionExpiredEvent.setValue(true);
        statusMessage.setValue("Phiên đăng nhập đã hết hạn, vui lòng đăng nhập lại");
    }

    public void toggleWatchlist(@NonNull String coinId,
                                @NonNull String coinSymbol,
                                @NonNull String coinName,
                                @Nullable String coinImage,
                                @Nullable WatchlistActionCallback callback) {
        String safeId = coinId.trim();
        String safeSymbol = coinSymbol.trim().toUpperCase(Locale.US);
        String safeName = coinName.trim().isEmpty() ? safeSymbol : coinName.trim();
        String safeImage = coinImage != null ? coinImage.trim() : "";

        if (safeId.isEmpty() || !authSessionManager.isLoggedIn()) {
            return;
        }
        if (!pendingWatchlistCoinIds.add(safeId)) {
            return; // Đang xử lý request trước đó cho chính coin này
        }

        boolean currentlySaved = isInWatchlist(safeId);
        List<WatchlistItem> snapshot = new ArrayList<>(cachedWatchlistItems);

        if (currentlySaved) {
            // Optimistic Remove
            for (int i = cachedWatchlistItems.size() - 1; i >= 0; i--) {
                if (safeId.equals(cachedWatchlistItems.get(i).getCoinId())) {
                    cachedWatchlistItems.remove(i);
                }
            }
            publishWatchlistState();

            watchlistRepository.removeFromWatchlist(safeId, new WatchlistRepository.MutationCallback() {
                @Override
                public void onSuccess() {
                    pendingWatchlistCoinIds.remove(safeId);
                    if (callback != null) {
                        callback.onResult(false, "Đã xóa " + safeSymbol + " khỏi Watchlist");
                    }
                }

                @Override
                public void onSessionExpired() {
                    pendingWatchlistCoinIds.remove(safeId);
                    handleWatchlistSessionExpired();
                }

                @Override
                public void onError(@NonNull String message) {
                    pendingWatchlistCoinIds.remove(safeId);
                    // Rollback về trạng thái cũ
                    cachedWatchlistItems.clear();
                    cachedWatchlistItems.addAll(snapshot);
                    publishWatchlistState();
                    if (callback != null) {
                        callback.onResult(true, message);
                    }
                }
            });
        } else {
            // Optimistic Add
            WatchlistItem newItem = new WatchlistItem(safeId, safeSymbol, safeName, safeImage, "");
            cachedWatchlistItems.add(0, newItem);
            isWatchlistLoaded = true;
            publishWatchlistState();

            watchlistRepository.addToWatchlist(newItem, new WatchlistRepository.MutationCallback() {
                @Override
                public void onSuccess() {
                    pendingWatchlistCoinIds.remove(safeId);
                    fetchMissingWatchlistMarketData();
                    if (callback != null) {
                        callback.onResult(true, "Đã thêm " + safeSymbol + " vào Watchlist");
                    }
                }

                @Override
                public void onSessionExpired() {
                    pendingWatchlistCoinIds.remove(safeId);
                    handleWatchlistSessionExpired();
                }

                @Override
                public void onError(@NonNull String message) {
                    pendingWatchlistCoinIds.remove(safeId);
                    // Rollback về trạng thái cũ
                    cachedWatchlistItems.clear();
                    cachedWatchlistItems.addAll(snapshot);
                    publishWatchlistState();
                    if (callback != null) {
                        callback.onResult(false, message);
                    }
                }
            });
        }
    }

    public void removeFromWatchlist(@NonNull String coinId,
                                    @NonNull String coinSymbol,
                                    @Nullable WatchlistActionCallback callback) {
        if (!isInWatchlist(coinId)) return;
        toggleWatchlist(coinId, coinSymbol, coinSymbol, "", callback);
    }

    private void publishWatchlistState() {
        List<WatchlistItem> copy = new ArrayList<>(cachedWatchlistItems);
        Set<String> idSet = new HashSet<>(copy.size());
        for (WatchlistItem item : copy) {
            idSet.add(item.getCoinId());
        }
        watchlistItems.setValue(copy);
        watchlistCoinIds.setValue(idSet);
        rebuildWatchlistCryptoCoins();
    }

    private void rebuildWatchlistCryptoCoins() {
        if (cachedWatchlistItems.isEmpty()) {
            watchlistCoins.setValue(new ArrayList<>());
            return;
        }

        Map<String, CryptoCoin> marketById = new HashMap<>();
        Map<String, CryptoCoin> marketBySymbol = new HashMap<>();
        for (CryptoCoin c : accumulatedCoins) {
            if (c.getId() != null) marketById.put(c.getId(), c);
            if (c.getSymbol() != null) {
                String sym = c.getSymbol().toUpperCase(Locale.US);
                if (!marketBySymbol.containsKey(sym)) {
                    marketBySymbol.put(sym, c);
                }
            }
        }

        List<CryptoCoin> resolved = new ArrayList<>(cachedWatchlistItems.size());
        for (WatchlistItem item : cachedWatchlistItems) {
            CryptoCoin found = marketById.get(item.getCoinId());
            if (found == null) {
                found = extraWatchlistMarketCoins.get(item.getCoinId());
            }
            if (found == null && item.getCoinId().startsWith("sym:")) {
                found = marketBySymbol.get(item.getCoinSymbol());
            }
            if (found != null) {
                resolved.add(found);
            } else {
                resolved.add(item.toFallbackCryptoCoin());
            }
        }
        watchlistCoins.setValue(resolved);
    }

    /**
     * Chỉ gọi 1 request gộp getCoinsByIds cho những coin trong Watchlist / Portfolio chưa có trong RAM
     * (ví dụ coin user tìm qua Remote Search nằm ngoài Top 100), tránh tốn quota CoinGecko.
     */
    private void fetchMissingWatchlistMarketData() {
        if (cachedWatchlistItems.isEmpty() && cachedPortfolioHoldings.isEmpty()) return;

        long now = System.currentTimeMillis();
        if (now - lastExtraCoinsFetchMs < 5000L) return;

        Set<String> needed = new HashSet<>();
        for (WatchlistItem item : cachedWatchlistItems) {
            String id = item.getCoinId();
            if (id.isEmpty() || id.startsWith("sym:")) continue;
            if (!loadedCoinIds.contains(id) && !extraWatchlistMarketCoins.containsKey(id)) {
                needed.add(id);
            }
        }
        for (PortfolioHolding h : cachedPortfolioHoldings) {
            String id = h.getCoinId();
            if (id.isEmpty() || id.startsWith("sym:")) continue;
            if (!loadedCoinIds.contains(id) && !extraWatchlistMarketCoins.containsKey(id)) {
                needed.add(id);
            }
        }

        if (needed.isEmpty()) return;

        StringBuilder missingIds = new StringBuilder();
        for (String id : needed) {
            if (missingIds.length() > 0) missingIds.append(",");
            missingIds.append(id);
        }

        lastExtraCoinsFetchMs = now;
        if (activeExtraWatchlistCall != null) {
            activeExtraWatchlistCall.cancel();
        }
        ApiService apiService = RetrofitClient.getClient().create(ApiService.class);
        activeExtraWatchlistCall = apiService.getCoinsByIds("usd", missingIds.toString(), "market_cap_desc", false);
        activeExtraWatchlistCall.enqueue(new Callback<List<CryptoCoin>>() {
            @Override
            public void onResponse(@NonNull Call<List<CryptoCoin>> call, @NonNull Response<List<CryptoCoin>> response) {
                if (call.isCanceled()) return;
                if (response.isSuccessful() && response.body() != null) {
                    for (CryptoCoin coin : response.body()) {
                        if (coin.getId() != null) {
                            extraWatchlistMarketCoins.put(coin.getId(), coin);
                        }
                    }
                    rebuildWatchlistCryptoCoins();
                    rebuildPortfolioAssets();
                }
            }

            @Override
            public void onFailure(@NonNull Call<List<CryptoCoin>> call, @NonNull Throwable t) {
                if (!call.isCanceled()) {
                    Log.w(TAG, "Không thể tải thêm giá cho Watchlist/Portfolio ngoài Top 100: " + t.getMessage());
                }
            }
        });
    }

    // ==================== PORTFOLIO (DANH MỤC ĐẦU TƯ) ====================

    public LiveData<List<PortfolioHolding>> getPortfolioHoldings() {
        return portfolioHoldings;
    }

    public LiveData<List<PortfolioAsset>> getPortfolioAssets() {
        return portfolioAssets;
    }

    public LiveData<Boolean> getIsPortfolioLoading() {
        return isPortfolioLoading;
    }

    @Nullable
    public PortfolioHolding findPortfolioHolding(@Nullable String coinId) {
        if (coinId == null || coinId.trim().isEmpty()) return null;
        String target = coinId.trim();
        for (PortfolioHolding h : cachedPortfolioHoldings) {
            if (target.equals(h.getCoinId())) return h;
        }
        return null;
    }

    public void syncPortfolioIfLoggedIn(boolean forceRefresh) {
        if (!authSessionManager.isLoggedIn()) {
            resetPortfolioInMemory();
            return;
        }
        if (isPortfolioLoaded && !forceRefresh) {
            return;
        }
        if (Boolean.TRUE.equals(isPortfolioLoading.getValue())) {
            return;
        }

        isPortfolioLoading.setValue(true);
        portfolioRepository.fetchHoldings(new PortfolioRepository.FetchCallback() {
            @Override
            public void onSuccess(@NonNull List<PortfolioHolding> holdings) {
                isPortfolioLoading.setValue(false);
                isPortfolioLoaded = true;
                cachedPortfolioHoldings.clear();
                cachedPortfolioHoldings.addAll(holdings);
                publishPortfolioState();
                fetchMissingWatchlistMarketData();
            }

            @Override
            public void onSessionExpired() {
                isPortfolioLoading.setValue(false);
                handleWatchlistSessionExpired();
            }

            @Override
            public void onError(@NonNull String message) {
                isPortfolioLoading.setValue(false);
                Log.w(TAG, "Fetch portfolio error: " + message);
                statusMessage.setValue(message);
            }
        });
    }

    public void cacheExternalMarketCoin(@Nullable CryptoCoin coin) {
        if (coin != null && coin.getId() != null && !coin.getId().isEmpty()) {
            extraWatchlistMarketCoins.put(coin.getId(), coin);
        }
    }

    public void savePortfolioHolding(@NonNull String coinId,
                                     @NonNull String coinSymbol,
                                     @NonNull String coinName,
                                     @Nullable String coinImage,
                                     double quantity,
                                     double avgBuyPrice,
                                     boolean isDirectUpdate,
                                     @Nullable PortfolioActionCallback callback) {
        String safeId = coinId.trim();
        String safeSymbol = coinSymbol.trim().toUpperCase(Locale.US);
        String safeName = coinName.trim().isEmpty() ? safeSymbol : coinName.trim();
        String safeImage = coinImage != null ? coinImage.trim() : "";

        if (safeId.isEmpty() || quantity <= 0 || avgBuyPrice < 0 || !authSessionManager.isLoggedIn()) {
            if (callback != null) callback.onResult(false, "Dữ liệu không hợp lệ");
            return;
        }
        if (!pendingPortfolioCoinIds.add(safeId)) {
            return;
        }

        List<PortfolioHolding> snapshot = new ArrayList<>(cachedPortfolioHoldings);
        PortfolioHolding existing = findPortfolioHolding(safeId);
        PortfolioHolding updated = new PortfolioHolding(
                safeId, safeSymbol, safeName, safeImage,
                quantity, avgBuyPrice,
                existing != null ? existing.getCreatedAt() : "",
                ""
        );

        // Optimistic update
        for (int i = cachedPortfolioHoldings.size() - 1; i >= 0; i--) {
            if (safeId.equals(cachedPortfolioHoldings.get(i).getCoinId())) {
                cachedPortfolioHoldings.remove(i);
            }
        }
        cachedPortfolioHoldings.add(0, updated);
        isPortfolioLoaded = true;
        publishPortfolioState();

        PortfolioRepository.MutationCallback repoCb = new PortfolioRepository.MutationCallback() {
            @Override
            public void onSuccess() {
                pendingPortfolioCoinIds.remove(safeId);
                fetchMissingWatchlistMarketData();
                if (callback != null) {
                    String msg = (existing != null)
                            ? ("Đã cập nhật " + safeSymbol + " trong Danh mục")
                            : ("Đã thêm " + safeSymbol + " vào Danh mục");
                    callback.onResult(true, msg);
                }
            }

            @Override
            public void onSessionExpired() {
                pendingPortfolioCoinIds.remove(safeId);
                handleWatchlistSessionExpired();
                if (callback != null) callback.onResult(false, null);
            }

            @Override
            public void onError(@NonNull String message) {
                pendingPortfolioCoinIds.remove(safeId);
                cachedPortfolioHoldings.clear();
                cachedPortfolioHoldings.addAll(snapshot);
                publishPortfolioState();
                if (callback != null) callback.onResult(false, message);
            }
        };

        if (isDirectUpdate && existing != null) {
            portfolioRepository.updateHolding(safeId, quantity, avgBuyPrice, repoCb);
        } else {
            portfolioRepository.upsertHolding(updated, repoCb);
        }
    }

    public void buyMorePortfolioHolding(@NonNull String coinId,
                                        @NonNull String coinSymbol,
                                        @NonNull String coinName,
                                        @Nullable String coinImage,
                                        double addQuantity,
                                        double buyPrice,
                                        @Nullable PortfolioActionCallback callback) {
        if (addQuantity <= 0 || buyPrice < 0) {
            if (callback != null) callback.onResult(false, "Số lượng và giá mua không hợp lệ");
            return;
        }
        PortfolioHolding existing = findPortfolioHolding(coinId);
        if (existing == null) {
            savePortfolioHolding(coinId, coinSymbol, coinName, coinImage, addQuantity, buyPrice, false, callback);
            return;
        }
        double newQty = existing.getQuantity() + addQuantity;
        double newAvg = ((existing.getQuantity() * existing.getAvgBuyPrice()) + (addQuantity * buyPrice)) / newQty;
        savePortfolioHolding(coinId, coinSymbol, coinName, coinImage, newQty, newAvg, true, callback);
    }

    public void deletePortfolioHolding(@NonNull String coinId,
                                       @NonNull String coinSymbol,
                                       @Nullable PortfolioActionCallback callback) {
        String safeId = coinId.trim();
        String safeSymbol = coinSymbol.trim().toUpperCase(Locale.US);
        if (safeId.isEmpty() || !authSessionManager.isLoggedIn()) return;
        if (!pendingPortfolioCoinIds.add(safeId)) return;

        List<PortfolioHolding> snapshot = new ArrayList<>(cachedPortfolioHoldings);
        for (int i = cachedPortfolioHoldings.size() - 1; i >= 0; i--) {
            if (safeId.equals(cachedPortfolioHoldings.get(i).getCoinId())) {
                cachedPortfolioHoldings.remove(i);
            }
        }
        publishPortfolioState();

        portfolioRepository.deleteHolding(safeId, new PortfolioRepository.MutationCallback() {
            @Override
            public void onSuccess() {
                pendingPortfolioCoinIds.remove(safeId);
                if (callback != null) {
                    callback.onResult(true, "Đã xóa " + safeSymbol + " khỏi Danh mục");
                }
            }

            @Override
            public void onSessionExpired() {
                pendingPortfolioCoinIds.remove(safeId);
                handleWatchlistSessionExpired();
                if (callback != null) callback.onResult(false, null);
            }

            @Override
            public void onError(@NonNull String message) {
                pendingPortfolioCoinIds.remove(safeId);
                cachedPortfolioHoldings.clear();
                cachedPortfolioHoldings.addAll(snapshot);
                publishPortfolioState();
                if (callback != null) callback.onResult(false, message);
            }
        });
    }

    private void publishPortfolioState() {
        portfolioHoldings.setValue(new ArrayList<>(cachedPortfolioHoldings));
        rebuildPortfolioAssets();
    }

    private void rebuildPortfolioAssets() {
        if (cachedPortfolioHoldings.isEmpty()) {
            portfolioAssets.setValue(new ArrayList<>());
            return;
        }

        Map<String, CryptoCoin> marketById = new HashMap<>();
        Map<String, CryptoCoin> marketBySymbol = new HashMap<>();
        for (CryptoCoin c : accumulatedCoins) {
            if (c.getId() != null) marketById.put(c.getId(), c);
            if (c.getSymbol() != null) {
                String sym = c.getSymbol().toUpperCase(Locale.US);
                if (!marketBySymbol.containsKey(sym)) {
                    marketBySymbol.put(sym, c);
                }
            }
        }

        List<PortfolioAsset> resolved = new ArrayList<>(cachedPortfolioHoldings.size());
        for (PortfolioHolding h : cachedPortfolioHoldings) {
            CryptoCoin found = marketById.get(h.getCoinId());
            if (found == null) {
                found = extraWatchlistMarketCoins.get(h.getCoinId());
            }
            if (found == null) {
                found = marketBySymbol.get(h.getCoinSymbol());
            }
            resolved.add(new PortfolioAsset(h, found));
        }

        // Sắp xếp giảm dần theo giá trị hiện tại ($)
        java.util.Collections.sort(resolved, (a, b) -> Double.compare(b.getCurrentValue(), a.getCurrentValue()));
        portfolioAssets.setValue(resolved);
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        cancelRemoteSearch();
        if (activeExtraWatchlistCall != null) {
            activeExtraWatchlistCall.cancel();
        }
        watchlistRepository.shutdown();
        portfolioRepository.shutdown();
    }
}
