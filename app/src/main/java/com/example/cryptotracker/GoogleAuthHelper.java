package com.example.cryptotracker;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;
import android.util.Log;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.browser.customtabs.CustomTabColorSchemeParams;
import androidx.browser.customtabs.CustomTabsIntent;
import org.json.JSONObject;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * Xử lý đăng nhập / đăng ký bằng Google thông qua Supabase OAuth 2.0 PKCE + Chrome Custom Tabs.
 * Deep Link callback: cryptotracker://login-callback
 */
public final class GoogleAuthHelper {

    private static final String TAG = "GoogleAuthHelper";
    public static final String REDIRECT_SCHEME = "cryptotracker";
    public static final String REDIRECT_HOST = "login-callback";
    public static final String REDIRECT_URL = REDIRECT_SCHEME + "://" + REDIRECT_HOST;

    private static final String PREFS_OAUTH = "GoogleOAuthPrefs";
    private static final String KEY_CODE_VERIFIER = "pkce_code_verifier";

    private static final MediaType JSON_MEDIA_TYPE =
            MediaType.parse("application/json; charset=utf-8");

    public interface AuthCallback {
        void onSuccess(@NonNull String email);
        void onError(@NonNull String message);
    }

    private GoogleAuthHelper() {}

    /**
     * Khởi chạy luồng "Tiếp tục với Google" qua Chrome Custom Tabs (PKCE S256).
     */
    public static void startGoogleSignIn(@NonNull Context context) {
        try {
            String codeVerifier = generateCodeVerifier();
            String codeChallenge = generateCodeChallenge(codeVerifier);

            SharedPreferences prefs = context.getApplicationContext()
                    .getSharedPreferences(PREFS_OAUTH, Context.MODE_PRIVATE);
            prefs.edit().putString(KEY_CODE_VERIFIER, codeVerifier).apply();

            Uri authUri = Uri.parse(ApiConfig.SUPABASE_URL + "/auth/v1/authorize")
                    .buildUpon()
                    .appendQueryParameter("provider", "google")
                    .appendQueryParameter("redirect_to", REDIRECT_URL)
                    .appendQueryParameter("code_challenge", codeChallenge)
                    .appendQueryParameter("code_challenge_method", "S256")
                    .appendQueryParameter("prompt", "select_account")
                    .build();

            CustomTabColorSchemeParams colorParams = new CustomTabColorSchemeParams.Builder()
                    .setToolbarColor(Color.WHITE)
                    .build();
            CustomTabsIntent customTabsIntent = new CustomTabsIntent.Builder()
                    .setDefaultColorSchemeParams(colorParams)
                    .setShowTitle(true)
                    .build();

            try {
                customTabsIntent.launchUrl(context, authUri);
            } catch (Exception e) {
                Intent fallback = new Intent(Intent.ACTION_VIEW, authUri);
                fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(fallback);
            }
        } catch (Exception e) {
            Log.e(TAG, "Failed to launch Google OAuth: " + e.getMessage());
        }
    }

    public static boolean isOAuthCallbackIntent(@Nullable Intent intent) {
        if (intent == null || intent.getData() == null) return false;
        Uri data = intent.getData();
        return REDIRECT_SCHEME.equalsIgnoreCase(data.getScheme())
                && REDIRECT_HOST.equalsIgnoreCase(data.getHost());
    }

    /**
     * Xử lý Deep Link trả về từ Supabase OAuth (hỗ trợ chuẩn PKCE ?code=... và fallback #access_token=...).
     */
    public static void handleOAuthCallback(@NonNull Context context,
                                           @NonNull Intent intent,
                                           @NonNull AuthSessionManager sessionManager,
                                           @NonNull AuthCallback callback) {
        Uri data = intent.getData();
        if (data == null) return;

        Handler mainHandler = new Handler(Looper.getMainLooper());

        String error = data.getQueryParameter("error");
        String errorDesc = data.getQueryParameter("error_description");
        if (error != null && !error.isEmpty()) {
            String msg = (errorDesc != null && !errorDesc.isEmpty()) ? errorDesc : error;
            mainHandler.post(() -> callback.onError("Đăng nhập Google thất bại: " + msg));
            return;
        }

        // 1. Luồng PKCE chuẩn (?code=...)
        String authCode = data.getQueryParameter("code");
        if (authCode != null && !authCode.isEmpty()) {
            SharedPreferences prefs = context.getApplicationContext()
                    .getSharedPreferences(PREFS_OAUTH, Context.MODE_PRIVATE);
            String codeVerifier = prefs.getString(KEY_CODE_VERIFIER, null);
            prefs.edit().remove(KEY_CODE_VERIFIER).apply();

            if (codeVerifier == null || codeVerifier.isEmpty()) {
                mainHandler.post(() -> callback.onError("Phiên xác thực Google đã hết hạn, vui lòng thử lại."));
                return;
            }
            exchangePkceCode(authCode, codeVerifier, sessionManager, mainHandler, callback);
            return;
        }

        // 2. Fallback implicit fragment (#access_token=...&refresh_token=...)
        String fragment = data.getFragment();
        if (fragment != null && !fragment.isEmpty()) {
            Uri parsedFragment = Uri.parse("https://dummy.local/?" + fragment);
            String fragErr = parsedFragment.getQueryParameter("error_description");
            if (fragErr != null && !fragErr.isEmpty()) {
                mainHandler.post(() -> callback.onError("Đăng nhập Google thất bại: " + fragErr));
                return;
            }
            String accessToken = parsedFragment.getQueryParameter("access_token");
            String refreshToken = parsedFragment.getQueryParameter("refresh_token");
            if (accessToken != null && !accessToken.isEmpty()) {
                fetchUserAndSaveSession(accessToken, refreshToken, sessionManager, mainHandler, callback);
                return;
            }
        }

        mainHandler.post(() -> callback.onError("Không nhận được mã xác thực từ Google."));
    }

    private static void exchangePkceCode(@NonNull String authCode,
                                         @NonNull String codeVerifier,
                                         @NonNull AuthSessionManager sessionManager,
                                         @NonNull Handler mainHandler,
                                         @NonNull AuthCallback callback) {
        try {
            JSONObject bodyJson = new JSONObject();
            bodyJson.put("auth_code", authCode);
            bodyJson.put("code_verifier", codeVerifier);

            RequestBody body = RequestBody.create(JSON_MEDIA_TYPE, bodyJson.toString());
            Request request = new Request.Builder()
                    .url(ApiConfig.SUPABASE_URL + "/auth/v1/token?grant_type=pkce")
                    .addHeader("apikey", ApiConfig.SUPABASE_KEY)
                    .addHeader("Authorization", "Bearer " + ApiConfig.SUPABASE_KEY)
                    .post(body)
                    .build();

            OkHttpClient client = RetrofitClient.getSharedHttpClient();
            client.newCall(request).enqueue(new Callback() {
                @Override
                public void onFailure(@NonNull Call call, @NonNull IOException e) {
                    mainHandler.post(() -> callback.onError("Lỗi mạng khi xác thực Google: " + e.getMessage()));
                }

                @Override
                public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                    String resStr = response.body() != null ? response.body().string() : "";
                    if (!response.isSuccessful() || resStr.isEmpty()) {
                        String msg = parseErrorMessage(resStr, "Xác thực Google thất bại (HTTP " + response.code() + ")");
                        mainHandler.post(() -> callback.onError(msg));
                        return;
                    }
                    try {
                        JSONObject json = new JSONObject(resStr);
                        String accessToken = json.optString("access_token", "");
                        String refreshToken = json.optString("refresh_token", "");
                        JSONObject userObj = json.optJSONObject("user");
                        String email = userObj != null ? userObj.optString("email", "") : "";
                        String userId = userObj != null ? userObj.optString("id", "") : "";

                        if (accessToken.isEmpty() || email.isEmpty()) {
                            mainHandler.post(() -> callback.onError("Không đọc được thông tin tài khoản Google."));
                            return;
                        }
                        sessionManager.saveSession(accessToken, refreshToken, email, userId);
                        mainHandler.post(() -> callback.onSuccess(email));
                    } catch (Exception e) {
                        mainHandler.post(() -> callback.onError("Lỗi xử lý dữ liệu Google: " + e.getMessage()));
                    }
                }
            });
        } catch (Exception e) {
            mainHandler.post(() -> callback.onError("Lỗi khởi tạo yêu cầu Google: " + e.getMessage()));
        }
    }

    private static void fetchUserAndSaveSession(@NonNull String accessToken,
                                                @Nullable String refreshToken,
                                                @NonNull AuthSessionManager sessionManager,
                                                @NonNull Handler mainHandler,
                                                @NonNull AuthCallback callback) {
        Request request = new Request.Builder()
                .url(ApiConfig.SUPABASE_URL + "/auth/v1/user")
                .addHeader("apikey", ApiConfig.SUPABASE_KEY)
                .addHeader("Authorization", "Bearer " + accessToken)
                .get()
                .build();

        RetrofitClient.getSharedHttpClient().newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                mainHandler.post(() -> callback.onError("Lỗi mạng khi lấy thông tin tài khoản Google."));
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                String resStr = response.body() != null ? response.body().string() : "";
                if (!response.isSuccessful() || resStr.isEmpty()) {
                    mainHandler.post(() -> callback.onError("Không lấy được thông tin tài khoản Google."));
                    return;
                }
                try {
                    JSONObject userObj = new JSONObject(resStr);
                    String email = userObj.optString("email", "");
                    String userId = userObj.optString("id", "");
                    if (email.isEmpty()) {
                        mainHandler.post(() -> callback.onError("Tài khoản Google không có địa chỉ email."));
                        return;
                    }
                    sessionManager.saveSession(accessToken, refreshToken, email, userId);
                    mainHandler.post(() -> callback.onSuccess(email));
                } catch (Exception e) {
                    mainHandler.post(() -> callback.onError("Lỗi đọc tài khoản Google."));
                }
            }
        });
    }

    @NonNull
    private static String generateCodeVerifier() {
        byte[] bytes = new byte[48];
        new SecureRandom().nextBytes(bytes);
        return Base64.encodeToString(bytes, Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING);
    }

    @NonNull
    private static String generateCodeChallenge(@NonNull String codeVerifier) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        byte[] hashed = digest.digest(codeVerifier.getBytes(StandardCharsets.US_ASCII));
        return Base64.encodeToString(hashed, Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING);
    }

    @NonNull
    private static String parseErrorMessage(@NonNull String rawBody, @NonNull String fallback) {
        try {
            if (!rawBody.isEmpty()) {
                JSONObject json = new JSONObject(rawBody);
                String msg = json.optString("msg",
                        json.optString("error_description",
                                json.optString("message", "")));
                if (!msg.isEmpty()) return msg;
            }
        } catch (Exception ignored) {
        }
        return fallback;
    }
}
