package com.example.cryptotracker;

import android.graphics.Color;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.navigation.Navigation;
import androidx.recyclerview.widget.RecyclerView;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class PortfolioAdapter extends RecyclerView.Adapter<PortfolioAdapter.HoldingViewHolder> {

    private static final int COLOR_PRIMARY = Color.parseColor("#14171F");
    private static final int COLOR_UP = Color.parseColor("#26B070");
    private static final int COLOR_DOWN = Color.parseColor("#E23C59");

    public interface OnEditClickListener {
        void onEdit(@NonNull PortfolioAsset asset);
    }

    private final OnEditClickListener editClickListener;
    private List<PortfolioAsset> assets = new ArrayList<>();
    private final Map<String, Integer> symbolToIndexMap = new HashMap<>();
    private final Map<String, Long> lastUpdateMap = new HashMap<>();
    private boolean privacyHidden = false;

    public PortfolioAdapter(@NonNull OnEditClickListener editClickListener) {
        this.editClickListener = editClickListener;
    }

    public void submitList(List<PortfolioAsset> newList) {
        this.assets = newList != null ? new ArrayList<>(newList) : new ArrayList<>();
        buildIndexMap();
        notifyDataSetChanged();
    }

    public List<PortfolioAsset> getAssets() {
        return assets;
    }

    public void setPrivacyHidden(boolean hidden) {
        if (this.privacyHidden != hidden) {
            this.privacyHidden = hidden;
            notifyDataSetChanged();
        }
    }

    private void buildIndexMap() {
        symbolToIndexMap.clear();
        for (int i = 0; i < assets.size(); i++) {
            String sym = assets.get(i).getCoinSymbol();
            if (!sym.isEmpty()) {
                String pair = sym.toUpperCase(Locale.US) + "USDT";
                if (!symbolToIndexMap.containsKey(pair)) {
                    symbolToIndexMap.put(pair, i);
                }
            }
        }
    }

    /**
     * Cập nhật giá realtime theo batch từ Binance WebSocket (throttle 1 giây/coin).
     * @return true nếu có ít nhất 1 tài sản thay đổi giá.
     */
    public boolean updatePricesBatch(Map<String, Double> updates) {
        if (updates == null || updates.isEmpty() || assets.isEmpty()) return false;
        boolean anyChanged = false;
        long now = System.currentTimeMillis();

        for (Map.Entry<String, Double> entry : updates.entrySet()) {
            String binanceSym = entry.getKey();
            Integer idx = symbolToIndexMap.get(binanceSym);
            if (idx == null || idx >= assets.size()) continue;

            Long last = lastUpdateMap.get(binanceSym);
            if (last != null && now - last < 1000L) continue;

            PortfolioAsset asset = assets.get(idx);
            double newPrice = entry.getValue();
            double oldPrice = asset.getCurrentPrice();
            if (newPrice <= 0 || oldPrice == newPrice) continue;
            if (oldPrice > 0 && (newPrice > oldPrice * 4.0 || newPrice < oldPrice * 0.25)) continue;

            lastUpdateMap.put(binanceSym, now);
            String payload = (oldPrice > 0 && newPrice < oldPrice) ? "PRICE_DOWN" : "PRICE_UP";
            asset.setCurrentPrice(newPrice);
            notifyItemChanged(idx, payload);
            anyChanged = true;
        }
        return anyChanged;
    }

    @NonNull
    @Override
    public HoldingViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_portfolio_holding, parent, false);
        return new HoldingViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull HoldingViewHolder holder, int position, @NonNull List<Object> payloads) {
        if (!payloads.isEmpty()) {
            String payload = (String) payloads.get(0);
            PortfolioAsset asset = assets.get(position);
            bindDynamicNumbers(holder, asset);
            holder.tvPrice.setTextColor("PRICE_DOWN".equals(payload) ? COLOR_DOWN : COLOR_UP);
            holder.tvPrice.postDelayed(() -> holder.tvPrice.setTextColor(COLOR_PRIMARY), 450);
        } else {
            super.onBindViewHolder(holder, position, payloads);
        }
    }

    @Override
    public void onBindViewHolder(@NonNull HoldingViewHolder holder, int position) {
        PortfolioAsset asset = assets.get(position);

        holder.tvSymbol.setText(asset.getCoinSymbol());
        holder.tvPrice.setTextColor(COLOR_PRIMARY);

        CoinLogoHelper.bindLogo(
                holder.logoBox,
                holder.ivLogo,
                holder.tvFallback,
                asset.getCoinSymbol(),
                asset.getImageUrl()
        );

        bindDynamicNumbers(holder, asset);

        // Cách B: Bấm vào dòng mở thẳng DetailFragment (biểu đồ nến), bấm icon bút để sửa/mua thêm/xóa
        holder.itemView.setOnClickListener(v -> {
            androidx.navigation.NavController nav = Navigation.findNavController(v);
            if (nav.getCurrentDestination() != null
                    && nav.getCurrentDestination().getId() == R.id.detailFragment) {
                return;
            }
            Bundle bundle = new Bundle();
            bundle.putString("coinId", asset.getCoinId());
            bundle.putString("coinName", asset.getCoinName());
            bundle.putString("coinSymbol", asset.getCoinSymbol());
            bundle.putDouble("coinPrice", asset.getCurrentPrice());
            bundle.putString("coinImage", asset.getImageUrl());
            bundle.putDouble("coinChange24h", asset.getPriceChange24hPct());
            bundle.putDouble("coinHigh24h", asset.getHigh24h());
            bundle.putDouble("coinLow24h", asset.getLow24h());
            bundle.putDouble("coinVolume24h", asset.getTotalVolume24h());
            bundle.putDouble("coinMarketCap", asset.getMarketCap());
            bundle.putInt("coinRank", asset.getMarketCapRank());
            nav.navigate(R.id.detailFragment, bundle);
        });

        holder.btnEdit.setOnClickListener(v -> editClickListener.onEdit(asset));
    }

    private void bindDynamicNumbers(HoldingViewHolder holder, PortfolioAsset asset) {
        holder.tvPrice.setText(formatPrice(asset.getCurrentPrice()));

        double chg24h = asset.getPriceChange24hPct();
        holder.tvChange24h.setText(String.format(Locale.US, "%s%.2f%%", chg24h >= 0 ? "+" : "", chg24h));
        holder.tvChange24h.setTextColor(chg24h >= 0 ? COLOR_UP : COLOR_DOWN);

        double pnlUsd = asset.getPnlUsd();
        double pnlPct = asset.getPnlPct();
        holder.tvPnl.setTextColor(pnlUsd >= 0 ? COLOR_UP : COLOR_DOWN);

        if (privacyHidden) {
            holder.tvValueUsd.setText("••••");
            holder.tvQuantity.setText("••• " + asset.getCoinSymbol());
            holder.tvPnl.setText(String.format(Locale.US, "%s%.1f%%", pnlPct >= 0 ? "+" : "", pnlPct));
        } else {
            holder.tvValueUsd.setText(formatMoney(asset.getCurrentValue()));
            holder.tvQuantity.setText(formatCompactQuantity(asset.getQuantity()) + " " + asset.getCoinSymbol());
            holder.tvPnl.setText(String.format(
                    Locale.US,
                    "%s (%s%.1f%%)",
                    formatCompactSignedMoney(pnlUsd),
                    pnlPct >= 0 ? "+" : "",
                    pnlPct
            ));
        }
    }

    @Override
    public int getItemCount() {
        return assets.size();
    }

    public static String formatPrice(double price) {
        if (price <= 0) return "$0.00";
        if (price < 0.00001) return String.format(Locale.US, "$%.8f", price);
        if (price < 0.0001) return String.format(Locale.US, "$%.7f", price);
        if (price < 0.001) return String.format(Locale.US, "$%.6f", price);
        if (price < 0.01) return String.format(Locale.US, "$%.5f", price);
        if (price < 1.0) return String.format(Locale.US, "$%.4f", price);
        if (price >= 1000.0) return String.format(Locale.US, "$%,.1f", price);
        return String.format(Locale.US, "$%,.2f", price);
    }

    public static String formatMoney(double val) {
        double abs = Math.abs(val);
        String prefix = val < 0 ? "-$" : "$";
        if (abs < 0.01 && abs > 0) return prefix + String.format(Locale.US, "%.4f", abs);
        if (abs >= 1_000_000.0) return prefix + String.format(Locale.US, "%,.0f", abs);
        return prefix + String.format(Locale.US, "%,.2f", abs);
    }

    public static String formatSignedMoney(double val) {
        String sign = val >= 0 ? "+" : "-";
        double abs = Math.abs(val);
        if (abs < 0.01 && abs > 0) return sign + "$" + String.format(Locale.US, "%.4f", abs);
        return sign + "$" + String.format(Locale.US, "%,.2f", abs);
    }

    public static String formatCompactSignedMoney(double val) {
        String sign = val >= 0 ? "+" : "-";
        double abs = Math.abs(val);
        if (abs >= 1_000_000.0) return sign + "$" + stripTrailingZeros(String.format(Locale.US, "%.2f", abs / 1_000_000.0)) + "M";
        if (abs >= 10_000.0) return sign + "$" + stripTrailingZeros(String.format(Locale.US, "%.1f", abs / 1_000.0)) + "K";
        if (abs >= 100.0) return sign + "$" + String.format(Locale.US, "%,.1f", abs);
        if (abs < 0.01 && abs > 0) return sign + "$" + String.format(Locale.US, "%.4f", abs);
        return sign + "$" + String.format(Locale.US, "%,.2f", abs);
    }

    public static String formatCompactQuantity(double qty) {
        double abs = Math.abs(qty);
        if (abs >= 1_000_000_000_000.0) return stripTrailingZeros(String.format(Locale.US, "%.2f", qty / 1_000_000_000_000.0)) + "T";
        if (abs >= 1_000_000_000.0) return stripTrailingZeros(String.format(Locale.US, "%.2f", qty / 1_000_000_000.0)) + "B";
        if (abs >= 1_000_000.0) return stripTrailingZeros(String.format(Locale.US, "%.2f", qty / 1_000_000.0)) + "M";
        if (abs >= 100_000.0) return stripTrailingZeros(String.format(Locale.US, "%.1f", qty / 1_000.0)) + "K";
        return formatQuantity(qty);
    }

    public static String formatQuantity(double qty) {
        if (qty >= 1000.0) return stripTrailingZeros(String.format(Locale.US, "%,.2f", qty));
        if (qty >= 1.0) return stripTrailingZeros(String.format(Locale.US, "%.4f", qty));
        return stripTrailingZeros(String.format(Locale.US, "%.6f", qty));
    }

    private static String stripTrailingZeros(String s) {
        if (!s.contains(".")) return s;
        int end = s.length();
        while (end > 0 && s.charAt(end - 1) == '0') end--;
        if (end > 0 && s.charAt(end - 1) == '.') end--;
        return s.substring(0, end);
    }

    static class HoldingViewHolder extends RecyclerView.ViewHolder {
        View logoBox;
        ImageView ivLogo, btnEdit;
        TextView tvFallback, tvSymbol, tvPnl, tvPrice, tvChange24h, tvValueUsd, tvQuantity;

        HoldingViewHolder(@NonNull View itemView) {
            super(itemView);
            logoBox = itemView.findViewById(R.id.layoutHoldingLogoBox);
            ivLogo = itemView.findViewById(R.id.ivHoldingLogo);
            tvFallback = itemView.findViewById(R.id.tvHoldingLogoFallback);
            tvSymbol = itemView.findViewById(R.id.tvHoldingSymbol);
            tvPnl = itemView.findViewById(R.id.tvHoldingPnl);
            tvPrice = itemView.findViewById(R.id.tvHoldingPrice);
            tvChange24h = itemView.findViewById(R.id.tvHoldingChange24h);
            tvValueUsd = itemView.findViewById(R.id.tvHoldingValueUsd);
            tvQuantity = itemView.findViewById(R.id.tvHoldingQuantity);
            btnEdit = itemView.findViewById(R.id.btnEditHolding);
        }
    }
}
