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
 * Gọi trực tiếp Supabase PostgREST (/rest/v1/portfolio_holdings) đầy đủ CRUD (GET/POST/PATCH/DELETE)
 * qua OkHttp 3.x dùng chung, tự động refresh access_token 1 lần khi gặp HTTP 401.
 */
public class PortfolioRepository {

    private static final String TAG = "PortfolioRepository";
    private static final MediaType JSON_MEDIA_TYPE =
            MediaType.parse("application/json; charset=utf-8");

    public interface FetchCallback {
        void onSuccess(@NonNull List<PortfolioHolding> holdings);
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

    private interface SuccessHandler {
        void onSuccess(int code, @NonNull String responseBody);
    }

    private interface ErrorHandler {
        void onError(@NonNull String message);
    }

    private final AuthSessionManager sessionManager;
    private final OkHttpClient httpClient;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    public PortfolioRepository(@NonNull AuthSessionManager sessionManager) {
        this.sessionManager = sessionManager;
        this.httpClient = RetrofitClient.getSharedHttpClient();
    }

    public void fetchHoldings(@NonNull FetchCallback callback) {
        executor.execute(() -> {
            String url = ApiConfig.SUPABASE_URL
                    + "/rest/v1/portfolio_holdings?select=coin_id,coin_symbol,coin_name,coin_image,quantity,avg_buy_price,created_at,updated_at&order=updated_at.desc";

            executeAuthenticated(
                    token -> new Request.Builder()
                            .url(url)
                            .addHeader("apikey", ApiConfig.SUPABASE_KEY)
                            .addHeader("Authorization", "Bearer " + token)
                            .addHeader("Accept", "application/json")
                            .get()
                            .build(),
                    (code, body) -> {
                        try {
                            JSONArray arr = new JSONArray(body.isEmpty() ? "[]" : body);
                            List<PortfolioHolding> list = new ArrayList<>(arr.length());
                            for (int i = 0; i < arr.length(); i++) {
                                JSONObject obj = arr.getJSONObject(i);
                                String coinId = obj.optString("coin_id", "");
                                String coinSymbol = obj.optString("coin_symbol", "");
                                String coinName = obj.optString("coin_name", coinSymbol);
                                String coinImage = obj.optString("coin_image", "");
                                double qty = obj.optDouble("quantity", 0.0);
                                double avgPrice = obj.optDouble("avg_buy_price", 0.0);
                                String createdAt = obj.optString("created_at", "");
                                String updatedAt = obj.optString("updated_at", "");
                                if (!coinId.isEmpty() && qty > 0) {
                                    list.add(new PortfolioHolding(
                                            coinId, coinSymbol, coinName, coinImage,
                                            qty, Math.max(0.0, avgPrice), createdAt, updatedAt
                                    ));
                                }
                            }
                            mainHandler.post(() -> callback.onSuccess(list));
                        } catch (Exception e) {
                            Log.e(TAG, "Parse portfolio JSON failed: " + e.getMessage());
                            mainHandler.post(() -> callback.onError("Lỗi đọc dữ liệu Danh mục"));
                        }
                    },
                    () -> mainHandler.post(callback::onSessionExpired),
                    msg -> mainHandler.post(() -> callback.onError(msg))
            );
        });
    }

    /**
     * Thêm mới hoặc ghi đè (UPSERT theo unique user_id, coin_id).
     */
    public void upsertHolding(@NonNull PortfolioHolding holding, @NonNull MutationCallback callback) {
        executor.execute(() -> {
            String url = ApiConfig.SUPABASE_URL
                    + "/rest/v1/portfolio_holdings?on_conflict=user_id,coin_id";
            String userId = sessionManager.getUserId();

            executeAuthenticated(
                    token -> {
                        JSONObject json = new JSONObject();
                        if (userId != null && !userId.isEmpty()) {
                            json.put("user_id", userId);
                        }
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
                    },
                    (code, body) -> mainHandler.post(callback::onSuccess),
                    () -> mainHandler.post(callback::onSessionExpired),
                    msg -> mainHandler.post(() -> callback.onError(msg))
            );
        });
    }

    /**
     * Cập nhật số lượng & giá mua trung bình (PATCH).
     */
    public void updateHolding(@NonNull String coinId,
                              double quantity,
                              double avgBuyPrice,
                              @NonNull MutationCallback callback) {
        executor.execute(() -> {
            String userId = sessionManager.getUserId();
            StringBuilder urlBuilder = new StringBuilder(ApiConfig.SUPABASE_URL)
                    .append("/rest/v1/portfolio_holdings?coin_id=eq.")
                    .append(Uri.encode(coinId));
            if (userId != null && !userId.isEmpty()) {
                urlBuilder.append("&user_id=eq.").append(Uri.encode(userId));
            }
            final String url = urlBuilder.toString();

            executeAuthenticated(
                    token -> {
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
                    },
                    (code, body) -> mainHandler.post(callback::onSuccess),
                    () -> mainHandler.post(callback::onSessionExpired),
                    msg -> mainHandler.post(() -> callback.onError(msg))
            );
        });
    }

    /**
     * Xóa tài sản khỏi danh mục (DELETE).
     */
    public void deleteHolding(@NonNull String coinId, @NonNull MutationCallback callback) {
        executor.execute(() -> {
            String userId = sessionManager.getUserId();
            StringBuilder urlBuilder = new StringBuilder(ApiConfig.SUPABASE_URL)
                    .append("/rest/v1/portfolio_holdings?coin_id=eq.")
                    .append(Uri.encode(coinId));
            if (userId != null && !userId.isEmpty()) {
                urlBuilder.append("&user_id=eq.").append(Uri.encode(userId));
            }
            final String url = urlBuilder.toString();

            executeAuthenticated(
                    token -> new Request.Builder()
                            .url(url)
                            .addHeader("apikey", ApiConfig.SUPABASE_KEY)
                            .addHeader("Authorization", "Bearer " + token)
                            .addHeader("Prefer", "return=minimal")
                            .delete()
                            .build(),
                    (code, body) -> mainHandler.post(callback::onSuccess),
                    () -> mainHandler.post(callback::onSessionExpired),
                    msg -> mainHandler.post(() -> callback.onError(msg))
            );
        });
    }

    private void executeAuthenticated(@NonNull RequestFactory factory,
                                      @NonNull SuccessHandler onSuccess,
                                      @NonNull Runnable onSessionExpired,
                                      @NonNull ErrorHandler onError) {
        String token = sessionManager.getAccessToken();
        if (token == null || token.isEmpty()) {
            onSessionExpired.run();
            return;
        }

        try {
            Request firstReq = factory.build(token);
            try (Response firstRes = httpClient.newCall(firstReq).execute()) {
                int code = firstRes.code();
                String body = firstRes.body() != null ? firstRes.body().string() : "";

                if (firstRes.isSuccessful()) {
                    onSuccess.onSuccess(code, body);
                    return;
                }

                if (code == 401) {
                    AuthSessionManager.RefreshResult refreshResult =
                            sessionManager.refreshAccessTokenSync(token);
                    if (refreshResult == AuthSessionManager.RefreshResult.REFRESHED) {
                        String newToken = sessionManager.getAccessToken();
                        if (newToken == null || newToken.isEmpty()) {
                            onSessionExpired.run();
                            return;
                        }
                        Request retryReq = factory.build(newToken);
                        try (Response retryRes = httpClient.newCall(retryReq).execute()) {
                            int retryCode = retryRes.code();
                            String retryBody = retryRes.body() != null ? retryRes.body().string() : "";
                            if (retryRes.isSuccessful()) {
                                onSuccess.onSuccess(retryCode, retryBody);
                            } else if (retryCode == 401) {
                                sessionManager.clearSession();
                                onSessionExpired.run();
                            } else {
                                onError.onError(extractSupabaseError(retryCode, retryBody));
                            }
                        }
                        return;
                    } else if (refreshResult == AuthSessionManager.RefreshResult.SESSION_EXPIRED) {
                        onSessionExpired.run();
                        return;
                    } else {
                        onError.onError("Lỗi kết nối mạng, vui lòng thử lại");
                        return;
                    }
                }

                onError.onError(extractSupabaseError(code, body));
            }
        } catch (IOException e) {
            Log.w(TAG, "Portfolio network error: " + e.getMessage());
            onError.onError("Lỗi kết nối mạng, vui lòng thử lại");
        } catch (Exception e) {
            Log.e(TAG, "Portfolio request error: " + e.getMessage());
            onError.onError("Không thể đồng bộ Danh mục lúc này");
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
