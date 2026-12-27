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

public class WatchlistAdapter extends RecyclerView.Adapter<WatchlistAdapter.WatchlistViewHolder> {

    private static final int COLOR_PRICE_DEFAULT = Color.parseColor("#14171F");
    private static final int COLOR_UP = Color.parseColor("#26B070");
    private static final int COLOR_DOWN = Color.parseColor("#E23C59");

    public interface OnRemoveClickListener {
        void onRemove(@NonNull CryptoCoin coin);
    }

    private final OnRemoveClickListener removeClickListener;
    private List<CryptoCoin> coinList = new ArrayList<>();
    private final Map<String, Integer> symbolToIndexMap = new HashMap<>();
    private final Map<String, Long> lastUpdateMap = new HashMap<>();

    public WatchlistAdapter(@NonNull OnRemoveClickListener removeClickListener) {
        this.removeClickListener = removeClickListener;
    }

    public void submitList(List<CryptoCoin> newList) {
        this.coinList = newList != null ? new ArrayList<>(newList) : new ArrayList<>();
        buildIndexMap();
        notifyDataSetChanged();
    }

    private void buildIndexMap() {
        symbolToIndexMap.clear();
        for (int i = 0; i < coinList.size(); i++) {
            String sym = coinList.get(i).getSymbol();
            if (sym != null && !sym.isEmpty()) {
                String pair = sym.toUpperCase(Locale.US) + "USDT";
                if (!symbolToIndexMap.containsKey(pair)) {
                    symbolToIndexMap.put(pair, i);
                }
            }
        }
    }

    public void updatePricesBatch(Map<String, Double> updates) {
        if (updates == null || updates.isEmpty() || coinList.isEmpty()) return;
        for (Map.Entry<String, Double> entry : updates.entrySet()) {
            updatePriceRealTime(entry.getKey(), entry.getValue());
        }
    }

    private void updatePriceRealTime(String binanceSymbol, double newPrice) {
        Integer index = symbolToIndexMap.get(binanceSymbol);
        if (index == null || index >= coinList.size()) return;

        CryptoCoin coin = coinList.get(index);
        double oldPrice = coin.getCurrentPrice();
        if (oldPrice == newPrice) return;
        if (oldPrice > 0 && (newPrice > oldPrice * 4.0 || newPrice < oldPrice * 0.25)) return;

        long now = System.currentTimeMillis();
        Long last = lastUpdateMap.get(binanceSymbol);
        if (last != null && now - last < 1000L) return;
        lastUpdateMap.put(binanceSymbol, now);

        String payload = (oldPrice > 0 && newPrice < oldPrice) ? "PRICE_DOWN" : "PRICE_UP";
        coin.setCurrentPrice(newPrice);
        notifyItemChanged(index, payload);
    }

    @NonNull
    @Override
    public WatchlistViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_watchlist, parent, false);
        return new WatchlistViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull WatchlistViewHolder holder, int position, @NonNull List<Object> payloads) {
        if (!payloads.isEmpty()) {
            String payload = (String) payloads.get(0);
            CryptoCoin coin = coinList.get(position);
            holder.tvPrice.setText(formatPrice(coin.getCurrentPrice()));
            if ("PRICE_UP".equals(payload)) {
                holder.tvPrice.setTextColor(COLOR_UP);
            } else if ("PRICE_DOWN".equals(payload)) {
                holder.tvPrice.setTextColor(COLOR_DOWN);
            }
            holder.tvPrice.postDelayed(() -> holder.tvPrice.setTextColor(COLOR_PRICE_DEFAULT), 500);
        } else {
            super.onBindViewHolder(holder, position, payloads);
        }
    }

    @Override
    public void onBindViewHolder(@NonNull WatchlistViewHolder holder, int position) {
        CryptoCoin coin = coinList.get(position);
        String symbol = coin.getSymbol() != null ? coin.getSymbol().toUpperCase(Locale.US) : "";

        holder.tvSymbol.setText(symbol);
        holder.tvName.setText(coin.getName() != null ? coin.getName() : symbol);
        holder.tvVolume.setText(coin.getTotalVolume() > 0 ? formatShortVolume(coin.getTotalVolume()) : "--");
        holder.tvPrice.setText(coin.getCurrentPrice() > 0 ? formatPrice(coin.getCurrentPrice()) : "--");
        holder.tvPrice.setTextColor(COLOR_PRICE_DEFAULT);

        double change = coin.getPriceChangePercentage24h();
        if (change >= 0) {
            holder.tvChange.setText(String.format(Locale.US, "+%.2f%%", change));
            holder.tvChange.setBackgroundResource(R.drawable.bg_change_up);
        } else {
            holder.tvChange.setText(String.format(Locale.US, "%.2f%%", change));
            holder.tvChange.setBackgroundResource(R.drawable.bg_change_down);
        }

        CoinLogoHelper.bindLogo(
                holder.logoBox,
                holder.ivLogo,
                holder.tvFallback,
                symbol,
                coin.getImageUrl()
        );

        holder.btnRemove.setOnClickListener(v -> removeClickListener.onRemove(coin));

        holder.itemView.setOnClickListener(v -> {
            androidx.navigation.NavController nav = Navigation.findNavController(v);
            if (nav.getCurrentDestination() != null
                    && nav.getCurrentDestination().getId() == R.id.detailFragment) {
                return;
            }
            Bundle bundle = new Bundle();
            bundle.putString("coinId", coin.getId());
            bundle.putString("coinName", coin.getName());
            bundle.putString("coinSymbol", symbol);
            bundle.putDouble("coinPrice", coin.getCurrentPrice());
            bundle.putString("coinImage", coin.getImageUrl());
            bundle.putDouble("coinChange24h", coin.getPriceChangePercentage24h());
            bundle.putDouble("coinHigh24h", coin.getHigh24h());
            bundle.putDouble("coinLow24h", coin.getLow24h());
            bundle.putDouble("coinVolume24h", coin.getTotalVolume());
            bundle.putDouble("coinMarketCap", coin.getMarketCap());
            bundle.putInt("coinRank", coin.getMarketCapRank());

            nav.navigate(R.id.detailFragment, bundle);
        });
    }

    private String formatPrice(double price) {
        if (price <= 0) return "--";
        if (price < 0.00001) return String.format(Locale.US, "$%.8f", price);
        if (price < 0.0001) return String.format(Locale.US, "$%.7f", price);
        if (price < 0.001) return String.format(Locale.US, "$%.6f", price);
        if (price < 0.01) return String.format(Locale.US, "$%.5f", price);
        if (price < 1.0) return String.format(Locale.US, "$%.4f", price);
        if (price >= 1000.0) return String.format(Locale.US, "$%,.1f", price);
        return String.format(Locale.US, "$%,.2f", price);
    }

    private String formatShortVolume(double volume) {
        if (volume >= 1_000_000_000) return String.format(Locale.US, "$%.1fB", volume / 1_000_000_000.0);
        if (volume >= 1_000_000) return String.format(Locale.US, "$%.1fM", volume / 1_000_000.0);
        if (volume >= 1_000) return String.format(Locale.US, "$%.1fK", volume / 1_000.0);
        return String.format(Locale.US, "$%.0f", volume);
    }

    @Override
    public int getItemCount() {
        return coinList.size();
    }

    static class WatchlistViewHolder extends RecyclerView.ViewHolder {
        View logoBox;
        ImageView ivLogo, btnRemove;
        TextView tvFallback, tvSymbol, tvName, tvVolume, tvPrice, tvChange;

        WatchlistViewHolder(@NonNull View itemView) {
            super(itemView);
            logoBox = itemView.findViewById(R.id.layoutWatchlistLogoBox);
            ivLogo = itemView.findViewById(R.id.ivWatchlistLogo);
            tvFallback = itemView.findViewById(R.id.tvWatchlistLogoFallback);
            tvSymbol = itemView.findViewById(R.id.tvWatchlistSymbol);
            tvName = itemView.findViewById(R.id.tvWatchlistName);
            tvVolume = itemView.findViewById(R.id.tvWatchlistVolume);
            tvPrice = itemView.findViewById(R.id.tvWatchlistPrice);
            tvChange = itemView.findViewById(R.id.tvWatchlistChange);
            btnRemove = itemView.findViewById(R.id.btnRemoveWatchlist);
        }
    }
}
