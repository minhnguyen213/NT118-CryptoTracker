package com.example.cryptotracker;

import android.os.Bundle;
import android.os.CountDownTimer;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Patterns;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavController;
import androidx.navigation.Navigation;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.IOException;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

public class RegisterFragment extends Fragment {

    private static final MediaType JSON_MEDIA_TYPE =
            MediaType.parse("application/json; charset=utf-8");
    private static final long OTP_COOLDOWN_MS = 60_000L;

    private EditText etRegEmail, etRegPassword, etRegConfirmPassword, etRegOtp;
    private TextView btnGetRegOtp;
    private Button btnDoRegister;
    private LinearLayout btnRegGoogle;

    private SharedViewModel sharedViewModel;
    private AuthSessionManager authSessionManager;
    private Call activeOtpCall;
    private Call activeVerifyCall;
    private CountDownTimer otpCooldownTimer;
    private String otpRequestedEmail = "";
    private String otpRequestedPassword = "";

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_register, container, false);

        etRegEmail = view.findViewById(R.id.etRegEmail);
        etRegPassword = view.findViewById(R.id.etRegPassword);
        etRegConfirmPassword = view.findViewById(R.id.etRegConfirmPassword);
        etRegOtp = view.findViewById(R.id.etRegOtp);
        btnGetRegOtp = view.findViewById(R.id.btnGetRegOtp);
        btnDoRegister = view.findViewById(R.id.btnDoRegister);
        btnRegGoogle = view.findViewById(R.id.btnRegGoogle);

        ImageView btnBackRegister = view.findViewById(R.id.btnBackRegister);
        ImageView btnToggleRegPass = view.findViewById(R.id.btnToggleRegPassword);
        ImageView btnToggleRegConfirm = view.findViewById(R.id.btnToggleRegConfirmPassword);

        AuthPasswordDialogs.setupPasswordToggle(etRegPassword, btnToggleRegPass);
        AuthPasswordDialogs.setupPasswordToggle(etRegConfirmPassword, btnToggleRegConfirm);

        sharedViewModel = new ViewModelProvider(requireActivity()).get(SharedViewModel.class);
        authSessionManager = sharedViewModel.getAuthSessionManager();

        btnBackRegister.setOnClickListener(v -> popRegisterSafely());
        btnGetRegOtp.setOnClickListener(v -> handleRequestSignupOtp());
        btnDoRegister.setOnClickListener(v -> handleVerifyAndFinishRegistration());
        btnRegGoogle.setOnClickListener(v -> GoogleAuthHelper.startGoogleSignIn(requireContext()));

        // Mở khóa ngay nút nhận mã nếu người dùng sửa lại địa chỉ email khác
        etRegEmail.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                String current = s != null ? s.toString().trim() : "";
                if (otpCooldownTimer != null && !otpRequestedEmail.isEmpty()
                        && !current.equalsIgnoreCase(otpRequestedEmail)) {
                    otpCooldownTimer.cancel();
                    otpCooldownTimer = null;
                    restoreGetOtpButton();
                }
            }
        });

        return view;
    }

    private void popRegisterSafely() {
        View root = getView();
        if (root == null || !isAdded()) return;
        try {
            NavController navController = Navigation.findNavController(root);
            navController.popBackStack(R.id.registerFragment, true);
        } catch (Exception ignored) {
        }
    }

    private boolean validateEmailAndPassword(@NonNull String email, @NonNull String pass, @NonNull String confirmPass) {
        if (email.isEmpty() || !Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            Toast.makeText(getContext(), "Vui lòng nhập Email hợp lệ!", Toast.LENGTH_SHORT).show();
            return false;
        }
        if (pass.length() < 6) {
            Toast.makeText(getContext(), "Mật khẩu phải có ít nhất 6 ký tự!", Toast.LENGTH_SHORT).show();
            return false;
        }
        if (!pass.equals(confirmPass)) {
            Toast.makeText(getContext(), "Mật khẩu xác nhận không khớp!", Toast.LENGTH_SHORT).show();
            return false;
        }
        return true;
    }

    private void handleRequestSignupOtp() {
        String email = etRegEmail.getText().toString().trim();
        String pass = etRegPassword.getText().toString().trim();
        String confirmPass = etRegConfirmPassword.getText().toString().trim();

        if (!validateEmailAndPassword(email, pass, confirmPass)) return;

        btnGetRegOtp.setEnabled(false);
        btnGetRegOtp.setText("Đang gửi...");
        if (getContext() != null) {
            btnGetRegOtp.setTextColor(ContextCompat.getColor(getContext(), R.color.cg_text_secondary));
        }

        boolean isResend = !otpRequestedEmail.isEmpty() && otpRequestedEmail.equalsIgnoreCase(email);
        OkHttpClient client = RetrofitClient.getSharedHttpClient();
        try {
            JSONObject jsonBody = new JSONObject();
            String url;
            if (isResend) {
                url = ApiConfig.SUPABASE_URL + "/auth/v1/resend";
                jsonBody.put("type", "signup");
                jsonBody.put("email", email);
            } else {
                url = ApiConfig.SUPABASE_URL + "/auth/v1/signup";
                jsonBody.put("email", email);
                jsonBody.put("password", pass);
            }

            RequestBody body = RequestBody.create(JSON_MEDIA_TYPE, jsonBody.toString());
            Request request = new Request.Builder()
                    .url(url)
                    .addHeader("apikey", ApiConfig.SUPABASE_KEY)
                    .addHeader("Authorization", "Bearer " + ApiConfig.SUPABASE_KEY)
                    .post(body)
                    .build();

            if (activeOtpCall != null) activeOtpCall.cancel();
            activeOtpCall = client.newCall(request);
            activeOtpCall.enqueue(new Callback() {
                @Override
                public void onFailure(@NonNull Call call, @NonNull IOException e) {
                    if (call.isCanceled()) return;
                    if (getActivity() != null && isAdded()) {
                        getActivity().runOnUiThread(() -> {
                            if (!isAdded()) return;
                            restoreGetOtpButton();
                            Toast.makeText(getContext(), "Lỗi mạng: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                        });
                    }
                }

                @Override
                public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                    String responseData;
                    boolean ok;
                    int code;
                    try (Response res = response) {
                        if (call.isCanceled()) return;
                        ok = res.isSuccessful();
                        code = res.code();
                        responseData = res.body() != null ? res.body().string() : "";
                    }
                    if (ok) {
                        try {
                            JSONObject resJson = responseData.isEmpty() ? new JSONObject() : new JSONObject(responseData);

                            String immediateToken = resJson.optString("access_token", "");
                            if (!immediateToken.isEmpty()) {
                                String refreshToken = resJson.optString("refresh_token", "");
                                JSONObject userObj = resJson.optJSONObject("user");
                                String uEmail = userObj != null ? userObj.optString("email", email) : email;
                                String uId = userObj != null ? userObj.optString("id", "") : "";
                                completeLoginAndExit(immediateToken, refreshToken, uEmail, uId);
                                return;
                            }

                            JSONObject userNode = resJson.has("user") ? resJson.optJSONObject("user") : resJson;
                            if (!isResend && userNode != null && userNode.has("identities")) {
                                JSONArray identities = userNode.optJSONArray("identities");
                                if (identities != null && identities.length() == 0) {
                                    if (getActivity() != null && isAdded()) {
                                        getActivity().runOnUiThread(() -> {
                                            if (!isAdded()) return;
                                            restoreGetOtpButton();
                                            Toast.makeText(getContext(),
                                                    "Email này đã được đăng ký. Vui lòng quay lại để Đăng nhập.",
                                                    Toast.LENGTH_LONG).show();
                                        });
                                    }
                                    return;
                                }
                            }
                        } catch (Exception ignored) {
                        }

                        otpRequestedEmail = email;
                        if (!isResend) {
                            otpRequestedPassword = pass;
                        }
                        if (getActivity() != null && isAdded()) {
                            getActivity().runOnUiThread(() -> {
                                if (!isAdded()) return;
                                Toast.makeText(getContext(),
                                        "Đã gửi mã xác minh về " + email + ". Kiểm tra hộp thư (hoặc Spam).",
                                        Toast.LENGTH_LONG).show();
                                etRegOtp.requestFocus();
                                startOtpCooldown();
                            });
                        }
                    } else {
                        String msg = AuthPasswordDialogs.parseSupabaseError(
                                responseData, "Không thể gửi mã xác minh (HTTP " + code + ")");
                        if (getActivity() != null && isAdded()) {
                            getActivity().runOnUiThread(() -> {
                                if (!isAdded()) return;
                                restoreGetOtpButton();
                                Toast.makeText(getContext(), msg, Toast.LENGTH_LONG).show();
                            });
                        }
                    }
                }
            });
        } catch (Exception e) {
            restoreGetOtpButton();
            Toast.makeText(getContext(), "Lỗi gửi yêu cầu: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void handleVerifyAndFinishRegistration() {
        String email = etRegEmail.getText().toString().trim();
        String pass = etRegPassword.getText().toString().trim();
        String confirmPass = etRegConfirmPassword.getText().toString().trim();
        String otp = etRegOtp.getText().toString().trim();

        if (!validateEmailAndPassword(email, pass, confirmPass)) return;
        if (otp.isEmpty()) {
            Toast.makeText(getContext(),
                    "Vui lòng bấm \"Nhận mã xác minh\" và nhập mã từ email.",
                    Toast.LENGTH_LONG).show();
            return;
        }

        btnDoRegister.setEnabled(false);
        btnDoRegister.setText("Đang xác minh...");

        OkHttpClient client = RetrofitClient.getSharedHttpClient();
        try {
            JSONObject verifyBodyJson = new JSONObject();
            verifyBodyJson.put("email", email);
            verifyBodyJson.put("token", otp);
            verifyBodyJson.put("type", "signup");

            RequestBody body = RequestBody.create(JSON_MEDIA_TYPE, verifyBodyJson.toString());
            Request request = new Request.Builder()
                    .url(ApiConfig.SUPABASE_URL + "/auth/v1/verify")
                    .addHeader("apikey", ApiConfig.SUPABASE_KEY)
                    .addHeader("Authorization", "Bearer " + ApiConfig.SUPABASE_KEY)
                    .post(body)
                    .build();

            if (activeVerifyCall != null) activeVerifyCall.cancel();
            activeVerifyCall = client.newCall(request);
            activeVerifyCall.enqueue(new Callback() {
                @Override
                public void onFailure(@NonNull Call call, @NonNull IOException e) {
                    if (!call.isCanceled()) {
                        resetRegisterButton("Lỗi kết nối mạng: " + e.getMessage());
                    }
                }

                @Override
                public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                    String responseData;
                    boolean ok;
                    try (Response res = response) {
                        if (call.isCanceled()) return;
                        ok = res.isSuccessful();
                        responseData = res.body() != null ? res.body().string() : "";
                    }
                    if (ok && !responseData.isEmpty()) {
                        try {
                            JSONObject json = new JSONObject(responseData);
                            String accessToken = json.optString("access_token", "");
                            String refreshToken = json.optString("refresh_token", "");
                            JSONObject userObj = json.optJSONObject("user");
                            String userEmail = userObj != null ? userObj.optString("email", email) : email;
                            String userId = userObj != null ? userObj.optString("id", "") : "";

                            if (!accessToken.isEmpty()) {
                                // Nếu người dùng sửa lại mật khẩu sau khi bấm Nhận mã, cập nhật luôn mật khẩu mới
                                if (!otpRequestedPassword.isEmpty() && !pass.equals(otpRequestedPassword)) {
                                    syncUpdatedPasswordThenExit(client, accessToken, refreshToken, userEmail, userId, pass);
                                } else {
                                    completeLoginAndExit(accessToken, refreshToken, userEmail, userId);
                                }
                                return;
                            }
                        } catch (Exception ignored) {
                        }
                        if (getActivity() != null && isAdded()) {
                            getActivity().runOnUiThread(() -> {
                                if (!isAdded()) return;
                                Toast.makeText(getContext(), "Xác minh thành công! Vui lòng đăng nhập.", Toast.LENGTH_LONG).show();
                                popRegisterSafely();
                            });
                        }
                    } else {
                        String msg = AuthPasswordDialogs.parseSupabaseError(
                                responseData, "Mã xác minh không đúng hoặc đã hết hạn.");
                        resetRegisterButton(msg);
                    }
                }
            });
        } catch (Exception e) {
            resetRegisterButton("Lỗi hệ thống: " + e.getMessage());
        }
    }

    private void syncUpdatedPasswordThenExit(@NonNull OkHttpClient client,
                                             @NonNull String accessToken,
                                             @Nullable String refreshToken,
                                             @NonNull String email,
                                             @NonNull String userId,
                                             @NonNull String updatedPassword) {
        try {
            JSONObject updateJson = new JSONObject();
            updateJson.put("password", updatedPassword);
            RequestBody updateBody = RequestBody.create(JSON_MEDIA_TYPE, updateJson.toString());
            Request updateReq = new Request.Builder()
                    .url(ApiConfig.SUPABASE_URL + "/auth/v1/user")
                    .addHeader("apikey", ApiConfig.SUPABASE_KEY)
                    .addHeader("Authorization", "Bearer " + accessToken)
                    .put(updateBody)
                    .build();
            activeVerifyCall = client.newCall(updateReq);
            activeVerifyCall.enqueue(new Callback() {
                @Override
                public void onFailure(@NonNull Call call, @NonNull IOException e) {
                    if (!call.isCanceled()) {
                        completeLoginAndExit(accessToken, refreshToken, email, userId);
                    }
                }

                @Override
                public void onResponse(@NonNull Call call, @NonNull Response response) {
                    response.close();
                    if (!call.isCanceled()) {
                        completeLoginAndExit(accessToken, refreshToken, email, userId);
                    }
                }
            });
        } catch (Exception e) {
            completeLoginAndExit(accessToken, refreshToken, email, userId);
        }
    }

    private void completeLoginAndExit(@NonNull String accessToken,
                                      @Nullable String refreshToken,
                                      @NonNull String email,
                                      @NonNull String userId) {
        authSessionManager.saveSession(accessToken, refreshToken, email, userId);
        if (getActivity() != null && isAdded()) {
            getActivity().runOnUiThread(() -> {
                if (!isAdded()) return;
                sharedViewModel.onAccountAuthenticated();
                Toast.makeText(getContext(), "Tạo tài khoản & đăng nhập thành công!", Toast.LENGTH_LONG).show();
                popRegisterSafely();
            });
        }
    }

    private void startOtpCooldown() {
        if (otpCooldownTimer != null) otpCooldownTimer.cancel();
        btnGetRegOtp.setEnabled(false);
        if (getContext() != null) {
            btnGetRegOtp.setTextColor(ContextCompat.getColor(getContext(), R.color.cg_text_secondary));
        }
        otpCooldownTimer = new CountDownTimer(OTP_COOLDOWN_MS, 1000L) {
            @Override
            public void onTick(long millisUntilFinished) {
                if (!isAdded() || btnGetRegOtp == null) return;
                long sec = Math.max(1L, (millisUntilFinished + 999L) / 1000L);
                btnGetRegOtp.setText("Gửi lại (" + sec + "s)");
            }

            @Override
            public void onFinish() {
                otpCooldownTimer = null;
                if (isAdded()) restoreGetOtpButton();
            }
        }.start();
    }

    private void restoreGetOtpButton() {
        if (btnGetRegOtp == null) return;
        btnGetRegOtp.setEnabled(true);
        btnGetRegOtp.setText("Nhận mã xác minh");
        if (getContext() != null) {
            btnGetRegOtp.setTextColor(ContextCompat.getColor(getContext(), R.color.cg_text_primary));
        }
    }

    private void resetRegisterButton(@Nullable String errorMsg) {
        if (getActivity() != null && isAdded()) {
            getActivity().runOnUiThread(() -> {
                if (!isAdded()) return;
                btnDoRegister.setEnabled(true);
                btnDoRegister.setText("Đăng ký ngay");
                if (errorMsg != null) {
                    Toast.makeText(getContext(), errorMsg, Toast.LENGTH_LONG).show();
                }
            });
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (activeOtpCall != null) {
            activeOtpCall.cancel();
            activeOtpCall = null;
        }
        if (activeVerifyCall != null) {
            activeVerifyCall.cancel();
            activeVerifyCall = null;
        }
        if (otpCooldownTimer != null) {
            otpCooldownTimer.cancel();
            otpCooldownTimer = null;
        }
    }
}
