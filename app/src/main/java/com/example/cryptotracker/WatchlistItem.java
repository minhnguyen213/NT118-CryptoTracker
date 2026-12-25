package com.example.cryptotracker;

import androidx.annotation.NonNull;
import java.util.Locale;

/**
 * Bản ghi Watchlist đồng bộ với bảng public.watchlist trên Supabase PostgreSQL.
 */
public class WatchlistItem {
    private final String coinId;
    private final String coinSymbol;
    private final String coinName;
    private final String coinImage;
    private final String createdAt;

    public WatchlistItem(@NonNull String coinId,
                         @NonNull String coinSymbol,
                         @NonNull String coinName,
                         @NonNull String coinImage,
                         @NonNull String createdAt) {
        this.coinId = coinId.trim();
        this.coinSymbol = coinSymbol.trim().toUpperCase(Locale.US);
        this.coinName = coinName.trim().isEmpty() ? this.coinSymbol : coinName.trim();
        this.coinImage = coinImage.trim();
        this.createdAt = createdAt;
    }

    @NonNull
    public String getCoinId() {
        return coinId;
    }

    @NonNull
    public String getCoinSymbol() {
        return coinSymbol;
    }

    @NonNull
    public String getCoinName() {
        return coinName;
    }

    @NonNull
    public String getCoinImage() {
        return coinImage;
    }

    @NonNull
    public String getCreatedAt() {
        return createdAt;
    }

    public CryptoCoin toFallbackCryptoCoin() {
        return new CryptoCoin(coinId, coinSymbol, coinName, 0.0, 0.0, coinImage);
    }
}
