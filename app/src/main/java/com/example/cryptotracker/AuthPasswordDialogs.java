package com.example.cryptotracker;

import android.content.Context;
import android.graphics.Typeface;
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
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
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
 * Tiện ích Auth dùng chung cho ProfileFragment & RegisterFragment:
 * - Bật/tắt xem mật khẩu đồng nhất (giữ nguyên con trỏ & font chữ)
 * - Đổi mật khẩu (xác thực lại mật khẩu hiện tại -> PUT /auth/v1/user)
 * - Quên mật khẩu qua mã xác nhận OTP trong email (POST /auth/v1/recover -> /auth/v1/verify -> PUT /auth/v1/user)
 */
public final class AuthPasswordDialogs {

    private static final MediaType JSON_MEDIA_TYPE =
            MediaType.parse("application/json; charset=utf-8");

    public interface OnPasswordResetListener {
        void onPasswordResetSuccess(@NonNull String email);
    }

    private AuthPasswordDialogs() {}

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

    // ==================== 1. ĐỔI MẬT KHẨU (KHI ĐÃ ĐĂNG NHẬP) ====================

    public static void showChangePasswordDialog(@NonNull Context context,
                                                @NonNull AuthSessionManager sessionManager) {
        String userEmail = sessionManager.getUserEmail();
        if (userEmail == null || userEmail.trim().isEmpty()) {
            Toast.makeText(context, "Vui lòng đăng nhập lại để đổi mật khẩu", Toast.LENGTH_SHORT).show();
            return;
        }

        BottomSheetDialog dialog = new BottomSheetDialog(context);
        View view = LayoutInflater.from(context).inflate(R.layout.dialog_change_password, null);
        dialog.setContentView(view);

        ImageView btnClose = view.findViewById(R.id.btnCloseChangePassword);
        TextView tvAccount = view.findViewById(R.id.tvChangePassAccount);
        EditText etCurrent = view.findViewById(R.id.etCurrentPassword);
        EditText etNew = view.findViewById(R.id.etNewPassword);
        EditText etConfirm = view.findViewById(R.id.etConfirmNewPassword);
        ImageView btnToggleCurrent = view.findViewById(R.id.btnToggleCurrentPass);
        ImageView btnToggleNew = view.findViewById(R.id.btnToggleNewPass);
        ImageView btnToggleConfirm = view.findViewById(R.id.btnToggleConfirmNewPass);
        Button btnSubmit = view.findViewById(R.id.btnSubmitChangePassword);

        tvAccount.setText("Tài khoản: " + userEmail);
        setupPasswordToggle(etCurrent, btnToggleCurrent);
        setupPasswordToggle(etNew, btnToggleNew);
        setupPasswordToggle(etConfirm, btnToggleConfirm);
        btnClose.setOnClickListener(v -> dialog.dismiss());

        Handler mainHandler = new Handler(Looper.getMainLooper());
        OkHttpClient client = RetrofitClient.getSharedHttpClient();

        btnSubmit.setOnClickListener(v -> {
            String currentPass = etCurrent.getText().toString().trim();
            String newPass = etNew.getText().toString().trim();
            String confirmPass = etConfirm.getText().toString().trim();

            if (currentPass.isEmpty()) {
                Toast.makeText(context, "Vui lòng nhập mật khẩu hiện tại", Toast.LENGTH_SHORT).show();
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
            if (newPass.equals(currentPass)) {
                Toast.makeText(context, "Mật khẩu mới phải khác mật khẩu hiện tại", Toast.LENGTH_SHORT).show();
                return;
            }

            btnSubmit.setEnabled(false);
            btnSubmit.setText("Đang xác thực...");

            // Bước 1: Xác thực lại mật khẩu hiện tại & lấy access_token mới
            try {
                JSONObject authJson = new JSONObject();
                authJson.put("email", userEmail);
                authJson.put("password", currentPass);

                RequestBody authBody = RequestBody.create(JSON_MEDIA_TYPE, authJson.toString());
                Request authReq = new Request.Builder()
                        .url(ApiConfig.SUPABASE_URL + "/auth/v1/token?grant_type=password")
                        .addHeader("apikey", ApiConfig.SUPABASE_KEY)
                        .addHeader("Authorization", "Bearer " + ApiConfig.SUPABASE_KEY)
                        .post(authBody)
                        .build();

                client.newCall(authReq).enqueue(new Callback() {
                    @Override
                    public void onFailure(@NonNull Call call, @NonNull IOException e) {
                        mainHandler.post(() -> {
                            if (!dialog.isShowing()) return;
                            btnSubmit.setEnabled(true);
                            btnSubmit.setText("Cập nhật mật khẩu");
                            Toast.makeText(context, "Lỗi kết nối mạng: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                        });
                    }

                    @Override
                    public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                        String bodyStr = response.body() != null ? response.body().string() : "";
                        if (!response.isSuccessful()) {
                            mainHandler.post(() -> {
                                if (!dialog.isShowing()) return;
                                btnSubmit.setEnabled(true);
                                btnSubmit.setText("Cập nhật mật khẩu");
                                Toast.makeText(context, "Mật khẩu hiện tại không đúng", Toast.LENGTH_SHORT).show();
                            });
                            return;
                        }

                        try {
                            JSONObject authRes = new JSONObject(bodyStr);
                            String freshAccess = authRes.getString("access_token");
                            String freshRefresh = authRes.optString("refresh_token", sessionManager.getRefreshToken());
                            JSONObject userObj = authRes.optJSONObject("user");
                            String userId = userObj != null ? userObj.optString("id", sessionManager.getUserId()) : sessionManager.getUserId();

                            // Bước 2: Gọi PUT /auth/v1/user cập nhật mật khẩu mới
                            JSONObject updateJson = new JSONObject();
                            updateJson.put("password", newPass);
                            RequestBody updateBody = RequestBody.create(JSON_MEDIA_TYPE, updateJson.toString());
                            Request updateReq = new Request.Builder()
                                    .url(ApiConfig.SUPABASE_URL + "/auth/v1/user")
                                    .addHeader("apikey", ApiConfig.SUPABASE_KEY)
                                    .addHeader("Authorization", "Bearer " + freshAccess)
                                    .put(updateBody)
                                    .build();

                            client.newCall(updateReq).enqueue(new Callback() {
                                @Override
                                public void onFailure(@NonNull Call c, @NonNull IOException e) {
                                    mainHandler.post(() -> {
                                        if (!dialog.isShowing()) return;
                                        btnSubmit.setEnabled(true);
                                        btnSubmit.setText("Cập nhật mật khẩu");
                                        Toast.makeText(context, "Lỗi kết nối khi đổi mật khẩu", Toast.LENGTH_SHORT).show();
                                    });
                                }

                                @Override
                                public void onResponse(@NonNull Call c, @NonNull Response updateRes) throws IOException {
                                    String updateBodyStr = updateRes.body() != null ? updateRes.body().string() : "";
                                    if (updateRes.isSuccessful()) {
                                        sessionManager.saveSession(freshAccess, freshRefresh, userEmail, userId);
                                        mainHandler.post(() -> {
                                            if (!dialog.isShowing()) return;
                                            Toast.makeText(context, "Đổi mật khẩu thành công!", Toast.LENGTH_SHORT).show();
                                            dialog.dismiss();
                                        });
                                    } else {
                                        String err = parseAuthError(updateBodyStr, "Không thể đổi mật khẩu (HTTP " + updateRes.code() + ")");
                                        mainHandler.post(() -> {
                                            if (!dialog.isShowing()) return;
                                            btnSubmit.setEnabled(true);
                                            btnSubmit.setText("Cập nhật mật khẩu");
                                            Toast.makeText(context, err, Toast.LENGTH_SHORT).show();
                                        });
                                    }
                                }
                            });
                        } catch (Exception e) {
                            mainHandler.post(() -> {
                                if (!dialog.isShowing()) return;
                                btnSubmit.setEnabled(true);
                                btnSubmit.setText("Cập nhật mật khẩu");
                                Toast.makeText(context, "Lỗi xử lý dữ liệu máy chủ", Toast.LENGTH_SHORT).show();
                            });
                        }
                    }
                });
            } catch (Exception e) {
                btnSubmit.setEnabled(true);
                btnSubmit.setText("Cập nhật mật khẩu");
                Toast.makeText(context, "Lỗi tạo yêu cầu: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            }
        });

        dialog.show();
    }

    // ==================== 2. QUÊN MẬT KHẨU (OTP QUA EMAIL) ====================

    public static void showForgotPasswordDialog(@NonNull Context context,
                                                @Nullable String prefillEmail,
                                                @Nullable OnPasswordResetListener listener) {
        BottomSheetDialog dialog = new BottomSheetDialog(context);
        View view = LayoutInflater.from(context).inflate(R.layout.dialog_forgot_password, null);
        dialog.setContentView(view);

        ImageView btnClose = view.findViewById(R.id.btnCloseForgotDialog);
        TextView tvSubtitle = view.findViewById(R.id.tvForgotSubtitle);
        LinearLayout layoutStep1 = view.findViewById(R.id.layoutForgotStep1);
        LinearLayout layoutStep2 = view.findViewById(R.id.layoutForgotStep2);

        EditText etEmail = view.findViewById(R.id.etForgotEmail);
        Button btnSendOtp = view.findViewById(R.id.btnSendRecoveryOtp);
        TextView btnJumpToOtp = view.findViewById(R.id.btnJumpToOtpStep);

        TextView tvStep2Email = view.findViewById(R.id.tvForgotStep2Email);
        EditText etOtp = view.findViewById(R.id.etForgotOtp);
        EditText etNewPass = view.findViewById(R.id.etForgotNewPass);
        EditText etConfirmPass = view.findViewById(R.id.etForgotConfirmPass);
        ImageView btnToggleNew = view.findViewById(R.id.btnToggleForgotNewPass);
        ImageView btnToggleConfirm = view.findViewById(R.id.btnToggleForgotConfirmPass);
        Button btnConfirmReset = view.findViewById(R.id.btnConfirmResetPassword);
        TextView btnBackToEmail = view.findViewById(R.id.btnBackToEmailStep);

        if (prefillEmail != null && !prefillEmail.trim().isEmpty()) {
            etEmail.setText(prefillEmail.trim());
            etEmail.setSelection(etEmail.getText().length());
        }

        setupPasswordToggle(etNewPass, btnToggleNew);
        setupPasswordToggle(etConfirmPass, btnToggleConfirm);
        btnClose.setOnClickListener(v -> dialog.dismiss());

        final String[] recoveryEmail = {prefillEmail != null ? prefillEmail.trim() : ""};
        Handler mainHandler = new Handler(Looper.getMainLooper());
        OkHttpClient client = RetrofitClient.getSharedHttpClient();

        Runnable showStep2 = () -> {
            tvStep2Email.setText("Email: " + recoveryEmail[0]);
            tvSubtitle.setText("Nhập mã xác nhận đã gửi về hộp thư của bạn và đặt mật khẩu mới.");
            layoutStep1.setVisibility(View.GONE);
            layoutStep2.setVisibility(View.VISIBLE);
            etOtp.requestFocus();
        };

        Runnable showStep1 = () -> {
            tvSubtitle.setText("Nhập email tài khoản của bạn để nhận mã xác nhận khôi phục mật khẩu.");
            layoutStep2.setVisibility(View.GONE);
            layoutStep1.setVisibility(View.VISIBLE);
        };

        btnJumpToOtp.setOnClickListener(v -> {
            String email = etEmail.getText().toString().trim();
            if (email.isEmpty() || !Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                Toast.makeText(context, "Vui lòng nhập Email trước khi nhập mã", Toast.LENGTH_SHORT).show();
                return;
            }
            recoveryEmail[0] = email;
            showStep2.run();
        });

        btnBackToEmail.setOnClickListener(v -> showStep1.run());

        // BƯỚC 1: Gửi email chứa mã xác nhận khôi phục (/auth/v1/recover)
        btnSendOtp.setOnClickListener(v -> {
            String email = etEmail.getText().toString().trim();
            if (email.isEmpty() || !Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                Toast.makeText(context, "Vui lòng nhập Email hợp lệ", Toast.LENGTH_SHORT).show();
                return;
            }
            recoveryEmail[0] = email;
            btnSendOtp.setEnabled(false);
            btnSendOtp.setText("Đang gửi mã...");

            try {
                JSONObject json = new JSONObject();
                json.put("email", email);
                RequestBody body = RequestBody.create(JSON_MEDIA_TYPE, json.toString());
                Request req = new Request.Builder()
                        .url(ApiConfig.SUPABASE_URL + "/auth/v1/recover")
                        .addHeader("apikey", ApiConfig.SUPABASE_KEY)
                        .addHeader("Authorization", "Bearer " + ApiConfig.SUPABASE_KEY)
                        .post(body)
                        .build();

                client.newCall(req).enqueue(new Callback() {
                    @Override
                    public void onFailure(@NonNull Call call, @NonNull IOException e) {
                        mainHandler.post(() -> {
                            if (!dialog.isShowing()) return;
                            btnSendOtp.setEnabled(true);
                            btnSendOtp.setText("Gửi mã xác nhận");
                            Toast.makeText(context, "Lỗi kết nối mạng: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                        });
                    }

                    @Override
                    public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                        String bodyStr = response.body() != null ? response.body().string() : "";
                        int code = response.code();
                        mainHandler.post(() -> {
                            if (!dialog.isShowing()) return;
                            btnSendOtp.setEnabled(true);
                            btnSendOtp.setText("Gửi mã xác nhận");
                            if (response.isSuccessful()) {
                                Toast.makeText(context, "Đã gửi mã xác nhận! Vui lòng kiểm tra hộp thư.", Toast.LENGTH_LONG).show();
                                showStep2.run();
                            } else if (code == 429) {
                                Toast.makeText(context, "Đã vượt giới hạn gửi email của Supabase, vui lòng thử lại sau.", Toast.LENGTH_LONG).show();
                            } else {
                                Toast.makeText(context, parseAuthError(bodyStr, "Không thể gửi mã xác nhận (HTTP " + code + ")"), Toast.LENGTH_LONG).show();
                            }
                        });
                    }
                });
            } catch (Exception e) {
                btnSendOtp.setEnabled(true);
                btnSendOtp.setText("Gửi mã xác nhận");
                Toast.makeText(context, "Lỗi tạo yêu cầu", Toast.LENGTH_SHORT).show();
            }
        });

        // BƯỚC 2: Xác thực OTP (/auth/v1/verify) -> Cập nhật mật khẩu mới (PUT /auth/v1/user)
        btnConfirmReset.setOnClickListener(v -> {
            String otp = etOtp.getText().toString().trim();
            String newPass = etNewPass.getText().toString().trim();
            String confirmPass = etConfirmPass.getText().toString().trim();

            if (otp.length() < 6) {
                Toast.makeText(context, "Vui lòng nhập đầy đủ mã xác nhận từ email", Toast.LENGTH_SHORT).show();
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

            btnConfirmReset.setEnabled(false);
            btnConfirmReset.setText("Đang xác thực mã...");

            try {
                JSONObject verifyJson = new JSONObject();
                verifyJson.put("email", recoveryEmail[0]);
                verifyJson.put("token", otp);
                verifyJson.put("type", "recovery");

                RequestBody verifyBody = RequestBody.create(JSON_MEDIA_TYPE, verifyJson.toString());
                Request verifyReq = new Request.Builder()
                        .url(ApiConfig.SUPABASE_URL + "/auth/v1/verify")
                        .addHeader("apikey", ApiConfig.SUPABASE_KEY)
                        .addHeader("Authorization", "Bearer " + ApiConfig.SUPABASE_KEY)
                        .post(verifyBody)
                        .build();

                client.newCall(verifyReq).enqueue(new Callback() {
                    @Override
                    public void onFailure(@NonNull Call call, @NonNull IOException e) {
                        mainHandler.post(() -> {
                            if (!dialog.isShowing()) return;
                            btnConfirmReset.setEnabled(true);
                            btnConfirmReset.setText("Đặt lại mật khẩu");
                            Toast.makeText(context, "Lỗi kết nối mạng", Toast.LENGTH_SHORT).show();
                        });
                    }

                    @Override
                    public void onResponse(@NonNull Call call, @NonNull Response verifyRes) throws IOException {
                        String verifyStr = verifyRes.body() != null ? verifyRes.body().string() : "";
                        if (!verifyRes.isSuccessful()) {
                            String err = parseAuthError(verifyStr, "Mã xác nhận không đúng hoặc đã hết hạn");
                            mainHandler.post(() -> {
                                if (!dialog.isShowing()) return;
                                btnConfirmReset.setEnabled(true);
                                btnConfirmReset.setText("Đặt lại mật khẩu");
                                Toast.makeText(context, err, Toast.LENGTH_LONG).show();
                            });
                            return;
                        }

                        try {
                            JSONObject resObj = new JSONObject(verifyStr);
                            String recoveryToken = resObj.optString("access_token", "");
                            if (recoveryToken.isEmpty()) {
                                mainHandler.post(() -> {
                                    if (!dialog.isShowing()) return;
                                    btnConfirmReset.setEnabled(true);
                                    btnConfirmReset.setText("Đặt lại mật khẩu");
                                    Toast.makeText(context, "Không lấy được phiên khôi phục từ máy chủ", Toast.LENGTH_SHORT).show();
                                });
                                return;
                            }

                            JSONObject updateJson = new JSONObject();
                            updateJson.put("password", newPass);
                            RequestBody updateBody = RequestBody.create(JSON_MEDIA_TYPE, updateJson.toString());
                            Request updateReq = new Request.Builder()
                                    .url(ApiConfig.SUPABASE_URL + "/auth/v1/user")
                                    .addHeader("apikey", ApiConfig.SUPABASE_KEY)
                                    .addHeader("Authorization", "Bearer " + recoveryToken)
                                    .put(updateBody)
                                    .build();

                            client.newCall(updateReq).enqueue(new Callback() {
                                @Override
                                public void onFailure(@NonNull Call c, @NonNull IOException e) {
                                    mainHandler.post(() -> {
                                        if (!dialog.isShowing()) return;
                                        btnConfirmReset.setEnabled(true);
                                        btnConfirmReset.setText("Đặt lại mật khẩu");
                                        Toast.makeText(context, "Lỗi mạng khi lưu mật khẩu mới", Toast.LENGTH_SHORT).show();
                                    });
                                }

                                @Override
                                public void onResponse(@NonNull Call c, @NonNull Response updateRes) throws IOException {
                                    String updateStr = updateRes.body() != null ? updateRes.body().string() : "";
                                    if (updateRes.isSuccessful()) {
                                        mainHandler.post(() -> {
                                            if (!dialog.isShowing()) return;
                                            Toast.makeText(context, "Đặt lại mật khẩu thành công! Hãy đăng nhập bằng mật khẩu mới.", Toast.LENGTH_LONG).show();
                                            if (listener != null) {
                                                listener.onPasswordResetSuccess(recoveryEmail[0]);
                                            }
                                            dialog.dismiss();
                                        });
                                    } else {
                                        String err = parseAuthError(updateStr, "Không thể đặt lại mật khẩu (HTTP " + updateRes.code() + ")");
                                        mainHandler.post(() -> {
                                            if (!dialog.isShowing()) return;
                                            btnConfirmReset.setEnabled(true);
                                            btnConfirmReset.setText("Đặt lại mật khẩu");
                                            Toast.makeText(context, err, Toast.LENGTH_LONG).show();
                                        });
                                    }
                                }
                            });
                        } catch (Exception e) {
                            mainHandler.post(() -> {
                                if (!dialog.isShowing()) return;
                                btnConfirmReset.setEnabled(true);
                                btnConfirmReset.setText("Đặt lại mật khẩu");
                                Toast.makeText(context, "Lỗi xử lý phản hồi máy chủ", Toast.LENGTH_SHORT).show();
                            });
                        }
                    }
                });
            } catch (Exception e) {
                btnConfirmReset.setEnabled(true);
                btnConfirmReset.setText("Đặt lại mật khẩu");
                Toast.makeText(context, "Lỗi tạo yêu cầu", Toast.LENGTH_SHORT).show();
            }
        });

        dialog.show();
    }

    private static String parseAuthError(@Nullable String body, @NonNull String fallback) {
        try {
            if (body != null && !body.isEmpty()) {
                JSONObject obj = new JSONObject(body);
                String msg = obj.optString("msg", obj.optString("error_description", obj.optString("message", "")));
                if (!msg.isEmpty()) return msg;
            }
        } catch (Exception ignored) {}
        return fallback;
    }
}
