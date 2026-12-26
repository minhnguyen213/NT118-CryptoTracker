package com.example.cryptotracker;

import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import androidx.annotation.NonNull;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.IOException;
import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * Gọi trực tiếp Supabase PostgREST cho hệ thống Đa danh mục & Lịch sử giao dịch:
 * - public.portfolios
 * - public.portfolio_holdings (FK portfolio_id -> portfolios.id ON DELETE CASCADE)
 * - public.portfolio_transactions (FK portfolio_id -> portfolios.id ON DELETE CASCADE)
 * Dùng chung RetrofitClient.getSharedHttpClient() (OkHttp 3.x), tự refresh token 1 lần khi gặp HTTP 401.
 */
public class PortfolioRepository {

    private static final String TAG = "PortfolioRepository";
    private static final MediaType JSON_MEDIA_TYPE =
            MediaType.parse("application/json; charset=utf-8");

    public static class FullPortfolioSnapshot {
        public final List<Portfolio> portfolios;
        public final List<PortfolioHolding> holdings;
        public final List<PortfolioTransaction> transactions;

        public FullPortfolioSnapshot(@NonNull List<Portfolio> portfolios,
                                     @NonNull List<PortfolioHolding> holdings,
                                     @NonNull List<PortfolioTransaction> transactions) {
            this.portfolios = portfolios;
            this.holdings = holdings;
            this.transactions = transactions;
        }
    }

    public interface FullSyncCallback {
        void onSuccess(@NonNull FullPortfolioSnapshot snapshot);
        void onSessionExpired();
        void onError(@NonNull String message);
    }

    public interface PortfolioCreatedCallback {
        void onSuccess(@NonNull Portfolio created);
        void onSessionExpired();
        void onError(@NonNull String message);
    }

    public interface TransactionCreatedCallback {
        void onSuccess(@NonNull PortfolioTransaction created);
        void onSessionExpired();
        void onError(@NonNull String message);
    }

    public interface MutationCallback {
        void onSuccess();
        void onSessionExpired();
        void onError(@NonNull String message);
    }

    private interface RequestFactory {
        Request build(@NonNull String accessToken) throws Exception;
    }

    private static class HttpCallResult {
        final boolean success;
        final boolean sessionExpired;
        final String body;
        final String errorMessage;

        private HttpCallResult(boolean success, boolean sessionExpired, String body, String errorMessage) {
            this.success = success;
            this.sessionExpired = sessionExpired;
            this.body = body;
            this.errorMessage = errorMessage;
        }

        static HttpCallResult ok(String body) {
            return new HttpCallResult(true, false, body, null);
        }

        static HttpCallResult expired() {
            return new HttpCallResult(false, true, "", null);
        }

        static HttpCallResult error(String msg) {
            return new HttpCallResult(false, false, "", msg);
        }
    }

    private final AuthSessionManager sessionManager;
    private final OkHttpClient httpClient;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    public PortfolioRepository(@NonNull AuthSessionManager sessionManager) {
        this.sessionManager = sessionManager;
        this.httpClient = RetrofitClient.getSharedHttpClient();
    }

    /**
     * Đồng bộ toàn bộ 3 bảng: portfolios -> tự tạo "Danh mục chính" nếu user chưa có -> holdings -> transactions.
     */
    public void fetchAll(@NonNull FullSyncCallback callback) {
        executor.execute(() -> {
            // 1. Tải danh sách portfolios
            String portfoliosUrl = ApiConfig.SUPABASE_URL
                    + "/rest/v1/portfolios?select=id,name,description,is_default,created_at,updated_at&order=is_default.desc,created_at.asc";
            HttpCallResult pRes = executeAuthenticatedSync(token -> new Request.Builder()
                    .url(portfoliosUrl)
                    .addHeader("apikey", ApiConfig.SUPABASE_KEY)
                    .addHeader("Authorization", "Bearer " + token)
                    .addHeader("Accept", "application/json")
                    .get()
                    .build());

            if (pRes.sessionExpired) {
                mainHandler.post(callback::onSessionExpired);
                return;
            }
            if (!pRes.success) {
                mainHandler.post(() -> callback.onError(pRes.errorMessage));
                return;
            }

            List<Portfolio> portfolios = parsePortfolios(pRes.body);

            // Tự động khởi tạo "Danh mục chính" nếu tài khoản chưa có danh mục nào
            if (portfolios.isEmpty()) {
                HttpCallResult createRes = createPortfolioInternal("Danh mục chính", "Danh mục đầu tư mặc định", true);
                if (createRes.sessionExpired) {
                    mainHandler.post(callback::onSessionExpired);
                    return;
                }
                if (createRes.success) {
                    List<Portfolio> createdList = parsePortfolios(createRes.body);
                    portfolios.addAll(createdList);
                } else {
                    mainHandler.post(() -> callback.onError(createRes.errorMessage));
                    return;
                }
            }

            // 2. Tải danh sách portfolio_holdings
            String holdingsUrl = ApiConfig.SUPABASE_URL
                    + "/rest/v1/portfolio_holdings?select=portfolio_id,coin_id,coin_symbol,coin_name,coin_image,quantity,avg_buy_price,created_at,updated_at&order=updated_at.desc";
            HttpCallResult hRes = executeAuthenticatedSync(token -> new Request.Builder()
                    .url(holdingsUrl)
                    .addHeader("apikey", ApiConfig.SUPABASE_KEY)
                    .addHeader("Authorization", "Bearer " + token)
                    .addHeader("Accept", "application/json")
                    .get()
                    .build());

            if (hRes.sessionExpired) {
                mainHandler.post(callback::onSessionExpired);
                return;
            }
            if (!hRes.success) {
                mainHandler.post(() -> callback.onError(hRes.errorMessage));
                return;
            }

            List<PortfolioHolding> holdings = parseHoldings(hRes.body);

            // 3. Tải lịch sử giao dịch (tối đa 150 giao dịch gần nhất để nhẹ RAM/mạng)
            String txUrl = ApiConfig.SUPABASE_URL
                    + "/rest/v1/portfolio_transactions?select=id,portfolio_id,coin_id,coin_symbol,coin_name,coin_image,tx_type,quantity,price_usd,total_usd,realized_pnl_usd,note,transacted_at&order=transacted_at.desc&limit=150";
            HttpCallResult tRes = executeAuthenticatedSync(token -> new Request.Builder()
                    .url(txUrl)
                    .addHeader("apikey", ApiConfig.SUPABASE_KEY)
                    .addHeader("Authorization", "Bearer " + token)
                    .addHeader("Accept", "application/json")
                    .get()
                    .build());

            if (tRes.sessionExpired) {
                mainHandler.post(callback::onSessionExpired);
                return;
            }
            if (!tRes.success) {
                mainHandler.post(() -> callback.onError(tRes.errorMessage));
                return;
            }

            List<PortfolioTransaction> transactions = parseTransactions(tRes.body);
            FullPortfolioSnapshot snapshot = new FullPortfolioSnapshot(portfolios, holdings, transactions);
            mainHandler.post(() -> callback.onSuccess(snapshot));
        });
    }

    // ==================== PORTFOLIOS CRUD ====================

    public void createPortfolio(@NonNull String name,
                                @NonNull String description,
                                boolean isDefault,
                                @NonNull PortfolioCreatedCallback callback) {
        executor.execute(() -> {
            HttpCallResult res = createPortfolioInternal(name, description, isDefault);
            if (res.sessionExpired) {
                mainHandler.post(callback::onSessionExpired);
                return;
            }
            if (!res.success) {
                mainHandler.post(() -> callback.onError(res.errorMessage));
                return;
            }
            List<Portfolio> created = parsePortfolios(res.body);
            if (created.isEmpty()) {
                mainHandler.post(() -> callback.onError("Không đọc được thông tin danh mục vừa tạo"));
                return;
            }
            Portfolio item = created.get(0);
            mainHandler.post(() -> callback.onSuccess(item));
        });
    }

    private HttpCallResult createPortfolioInternal(String name, String description, boolean isDefault) {
        String url = ApiConfig.SUPABASE_URL + "/rest/v1/portfolios";
        String userId = sessionManager.getUserId();
        return executeAuthenticatedSync(token -> {
            JSONObject json = new JSONObject();
            if (userId != null && !userId.isEmpty()) {
                json.put("user_id", userId);
            }
            json.put("name", name.trim());
            json.put("description", description.trim());
            json.put("is_default", isDefault);
            json.put("updated_at", nowIsoUtc());

            RequestBody body = RequestBody.create(JSON_MEDIA_TYPE, json.toString());
            return new Request.Builder()
                    .url(url)
                    .addHeader("apikey", ApiConfig.SUPABASE_KEY)
                    .addHeader("Authorization", "Bearer " + token)
                    .addHeader("Prefer", "return=representation")
                    .post(body)
                    .build();
        });
    }

    public void renamePortfolio(long portfolioId,
                                @NonNull String newName,
                                @NonNull String newDescription,
                                @NonNull MutationCallback callback) {
        executor.execute(() -> {
            String url = ApiConfig.SUPABASE_URL + "/rest/v1/portfolios?id=eq." + portfolioId;
            HttpCallResult res = executeAuthenticatedSync(token -> {
                JSONObject json = new JSONObject();
                json.put("name", newName.trim());
                json.put("description", newDescription.trim());
                json.put("updated_at", nowIsoUtc());

                RequestBody body = RequestBody.create(JSON_MEDIA_TYPE, json.toString());
                return new Request.Builder()
                        .url(url)
                        .addHeader("apikey", ApiConfig.SUPABASE_KEY)
                        .addHeader("Authorization", "Bearer " + token)
                        .addHeader("Prefer", "return=minimal")
                        .patch(body)
                        .build();
            });
            dispatchMutationResult(res, callback);
        });
    }

    public void deletePortfolio(long portfolioId, @NonNull MutationCallback callback) {
        executor.execute(() -> {
            String url = ApiConfig.SUPABASE_URL + "/rest/v1/portfolios?id=eq." + portfolioId;
            HttpCallResult res = executeAuthenticatedSync(token -> new Request.Builder()
                    .url(url)
                    .addHeader("apikey", ApiConfig.SUPABASE_KEY)
                    .addHeader("Authorization", "Bearer " + token)
                    .addHeader("Prefer", "return=minimal")
                    .delete()
                    .build());
            dispatchMutationResult(res, callback);
        });
    }

    // ==================== HOLDINGS CRUD ====================

    public void upsertHolding(@NonNull PortfolioHolding holding, @NonNull MutationCallback callback) {
        executor.execute(() -> {
            HttpCallResult res = upsertHoldingInternal(holding);
            dispatchMutationResult(res, callback);
        });
    }

    private HttpCallResult upsertHoldingInternal(@NonNull PortfolioHolding holding) {
        String url = ApiConfig.SUPABASE_URL
                + "/rest/v1/portfolio_holdings?on_conflict=portfolio_id,coin_id";
        String userId = sessionManager.getUserId();

        return executeAuthenticatedSync(token -> {
            JSONObject json = new JSONObject();
            if (userId != null && !userId.isEmpty()) {
                json.put("user_id", userId);
            }
            json.put("portfolio_id", holding.getPortfolioId());
            json.put("coin_id", holding.getCoinId());
            json.put("coin_symbol", holding.getCoinSymbol());
            json.put("coin_name", holding.getCoinName());
            json.put("coin_image", holding.getCoinImage());
            json.put("quantity", formatNumeric(holding.getQuantity()));
            json.put("avg_buy_price", formatNumeric(holding.getAvgBuyPrice()));
            json.put("updated_at", nowIsoUtc());

            RequestBody body = RequestBody.create(JSON_MEDIA_TYPE, json.toString());
            return new Request.Builder()
                    .url(url)
                    .addHeader("apikey", ApiConfig.SUPABASE_KEY)
                    .addHeader("Authorization", "Bearer " + token)
                    .addHeader("Prefer", "return=minimal,resolution=merge-duplicates")
                    .post(body)
                    .build();
        });
    }

    public void updateHolding(long portfolioId,
                              @NonNull String coinId,
                              double quantity,
                              double avgBuyPrice,
                              @NonNull MutationCallback callback) {
        executor.execute(() -> {
            HttpCallResult res = updateHoldingInternal(portfolioId, coinId, quantity, avgBuyPrice);
            dispatchMutationResult(res, callback);
        });
    }

    private HttpCallResult updateHoldingInternal(long portfolioId, String coinId, double quantity, double avgBuyPrice) {
        String url = ApiConfig.SUPABASE_URL
                + "/rest/v1/portfolio_holdings?portfolio_id=eq." + portfolioId
                + "&coin_id=eq." + Uri.encode(coinId);

        return executeAuthenticatedSync(token -> {
            JSONObject json = new JSONObject();
            json.put("quantity", formatNumeric(quantity));
            json.put("avg_buy_price", formatNumeric(avgBuyPrice));
            json.put("updated_at", nowIsoUtc());

            RequestBody body = RequestBody.create(JSON_MEDIA_TYPE, json.toString());
            return new Request.Builder()
                    .url(url)
                    .addHeader("apikey", ApiConfig.SUPABASE_KEY)
                    .addHeader("Authorization", "Bearer " + token)
                    .addHeader("Prefer", "return=minimal")
                    .patch(body)
                    .build();
        });
    }

    public void deleteHolding(long portfolioId, @NonNull String coinId, @NonNull MutationCallback callback) {
        executor.execute(() -> {
            HttpCallResult res = deleteHoldingInternal(portfolioId, coinId);
            dispatchMutationResult(res, callback);
        });
    }

    private HttpCallResult deleteHoldingInternal(long portfolioId, String coinId) {
        String url = ApiConfig.SUPABASE_URL
                + "/rest/v1/portfolio_holdings?portfolio_id=eq." + portfolioId
                + "&coin_id=eq." + Uri.encode(coinId);

        return executeAuthenticatedSync(token -> new Request.Builder()
                .url(url)
                .addHeader("apikey", ApiConfig.SUPABASE_KEY)
                .addHeader("Authorization", "Bearer " + token)
                .addHeader("Prefer", "return=minimal")
                .delete()
                .build());
    }

    // ==================== ATOMIC BUY / SELL + TRANSACTION LOG ====================

    /**
     * Thực thi tuần tự trên cùng 1 worker thread:
     * 1) Cập nhật/Thêm/Xóa bản ghi trong portfolio_holdings
     * 2) Ghi bản ghi BUY hoặc SELL vào portfolio_transactions
     */
    public void recordTradeAndSyncHolding(@NonNull PortfolioHolding resultingHolding,
                                          boolean deleteHoldingBecauseSoldAll,
                                          boolean isExistingHolding,
                                          @NonNull PortfolioTransaction txToInsert,
                                          @NonNull TransactionCreatedCallback callback) {
        executor.execute(() -> {
            HttpCallResult holdingRes;
            if (deleteHoldingBecauseSoldAll) {
                holdingRes = deleteHoldingInternal(resultingHolding.getPortfolioId(), resultingHolding.getCoinId());
            } else if (isExistingHolding) {
                holdingRes = updateHoldingInternal(
                        resultingHolding.getPortfolioId(),
                        resultingHolding.getCoinId(),
                        resultingHolding.getQuantity(),
                        resultingHolding.getAvgBuyPrice()
                );
            } else {
                holdingRes = upsertHoldingInternal(resultingHolding);
            }

            if (holdingRes.sessionExpired) {
                mainHandler.post(callback::onSessionExpired);
                return;
            }
            if (!holdingRes.success) {
                mainHandler.post(() -> callback.onError(holdingRes.errorMessage));
                return;
            }

            HttpCallResult txRes = insertTransactionInternal(txToInsert);
            if (txRes.sessionExpired) {
                mainHandler.post(callback::onSessionExpired);
                return;
            }
            if (!txRes.success) {
                mainHandler.post(() -> callback.onError(txRes.errorMessage));
                return;
            }

            List<PortfolioTransaction> parsed = parseTransactions(txRes.body);
            PortfolioTransaction savedTx = parsed.isEmpty() ? txToInsert : parsed.get(0);
            mainHandler.post(() -> callback.onSuccess(savedTx));
        });
    }

    private HttpCallResult insertTransactionInternal(@NonNull PortfolioTransaction tx) {
        String url = ApiConfig.SUPABASE_URL + "/rest/v1/portfolio_transactions";
        String userId = sessionManager.getUserId();

        return executeAuthenticatedSync(token -> {
            JSONObject json = new JSONObject();
            if (userId != null && !userId.isEmpty()) {
                json.put("user_id", userId);
            }
            json.put("portfolio_id", tx.getPortfolioId());
            json.put("coin_id", tx.getCoinId());
            json.put("coin_symbol", tx.getCoinSymbol());
            json.put("coin_name", tx.getCoinName());
            json.put("coin_image", tx.getCoinImage());
            json.put("tx_type", tx.getTxType());
            json.put("quantity", formatNumeric(tx.getQuantity()));
            json.put("price_usd", formatNumeric(tx.getPriceUsd()));
            json.put("total_usd", formatNumeric(tx.getTotalUsd()));
            json.put("realized_pnl_usd", formatNumeric(tx.getRealizedPnlUsd()));
            json.put("note", tx.getNote());
            json.put("transacted_at", nowIsoUtc());

            RequestBody body = RequestBody.create(JSON_MEDIA_TYPE, json.toString());
            return new Request.Builder()
                    .url(url)
                    .addHeader("apikey", ApiConfig.SUPABASE_KEY)
                    .addHeader("Authorization", "Bearer " + token)
                    .addHeader("Prefer", "return=representation")
                    .post(body)
                    .build();
        });
    }

    public void deleteTransaction(long txId, @NonNull MutationCallback callback) {
        executor.execute(() -> {
            String url = ApiConfig.SUPABASE_URL + "/rest/v1/portfolio_transactions?id=eq." + txId;
            HttpCallResult res = executeAuthenticatedSync(token -> new Request.Builder()
                    .url(url)
                    .addHeader("apikey", ApiConfig.SUPABASE_KEY)
                    .addHeader("Authorization", "Bearer " + token)
                    .addHeader("Prefer", "return=minimal")
                    .delete()
                    .build());
            dispatchMutationResult(res, callback);
        });
    }

    // ==================== PARSING & AUTH EXECUTION ====================

    private List<Portfolio> parsePortfolios(String body) {
        List<Portfolio> list = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(body == null || body.isEmpty() ? "[]" : body);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject obj = arr.getJSONObject(i);
                long id = obj.optLong("id", -1L);
                String name = obj.optString("name", "Danh mục chính");
                String desc = obj.optString("description", "");
                boolean isDef = obj.optBoolean("is_default", false);
                String created = obj.optString("created_at", "");
                String updated = obj.optString("updated_at", "");
                if (id > 0) {
                    list.add(new Portfolio(id, name, desc, isDef, created, updated));
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Parse portfolios failed: " + e.getMessage());
        }
        return list;
    }

    private List<PortfolioHolding> parseHoldings(String body) {
        List<PortfolioHolding> list = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(body == null || body.isEmpty() ? "[]" : body);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject obj = arr.getJSONObject(i);
                long portfolioId = obj.optLong("portfolio_id", -1L);
                String coinId = obj.optString("coin_id", "");
                String coinSymbol = obj.optString("coin_symbol", "");
                String coinName = obj.optString("coin_name", coinSymbol);
                String coinImage = obj.optString("coin_image", "");
                double qty = obj.optDouble("quantity", 0.0);
                double avgPrice = obj.optDouble("avg_buy_price", 0.0);
                String createdAt = obj.optString("created_at", "");
                String updatedAt = obj.optString("updated_at", "");
                if (portfolioId > 0 && !coinId.isEmpty() && qty > 0) {
                    list.add(new PortfolioHolding(
                            portfolioId, coinId, coinSymbol, coinName, coinImage,
                            qty, Math.max(0.0, avgPrice), createdAt, updatedAt
                    ));
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Parse holdings failed: " + e.getMessage());
        }
        return list;
    }

    private List<PortfolioTransaction> parseTransactions(String body) {
        List<PortfolioTransaction> list = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(body == null || body.isEmpty() ? "[]" : body);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject obj = arr.getJSONObject(i);
                long id = obj.optLong("id", 0L);
                long portfolioId = obj.optLong("portfolio_id", -1L);
                String coinId = obj.optString("coin_id", "");
                String coinSymbol = obj.optString("coin_symbol", "");
                String coinName = obj.optString("coin_name", coinSymbol);
                String coinImage = obj.optString("coin_image", "");
                String txType = obj.optString("tx_type", PortfolioTransaction.TYPE_BUY);
                double qty = obj.optDouble("quantity", 0.0);
                double price = obj.optDouble("price_usd", 0.0);
                double total = obj.optDouble("total_usd", qty * price);
                double realized = obj.optDouble("realized_pnl_usd", 0.0);
                String note = obj.optString("note", "");
                String transactedAt = obj.optString("transacted_at", "");
                if (portfolioId > 0 && !coinId.isEmpty() && qty > 0) {
                    list.add(new PortfolioTransaction(
                            id, portfolioId, coinId, coinSymbol, coinName, coinImage,
                            txType, qty, price, total, realized, note, transactedAt
                    ));
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Parse transactions failed: " + e.getMessage());
        }
        return list;
    }

    private void dispatchMutationResult(HttpCallResult res, MutationCallback callback) {
        if (res.sessionExpired) {
            mainHandler.post(callback::onSessionExpired);
        } else if (res.success) {
            mainHandler.post(callback::onSuccess);
        } else {
            mainHandler.post(() -> callback.onError(res.errorMessage));
        }
    }

    private HttpCallResult executeAuthenticatedSync(@NonNull RequestFactory factory) {
        String token = sessionManager.getAccessToken();
        if (token == null || token.isEmpty()) {
            return HttpCallResult.expired();
        }

        try {
            Request firstReq = factory.build(token);
            try (Response firstRes = httpClient.newCall(firstReq).execute()) {
                int code = firstRes.code();
                String body = firstRes.body() != null ? firstRes.body().string() : "";

                if (firstRes.isSuccessful()) {
                    return HttpCallResult.ok(body);
                }

                if (code == 401) {
                    AuthSessionManager.RefreshResult refreshResult =
                            sessionManager.refreshAccessTokenSync(token);
                    if (refreshResult == AuthSessionManager.RefreshResult.REFRESHED) {
                        String newToken = sessionManager.getAccessToken();
                        if (newToken == null || newToken.isEmpty()) {
                            return HttpCallResult.expired();
                        }
                        Request retryReq = factory.build(newToken);
                        try (Response retryRes = httpClient.newCall(retryReq).execute()) {
                            int retryCode = retryRes.code();
                            String retryBody = retryRes.body() != null ? retryRes.body().string() : "";
                            if (retryRes.isSuccessful()) {
                                return HttpCallResult.ok(retryBody);
                            } else if (retryCode == 401) {
                                sessionManager.clearSession();
                                return HttpCallResult.expired();
                            } else {
                                return HttpCallResult.error(extractSupabaseError(retryCode, retryBody));
                            }
                        }
                    } else if (refreshResult == AuthSessionManager.RefreshResult.SESSION_EXPIRED) {
                        return HttpCallResult.expired();
                    } else {
                        return HttpCallResult.error("Lỗi kết nối mạng, vui lòng thử lại");
                    }
                }

                return HttpCallResult.error(extractSupabaseError(code, body));
            }
        } catch (IOException e) {
            Log.w(TAG, "Portfolio network error: " + e.getMessage());
            return HttpCallResult.error("Lỗi kết nối mạng, vui lòng thử lại");
        } catch (Exception e) {
            Log.e(TAG, "Portfolio request error: " + e.getMessage());
            return HttpCallResult.error("Không thể đồng bộ Danh mục lúc này");
        }
    }

    private String formatNumeric(double value) {
        if (Double.isNaN(value) || Double.isInfinite(value)) return "0";
        return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
    }

    private String nowIsoUtc() {
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US);
        sdf.setTimeZone(TimeZone.getTimeZone("UTC"));
        return sdf.format(new Date());
    }

    @NonNull
    private String extractSupabaseError(int code, @NonNull String body) {
        try {
            if (!body.isEmpty()) {
                JSONObject err = new JSONObject(body);
                String msg = err.optString("message", err.optString("msg", ""));
                if (!msg.isEmpty()) {
                    return "Lỗi máy chủ (" + code + "): " + msg;
                }
            }
        } catch (Exception ignored) {}
        return "Không thể đồng bộ Danh mục (HTTP " + code + ")";
    }

    public void shutdown() {
        executor.shutdownNow();
    }
}
