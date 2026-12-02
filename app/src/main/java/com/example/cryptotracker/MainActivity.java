
package com.example.cryptotracker;

import android.os.Bundle;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.WindowCompat;
import androidx.navigation.NavController;
import androidx.navigation.fragment.NavHostFragment;
import androidx.navigation.ui.NavigationUI;

import com.example.cryptotracker.databinding.ActivityMainBinding;

public class MainActivity extends AppCompatActivity {

    private ActivityMainBinding binding;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        WindowCompat.setDecorFitsSystemWindows(getWindow(), true);

        getWindow().setStatusBarColor(
                getResources().getColor(R.color.bg_primary)
        );

        getWindow().setNavigationBarColor(
                getResources().getColor(R.color.bg_primary)
        );

        WindowCompat.getInsetsController(
                getWindow(),
                getWindow().getDecorView()
        ).setAppearanceLightStatusBars(true);

        WindowCompat.getInsetsController(
                getWindow(),
                getWindow().getDecorView()
        ).setAppearanceLightNavigationBars(true);

        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        // Luôn hiển thị Bottom Navigation để kiểm tra
        binding.bottomNavigation.setVisibility(View.VISIBLE);
        binding.bottomNavigation.bringToFront();

        NavHostFragment navHostFragment =
                (NavHostFragment) getSupportFragmentManager()
                        .findFragmentById(R.id.nav_host_fragment);

        if (navHostFragment != null) {
            NavController navController =
                    navHostFragment.getNavController();

            NavigationUI.setupWithNavController(
                    binding.bottomNavigation,
                    navController
            );

            // Visual-only transition: keep the same destinations and navigation callbacks.
            navController.addOnDestinationChangedListener((controller, destination, arguments) -> {
                binding.navHostFragment.animate().cancel();
                binding.navHostFragment.setAlpha(0f);
                binding.navHostFragment.animate()
                        .alpha(1f)
                        .setDuration(220L)
                        .setInterpolator(new DecelerateInterpolator(1.4f))
                        .start();
            });
        }
    }
}
