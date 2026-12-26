package com.example.cryptotracker;

import android.os.Bundle;
import android.util.Patterns;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.Navigation;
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

    private EditText etRegEmail, etRegPassword, etRegConfirmPassword;
    private Button btnDoRegister;
    private Call activeRegisterCall;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_register, container, false);

        etRegEmail = view.findViewById(R.id.etRegEmail);
        etRegPassword = view.findViewById(R.id.etRegPassword);
        etRegConfirmPassword = view.findViewById(R.id.etRegConfirmPassword);
        btnDoRegister = view.findViewById(R.id.btnDoRegister);
        ImageView btnBackRegister = view.findViewById(R.id.btnBackRegister);
        ImageView btnToggleRegPass = view.findViewById(R.id.btnToggleRegPassword);
        ImageView btnToggleRegConfirm = view.findViewById(R.id.btnToggleRegConfirmPassword);

        AuthPasswordDialogs.setupPasswordToggle(etRegPassword, btnToggleRegPass);
        AuthPasswordDialogs.setupPasswordToggle(etRegConfirmPassword, btnToggleRegConfirm);

        btnBackRegister.setOnClickListener(v -> Navigation.findNavController(v).navigateUp());

        btnDoRegister.setOnClickListener(v -> handleRegistration());

        return view;
    }

    private void handleRegistration() {
        String email = etRegEmail.getText().toString().trim();
        String pass = etRegPassword.getText().toString().trim();
        String confirmPass = etRegConfirmPassword.getText().toString().trim();

        if (email.isEmpty() || !Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            Toast.makeText(getContext(), "Vui lòng nhập Email hợp lệ!", Toast.LENGTH_SHORT).show();
            return;
        }
        if (pass.length() < 6) {
            Toast.makeText(getContext(), "Mật khẩu phải có ít nhất 6 ký tự!", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!pass.equals(confirmPass)) {
            Toast.makeText(getContext(), "Mật khẩu xác nhận không khớp!", Toast.LENGTH_SHORT).show();
            return;
        }

        btnDoRegister.setEnabled(false);
        btnDoRegister.setText("Đang khởi tạo...");

        OkHttpClient client = RetrofitClient.getSharedHttpClient();
        try {
            JSONObject jsonBody = new JSONObject();
            jsonBody.put("email", email);
            jsonBody.put("password", pass);

            RequestBody body = RequestBody.create(MediaType.parse("application/json; charset=utf-8"), jsonBody.toString());
            Request request = new Request.Builder()
                    .url(ApiConfig.SUPABASE_URL + "/auth/v1/signup")
                    .addHeader("apikey", ApiConfig.SUPABASE_KEY)
                    .addHeader("Authorization", "Bearer " + ApiConfig.SUPABASE_KEY)
                    .post(body)
                    .build();

            if (activeRegisterCall != null) activeRegisterCall.cancel();
            activeRegisterCall = client.newCall(request);
            activeRegisterCall.enqueue(new Callback() {
                @Override
                public void onFailure(@NonNull Call call, @NonNull IOException e) {
                    if (!call.isCanceled()) {
                        resetUI("Lỗi kết nối mạng: " + e.getMessage());
                    }
                }

                @Override
                public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                    if (call.isCanceled()) return;
                    String responseData = response.body() != null ? response.body().string() : "";
                    if (response.isSuccessful()) {
                        if (getActivity() != null && isAdded()) {
                            getActivity().runOnUiThread(() -> {
                                if (!isAdded()) return;
                                Toast.makeText(getContext(), "Tạo tài khoản thành công! Hãy đăng nhập.", Toast.LENGTH_LONG).show();
                                View root = getView();
                                if (root != null) {
                                    Navigation.findNavController(root).navigateUp();
                                }
                            });
                        }
                    } else {
                        try {
                            JSONObject errJson = new JSONObject(responseData);
                            String msg = errJson.optString("msg", errJson.optString("error_description", "Lỗi tạo tài khoản"));
                            resetUI("Lỗi: " + msg);
                        } catch (Exception e) {
                            resetUI("Đăng ký thất bại!");
                        }
                    }
                }
            });
        } catch (Exception e) {
            resetUI("Lỗi hệ thống: " + e.getMessage());
        }
    }

    private void resetUI(String errorMsg) {
        if (getActivity() != null && isAdded()) {
            getActivity().runOnUiThread(() -> {
                if (!isAdded()) return;
                btnDoRegister.setEnabled(true);
                btnDoRegister.setText("Đăng ký ngay");
                if (errorMsg != null) {
                    Toast.makeText(getContext(), errorMsg, Toast.LENGTH_SHORT).show();
                }
            });
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (activeRegisterCall != null) {
            activeRegisterCall.cancel();
            activeRegisterCall = null;
        }
    }
}