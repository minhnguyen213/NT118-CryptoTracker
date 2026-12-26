package com.example.cryptotracker;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class PaperTradeAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    private static final int TYPE_POSITION = 0;
    private static final int TYPE_HISTORY = 1;

    public interface OnPositionClickListener {
        void onPositionClick(PaperTradingRepository.PaperPosition position);
    }

    private boolean showHistory = false;
    private List<PaperTradingRepository.PaperPosition> positions = new ArrayList<>();
    private List<PaperTradingRepository.PaperOrder> history = new ArrayList<>();
    private Map<String, Double> livePriceMap = new HashMap<>();
    private final OnPositionClickListener listener;

    public PaperTradeAdapter(OnPositionClickListener listener) {
        this.listener = listener;
    }

    public void update(boolean showHistory,
            List<PaperTradingRepository.PaperPosition> positions,
            List<PaperTradingRepository.PaperOrder> history,
            Map<String, Double> livePriceMap) {
        this.showHistory = showHistory;
        this.positions = positions != null ? positions : new ArrayList<>();
        this.history = history != null ? history : new ArrayList<>();
        this.livePriceMap = livePriceMap != null ? livePriceMap : new HashMap<>();
        notifyDataSetChanged();
    }

    @Override
    public int getItemViewType(int position) {
        return showHistory ? TYPE_HISTORY : TYPE_POSITION;
    }

    @Override
    public int getItemCount() {
        return showHistory ? history.size() : positions.size();
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inf = LayoutInflater.from(parent.getContext());
        if (viewType == TYPE_POSITION) {
            return new PositionVH(inf.inflate(R.layout.item_paper_position, parent, false));
        }
        return new HistoryVH(inf.inflate(R.layout.item_paper_history, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        if (holder instanceof PositionVH) {
            PaperTradingRepository.PaperPosition pos = positions.get(position);
            PositionVH vh = (PositionVH) holder;
            double livePrice = livePriceMap.getOrDefault(pos.symbol.toUpperCase(Locale.ROOT), pos.avgEntryPrice);
            double currentValue = pos.quantity * livePrice;
            double costBasis = pos.quantity * pos.avgEntryPrice;
            double pnl = currentValue - costBasis;
            double pnlPct = costBasis > 0 ? (pnl / costBasis) * 100.0 : 0.0;

            vh.tvSymbol.setText(pos.symbol + " (" + pos.name + ")");
            vh.tvQty.setText("SL: " + formatQty(pos.quantity));
            vh.tvAvg.setText("Vốn: " + formatPrice(pos.avgEntryPrice));
            vh.tvValue.setText(String.format(Locale.US, "$%,.2f", currentValue));
            vh.tvPnl.setText(String.format(Locale.US, "%+,.2f$ (%+.2f%%)", pnl, pnlPct));
            vh.tvPnl.setTextColor(ContextCompat.getColor(
                    vh.itemView.getContext(),
                    pnl >= 0 ? R.color.cg_green : R.color.cg_red));
            vh.itemView.setOnClickListener(v -> {
                if (listener != null)
                    listener.onPositionClick(pos);
            });
        } else if (holder instanceof HistoryVH) {
            PaperTradingRepository.PaperOrder ord = history.get(position);
            HistoryVH vh = (HistoryVH) holder;
            vh.tvSymbol.setText(ord.symbol + "/USDT");
            vh.tvTime.setText(ord.timeLabel);
            vh.tvDetails.setText(formatQty(ord.quantity) + " @ " + formatPrice(ord.price));

            if (ord.isBuy) {
                vh.tvSide.setText("MUA");
                vh.tvSide.setBackgroundResource(R.drawable.bg_badge_up_soft);
                vh.tvSide.setTextColor(ContextCompat.getColor(vh.itemView.getContext(), R.color.cg_green));
                vh.tvTotal.setText(String.format(Locale.US, "$%,.2f", ord.totalUsd));
                vh.tvTotal.setTextColor(ContextCompat.getColor(vh.itemView.getContext(), R.color.cg_text_primary));
            } else {
                vh.tvSide.setText("BÁN");
                vh.tvSide.setBackgroundResource(R.drawable.bg_badge_down_soft);
                vh.tvSide.setTextColor(ContextCompat.getColor(vh.itemView.getContext(), R.color.cg_red));
                vh.tvTotal.setText(String.format(Locale.US, "$%,.2f (PnL %+,.2f$)", ord.totalUsd, ord.realizedPnlUsd));
                vh.tvTotal.setTextColor(ContextCompat.getColor(
                        vh.itemView.getContext(),
                        ord.realizedPnlUsd >= 0 ? R.color.cg_green : R.color.cg_red));
            }
        }
    }

    private String formatPrice(double p) {
        if (p >= 1.0) return String.format(Locale.US, "$%,.2f", p);
        if (p >= 0.01) return String.format(Locale.US, "$%.4f", p);
        if (p >= 0.0001) return String.format(Locale.US, "$%.6f", p);
        return String.format(Locale.US, "$%.8f", p);
    }

    private String formatQty(double q) {
        if (q >= 1000) return String.format(Locale.US, "%,.2f", q);
        if (q >= 1) return String.format(Locale.US, "%.4f", q);
        return String.format(Locale.US, "%.6f", q);
    }

    static class PositionVH extends RecyclerView.ViewHolder {
        TextView tvSymbol, tvPnl, tvQty, tvAvg, tvValue;

        PositionVH(@NonNull View itemView) {
            super(itemView);
            tvSymbol = itemView.findViewById(R.id.tvPosSymbol);
            tvPnl = itemView.findViewById(R.id.tvPosPnl);
            tvQty = itemView.findViewById(R.id.tvPosQty);
            tvAvg = itemView.findViewById(R.id.tvPosAvg);
            tvValue = itemView.findViewById(R.id.tvPosValue);
        }
    }

    static class HistoryVH extends RecyclerView.ViewHolder {
        TextView tvSide, tvSymbol, tvTime, tvDetails, tvTotal;

        HistoryVH(@NonNull View itemView) {
            super(itemView);
            tvSide = itemView.findViewById(R.id.tvHistSide);
            tvSymbol = itemView.findViewById(R.id.tvHistSymbol);
            tvTime = itemView.findViewById(R.id.tvHistTime);
            tvDetails = itemView.findViewById(R.id.tvHistDetails);
            tvTotal = itemView.findViewById(R.id.tvHistTotal);
        }
    }
}
