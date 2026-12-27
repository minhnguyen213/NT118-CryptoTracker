package com.example.cryptotracker;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.graphics.Typeface;
import android.os.CountDownTimer;
import android.os.Handler;
import android.os.Looper;
import android.text.method.HideReturnsTransformationMethod;
import android.text.method.PasswordTransformationMethod;
import android.util.Patterns;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import org.json.JSONObject;
import java.io.IOException;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * Tiện ích Auth thống nhất chuẩn Coinglass:
 * - Bật/tắt xem mật khẩu đồng nhất (giữ nguyên con trỏ & font chữ)
 * - Một luồng duy nhất cho cả "Đổi mật khẩu" (khi đã đăng nhập, gồm cả tài khoản Google)
 *   và "Quên mật khẩu" (khi chưa đăng nhập) thông qua Email OTP:
 *   POST /auth/v1/recover -> POST /auth/v1/verify (type=recovery) -> PUT /auth/v1/user
 */
public final class AuthPasswordDialogs {

    private static final MediaType JSON_MEDIA_TYPE =
            MediaType.parse("application/json; charset=utf-8");

    private static final long OTP_COOLDOWN_MS = 60_000L;

    public interface OnPasswordResetListener {
        void onPasswordResetSuccess(@NonNull String email);
    }

    private AuthPasswordDialogs() {}

    public static boolean isContextValid(@Nullable Context context) {
        if (context == null) return false;
        Context c = context;
        while (c instanceof ContextWrapper) {
            if (c instanceof Activity) {
                Activity a = (Activity) c;
                return !a.isFinishing() && !a.isDestroyed();
            }
            c = ((ContextWrapper) c).getBaseContext();
        }
        return true;
    }

    /**
     * Gắn nút con mắt ẩn/hiện mật khẩu cho bất kỳ cặp (EditText, ImageView) nào.
     */
    public static void setupPasswordToggle(@NonNull EditText editText, @NonNull ImageView toggleButton) {
        final boolean[] visible = {false};
        toggleButton.setImageResource(R.drawable.ic_eye_open);
        toggleButton.setOnClickListener(v -> {
            visible[0] = !visible[0];
            int selection = editText.getSelectionEnd();
            if (visible[0]) {
                editText.setTransformationMethod(HideReturnsTransformationMethod.getInstance());
                toggleButton.setImageResource(R.drawable.ic_eye_off);
            } else {
                editText.setTransformationMethod(PasswordTransformationMethod.getInstance());
                toggleButton.setImageResource(R.drawable.ic_eye_open);
            }
            editText.setTypeface(Typeface.DEFAULT);
            if (selection >= 0 && selection <= editText.getText().length()) {
                editText.setSelection(selection);
            }
        });
    }

    /**
     * Mở form "Đổi mật khẩu" (từ Profile khi đã đăng nhập — tương thích cả user Email lẫn user Google).
     */
    public static void showChangePasswordDialog(@NonNull Context context,
                                                @NonNull AuthSessionManager sessionManager) {
        String userEmail = sessionManager.getUserEmail();
        if (userEmail == null || userEmail.trim().isEmpty()) {
            Toast.makeText(context, "Vui lòng đăng nhập lại để đổi mật khẩu", Toast.LENGTH_SHORT).show();
            return;
        }
        showEmailOtpPasswordDialog(
                context,
                "Đổi mật khẩu",
                "Nhận mã xác minh gửi về email của bạn để đặt mật khẩu mới (hỗ trợ cả tài khoản Google).",
                userEmail.trim(),
                true,
                sessionManager,
                null
        );
    }

    /**
     * Mở form "Quên mật khẩu" (từ màn hình Đăng nhập khi chưa đăng nhập).
     */
    public static void showForgotPasswordDialog(@NonNull Context context,
                                                @Nullable String prefillEmail,
                                                @Nullable OnPasswordResetListener listener) {
        showEmailOtpPasswordDialog(
                context,
                "Quên mật khẩu",
                "Nhập địa chỉ email đã đăng ký để nhận mã xác minh và đặt lại mật khẩu mới.",
                prefillEmail != null ? prefillEmail.trim() : "",
                false,
                null,
                listener
        );
    }

    private static void showEmailOtpPasswordDialog(@NonNull Context context,
                                                   @NonNull String title,
                                                   @NonNull String subtitle,
                                                   @NonNull String initialEmail,
                                                   boolean lockEmail,
                                                   @Nullable AuthSessionManager loggedInSessionManager,
                                                   @Nullable OnPasswordResetListener listener) {
        if (!isContextValid(context)) return;

        BottomSheetDialog dialog = new BottomSheetDialog(context);
        View view = LayoutInflater.from(context).inflate(R.layout.dialog_forgot_password, null);
        dialog.setContentView(view);

        TextView tvTitle = view.findViewById(R.id.tvResetTitle);
        TextView tvSubtitle = view.findViewById(R.id.tvResetSubtitle);
        ImageView btnClose = view.findViewById(R.id.btnCloseResetDialog);
        EditText etEmail = view.findViewById(R.id.etResetEmail);
        EditText etOtp = view.findViewById(R.id.etResetOtp);
        TextView btnGetOtp = view.findViewById(R.id.btnGetResetOtp);
        EditText etNewPass = view.findViewById(R.id.etResetNewPass);
        EditText etConfirmPass = view.findViewById(R.id.etResetConfirmPass);
        ImageView btnToggleNew = view.findViewById(R.id.btnToggleResetNewPass);
        ImageView btnToggleConfirm = view.findViewById(R.id.btnToggleResetConfirmPass);
        Button btnSubmit = view.findViewById(R.id.btnSubmitResetPassword);

        tvTitle.setText(title);
        tvSubtitle.setText(subtitle);
        if (!initialEmail.isEmpty()) {
            etEmail.setText(initialEmail);
        }
        if (lockEmail) {
            etEmail.setEnabled(false);
            etEmail.setFocusable(false);
            etEmail.setTextColor(ContextCompat.getColor(context, R.color.cg_text_secondary));
        }

        setupPasswordToggle(etNewPass, btnToggleNew);
        setupPasswordToggle(etConfirmPass, btnToggleConfirm);
        btnClose.setOnClickListener(v -> {
            if (isContextValid(context) && dialog.isShowing()) {
                dialog.dismiss();
            }
        });

        Handler mainHandler = new Handler(Looper.getMainLooper());
        OkHttpClient client = RetrofitClient.getSharedHttpClient();
        final Call[] activeOtpCall = {null};
        final Call[] activeSubmitCall = {null};
        final CountDownTimer[] cooldownTimer = {null};

        // Lưu phiên khôi phục đã verify để nếu PUT /user báo lỗi (vd trùng mật khẩu cũ) thì bấm lại không mất OTP
        final String[] verifiedKey = {""};
        final String[] verifiedTokenHolder = {"", "", "", ""}; // [accessToken, refreshToken, email, userId]

        dialog.setOnDismissListener(d -> {
            if (activeOtpCall[0] != null) {
                activeOtpCall[0].cancel();
                activeOtpCall[0] = null;
            }
            if (activeSubmitCall[0] != null) {
                activeSubmitCall[0].cancel();
                activeSubmitCall[0] = null;
            }
            if (cooldownTimer[0] != null) {
                cooldownTimer[0].cancel();
                cooldownTimer[0] = null;
            }
        });

        // 1. Nút nội tuyến "Nhận mã xác minh" -> POST /auth/v1/recover
        btnGetOtp.setOnClickListener(v -> {
            String email = etEmail.getText().toString().trim();
            if (email.isEmpty() || !Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                Toast.makeText(context, "Vui lòng nhập địa chỉ email hợp lệ", Toast.LENGTH_SHORT).show();
                return;
            }

            verifiedKey[0] = "";
            verifiedTokenHolder[0] = "";

            btnGetOtp.setEnabled(false);
            btnGetOtp.setText("Đang gửi...");
            btnGetOtp.setTextColor(ContextCompat.getColor(context, R.color.cg_text_secondary));

            try {
                JSONObject recoverJson = new JSONObject();
                recoverJson.put("email", email);

                RequestBody body = RequestBody.create(JSON_MEDIA_TYPE, recoverJson.toString());
                Request req = new Request.Builder()
                        .url(ApiConfig.SUPABASE_URL + "/auth/v1/recover")
                        .addHeader("apikey", ApiConfig.SUPABASE_KEY)
                        .addHeader("Authorization", "Bearer " + ApiConfig.SUPABASE_KEY)
                        .post(body)
                        .build();

                if (activeOtpCall[0] != null) activeOtpCall[0].cancel();
                activeOtpCall[0] = client.newCall(req);
                activeOtpCall[0].enqueue(new Callback() {
                    @Override
                    public void onFailure(@NonNull Call call, @NonNull IOException e) {
                        if (call.isCanceled()) return;
                        mainHandler.post(() -> {
                            if (!isContextValid(context) || !dialog.isShowing()) return;
                            restoreGetOtpButton(context, btnGetOtp);
                            Toast.makeText(context, "Lỗi mạng: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                        });
                    }

                    @Override
                    public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                        try (Response res = response) {
                            if (call.isCanceled()) return;
                            String resStr = res.body() != null ? res.body().string() : "";
                            final boolean ok = res.isSuccessful();
                            final int code = res.code();
                            mainHandler.post(() -> {
                                if (!isContextValid(context) || !dialog.isShowing()) return;
                                if (ok) {
                                    Toast.makeText(context,
                                            "Đã gửi mã xác minh về " + email + ". Kiểm tra hộp thư (hoặc Spam).",
                                            Toast.LENGTH_LONG).show();
                                    etOtp.requestFocus();
                                    startOtpCooldown(context, btnGetOtp, cooldownTimer);
                                } else {
                                    restoreGetOtpButton(context, btnGetOtp);
                                    String msg = parseSupabaseError(resStr, "Không thể gửi mã (HTTP " + code + ")");
                                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show();
                                }
                            });
                        }
                    }
                });
            } catch (Exception e) {
                restoreGetOtpButton(context, btnGetOtp);
                Toast.makeText(context, "Lỗi gửi yêu cầu: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            }
        });

        // 2. Nút "Đặt lại" -> POST /auth/v1/verify (type=recovery) -> PUT /auth/v1/user
        btnSubmit.setOnClickListener(v -> {
            String email = etEmail.getText().toString().trim();
            String otp = etOtp.getText().toString().trim();
            String newPass = etNewPass.getText().toString().trim();
            String confirmPass = etConfirmPass.getText().toString().trim();

            if (email.isEmpty() || !Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                Toast.makeText(context, "Vui lòng nhập địa chỉ email hợp lệ", Toast.LENGTH_SHORT).show();
                return;
            }
            if (otp.isEmpty()) {
                Toast.makeText(context, "Vui lòng nhập mã xác minh từ email", Toast.LENGTH_SHORT).show();
                return;
            }
            if (newPass.length() < 6) {
                Toast.makeText(context, "Mật khẩu mới phải có ít nhất 6 ký tự", Toast.LENGTH_SHORT).show();
                return;
            }
            if (!newPass.equals(confirmPass)) {
                Toast.makeText(context, "Mật khẩu xác nhận không khớp", Toast.LENGTH_SHORT).show();
                return;
            }

            btnSubmit.setEnabled(false);
            btnSubmit.setText("Đang xác minh...");

            String currentKey = email.toLowerCase() + "|" + otp;
            if (currentKey.equals(verifiedKey[0]) && !verifiedTokenHolder[0].isEmpty()) {
                updatePasswordWithToken(
                        context,
                        client,
                        mainHandler,
                        dialog,
                        activeSubmitCall,
                        verifiedTokenHolder[0],
                        verifiedTokenHolder[1],
                        verifiedTokenHolder[2],
                        verifiedTokenHolder[3],
                        newPass,
                        loggedInSessionManager,
                        btnSubmit,
                        listener
                );
                return;
            }

            try {
                JSONObject verifyJson = new JSONObject();
                verifyJson.put("email", email);
                verifyJson.put("token", otp);
                verifyJson.put("type", "recovery");

                RequestBody verifyBody = RequestBody.create(JSON_MEDIA_TYPE, verifyJson.toString());
                Request verifyReq = new Request.Builder()
                        .url(ApiConfig.SUPABASE_URL + "/auth/v1/verify")
                        .addHeader("apikey", ApiConfig.SUPABASE_KEY)
                        .addHeader("Authorization", "Bearer " + ApiConfig.SUPABASE_KEY)
                        .post(verifyBody)
                        .build();

                if (activeSubmitCall[0] != null) activeSubmitCall[0].cancel();
                activeSubmitCall[0] = client.newCall(verifyReq);
                activeSubmitCall[0].enqueue(new Callback() {
                    @Override
                    public void onFailure(@NonNull Call call, @NonNull IOException e) {
                        if (call.isCanceled()) return;
                        mainHandler.post(() -> {
                            if (!isContextValid(context) || !dialog.isShowing()) return;
                            btnSubmit.setEnabled(true);
                            btnSubmit.setText("Đặt lại");
                            Toast.makeText(context, "Lỗi mạng: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                        });
                    }

                    @Override
                    public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                        String verifyRes;
                        boolean ok;
                        try (Response res = response) {
                            if (call.isCanceled()) return;
                            ok = res.isSuccessful();
                            verifyRes = res.body() != null ? res.body().string() : "";
                        }
                        if (!ok || verifyRes.isEmpty()) {
                            String msg = parseSupabaseError(verifyRes, "Mã xác minh không đúng hoặc đã hết hạn");
                            mainHandler.post(() -> {
                                if (!isContextValid(context) || !dialog.isShowing()) return;
                                btnSubmit.setEnabled(true);
                                btnSubmit.setText("Đặt lại");
                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show();
                            });
                            return;
                        }

                        String recoveryAccessToken;
                        String recoveryRefreshToken;
                        String resolvedEmail = email;
                        String resolvedUserId = "";
                        try {
                            JSONObject json = new JSONObject(verifyRes);
                            recoveryAccessToken = json.optString("access_token", "");
                            recoveryRefreshToken = json.optString("refresh_token", "");
                            JSONObject userObj = json.optJSONObject("user");
                            if (userObj != null) {
                                String uEmail = userObj.optString("email", "");
                                String uId = userObj.optString("id", "");
                                if (!uEmail.isEmpty()) resolvedEmail = uEmail;
                                if (!uId.isEmpty()) resolvedUserId = uId;
                            }
                        } catch (Exception e) {
                            recoveryAccessToken = "";
                            recoveryRefreshToken = "";
                        }

                        if (recoveryAccessToken.isEmpty()) {
                            mainHandler.post(() -> {
                                if (!isContextValid(context) || !dialog.isShowing()) return;
                                btnSubmit.setEnabled(true);
                                btnSubmit.setText("Đặt lại");
                                Toast.makeText(context, "Không nhận được phiên xác thực khôi phục.", Toast.LENGTH_SHORT).show();
                            });
                            return;
                        }

                        verifiedKey[0] = currentKey;
                        verifiedTokenHolder[0] = recoveryAccessToken;
                        verifiedTokenHolder[1] = recoveryRefreshToken;
                        verifiedTokenHolder[2] = resolvedEmail;
                        verifiedTokenHolder[3] = resolvedUserId;

                        updatePasswordWithToken(
                                context,
                                client,
                                mainHandler,
                                dialog,
                                activeSubmitCall,
                                recoveryAccessToken,
                                recoveryRefreshToken,
                                resolvedEmail,
                                resolvedUserId,
                                newPass,
                                loggedInSessionManager,
                                btnSubmit,
                                listener
                        );
                    }
                });
            } catch (Exception e) {
                btnSubmit.setEnabled(true);
                btnSubmit.setText("Đặt lại");
                Toast.makeText(context, "Lỗi xử lý: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            }
        });

        dialog.show();
    }

    private static void updatePasswordWithToken(@NonNull Context context,
                                                @NonNull OkHttpClient client,
                                                @NonNull Handler mainHandler,
                                                @NonNull BottomSheetDialog dialog,
                                                @NonNull Call[] activeSubmitCall,
                                                @NonNull String accessToken,
                                                @NonNull String refreshToken,
                                                @NonNull String email,
                                                @NonNull String userId,
                                                @NonNull String newPass,
                                                @Nullable AuthSessionManager loggedInSessionManager,
                                                @NonNull Button btnSubmit,
                                                @Nullable OnPasswordResetListener listener) {
        try {
            JSONObject updateJson = new JSONObject();
            updateJson.put("password", newPass);

            RequestBody updateBody = RequestBody.create(JSON_MEDIA_TYPE, updateJson.toString());
            Request updateReq = new Request.Builder()
                    .url(ApiConfig.SUPABASE_URL + "/auth/v1/user")
                    .addHeader("apikey", ApiConfig.SUPABASE_KEY)
                    .addHeader("Authorization", "Bearer " + accessToken)
                    .put(updateBody)
                    .build();

            activeSubmitCall[0] = client.newCall(updateReq);
            activeSubmitCall[0].enqueue(new Callback() {
                @Override
                public void onFailure(@NonNull Call call, @NonNull IOException e) {
                    if (call.isCanceled()) return;
                    mainHandler.post(() -> {
                        if (!isContextValid(context) || !dialog.isShowing()) return;
                        btnSubmit.setEnabled(true);
                        btnSubmit.setText("Đặt lại");
                        Toast.makeText(context, "Lỗi mạng khi cập nhật mật khẩu: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                    });
                }

                @Override
                public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                    String resStr;
                    boolean ok;
                    int code;
                    try (Response res = response) {
                        if (call.isCanceled()) return;
                        ok = res.isSuccessful();
                        code = res.code();
                        resStr = res.body() != null ? res.body().string() : "";
                    }
                    if (ok) {
                        if (loggedInSessionManager != null && loggedInSessionManager.isLoggedIn()) {
                            String uid = !userId.isEmpty() ? userId : loggedInSessionManager.getUserId();
                            String rt = !refreshToken.isEmpty() ? refreshToken : loggedInSessionManager.getRefreshToken();
                            loggedInSessionManager.saveSession(accessToken, rt, email, uid);
                        }
                        mainHandler.post(() -> {
                            if (!isContextValid(context)) return;
                            if (dialog.isShowing()) dialog.dismiss();
                            String successMsg = (loggedInSessionManager != null)
                                    ? "Đổi mật khẩu thành công!"
                                    : "Đặt lại mật khẩu thành công! Bạn có thể đăng nhập ngay.";
                            Toast.makeText(context, successMsg, Toast.LENGTH_LONG).show();
                            if (listener != null) {
                                listener.onPasswordResetSuccess(email);
                            }
                        });
                    } else {
                        String msg = parseSupabaseError(resStr, "Không thể cập nhật mật khẩu (HTTP " + code + ")");
                        mainHandler.post(() -> {
                            if (!isContextValid(context) || !dialog.isShowing()) return;
                            btnSubmit.setEnabled(true);
                            btnSubmit.setText("Đặt lại");
                            Toast.makeText(context, msg, Toast.LENGTH_LONG).show();
                        });
                    }
                }
            });
        } catch (Exception e) {
            mainHandler.post(() -> {
                if (!isContextValid(context) || !dialog.isShowing()) return;
                btnSubmit.setEnabled(true);
                btnSubmit.setText("Đặt lại");
                Toast.makeText(context, "Lỗi hệ thống: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            });
        }
    }

    private static void startOtpCooldown(@NonNull Context context,
                                         @NonNull TextView btnGetOtp,
                                         @NonNull CountDownTimer[] holder) {
        if (holder[0] != null) holder[0].cancel();
        btnGetOtp.setEnabled(false);
        btnGetOtp.setTextColor(ContextCompat.getColor(context, R.color.cg_text_secondary));
        holder[0] = new CountDownTimer(OTP_COOLDOWN_MS, 1000L) {
            @Override
            public void onTick(long millisUntilFinished) {
                if (!isContextValid(context)) return;
                long sec = Math.max(1L, (millisUntilFinished + 999L) / 1000L);
                btnGetOtp.setText("Gửi lại (" + sec + "s)");
            }

            @Override
            public void onFinish() {
                if (isContextValid(context)) {
                    restoreGetOtpButton(context, btnGetOtp);
                }
            }
        }.start();
    }

    private static void restoreGetOtpButton(@NonNull Context context, @NonNull TextView btnGetOtp) {
        btnGetOtp.setEnabled(true);
        btnGetOtp.setText("Nhận mã xác minh");
        btnGetOtp.setTextColor(ContextCompat.getColor(context, R.color.cg_text_primary));
    }

    @NonNull
    public static String parseSupabaseError(@NonNull String rawBody, @NonNull String fallback) {
        try {
            if (!rawBody.isEmpty()) {
                JSONObject json = new JSONObject(rawBody);
                String msg = json.optString("msg",
                        json.optString("error_description",
                                json.optString("message", "")));
                if (!msg.isEmpty()) {
                    String lower = msg.toLowerCase();
                    if (lower.contains("rate limit") || lower.contains("too many requests") || lower.contains("security purposes")) {
                        return "Bạn thao tác quá nhanh, vui lòng đợi 1 phút rồi thử lại.";
                    }
                    if (lower.contains("expired") || (lower.contains("invalid") && lower.contains("token"))) {
                        return "Mã xác minh không đúng hoặc đã hết hạn.";
                    }
                    if (lower.contains("already registered") || lower.contains("already exists")) {
                        return "Email này đã được đăng ký, vui lòng chuyển sang Đăng nhập.";
                    }
                    if (lower.contains("same_password") || lower.contains("different from the old password")) {
                        return "Mật khẩu mới phải khác mật khẩu cũ.";
                    }
                    return msg;
                }
            }
        } catch (Exception ignored) {
        }
        return fallback;
    }
}
