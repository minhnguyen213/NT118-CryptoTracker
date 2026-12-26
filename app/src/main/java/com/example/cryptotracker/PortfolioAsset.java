package com.example.cryptotracker;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Kết hợp PortfolioHolding từ Supabase với giá thị trường thực tế (CoinGecko + Binance WebSocket)
 * để tính toán giá trị hiện tại, biến động 24h và lời/lỗ (PnL).
 */
public class PortfolioAsset {
    private final PortfolioHolding holding;
    private double currentPrice;
    private final double priceChange24hPct;
    private final double high24h;
    private final double low24h;
    private final double totalVolume24h;
    private final double marketCap;
    private final int marketCapRank;
    private final String imageUrl;

    public PortfolioAsset(@NonNull PortfolioHolding holding, @Nullable CryptoCoin marketCoin) {
        this.holding = holding;
        if (marketCoin != null) {
            this.currentPrice = marketCoin.getCurrentPrice() > 0
                    ? marketCoin.getCurrentPrice()
                    : holding.getAvgBuyPrice();
            this.priceChange24hPct = marketCoin.getPriceChangePercentage24h();
            this.high24h = marketCoin.getHigh24h();
            this.low24h = marketCoin.getLow24h();
            this.totalVolume24h = marketCoin.getTotalVolume();
            this.marketCap = marketCoin.getMarketCap();
            this.marketCapRank = marketCoin.getMarketCapRank();
            String img = marketCoin.getImageUrl();
            this.imageUrl = (img != null && !img.isEmpty()) ? img : holding.getCoinImage();
        } else {
            this.currentPrice = holding.getAvgBuyPrice();
            this.priceChange24hPct = 0.0;
            this.high24h = 0.0;
            this.low24h = 0.0;
            this.totalVolume24h = 0.0;
            this.marketCap = 0.0;
            this.marketCapRank = 0;
            this.imageUrl = holding.getCoinImage();
        }
    }

    @NonNull
    public PortfolioHolding getHolding() {
        return holding;
    }

    public long getPortfolioId() {
        return holding.getPortfolioId();
    }

    @NonNull
    public String getCoinId() {
        return holding.getCoinId();
    }

    @NonNull
    public String getCoinSymbol() {
        return holding.getCoinSymbol();
    }

    @NonNull
    public String getCoinName() {
        return holding.getCoinName();
    }

    @NonNull
    public String getImageUrl() {
        return imageUrl != null ? imageUrl : "";
    }

    public double getQuantity() {
        return holding.getQuantity();
    }

    public double getAvgBuyPrice() {
        return holding.getAvgBuyPrice();
    }

    public double getCurrentPrice() {
        return currentPrice;
    }

    public void setCurrentPrice(double currentPrice) {
        if (currentPrice > 0) {
            this.currentPrice = currentPrice;
        }
    }

    public double getPriceChange24hPct() {
        return priceChange24hPct;
    }

    public double getHigh24h() {
        return high24h;
    }

    public double getLow24h() {
        return low24h;
    }

    public double getTotalVolume24h() {
        return totalVolume24h;
    }

    public double getMarketCap() {
        return marketCap;
    }

    public int getMarketCapRank() {
        return marketCapRank;
    }

    public double getCostBasis() {
        return holding.getCostBasis();
    }

    public double getCurrentValue() {
        return holding.getQuantity() * currentPrice;
    }

    public double getPnlUsd() {
        return getCurrentValue() - getCostBasis();
    }

    public double getPnlPct() {
        double cost = getCostBasis();
        if (cost <= 0.0) return 0.0;
        return (getPnlUsd() / cost) * 100.0;
    }

    public double getChange24hUsd() {
        double value = getCurrentValue();
        double denom = 1.0 + (priceChange24hPct / 100.0);
        if (denom <= 0.0001) return 0.0;
        double value24hAgo = value / denom;
        return value - value24hAgo;
    }
}
