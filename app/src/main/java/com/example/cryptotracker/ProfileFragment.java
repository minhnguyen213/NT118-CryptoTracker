package com.example.cryptotracker;

import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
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

public class ProfileFragment extends Fragment {

    private ScrollView layoutProfileMain, layoutLoginForm;
    private LinearLayout layoutAccountHeader, btnWatchlist, rowChangePassword, btnLogout, btnLoginGoogle;
    private LinearLayout rowShare, rowAbout;
    private ImageView ivHeaderChevron, btnBackLogin, btnToggleLoginPassword;
    private TextView tvProfileEmail, tvProfileSub, tvWatchlistBadge, btnForgotPassword;
    private EditText etEmail, etPassword;
    private Button btnLogin, btnRegister;

    private SharedViewModel sharedViewModel;
    private AuthSessionManager authSessionManager;
    private boolean isLoggedIn = false;
    private Call activeLoginCall;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_profile, container, false);

        layoutProfileMain = view.findViewById(R.id.layoutProfileMain);
        layoutLoginForm = view.findViewById(R.id.layoutLoginForm);
        layoutAccountHeader = view.findViewById(R.id.layoutAccountHeader);
        ivHeaderChevron = view.findViewById(R.id.ivHeaderChevron);
        btnBackLogin = view.findViewById(R.id.btnBackLogin);

        tvProfileEmail = view.findViewById(R.id.tvProfileEmail);
        tvProfileSub = view.findViewById(R.id.tvProfileSub);
        tvWatchlistBadge = view.findViewById(R.id.tvWatchlistBadge);
        btnWatchlist = view.findViewById(R.id.btnWatchlist);
        rowChangePassword = view.findViewById(R.id.rowChangePassword);
        btnLogout = view.findViewById(R.id.btnLogout);

        rowShare = view.findViewById(R.id.rowShare);
        rowAbout = view.findViewById(R.id.rowAbout);

        etEmail = view.findViewById(R.id.etEmail);
        etPassword = view.findViewById(R.id.etPassword);
        btnToggleLoginPassword = view.findViewById(R.id.btnToggleLoginPassword);
        btnForgotPassword = view.findViewById(R.id.btnForgotPassword);
        btnLogin = view.findViewById(R.id.btnLogin);
        btnRegister = view.findViewById(R.id.btnRegister);
        btnLoginGoogle = view.findViewById(R.id.btnLoginGoogle);

        AuthPasswordDialogs.setupPasswordToggle(etPassword, btnToggleLoginPassword);

        sharedViewModel = new ViewModelProvider(requireActivity()).get(SharedViewModel.class);
        authSessionManager = sharedViewModel.getAuthSessionManager();

        checkLoginState();
        setupListeners();
        observeWatchlistState();

        if (!isLoggedIn && sharedViewModel.consumeOpenLoginFormRequest()) {
            layoutProfileMain.setVisibility(View.GONE);
            layoutLoginForm.setVisibility(View.VISIBLE);
        }

        return view;
    }

    @Override
    public void onResume() {
        super.onResume();
        checkLoginState();
        if (!isLoggedIn && sharedViewModel.consumeOpenLoginFormRequest()) {
            layoutProfileMain.setVisibility(View.GONE);
            layoutLoginForm.setVisibility(View.VISIBLE);
        } else if (isLoggedIn) {
            sharedViewModel.syncWatchlistIfLoggedIn(false);
        }
    }

    private void observeWatchlistState() {
        sharedViewModel.getWatchlistItems().observe(getViewLifecycleOwner(), items -> updateWatchlistBadge());
        sharedViewModel.getSessionExpiredEvent().observe(getViewLifecycleOwner(), expired -> {
            if (Boolean.TRUE.equals(expired)) {
                checkLoginState();
                sharedViewModel.clearSessionExpiredEvent();
            }
        });
        sharedViewModel.getAuthStateChangedEvent().observe(getViewLifecycleOwner(), changed -> {
            if (Boolean.TRUE.equals(changed)) {
                checkLoginState();
                if (etEmail != null) etEmail.setText("");
                if (etPassword != null) etPassword.setText("");
                sharedViewModel.clearAuthStateChangedEvent();
            }
        });
    }

    private void updateWatchlistBadge() {
        if (tvWatchlistBadge == null) return;
        if (!isLoggedIn) {
            tvWatchlistBadge.setText("Watchlist");
            return;
        }
        java.util.List<WatchlistItem> items = sharedViewModel.getWatchlistItems().getValue();
        int count = items != null ? items.size() : 0;
        tvWatchlistBadge.setText(count > 0 ? (count + " coin") : "Trống");
    }

    private void checkLoginState() {
        String savedEmail = authSessionManager.getUserEmail();
        isLoggedIn = authSessionManager.isLoggedIn();

        if (isLoggedIn) {
            tvProfileEmail.setText(savedEmail);
            tvProfileEmail.setTextSize(18f);
            tvProfileSub.setVisibility(View.VISIBLE);
            ivHeaderChevron.setVisibility(View.GONE);
            rowChangePassword.setVisibility(View.VISIBLE);
            btnLogout.setVisibility(View.VISIBLE);
            layoutLoginForm.setVisibility(View.GONE);
            layoutProfileMain.setVisibility(View.VISIBLE);
        } else {
            tvProfileEmail.setText("Đăng nhập / Đăng ký");
            tvProfileEmail.setTextSize(20f);
            tvProfileSub.setVisibility(View.GONE);
            ivHeaderChevron.setVisibility(View.VISIBLE);
            rowChangePassword.setVisibility(View.GONE);
            btnLogout.setVisibility(View.GONE);
        }
        updateWatchlistBadge();
    }

    private void setupListeners() {
        layoutAccountHeader.setOnClickListener(v -> {
            if (!isLoggedIn) {
                layoutProfileMain.setVisibility(View.GONE);
                layoutLoginForm.setVisibility(View.VISIBLE);
            }
        });

        btnBackLogin.setOnClickListener(v -> {
            layoutLoginForm.setVisibility(View.GONE);
            layoutProfileMain.setVisibility(View.VISIBLE);
        });

        btnRegister.setOnClickListener(v -> {
            androidx.navigation.NavController nav = Navigation.findNavController(v);
            if (nav.getCurrentDestination() != null
                    && nav.getCurrentDestination().getId() == R.id.profileFragment) {
                nav.navigate(R.id.registerFragment);
            }
        });

        btnLogin.setOnClickListener(v -> performLogin());

        btnLoginGoogle.setOnClickListener(v -> GoogleAuthHelper.startGoogleSignIn(requireContext()));

        btnForgotPassword.setOnClickListener(v -> AuthPasswordDialogs.showForgotPasswordDialog(
                requireContext(),
                etEmail.getText().toString().trim(),
                resetEmail -> {
                    etEmail.setText(resetEmail);
                    etPassword.setText("");
                    etPassword.requestFocus();
                }
        ));

        btnLogout.setOnClickListener(v -> {
            sharedViewModel.clearWatchlistOnLogout();
            checkLoginState();
            Toast.makeText(getContext(), "Đã đăng xuất", Toast.LENGTH_SHORT).show();
        });

        btnWatchlist.setOnClickListener(v -> {
            if (!isLoggedIn) {
                Toast.makeText(getContext(), "Vui lòng đăng nhập để sử dụng Watchlist", Toast.LENGTH_SHORT).show();
                layoutProfileMain.setVisibility(View.GONE);
                layoutLoginForm.setVisibility(View.VISIBLE);
            } else {
                androidx.navigation.NavController nav = Navigation.findNavController(v);
                if (nav.getCurrentDestination() != null
                        && nav.getCurrentDestination().getId() == R.id.profileFragment) {
                    nav.navigate(R.id.watchlistFragment);
                }
            }
        });

        rowChangePassword.setOnClickListener(v -> {
            if (isLoggedIn) {
                AuthPasswordDialogs.showChangePasswordDialog(requireContext(), authSessionManager);
            }
        });

        rowShare.setOnClickListener(v -> {
            Intent shareIntent = new Intent(Intent.ACTION_SEND);
            shareIntent.setType("text/plain");
            shareIntent.putExtra(Intent.EXTRA_SUBJECT, "CryptoTracker");
            shareIntent.putExtra(Intent.EXTRA_TEXT, "Theo dõi thị trường tiền mã hóa thời gian thực với CryptoTracker (NT118 - UIT).");
            startActivity(Intent.createChooser(shareIntent, "Chia sẻ CryptoTracker"));
        });

        rowAbout.setOnClickListener(v -> new AlertDialog.Builder(requireContext())
                .setTitle("CryptoTracker")
                .setMessage("Phiên bản 1.0\nĐồ án môn Phát triển ứng dụng trên thiết bị di động (NT118 - UIT).\nTheo dõi giá thời gian thực, phân tích phái sinh đa sàn, quản lý Watchlist và Danh mục đầu tư đồng bộ đám mây.")
                .setPositiveButton("Đóng", null)
                .show());
    }

    private void performLogin() {
        String email = etEmail.getText().toString().trim();
        String password = etPassword.getText().toString().trim();

        if (email.isEmpty() || password.isEmpty()) {
            Toast.makeText(getContext(), "Vui lòng nhập Email và Mật khẩu", Toast.LENGTH_SHORT).show();
            return;
        }

        btnLogin.setEnabled(false);
        btnRegister.setEnabled(false);
        btnLogin.setText("Đang đăng nhập...");

        OkHttpClient client = RetrofitClient.getSharedHttpClient();
        try {
            JSONObject jsonBody = new JSONObject();
            jsonBody.put("email", email);
            jsonBody.put("password", password);

            RequestBody body = RequestBody.create(MediaType.parse("application/json; charset=utf-8"), jsonBody.toString());

            Request request = new Request.Builder()
                    .url(ApiConfig.SUPABASE_URL + "/auth/v1/token?grant_type=password")
                    .addHeader("apikey", ApiConfig.SUPABASE_KEY)
                    .addHeader("Authorization", "Bearer " + ApiConfig.SUPABASE_KEY)
                    .post(body)
                    .build();

            if (activeLoginCall != null) activeLoginCall.cancel();
            activeLoginCall = client.newCall(request);
            activeLoginCall.enqueue(new Callback() {
                @Override
                public void onFailure(@NonNull Call call, @NonNull IOException e) {
                    if (!call.isCanceled()) {
                        resetButtons("Lỗi mạng: " + e.getMessage());
                    }
                }

                @Override
                public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                    if (call.isCanceled()) return;
                    String responseData = response.body() != null ? response.body().string() : "";

                    if (response.isSuccessful()) {
                        try {
                            JSONObject jsonRes = new JSONObject(responseData);
                            String accessToken = jsonRes.getString("access_token");
                            String refreshToken = jsonRes.optString("refresh_token", "");
                            JSONObject userObj = jsonRes.getJSONObject("user");
                            String userEmail = userObj.getString("email");
                            String userId = userObj.optString("id", "");

                            authSessionManager.saveSession(accessToken, refreshToken, userEmail, userId);

                            if (getActivity() != null && isAdded()) {
                                getActivity().runOnUiThread(() -> {
                                    if (!isAdded()) return;
                                    Toast.makeText(getContext(), "Đăng nhập thành công!", Toast.LENGTH_SHORT).show();
                                    sharedViewModel.onAccountAuthenticated();
                                    checkLoginState();
                                    resetButtons(null);
                                    etEmail.setText("");
                                    etPassword.setText("");
                                });
                            }
                        } catch (Exception e) {
                            resetButtons("Lỗi đọc dữ liệu máy chủ: " + e.getMessage());
                        }
                    } else {
                        try {
                            JSONObject errJson = new JSONObject(responseData);
                            String msg = errJson.optString("error_description", errJson.optString("msg", "Sai thông tin đăng nhập"));
                            resetButtons("Lỗi: " + msg);
                        } catch (Exception e) {
                            resetButtons("Đăng nhập thất bại (HTTP " + response.code() + ")");
                        }
                    }
                }
            });
        } catch (Exception e) {
            resetButtons("Lỗi tạo yêu cầu: " + e.getMessage());
        }
    }

    private void resetButtons(String errorMessage) {
        if (getActivity() != null && isAdded()) {
            getActivity().runOnUiThread(() -> {
                if (!isAdded()) return;
                btnLogin.setEnabled(true);
                btnRegister.setEnabled(true);
                btnLogin.setText("Đăng nhập");
                if (errorMessage != null) {
                    Toast.makeText(getContext(), errorMessage, Toast.LENGTH_SHORT).show();
                }
            });
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (activeLoginCall != null) {
            activeLoginCall.cancel();
            activeLoginCall = null;
        }
    }
}
