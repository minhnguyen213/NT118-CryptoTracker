package com.example.cryptotracker;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import org.json.JSONObject;
import java.io.IOException;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * Quản lý phiên đăng nhập Supabase Auth (AuthPrefs) tập trung cho toàn app:
 * - Lưu access_token, refresh_token, user_email, user_id
 * - Hỗ trợ tự động làm mới JWT (refresh_token) an toàn đa luồng khi gặp HTTP 401
 */
public class AuthSessionManager {

    private static final String TAG = "AuthSessionManager";
    public static final String PREFS_NAME = "AuthPrefs";
    private static final String KEY_ACCESS_TOKEN = "access_token";
    private static final String KEY_REFRESH_TOKEN = "refresh_token";
    private static final String KEY_USER_EMAIL = "user_email";
    private static final String KEY_USER_ID = "user_id";

    private static final MediaType JSON_MEDIA_TYPE =
            MediaType.parse("application/json; charset=utf-8");

    private static final Object REFRESH_LOCK = new Object();

    public enum RefreshResult {
        REFRESHED,
        SESSION_EXPIRED,
        NETWORK_ERROR
    }

    private final SharedPreferences prefs;

    public AuthSessionManager(@NonNull Context context) {
        this.prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public boolean isLoggedIn() {
        String token = getAccessToken();
        String email = getUserEmail();
        return token != null && !token.isEmpty() && email != null && !email.isEmpty();
    }

    @Nullable
    public String getAccessToken() {
        return prefs.getString(KEY_ACCESS_TOKEN, null);
    }

    @Nullable
    public String getRefreshToken() {
        return prefs.getString(KEY_REFRESH_TOKEN, null);
    }

    @Nullable
    public String getUserEmail() {
        return prefs.getString(KEY_USER_EMAIL, null);
    }

    @Nullable
    public String getUserId() {
        return prefs.getString(KEY_USER_ID, null);
    }

    public void saveSession(@NonNull String accessToken,
                            @Nullable String refreshToken,
                            @NonNull String email,
                            @Nullable String userId) {
        synchronized (REFRESH_LOCK) {
            SharedPreferences.Editor editor = prefs.edit()
                    .putString(KEY_ACCESS_TOKEN, accessToken)
                    .putString(KEY_USER_EMAIL, email)
                    .putString(KEY_USER_ID, userId != null ? userId : "");
            if (refreshToken != null && !refreshToken.isEmpty()) {
                editor.putString(KEY_REFRESH_TOKEN, refreshToken);
            } else {
                editor.remove(KEY_REFRESH_TOKEN);
            }
            editor.apply();
        }
    }

    public void clearSession() {
        synchronized (REFRESH_LOCK) {
            prefs.edit().clear().apply();
        }
    }

    /**
     * Gọi đồng bộ trên background thread để đổi refresh_token lấy access_token mới khi gặp 401.
     * Dùng REFRESH_LOCK chống nhiều request gọi refresh song song làm vô hiệu hóa token của nhau.
     */
    @NonNull
    public RefreshResult refreshAccessTokenSync(@Nullable String failedAccessToken) {
        synchronized (REFRESH_LOCK) {
            String currentAccessToken = getAccessToken();
            if (currentAccessToken != null && !currentAccessToken.isEmpty()
                    && failedAccessToken != null
                    && !currentAccessToken.equals(failedAccessToken)) {
                return RefreshResult.REFRESHED;
            }

            String refreshToken = getRefreshToken();
            if (refreshToken == null || refreshToken.isEmpty()) {
                clearSession();
                return RefreshResult.SESSION_EXPIRED;
            }

            try {
                JSONObject jsonBody = new JSONObject();
                jsonBody.put("refresh_token", refreshToken);

                RequestBody body = RequestBody.create(JSON_MEDIA_TYPE, jsonBody.toString());
                Request request = new Request.Builder()
                        .url(ApiConfig.SUPABASE_URL + "/auth/v1/token?grant_type=refresh_token")
                        .addHeader("apikey", ApiConfig.SUPABASE_KEY)
                        .addHeader("Authorization", "Bearer " + ApiConfig.SUPABASE_KEY)
                        .post(body)
                        .build();

                OkHttpClient client = RetrofitClient.getSharedHttpClient();
                try (Response response = client.newCall(request).execute()) {
                    String responseData = response.body() != null ? response.body().string() : "";
                    if (response.isSuccessful() && !responseData.isEmpty()) {
                        JSONObject jsonRes = new JSONObject(responseData);
                        String newAccess = jsonRes.optString("access_token", "");
                        String newRefresh = jsonRes.optString("refresh_token", refreshToken);
                        if (newAccess.isEmpty()) {
                            clearSession();
                            return RefreshResult.SESSION_EXPIRED;
                        }

                        String email = getUserEmail() != null ? getUserEmail() : "";
                        String userId = getUserId() != null ? getUserId() : "";
                        JSONObject userObj = jsonRes.optJSONObject("user");
                        if (userObj != null) {
                            String resEmail = userObj.optString("email", "");
                            String resId = userObj.optString("id", "");
                            if (!resEmail.isEmpty()) email = resEmail;
                            if (!resId.isEmpty()) userId = resId;
                        }

                        saveSession(newAccess, newRefresh, email, userId);
                        return RefreshResult.REFRESHED;
                    }

                    int code = response.code();
                    Log.w(TAG, "Refresh token failed HTTP " + code);
                    if (code == 400 || code == 401 || code == 403) {
                        clearSession();
                        return RefreshResult.SESSION_EXPIRED;
                    }
                    return RefreshResult.NETWORK_ERROR;
                }
            } catch (IOException e) {
                Log.w(TAG, "Network error while refreshing token: " + e.getMessage());
                return RefreshResult.NETWORK_ERROR;
            } catch (Exception e) {
                Log.e(TAG, "Unexpected refresh token error: " + e.getMessage());
                return RefreshResult.NETWORK_ERROR;
            }
        }
    }
}
