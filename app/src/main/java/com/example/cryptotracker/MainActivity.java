package com.example.cryptotracker;

import android.os.Bundle;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.navigation.NavController;
import androidx.navigation.fragment.NavHostFragment;
import androidx.navigation.ui.NavigationUI;
import com.example.cryptotracker.databinding.ActivityMainBinding;

public class MainActivity extends AppCompatActivity {
    private ActivityMainBinding binding;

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

        NavHostFragment navHostFragment = (NavHostFragment) getSupportFragmentManager().findFragmentById(R.id.nav_host_fragment);
        if (navHostFragment != null) {
            NavController navController = navHostFragment.getNavController();
            NavigationUI.setupWithNavController(binding.bottomNavigation, navController);
            setupFloatingAiBubble(navController);
        }
    }

    @android.annotation.SuppressLint("ClickableViewAccessibility")
    private void setupFloatingAiBubble(NavController navController) {
        android.view.View bubble = binding.fabAiBubble;
        if (bubble == null) return;

        // Hide floating bubble when already inside AI Assistant chat screen
        navController.addOnDestinationChangedListener((controller, destination, arguments) -> {
            int destId = destination.getId();
            boolean hide = destId == R.id.aiAssistantFragment || destId == R.id.registerFragment;
            bubble.setVisibility(hide ? android.view.View.GONE : android.view.View.VISIBLE);
        });

        // Draggable chat bubble + tap to open AI Assistant
        final float[] dX = {0f};
        final float[] dY = {0f};
        final float[] downRawX = {0f};
        final float[] downRawY = {0f};
        final boolean[] isDragging = {false};
        final float touchSlop = android.view.ViewConfiguration.get(this).getScaledTouchSlop();

        bubble.setOnTouchListener((v, event) -> {
            switch (event.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    dX[0] = v.getX() - event.getRawX();
                    dY[0] = v.getY() - event.getRawY();
                    downRawX[0] = event.getRawX();
                    downRawY[0] = event.getRawY();
                    isDragging[0] = false;
                    return true;

                case android.view.MotionEvent.ACTION_MOVE:
                    float moveDistX = Math.abs(event.getRawX() - downRawX[0]);
                    float moveDistY = Math.abs(event.getRawY() - downRawY[0]);
                    if (moveDistX > touchSlop || moveDistY > touchSlop) {
                        isDragging[0] = true;
                        android.view.View parent = (android.view.View) v.getParent();
                        float maxX = Math.max(0f, parent.getWidth() - v.getWidth());
                        float maxY = Math.max(0f, binding.bottomNavDivider.getTop() - v.getHeight());
                        float newX = Math.max(0f, Math.min(maxX, event.getRawX() + dX[0]));
                        float newY = Math.max(0f, Math.min(maxY, event.getRawY() + dY[0]));
                        v.setX(newX);
                        v.setY(newY);
                    }
                    return true;

                case android.view.MotionEvent.ACTION_UP:
                    if (!isDragging[0]) {
                        v.performClick();
                        if (navController.getCurrentDestination() == null
                                || navController.getCurrentDestination().getId() != R.id.aiAssistantFragment) {
                            navController.navigate(R.id.aiAssistantFragment);
                        }
                    }
                    return true;

                default:
                    return false;
            }
        });
    }
}
