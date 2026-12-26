package com.example.cryptotracker;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;
import java.util.Locale;

public class WhaleAdapter extends RecyclerView.Adapter<WhaleAdapter.WhaleViewHolder> {

    public static class WhaleTrade {
        public final String symbol;
        public final boolean isBuy;
        public final double price;
        public final double quantity;
        public final double valueUsd;
        public final String timeLabel;

        public WhaleTrade(String symbol, boolean isBuy, double price, double quantity, double valueUsd, String timeLabel) {
            this.symbol = symbol;
            this.isBuy = isBuy;
            this.price = price;
            this.quantity = quantity;
            this.valueUsd = valueUsd;
            this.timeLabel = timeLabel;
        }
    }

    private List<WhaleTrade> trades;

    public WhaleAdapter(List<WhaleTrade> trades) {
        this.trades = trades;
    }

    public void updateData(List<WhaleTrade> newTrades) {
        this.trades = newTrades;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public WhaleViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_whale_trade, parent, false);
        return new WhaleViewHolder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull WhaleViewHolder holder, int position) {
        WhaleTrade t = trades.get(position);
        holder.tvSymbol.setText(t.symbol + "/USDT");
        holder.tvTime.setText(t.timeLabel);

        int green = ContextCompat.getColor(holder.itemView.getContext(), R.color.cg_green);
        int red = ContextCompat.getColor(holder.itemView.getContext(), R.color.cg_red);
        int orange = ContextCompat.getColor(holder.itemView.getContext(), R.color.cg_orange);

        if (t.isBuy) {
            holder.tvSide.setText("CÁ VOI MUA");
            holder.tvSide.setBackgroundResource(R.drawable.bg_badge_up_soft);
            holder.tvSide.setTextColor(green);
            holder.tvValue.setTextColor(t.valueUsd >= 250_000 ? orange : green);
        } else {
            holder.tvSide.setText("CÁ VOI XẢ");
            holder.tvSide.setBackgroundResource(R.drawable.bg_badge_down_soft);
            holder.tvSide.setTextColor(red);
            holder.tvValue.setTextColor(t.valueUsd >= 250_000 ? orange : red);
        }

        holder.tvPrice.setText(formatPrice(t.price));
        holder.tvQty.setText(String.format(Locale.US, "%.2f %s", t.quantity, t.symbol));
        holder.tvValue.setText(formatCompactUsd(t.valueUsd));
    }

    @Override
    public int getItemCount() {
        return trades == null ? 0 : trades.size();
    }

    private String formatPrice(double p) {
        if (p >= 100) return String.format(Locale.US, "$%,.2f", p);
        if (p >= 1) return String.format(Locale.US, "$%.3f", p);
        return String.format(Locale.US, "$%.5f", p);
    }

    private String formatCompactUsd(double v) {
        if (v >= 1_000_000) return String.format(Locale.US, "$%.2fM", v / 1_000_000.0);
        return String.format(Locale.US, "$%.1fK", v / 1_000.0);
    }

    static class WhaleViewHolder extends RecyclerView.ViewHolder {
        TextView tvSymbol, tvTime, tvSide, tvPrice, tvQty, tvValue;

        WhaleViewHolder(@NonNull View itemView) {
            super(itemView);
            tvSymbol = itemView.findViewById(R.id.tvWhaleSymbol);
            tvTime = itemView.findViewById(R.id.tvWhaleTime);
            tvSide = itemView.findViewById(R.id.tvWhaleSide);
            tvPrice = itemView.findViewById(R.id.tvWhalePrice);
            tvQty = itemView.findViewById(R.id.tvWhaleQty);
            tvValue = itemView.findViewById(R.id.tvWhaleValue);
        }
    }
}
