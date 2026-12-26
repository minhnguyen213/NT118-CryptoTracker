package com.example.cryptotracker;

import androidx.annotation.NonNull;
import java.util.Locale;

/**
 * Bản ghi lịch sử giao dịch Mua / Bán đồng bộ với bảng public.portfolio_transactions trên Supabase.
 */
public class PortfolioTransaction {
    public static final String TYPE_BUY = "BUY";
    public static final String TYPE_SELL = "SELL";

    private final long id;
    private final long portfolioId;
    private final String coinId;
    private final String coinSymbol;
    private final String coinName;
    private final String coinImage;
    private final String txType;
    private final double quantity;
    private final double priceUsd;
    private final double totalUsd;
    private final double realizedPnlUsd;
    private final String note;
    private final String transactedAt;

    public PortfolioTransaction(long id,
                                long portfolioId,
                                @NonNull String coinId,
                                @NonNull String coinSymbol,
                                @NonNull String coinName,
                                @NonNull String coinImage,
                                @NonNull String txType,
                                double quantity,
                                double priceUsd,
                                double totalUsd,
                                double realizedPnlUsd,
                                @NonNull String note,
                                @NonNull String transactedAt) {
        this.id = id;
        this.portfolioId = portfolioId;
        this.coinId = coinId.trim();
        this.coinSymbol = coinSymbol.trim().toUpperCase(Locale.US);
        this.coinName = coinName.trim().isEmpty() ? this.coinSymbol : coinName.trim();
        this.coinImage = coinImage.trim();
        this.txType = TYPE_SELL.equalsIgnoreCase(txType) ? TYPE_SELL : TYPE_BUY;
        this.quantity = quantity;
        this.priceUsd = priceUsd;
        this.totalUsd = totalUsd;
        this.realizedPnlUsd = realizedPnlUsd;
        this.note = note.trim();
        this.transactedAt = transactedAt;
    }

    public long getId() {
        return id;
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

    @NonNull
    public String getTxType() {
        return txType;
    }

    public boolean isSell() {
        return TYPE_SELL.equals(txType);
    }

    public double getQuantity() {
        return quantity;
    }

    public double getPriceUsd() {
        return priceUsd;
    }

    public double getTotalUsd() {
        return totalUsd;
    }

    public double getRealizedPnlUsd() {
        return realizedPnlUsd;
    }

    @NonNull
    public String getNote() {
        return note;
    }

    @NonNull
    public String getTransactedAt() {
        return transactedAt;
    }
}
