package com.example.cryptotracker;

import android.content.Context;
import android.content.SharedPreferences;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.lang.reflect.Type;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class PaperTradingRepository {

    public static final double INITIAL_USDT = 10_000.0;
    private static final String PREFS_NAME = "PaperTradingPrefs";
    private static final String KEY_USDT = "usdt_balance";
    private static final String KEY_POSITIONS = "positions_json";
    private static final String KEY_HISTORY = "history_json";

    public static class PaperPosition {
        public String symbol;
        public String name;
        public double quantity;
        public double avgEntryPrice;

        public PaperPosition(String symbol, String name, double quantity, double avgEntryPrice) {
            this.symbol = symbol;
            this.name = name;
            this.quantity = quantity;
            this.avgEntryPrice = avgEntryPrice;
        }
    }

    public static class PaperOrder {
        public String symbol;
        public boolean isBuy;
        public double price;
        public double quantity;
        public double totalUsd;
        public double realizedPnlUsd;
        public String timeLabel;

        public PaperOrder(String symbol, boolean isBuy, double price, double quantity,
                          double totalUsd, double realizedPnlUsd, String timeLabel) {
            this.symbol = symbol;
            this.isBuy = isBuy;
            this.price = price;
            this.quantity = quantity;
            this.totalUsd = totalUsd;
            this.realizedPnlUsd = realizedPnlUsd;
            this.timeLabel = timeLabel;
        }
    }

    private final SharedPreferences prefs;
    private final Gson gson = new Gson();
    private final SimpleDateFormat timeFmt = new SimpleDateFormat("dd/MM HH:mm:ss", Locale.US);

    private double usdtBalance;
    private final List<PaperPosition> positions = new ArrayList<>();
    private final List<PaperOrder> history = new ArrayList<>();

    public PaperTradingRepository(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        loadState();
    }

    private void loadState() {
        usdtBalance = Double.longBitsToDouble(
                prefs.getLong(KEY_USDT, Double.doubleToRawLongBits(INITIAL_USDT))
        );
        positions.clear();
        history.clear();
        try {
            String posJson = prefs.getString(KEY_POSITIONS, null);
            if (posJson != null) {
                Type type = new TypeToken<List<PaperPosition>>() {}.getType();
                List<PaperPosition> loaded = gson.fromJson(posJson, type);
                if (loaded != null) positions.addAll(loaded);
            }
            String histJson = prefs.getString(KEY_HISTORY, null);
            if (histJson != null) {
                Type type = new TypeToken<List<PaperOrder>>() {}.getType();
                List<PaperOrder> loaded = gson.fromJson(histJson, type);
                if (loaded != null) history.addAll(loaded);
            }
        } catch (Exception ignored) {
        }
    }

    private void saveState() {
        prefs.edit()
                .putLong(KEY_USDT, Double.doubleToRawLongBits(usdtBalance))
                .putString(KEY_POSITIONS, gson.toJson(positions))
                .putString(KEY_HISTORY, gson.toJson(history))
                .apply();
    }

    public double getUsdtBalance() {
        return usdtBalance;
    }

    public List<PaperPosition> getPositions() {
        return new ArrayList<>(positions);
    }

    public List<PaperOrder> getHistory() {
        return new ArrayList<>(history);
    }

    public PaperPosition findPosition(String symbol) {
        for (PaperPosition p : positions) {
            if (p.symbol.equalsIgnoreCase(symbol)) return p;
        }
        return null;
    }

    public String executeBuy(String symbol, String name, double livePrice, double usdtAmount) {
        if (livePrice <= 0) return "Chưa có giá thị trường hợp lệ.";
        if (usdtAmount <= 0) return "Vui lòng nhập số USDT lớn hơn 0.";
        if (usdtAmount > usdtBalance + 0.0001) return "Số dư USDT ảo không đủ.";

        double spend = Math.min(usdtAmount, usdtBalance);
        double qtyBought = spend / livePrice;
        usdtBalance = Math.max(0.0, usdtBalance - spend);

        PaperPosition existing = findPosition(symbol);
        if (existing == null) {
            positions.add(0, new PaperPosition(symbol.toUpperCase(Locale.ROOT), name, qtyBought, livePrice));
        } else {
            double totalCost = existing.quantity * existing.avgEntryPrice + spend;
            existing.quantity += qtyBought;
            existing.avgEntryPrice = totalCost / existing.quantity;
        }

        history.add(0, new PaperOrder(
                symbol.toUpperCase(Locale.ROOT),
                true,
                livePrice,
                qtyBought,
                spend,
                0.0,
                timeFmt.format(new Date())
        ));
        if (history.size() > 80) history.remove(history.size() - 1);
        saveState();
        return null; // success
    }

    public String executeSell(String symbol, double livePrice, double qtyToSell) {
        if (livePrice <= 0) return "Chưa có giá thị trường hợp lệ.";
        PaperPosition existing = findPosition(symbol);
        if (existing == null || existing.quantity <= 0) return "Bạn không nắm giữ " + symbol + ".";
        if (qtyToSell <= 0) return "Vui lòng nhập số lượng bán lớn hơn 0.";
        if (qtyToSell > existing.quantity * 1.0001) return "Số lượng bán vượt quá số đang nắm giữ.";

        double sellQty = Math.min(qtyToSell, existing.quantity);
        double proceedsUsd = sellQty * livePrice;
        double realizedPnl = (livePrice - existing.avgEntryPrice) * sellQty;

        usdtBalance += proceedsUsd;
        existing.quantity -= sellQty;
        if (existing.quantity < 1e-8) {
            positions.remove(existing);
        }

        history.add(0, new PaperOrder(
                symbol.toUpperCase(Locale.ROOT),
                false,
                livePrice,
                sellQty,
                proceedsUsd,
                realizedPnl,
                timeFmt.format(new Date())
        ));
        if (history.size() > 80) history.remove(history.size() - 1);
        saveState();
        return null; // success
    }

    public void resetAccount() {
        usdtBalance = INITIAL_USDT;
        positions.clear();
        history.clear();
        saveState();
    }
}
