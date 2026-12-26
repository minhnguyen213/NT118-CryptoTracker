package com.example.cryptotracker;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.navigation.Navigation;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;

import java.util.List;
import java.util.Locale;

public class NewsAdapter extends RecyclerView.Adapter<NewsAdapter.NewsViewHolder> {

    public static class NewsArticle {
        public final String title;
        public final String summary;
        public final String source;
        public final String url;
        public final String imageUrl;
        public final String categories;
        public final long publishedAtSec;
        public final int sentiment; // 1 = bullish, -1 = bearish, 0 = neutral

        public NewsArticle(String title, String summary, String source, String url,
                           String imageUrl, String categories, long publishedAtSec, int sentiment) {
            this.title = title;
            this.summary = summary;
            this.source = source;
            this.url = url;
            this.imageUrl = imageUrl;
            this.categories = categories;
            this.publishedAtSec = publishedAtSec;
            this.sentiment = sentiment;
        }
    }

    private List<NewsArticle> items;

    public NewsAdapter(List<NewsArticle> items) {
        this.items = items;
    }

    public void updateData(List<NewsArticle> newItems) {
        this.items = newItems;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public NewsViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_news, parent, false);
        return new NewsViewHolder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull NewsViewHolder holder, int position) {
        NewsArticle article = items.get(position);
        holder.tvSource.setText(article.source);
        holder.tvTime.setText("· " + formatRelativeTime(article.publishedAtSec));
        holder.tvTitle.setText(article.title);
        holder.tvSummary.setText(article.summary);

        if (article.sentiment > 0) {
            holder.tvSentiment.setText("Tích cực");
            holder.tvSentiment.setBackgroundResource(R.drawable.bg_badge_up_soft);
            holder.tvSentiment.setTextColor(ContextCompat.getColor(holder.itemView.getContext(), R.color.cg_green));
        } else if (article.sentiment < 0) {
            holder.tvSentiment.setText("Tiêu cực");
            holder.tvSentiment.setBackgroundResource(R.drawable.bg_badge_down_soft);
            holder.tvSentiment.setTextColor(ContextCompat.getColor(holder.itemView.getContext(), R.color.cg_red));
        } else {
            holder.tvSentiment.setText("Trung lập");
            holder.tvSentiment.setBackgroundResource(R.drawable.bg_pill_chip);
            holder.tvSentiment.setTextColor(ContextCompat.getColor(holder.itemView.getContext(), R.color.cg_text_secondary));
        }

        if (article.imageUrl != null && !article.imageUrl.isEmpty()) {
            holder.ivThumb.setVisibility(View.VISIBLE);
            Glide.with(holder.itemView.getContext())
                    .load(article.imageUrl)
                    .centerCrop()
                    .placeholder(R.drawable.bg_card_flat)
                    .into(holder.ivThumb);
        } else {
            holder.ivThumb.setVisibility(View.GONE);
        }

        holder.btnAiSummarize.setOnClickListener(v -> {
            Bundle args = new Bundle();
            args.putString(AiAssistantFragment.ARG_AUTO_PROMPT,
                    "Tóm tắt và phân tích tác động thị trường của bài báo: \"" + article.title + "\"");
            args.putString(AiAssistantFragment.ARG_ARTICLE_TITLE, article.title);
            args.putString(AiAssistantFragment.ARG_ARTICLE_SUMMARY, article.summary);
            args.putString(AiAssistantFragment.ARG_ARTICLE_SOURCE, article.source);
            args.putString(AiAssistantFragment.ARG_ARTICLE_URL, article.url);
            args.putInt(AiAssistantFragment.ARG_ARTICLE_SENTIMENT, article.sentiment);
            args.putString(AiAssistantFragment.ARG_CONTEXT_DATA,
                    "Nguồn báo: " + article.source
                            + "\nTiêu đề: " + article.title
                            + "\nNội dung tóm lược: " + article.summary
                            + "\nLiên kết: " + article.url);
            try {
                Navigation.findNavController(v).navigate(R.id.aiAssistantFragment, args);
            } catch (Exception e) {
                Toast.makeText(v.getContext(), "Không thể mở Trợ lý AI", Toast.LENGTH_SHORT).show();
            }
        });

        holder.itemView.setOnClickListener(v -> {
            if (article.url == null || article.url.trim().isEmpty()) {
                Toast.makeText(v.getContext(), "Bài viết không có liên kết", Toast.LENGTH_SHORT).show();
                return;
            }
            try {
                Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(article.url));
                v.getContext().startActivity(intent);
            } catch (Exception e) {
                Toast.makeText(v.getContext(), "Không thể mở trình duyệt", Toast.LENGTH_SHORT).show();
            }
        });
    }

    @Override
    public int getItemCount() {
        return items == null ? 0 : items.size();
    }

    private String formatRelativeTime(long publishedSec) {
        if (publishedSec <= 0) return "Mới cập nhật";
        long nowSec = System.currentTimeMillis() / 1000L;
        long diff = Math.max(0L, nowSec - publishedSec);
        if (diff < 60) return "Vừa xong";
        if (diff < 3600) return String.format(Locale.US, "%d phút trước", diff / 60);
        if (diff < 86400) return String.format(Locale.US, "%d giờ trước", diff / 3600);
        return String.format(Locale.US, "%d ngày trước", diff / 86400);
    }

    static class NewsViewHolder extends RecyclerView.ViewHolder {
        TextView tvSource, tvTime, tvSentiment, tvTitle, tvSummary, btnAiSummarize;
        ImageView ivThumb;

        NewsViewHolder(@NonNull View itemView) {
            super(itemView);
            tvSource = itemView.findViewById(R.id.tvNewsSource);
            tvTime = itemView.findViewById(R.id.tvNewsTime);
            tvSentiment = itemView.findViewById(R.id.tvNewsSentiment);
            tvTitle = itemView.findViewById(R.id.tvNewsTitle);
            tvSummary = itemView.findViewById(R.id.tvNewsSummary);
            btnAiSummarize = itemView.findViewById(R.id.btnNewsAiSummarize);
            ivThumb = itemView.findViewById(R.id.ivNewsThumb);
        }
    }
}
