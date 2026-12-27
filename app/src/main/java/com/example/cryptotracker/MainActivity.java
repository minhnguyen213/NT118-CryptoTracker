package com.example.cryptotracker;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavController;
import androidx.navigation.fragment.NavHostFragment;
import androidx.navigation.ui.NavigationUI;
import com.example.cryptotracker.databinding.ActivityMainBinding;

public class MainActivity extends AppCompatActivity {
    private ActivityMainBinding binding;
    private SharedViewModel sharedViewModel;
    private NavController navController;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        // Đảm bảo icon thanh trạng thái và thanh điều hướng hiển thị tối rõ nét trên nền trắng
        WindowInsetsControllerCompat controller =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        if (controller != null) {
            controller.setAppearanceLightStatusBars(true);
            controller.setAppearanceLightNavigationBars(true);
        }

        // Xử lý WindowInsets chuẩn Android 15+ (targetSdk 37): tránh đè status bar & tránh cụt bottom nav
        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (v, windowInsets) -> {
            Insets systemBars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());
            Insets ime = windowInsets.getInsets(WindowInsetsCompat.Type.ime());
            int bottomInset = Math.max(systemBars.bottom, ime.bottom);
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, bottomInset);
            return WindowInsetsCompat.CONSUMED;
        });

        sharedViewModel = new ViewModelProvider(this).get(SharedViewModel.class);

        NavHostFragment navHostFragment = (NavHostFragment) getSupportFragmentManager().findFragmentById(R.id.nav_host_fragment);
        if (navHostFragment != null) {
            navController = navHostFragment.getNavController();
            NavigationUI.setupWithNavController(binding.bottomNavigation, navController);
        }

        handleOAuthIntentIfNeeded(getIntent());
    }

    @Override
    protected void onNewIntent(@NonNull Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleOAuthIntentIfNeeded(intent);
    }

    private void handleOAuthIntentIfNeeded(Intent intent) {
        if (!GoogleAuthHelper.isOAuthCallbackIntent(intent)) return;

        // Tránh xử lý lặp mã PKCE dùng 1 lần khi xoay màn hình
        Intent copy = new Intent(intent);
        intent.setData(null);

        Toast.makeText(this, "Đang xác thực tài khoản Google...", Toast.LENGTH_SHORT).show();
        GoogleAuthHelper.handleOAuthCallback(
                this,
                copy,
                sharedViewModel.getAuthSessionManager(),
                new GoogleAuthHelper.AuthCallback() {
                    @Override
                    public void onSuccess(@NonNull String email) {
                        if (isFinishing() || isDestroyed()) return;
                        sharedViewModel.syncWatchlistIfLoggedIn(true);
                        sharedViewModel.syncPortfolioIfLoggedIn(true);
                        sharedViewModel.notifyAuthStateChanged();
                        Toast.makeText(MainActivity.this,
                                "Đăng nhập Google thành công: " + email,
                                Toast.LENGTH_LONG).show();
                        if (navController != null
                                && navController.getCurrentDestination() != null
                                && navController.getCurrentDestination().getId() == R.id.registerFragment) {
                            navController.navigateUp();
                        }
                    }

                    @Override
                    public void onError(@NonNull String message) {
                        if (isFinishing() || isDestroyed()) return;
                        Toast.makeText(MainActivity.this, message, Toast.LENGTH_LONG).show();
                    }
                }
        );
    }
}
