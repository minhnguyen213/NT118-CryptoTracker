package com.example.cryptotracker;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class NewsFragment extends Fragment {

    private SwipeRefreshLayout swipeNews;
    private RecyclerView rvNews;
    private TextView tvNewsEmpty;
    private TextView chipAll, chipBtc, chipEth, chipDefi, chipMarket;

    private NewsAdapter adapter;
    private final List<NewsAdapter.NewsArticle> allArticles = new ArrayList<>();
    private String selectedCategory = "ALL";

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_news, container, false);

        swipeNews = view.findViewById(R.id.swipeNews);
        rvNews = view.findViewById(R.id.rvNews);
        tvNewsEmpty = view.findViewById(R.id.tvNewsEmpty);

        chipAll = view.findViewById(R.id.chipNewsAll);
        chipBtc = view.findViewById(R.id.chipNewsBtc);
        chipEth = view.findViewById(R.id.chipNewsEth);
        chipDefi = view.findViewById(R.id.chipNewsDefi);
        chipMarket = view.findViewById(R.id.chipNewsMarket);

        rvNews.setLayoutManager(new LinearLayoutManager(requireContext()));
        adapter = new NewsAdapter(new ArrayList<>());
        rvNews.setAdapter(adapter);

        setupChipListeners();
        swipeNews.setOnRefreshListener(() -> loadNews(true));

        loadNews(false);
        return view;
    }

    private void setupChipListeners() {
        chipAll.setOnClickListener(v -> selectCategory("ALL"));
        chipBtc.setOnClickListener(v -> selectCategory("BTC"));
        chipEth.setOnClickListener(v -> selectCategory("ETH"));
        chipDefi.setOnClickListener(v -> selectCategory("DEFI"));
        chipMarket.setOnClickListener(v -> selectCategory("MARKET"));
    }

    private void selectCategory(String category) {
        selectedCategory = category;
        styleChip(chipAll, "ALL".equals(category));
        styleChip(chipBtc, "BTC".equals(category));
        styleChip(chipEth, "ETH".equals(category));
        styleChip(chipDefi, "DEFI".equals(category));
        styleChip(chipMarket, "MARKET".equals(category));
        applyFilter();
    }

    private void styleChip(TextView chip, boolean active) {
        if (!isAdded()) return;
        chip.setBackgroundResource(active ? R.drawable.bg_pill_chip_active : R.drawable.bg_pill_chip);
        chip.setTextColor(ContextCompat.getColor(
                requireContext(),
                active ? R.color.white : R.color.cg_text_secondary
        ));
    }

    private void loadNews(boolean forceRefresh) {
        if (swipeNews != null) swipeNews.setRefreshing(true);
        NewsRepository.fetchNews(forceRefresh, new NewsRepository.NewsCallback() {
            @Override
            public void onSuccess(@NonNull List<NewsAdapter.NewsArticle> articles) {
                if (!isAdded()) return;
                swipeNews.setRefreshing(false);
                allArticles.clear();
                allArticles.addAll(articles);
                applyFilter();
            }

            @Override
            public void onError(@NonNull String message) {
                if (!isAdded()) return;
                swipeNews.setRefreshing(false);
                if (allArticles.isEmpty()) {
                    tvNewsEmpty.setVisibility(View.VISIBLE);
                    tvNewsEmpty.setText(message);
                }
            }
        });
    }

    private void applyFilter() {
        List<NewsAdapter.NewsArticle> filtered = new ArrayList<>();
        for (NewsAdapter.NewsArticle a : allArticles) {
            if ("ALL".equals(selectedCategory)) {
                filtered.add(a);
                continue;
            }
            String hay = (a.categories + " " + a.title + " " + a.summary).toUpperCase(Locale.ROOT);
            if ("BTC".equals(selectedCategory) && (hay.contains("BTC") || hay.contains("BITCOIN"))) {
                filtered.add(a);
            } else if ("ETH".equals(selectedCategory) && (hay.contains("ETH") || hay.contains("ETHEREUM"))) {
                filtered.add(a);
            } else if ("DEFI".equals(selectedCategory) && (hay.contains("DEFI") || hay.contains("DEX") || hay.contains("STAKING") || hay.contains("SOLANA"))) {
                filtered.add(a);
            } else if ("MARKET".equals(selectedCategory) && (hay.contains("MARKET") || hay.contains("PRICE") || hay.contains("ETF") || hay.contains("FED") || hay.contains("TRADING"))) {
                filtered.add(a);
            }
        }

        adapter.updateData(filtered);
        if (filtered.isEmpty()) {
            tvNewsEmpty.setVisibility(View.VISIBLE);
            tvNewsEmpty.setText("Không có bài viết nào trong danh mục này.");
        } else {
            tvNewsEmpty.setVisibility(View.GONE);
        }
    }
}
