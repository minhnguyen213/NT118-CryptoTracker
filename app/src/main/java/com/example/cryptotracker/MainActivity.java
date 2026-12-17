package com.example.cryptotracker;

import android.graphics.Color;
import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.WindowCompat;
import androidx.lifecycle.ViewModelProvider;

import com.example.cryptotracker.ui.CoinGlassComposeBridge;

public class MainActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Enforce Light Mode system bars by default before Compose mounts;
        // CoinGlassTheme immediately updates system bars when user switches mode in Settings.
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        getWindow().setStatusBarColor(Color.WHITE);
        getWindow().setNavigationBarColor(Color.WHITE);
        WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView())
                .setAppearanceLightStatusBars(true);
        WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView())
                .setAppearanceLightNavigationBars(true);

        // Preserve existing SharedViewModel (CoinGecko API pipeline) and bind directly into Compose UI
        SharedViewModel sharedViewModel = new ViewModelProvider(this).get(SharedViewModel.class);
        CoinGlassComposeBridge.mount(this, sharedViewModel);
    }
}
