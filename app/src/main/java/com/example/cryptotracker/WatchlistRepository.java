package com.example.cryptotracker;

import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import androidx.annotation.NonNull;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * Gọi trực tiếp Supabase PostgREST (/rest/v1/watchlist) qua OkHttp 3.x dùng chung,
 * có tự động làm mới access_token 1 lần nếu gặp HTTP 401.
 */
public class WatchlistRepository {

    private static final String TAG = "WatchlistRepository";
    private static final MediaType JSON_MEDIA_TYPE =
            MediaType.parse("application/json; charset=utf-8");

    public interface FetchCallback {
        void onSuccess(@NonNull List<WatchlistItem> items);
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

    private final AuthSessionManager sessionManager;
    private final OkHttpClient httpClient;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    public WatchlistRepository(@NonNull AuthSessionManager sessionManager) {
        this.sessionManager = sessionManager;
        this.httpClient = RetrofitClient.getSharedHttpClient();
    }

    public void fetchWatchlist(@NonNull FetchCallback callback) {
        executor.execute(() -> {
            String url = ApiConfig.SUPABASE_URL
                    + "/rest/v1/watchlist?select=coin_id,coin_symbol,coin_name,coin_image,created_at&order=created_at.desc";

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
                            List<WatchlistItem> items = new ArrayList<>(arr.length());
                            for (int i = 0; i < arr.length(); i++) {
                                JSONObject obj = arr.getJSONObject(i);
                                String coinId = obj.optString("coin_id", "");
                                String coinSymbol = obj.optString("coin_symbol", "");
                                String coinName = obj.optString("coin_name", coinSymbol);
                                String coinImage = obj.optString("coin_image", "");
                                String createdAt = obj.optString("created_at", "");
                                if (!coinId.isEmpty()) {
                                    items.add(new WatchlistItem(coinId, coinSymbol, coinName, coinImage, createdAt));
                                }
                            }
                            mainHandler.post(() -> callback.onSuccess(items));
                        } catch (Exception e) {
                            Log.e(TAG, "Parse watchlist JSON failed: " + e.getMessage());
                            mainHandler.post(() -> callback.onError("Lỗi đọc dữ liệu Watchlist"));
                        }
                    },
                    () -> mainHandler.post(callback::onSessionExpired),
                    msg -> mainHandler.post(() -> callback.onError(msg))
            );
        });
    }

    public void addToWatchlist(@NonNull WatchlistItem item, @NonNull MutationCallback callback) {
        executor.execute(() -> {
            String url = ApiConfig.SUPABASE_URL + "/rest/v1/watchlist";
            String userId = sessionManager.getUserId();

            executeAuthenticated(
                    token -> {
                        JSONObject json = new JSONObject();
                        if (userId != null && !userId.isEmpty()) {
                            json.put("user_id", userId);
                        }
                        json.put("coin_id", item.getCoinId());
                        json.put("coin_symbol", item.getCoinSymbol());
                        json.put("coin_name", item.getCoinName());
                        json.put("coin_image", item.getCoinImage());

                        RequestBody body = RequestBody.create(JSON_MEDIA_TYPE, json.toString());
                        return new Request.Builder()
                                .url(url)
                                .addHeader("apikey", ApiConfig.SUPABASE_KEY)
                                .addHeader("Authorization", "Bearer " + token)
                                .addHeader("Prefer", "return=minimal,resolution=ignore-duplicates")
                                .post(body)
                                .build();
                    },
                    (code, body) -> mainHandler.post(callback::onSuccess),
                    () -> mainHandler.post(callback::onSessionExpired),
                    msg -> mainHandler.post(() -> callback.onError(msg))
            );
        });
    }

    public void removeFromWatchlist(@NonNull String coinId, @NonNull MutationCallback callback) {
        executor.execute(() -> {
            String userId = sessionManager.getUserId();
            StringBuilder urlBuilder = new StringBuilder(ApiConfig.SUPABASE_URL)
                    .append("/rest/v1/watchlist?coin_id=eq.")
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

    private interface SuccessHandler {
        void onSuccess(int code, @NonNull String responseBody);
    }

    private interface ErrorHandler {
        void onError(@NonNull String message);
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
            Log.w(TAG, "Watchlist network error: " + e.getMessage());
            onError.onError("Lỗi kết nối mạng, vui lòng thử lại");
        } catch (Exception e) {
            Log.e(TAG, "Watchlist request error: " + e.getMessage());
            onError.onError("Không thể đồng bộ Watchlist lúc này");
        }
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
        return "Không thể đồng bộ Watchlist (HTTP " + code + ")";
    }

    public void shutdown() {
        executor.shutdownNow();
    }
}
