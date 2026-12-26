package com.example.cryptotracker;

import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

public class PortfolioTransactionAdapter extends RecyclerView.Adapter<PortfolioTransactionAdapter.TxViewHolder> {

    private static final int COLOR_UP = Color.parseColor("#26B070");
    private static final int COLOR_DOWN = Color.parseColor("#E23C59");

    public interface OnDeleteClickListener {
        void onDelete(@NonNull PortfolioTransaction tx);
    }

    public interface PortfolioNameResolver {
        @NonNull String resolveName(long portfolioId);
    }

    private final OnDeleteClickListener deleteListener;
    private final PortfolioNameResolver nameResolver;
    private List<PortfolioTransaction> list = new ArrayList<>();
    private boolean showPortfolioTag = false;
    private boolean privacyHidden = false;

    public PortfolioTransactionAdapter(@NonNull OnDeleteClickListener deleteListener,
                                       @NonNull PortfolioNameResolver nameResolver) {
        this.deleteListener = deleteListener;
        this.nameResolver = nameResolver;
    }

    public void submitList(List<PortfolioTransaction> newList,
                           boolean showPortfolioTag,
                           boolean privacyHidden) {
        this.list = newList != null ? new ArrayList<>(newList) : new ArrayList<>();
        this.showPortfolioTag = showPortfolioTag;
        this.privacyHidden = privacyHidden;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public TxViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_portfolio_transaction, parent, false);
        return new TxViewHolder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull TxViewHolder holder, int position) {
        PortfolioTransaction tx = list.get(position);
        boolean isSell = tx.isSell();

        holder.tvTypeBadge.setText(isSell ? "BÁN" : "MUA");
        holder.tvTypeBadge.setTextColor(isSell ? COLOR_DOWN : COLOR_UP);
        holder.tvTypeBadge.setBackgroundResource(isSell ? R.drawable.bg_badge_down_soft : R.drawable.bg_badge_up_soft);

        holder.tvSymbol.setText(tx.getCoinSymbol());
        holder.tvTime.setText(formatIsoTime(tx.getTransactedAt()));

        if (showPortfolioTag) {
            holder.tvPortfolioTag.setVisibility(View.VISIBLE);
            holder.tvPortfolioTag.setText(nameResolver.resolveName(tx.getPortfolioId()));
        } else {
            holder.tvPortfolioTag.setVisibility(View.GONE);
        }

        if (privacyHidden) {
            holder.tvTotalUsd.setText("••••");
            holder.tvQtyPrice.setText("••• × " + PortfolioAdapter.formatPrice(tx.getPriceUsd()));
        } else {
            holder.tvTotalUsd.setText(PortfolioAdapter.formatMoney(tx.getTotalUsd()));
            holder.tvQtyPrice.setText(PortfolioAdapter.formatCompactQuantity(tx.getQuantity())
                    + " × " + PortfolioAdapter.formatPrice(tx.getPriceUsd()));
        }

        boolean showPnl = isSell;
        boolean hasNote = !tx.getNote().isEmpty();

        if (showPnl || hasNote) {
            holder.layoutMeta.setVisibility(View.VISIBLE);
            if (showPnl) {
                holder.tvRealizedPnl.setVisibility(View.VISIBLE);
                double pnl = tx.getRealizedPnlUsd();
                holder.tvRealizedPnl.setTextColor(pnl >= 0 ? COLOR_UP : COLOR_DOWN);
                holder.tvRealizedPnl.setText(privacyHidden
                        ? "Chốt lời/lỗ: ••••"
                        : ("Chốt lời/lỗ: " + PortfolioAdapter.formatSignedMoney(pnl)));
            } else {
                holder.tvRealizedPnl.setVisibility(View.GONE);
            }

            if (hasNote) {
                holder.tvNote.setVisibility(View.VISIBLE);
                holder.tvNote.setText(tx.getNote());
                holder.tvNote.setGravity(showPnl ? android.view.Gravity.END : android.view.Gravity.START);
            } else {
                holder.tvNote.setVisibility(View.GONE);
            }
        } else {
            holder.layoutMeta.setVisibility(View.GONE);
        }

        CoinLogoHelper.bindLogo(
                holder.logoBox,
                holder.ivLogo,
                holder.tvFallback,
                tx.getCoinSymbol(),
                tx.getCoinImage()
        );

        holder.btnDelete.setVisibility(tx.getId() > 0 ? View.VISIBLE : View.INVISIBLE);
        holder.btnDelete.setOnClickListener(v -> deleteListener.onDelete(tx));
    }

    private String formatIsoTime(String iso) {
        if (iso == null || iso.trim().isEmpty()) return "Vừa xong";
        String[] patterns = new String[]{
                "yyyy-MM-dd'T'HH:mm:ss.SSSSSSXXX",
                "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
                "yyyy-MM-dd'T'HH:mm:ssXXX",
                "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
                "yyyy-MM-dd'T'HH:mm:ss'Z'"
        };
        for (String p : patterns) {
            try {
                SimpleDateFormat in = new SimpleDateFormat(p, Locale.US);
                in.setTimeZone(TimeZone.getTimeZone("UTC"));
                Date d = in.parse(iso);
                if (d != null) {
                    SimpleDateFormat out = new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault());
                    return out.format(d);
                }
            } catch (Exception ignored) {}
        }
        return iso.length() >= 16 ? iso.substring(0, 16).replace("T", " ") : iso;
    }

    @Override
    public int getItemCount() {
        return list.size();
    }

    static class TxViewHolder extends RecyclerView.ViewHolder {
        View logoBox;
        ImageView ivLogo, btnDelete;
        TextView tvFallback, tvTypeBadge, tvSymbol, tvPortfolioTag, tvTime, tvTotalUsd, tvQtyPrice;
        LinearLayout layoutMeta;
        TextView tvRealizedPnl, tvNote;

        TxViewHolder(@NonNull View itemView) {
            super(itemView);
            logoBox = itemView.findViewById(R.id.layoutTxLogoBox);
            ivLogo = itemView.findViewById(R.id.ivTxLogo);
            tvFallback = itemView.findViewById(R.id.tvTxLogoFallback);
            tvTypeBadge = itemView.findViewById(R.id.tvTxTypeBadge);
            tvSymbol = itemView.findViewById(R.id.tvTxSymbol);
            tvPortfolioTag = itemView.findViewById(R.id.tvTxPortfolioTag);
            tvTime = itemView.findViewById(R.id.tvTxTime);
            tvTotalUsd = itemView.findViewById(R.id.tvTxTotalUsd);
            tvQtyPrice = itemView.findViewById(R.id.tvTxQtyPrice);
            btnDelete = itemView.findViewById(R.id.btnDeleteTx);
            layoutMeta = itemView.findViewById(R.id.layoutTxMeta);
            tvRealizedPnl = itemView.findViewById(R.id.tvTxRealizedPnl);
            tvNote = itemView.findViewById(R.id.tvTxNote);
        }
    }
}
