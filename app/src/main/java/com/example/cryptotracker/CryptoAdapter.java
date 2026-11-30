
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
import java.util.Locale;
import java.util.Map;

public class CryptoAdapter extends RecyclerView.Adapter<CryptoAdapter.CryptoViewHolder> {

    private List<CryptoCoin> coinList;
    private final Map<String, Integer> symbolToIndexMap = new HashMap<>();

    private static final int COLOR_TEXT = Color.parseColor("#172033");
    private static final int COLOR_SECONDARY = Color.parseColor("#64748B");
    private static final int COLOR_GREEN = Color.parseColor("#16A34A");
    private static final int COLOR_RED = Color.parseColor("#DC2626");

    private static final long COLOR_RESET_DELAY = 700;

    public CryptoAdapter(List<CryptoCoin> coinList) {
        this.coinList = coinList;
        buildIndexMap();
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
            CryptoCoin coin = coinList.get(i);

            if (coin == null || coin.getSymbol() == null) {
                continue;
            }

            String symbol = coin.getSymbol()
                    .trim()
                    .toUpperCase(Locale.ROOT) + "USDT";

            symbolToIndexMap.put(symbol, i);
        }
    }

    // Cập nhật giá của một coin
    public void updatePriceRealTime(String binanceSymbol, double newPrice) {
        if (binanceSymbol == null ||
                !Double.isFinite(newPrice) ||
                newPrice <= 0 ||
                coinList == null) {
            return;
        }

        Integer index = symbolToIndexMap.get(
                binanceSymbol.toUpperCase(Locale.ROOT)
        );

        if (index == null || index >= coinList.size()) {
            return;
        }

        CryptoCoin coin = coinList.get(index);

        if (coin == null) return;

        double oldPrice = coin.getCurrentPrice();

        if (Double.compare(oldPrice, newPrice) == 0) {
            return;
        }

        String oldText = formatPrice(oldPrice);
        String newText = formatPrice(newPrice);

        coin.setCurrentPrice(newPrice);

        // Không cập nhật giao diện nếu giá hiển thị không đổi
        if (oldText.equals(newText)) {
            return;
        }

        String payload = newPrice > oldPrice
                ? "PRICE_UP"
                : "PRICE_DOWN";

        // Chỉ cập nhật dòng coin thay đổi
        notifyItemChanged(index, payload);
    }

    // Định dạng giá phù hợp với từng mức giá
    private String formatPrice(double price) {
        if (price >= 1) {
            return String.format(Locale.US, "$%,.2f", price);
        } else if (price >= 0.01) {
            return String.format(Locale.US, "$%,.4f", price);
        } else if (price >= 0.0001) {
            return String.format(Locale.US, "$%,.6f", price);
        } else {
            return String.format(Locale.US, "$%,.8f", price);
        }
    }

    @NonNull
    @Override
    public CryptoViewHolder onCreateViewHolder(
            @NonNull ViewGroup parent,
            int viewType
    ) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_crypto, parent, false);

        return new CryptoViewHolder(view);
    }

    @Override
    public void onBindViewHolder(
            @NonNull CryptoViewHolder holder,
            int position,
            @NonNull List<Object> payloads
    ) {
        if (position < 0 || position >= getItemCount()) {
            return;
        }

        if (payloads.isEmpty()) {
            super.onBindViewHolder(holder, position, payloads);
            return;
        }

        CryptoCoin coin = coinList.get(position);

        if (coin == null) return;

        Object lastPayload = payloads.get(payloads.size() - 1);

        if (!(lastPayload instanceof String)) {
            super.onBindViewHolder(holder, position, payloads);
            return;
        }

        String payload = (String) lastPayload;

        // Chỉ cập nhật giá, không bind lại tên, logo và các thành phần khác
        String priceText = formatPrice(coin.getCurrentPrice());

        if (!priceText.contentEquals(holder.tvCoinPrice.getText())) {
            holder.tvCoinPrice.setText(priceText);
        }

        if ("PRICE_UP".equals(payload)) {
            holder.showPriceChange(COLOR_GREEN);
        } else if ("PRICE_DOWN".equals(payload)) {
            holder.showPriceChange(COLOR_RED);
        }
    }

    @Override
    public void onBindViewHolder(
            @NonNull CryptoViewHolder holder,
            int position
    ) {
        CryptoCoin coin = coinList.get(position);

        if (coin == null) return;

        // Xóa hiệu ứng màu cũ khi ViewHolder được tái sử dụng
        holder.clearPriceHighlight();

        holder.tvCoinName.setText(coin.getName());

        String symbol = coin.getSymbol() == null
                ? ""
                : coin.getSymbol().toUpperCase(Locale.ROOT);

        holder.tvCoinSymbol.setText(symbol);

        holder.tvCoinPrice.setText(
                formatPrice(coin.getCurrentPrice())
        );

        holder.tvCoinChange.setTextColor(COLOR_SECONDARY);

        double change = coin.getPriceChangePercentage24h();

        if (change > 0) {
            holder.tvCoinChange.setText(
                    String.format(Locale.US, "+%.2f%%", change)
            );
            holder.tvCoinChange.setTextColor(COLOR_GREEN);

        } else if (change < 0) {
            holder.tvCoinChange.setText(
                    String.format(Locale.US, "%.2f%%", change)
            );
            holder.tvCoinChange.setTextColor(COLOR_RED);

        } else {
            holder.tvCoinChange.setText("0.00%");
        }

        Glide.with(holder.itemView.getContext())
                .load(coin.getImageUrl())
                .placeholder(R.drawable.ic_market)
                .into(holder.ivCoinLogo);

        holder.itemView.setOnClickListener(v -> {
            int currentPosition = holder.getBindingAdapterPosition();

            if (currentPosition == RecyclerView.NO_POSITION ||
                    currentPosition >= coinList.size()) {
                return;
            }

            CryptoCoin selectedCoin = coinList.get(currentPosition);

            android.os.Bundle bundle = new android.os.Bundle();

            bundle.putString("coinId", selectedCoin.getId());
            bundle.putString("coinName", selectedCoin.getName());
            bundle.putString(
                    "coinSymbol",
                    selectedCoin.getSymbol().toUpperCase(Locale.ROOT)
            );
            bundle.putDouble(
                    "coinPrice",
                    selectedCoin.getCurrentPrice()
            );
            bundle.putString("coinImage", selectedCoin.getImageUrl());

            androidx.navigation.Navigation.findNavController(v)
                    .navigate(R.id.detailFragment, bundle);
        });
    }

    @Override
    public int getItemCount() {
        return coinList == null ? 0 : coinList.size();
    }

    static class CryptoViewHolder extends RecyclerView.ViewHolder {

        ImageView ivCoinLogo;
        TextView tvCoinName;
        TextView tvCoinSymbol;
        TextView tvCoinPrice;
        TextView tvCoinChange;

        private final Runnable resetPriceColorRunnable;

        CryptoViewHolder(@NonNull View itemView) {
            super(itemView);

            ivCoinLogo = itemView.findViewById(R.id.ivCoinLogo);
            tvCoinName = itemView.findViewById(R.id.tvCoinName);
            tvCoinSymbol = itemView.findViewById(R.id.tvCoinSymbol);
            tvCoinPrice = itemView.findViewById(R.id.tvCoinPrice);
            tvCoinChange = itemView.findViewById(R.id.tvCoinChange);

            resetPriceColorRunnable = () ->
                    tvCoinPrice.setTextColor(COLOR_TEXT);
        }

        void showPriceChange(int color) {
            tvCoinPrice.removeCallbacks(resetPriceColorRunnable);

            tvCoinPrice.setTextColor(color);

            tvCoinPrice.postDelayed(
                    resetPriceColorRunnable,
                    COLOR_RESET_DELAY
            );
        }

        void clearPriceHighlight() {
            tvCoinPrice.removeCallbacks(resetPriceColorRunnable);
            tvCoinPrice.setTextColor(COLOR_TEXT);
        }
    }
}
