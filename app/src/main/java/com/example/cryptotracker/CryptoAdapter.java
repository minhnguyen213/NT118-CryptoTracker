package com.example.cryptotracker;

import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.bumptech.glide.Glide;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class CryptoAdapter extends RecyclerView.Adapter<CryptoAdapter.CryptoViewHolder> {

    private static final int COLOR_PRICE_DEFAULT = Color.parseColor("#14171F");
    private static final int COLOR_UP = Color.parseColor("#26B070");
    private static final int COLOR_DOWN = Color.parseColor("#E23C59");

    private List<CryptoCoin> coinList;
    private final Map<String, Integer> symbolToIndexMap = new HashMap<>();
    private final Map<String, Long> lastUpdateMap = new HashMap<>();

    public CryptoAdapter(List<CryptoCoin> coinList) {
        this.coinList = coinList;
    }

    public void updateData(List<CryptoCoin> newList) {
        this.coinList = newList;
        buildIndexMap();
        notifyDataSetChanged();
    }

    public void setFilteredList(List<CryptoCoin> filteredList) {
        this.coinList = filteredList;
        buildIndexMap();
        notifyDataSetChanged();
    }

    private void buildIndexMap() {
        symbolToIndexMap.clear();
        if (coinList == null) return;
        for (int i = 0; i < coinList.size(); i++) {
            String sym = coinList.get(i).getSymbol();
            if (sym == null || sym.isEmpty()) continue;
            String binanceSymbol = sym.toUpperCase() + "USDT";
            // Ưu tiên coin vốn hóa lớn hơn đứng đầu danh sách nếu có token nhỏ trùng mã
            if (!symbolToIndexMap.containsKey(binanceSymbol)) {
                symbolToIndexMap.put(binanceSymbol, i);
            }
        }
    }

    public void updatePricesBatch(Map<String, Double> updates) {
        if (updates == null || updates.isEmpty() || coinList == null || coinList.isEmpty()) return;
        for (Map.Entry<String, Double> entry : updates.entrySet()) {
            updatePriceRealTime(entry.getKey(), entry.getValue());
        }
    }

    public void updatePriceRealTime(String binanceSymbol, double newPrice) {
        Integer index = symbolToIndexMap.get(binanceSymbol);
        if (index != null && index < coinList.size()) {
            long currentTime = System.currentTimeMillis();
            if (lastUpdateMap.containsKey(binanceSymbol)) {
                if (currentTime - lastUpdateMap.get(binanceSymbol) < 1000) {
                    return;
                }
            }
            lastUpdateMap.put(binanceSymbol, currentTime);

            CryptoCoin coin = coinList.get(index);
            double oldPrice = coin.getCurrentPrice();

            if (oldPrice == newPrice) return;

            String payload = newPrice > oldPrice ? "PRICE_UP" : "PRICE_DOWN";

            coin.setCurrentPrice(newPrice);
            notifyItemChanged(index, payload);
        }
    }

    @NonNull
    @Override
    public CryptoViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_crypto, parent, false);
        return new CryptoViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull CryptoViewHolder holder, int position, @NonNull List<Object> payloads) {
        if (!payloads.isEmpty()) {
            String payload = (String) payloads.get(0);
            CryptoCoin coin = coinList.get(position);

            holder.tvCoinPrice.setText(formatPrice(coin.getCurrentPrice()));

            if ("PRICE_UP".equals(payload)) {
                holder.tvCoinPrice.setTextColor(COLOR_UP);
            } else if ("PRICE_DOWN".equals(payload)) {
                holder.tvCoinPrice.setTextColor(COLOR_DOWN);
            }

            holder.tvCoinPrice.postDelayed(() -> holder.tvCoinPrice.setTextColor(COLOR_PRICE_DEFAULT), 500);
        } else {
            super.onBindViewHolder(holder, position, payloads);
        }
    }

    @Override
    public void onBindViewHolder(@NonNull CryptoViewHolder holder, int position) {
        CryptoCoin coin = coinList.get(position);

        holder.tvCoinSymbol.setText(coin.getSymbol().toUpperCase());
        holder.tvCoinName.setText(coin.getName());
        holder.tvCoinVolume.setText(formatShortVolume(coin.getTotalVolume()));
        holder.tvCoinPrice.setText(formatPrice(coin.getCurrentPrice()));
        holder.tvCoinPrice.setTextColor(COLOR_PRICE_DEFAULT);

        double change = coin.getPriceChangePercentage24h();
        if (change >= 0) {
            holder.tvCoinChange.setText(String.format("+%.2f%%", change));
            holder.tvCoinChange.setBackgroundResource(R.drawable.bg_change_up);
        } else {
            holder.tvCoinChange.setText(String.format("%.2f%%", change));
            holder.tvCoinChange.setBackgroundResource(R.drawable.bg_change_down);
        }

        Glide.with(holder.itemView.getContext())
                .load(coin.getImageUrl())
                .circleCrop()
                .placeholder(R.drawable.ic_market)
                .into(holder.ivCoinLogo);

        holder.itemView.setOnClickListener(v -> {
            android.os.Bundle bundle = new android.os.Bundle();
            bundle.putString("coinId", coin.getId());
            bundle.putString("coinName", coin.getName());
            bundle.putString("coinSymbol", coin.getSymbol().toUpperCase());
            bundle.putDouble("coinPrice", coin.getCurrentPrice());
            bundle.putString("coinImage", coin.getImageUrl());
            bundle.putDouble("coinChange24h", coin.getPriceChangePercentage24h());
            bundle.putDouble("coinHigh24h", coin.getHigh24h());
            bundle.putDouble("coinLow24h", coin.getLow24h());
            bundle.putDouble("coinVolume24h", coin.getTotalVolume());
            bundle.putDouble("coinMarketCap", coin.getMarketCap());
            bundle.putInt("coinRank", coin.getMarketCapRank());

            androidx.navigation.Navigation.findNavController(v).navigate(R.id.detailFragment, bundle);
        });
    }

    private String formatPrice(double price) {
        if (price <= 0) return "$0.00";
        if (price < 0.00001) return String.format("$%.8f", price);
        if (price < 0.0001) return String.format("$%.7f", price);
        if (price < 0.001) return String.format("$%.6f", price);
        if (price < 0.01) return String.format("$%.5f", price);
        if (price < 1.0) return String.format("$%.4f", price);
        if (price >= 1000.0) return String.format("$%,.1f", price);
        return String.format("$%,.2f", price);
    }

    private String formatShortVolume(double volume) {
        if (volume >= 1_000_000_000) {
            return String.format("$%.1fB", volume / 1_000_000_000.0);
        } else if (volume >= 1_000_000) {
            return String.format("$%.1fM", volume / 1_000_000.0);
        } else if (volume >= 1_000) {
            return String.format("$%.1fK", volume / 1_000.0);
        } else {
            return String.format("$%.0f", volume);
        }
    }

    @Override
    public int getItemCount() {
        return coinList == null ? 0 : coinList.size();
    }

    static class CryptoViewHolder extends RecyclerView.ViewHolder {
        ImageView ivCoinLogo;
        TextView tvCoinName, tvCoinSymbol, tvCoinVolume, tvCoinPrice, tvCoinChange;

        public CryptoViewHolder(@NonNull View itemView) {
            super(itemView);
            ivCoinLogo = itemView.findViewById(R.id.ivCoinLogo);
            tvCoinName = itemView.findViewById(R.id.tvCoinName);
            tvCoinSymbol = itemView.findViewById(R.id.tvCoinSymbol);
            tvCoinVolume = itemView.findViewById(R.id.tvCoinVolume);
            tvCoinPrice = itemView.findViewById(R.id.tvCoinPrice);
            tvCoinChange = itemView.findViewById(R.id.tvCoinChange);
        }
    }
}
