package com.example.cryptotracker;

import androidx.annotation.NonNull;
import java.util.Locale;

/**
 * Bản ghi tài sản nắm giữ đồng bộ với bảng public.portfolio_holdings (gắn portfolio_id FK -> public.portfolios).
 */
public class PortfolioHolding {
    private final long portfolioId;
    private final String coinId;
    private final String coinSymbol;
    private final String coinName;
    private final String coinImage;
    private final double quantity;
    private final double avgBuyPrice;
    private final String createdAt;
    private final String updatedAt;

    public PortfolioHolding(long portfolioId,
                            @NonNull String coinId,
                            @NonNull String coinSymbol,
                            @NonNull String coinName,
                            @NonNull String coinImage,
                            double quantity,
                            double avgBuyPrice,
                            @NonNull String createdAt,
                            @NonNull String updatedAt) {
        this.portfolioId = portfolioId;
        this.coinId = coinId.trim();
        this.coinSymbol = coinSymbol.trim().toUpperCase(Locale.US);
        this.coinName = coinName.trim().isEmpty() ? this.coinSymbol : coinName.trim();
        this.coinImage = coinImage.trim();
        this.quantity = quantity;
        this.avgBuyPrice = avgBuyPrice;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public long getPortfolioId() {
        return portfolioId;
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

    public double getQuantity() {
        return quantity;
    }

    public double getAvgBuyPrice() {
        return avgBuyPrice;
    }

    @NonNull
    public String getCreatedAt() {
        return createdAt;
    }

    @NonNull
    public String getUpdatedAt() {
        return updatedAt;
    }

    public double getCostBasis() {
        return quantity * avgBuyPrice;
    }
}
