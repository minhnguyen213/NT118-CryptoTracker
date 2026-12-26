package com.example.cryptotracker;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.tabs.TabLayout;
import org.json.JSONObject;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

public class HomeFragment extends Fragment {

    private static final String HOME_CACHE_PREFS = "HomeOverviewCache";

    private TabLayout tabLayoutHome;
    private ScrollView scrollOverview;
    private FrameLayout homeTabContainer;

    private TextView tvFearGreedValue, tvFearGreedText;
    private TextView tvGlobalMarketCap, tvGlobalVolume, tvAltcoinIndex;
    private FearGreedGaugeView gaugeFearGreed;
    private ProgressBar pbAltcoinSeason;
    private RecyclerView rvGainers, rvLosers, rvFeaturedNews;
    private TrendingAdapter gainersAdapter, losersAdapter;
    private NewsAdapter featuredNewsAdapter;
    private TextView tvFeaturedNewsStatus;

    private SharedPreferences homeCachePrefs;
    private int currentTabPos = 0;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_home, container, false);

        homeCachePrefs = requireContext().getSharedPreferences(HOME_CACHE_PREFS, Context.MODE_PRIVATE);

        tabLayoutHome = view.findViewById(R.id.tabLayoutHome);
        scrollOverview = view.findViewById(R.id.scrollOverview);
        homeTabContainer = view.findViewById(R.id.homeTabContainer);

        rvFeaturedNews = view.findViewById(R.id.rvFeaturedNews);
        tvFeaturedNewsStatus = view.findViewById(R.id.tvFeaturedNewsStatus);
        View btnSeeAllNews = view.findViewById(R.id.btnHomeSeeAllNews);
        if (btnSeeAllNews != null) {
            btnSeeAllNews.setOnClickListener(v -> {
                TabLayout.Tab newsTab = tabLayoutHome.getTabAt(6);
                if (newsTab != null) newsTab.select();
            });
        }

        tvFearGreedValue = view.findViewById(R.id.tvFearGreedValue);
        tvFearGreedText = view.findViewById(R.id.tvFearGreedText);
        rvGainers = view.findViewById(R.id.rvGainers);
        rvLosers = view.findViewById(R.id.rvLosers);

        tvGlobalMarketCap = view.findViewById(R.id.tvGlobalMarketCap);
        tvGlobalVolume = view.findViewById(R.id.tvGlobalVolume);
        tvAltcoinIndex = view.findViewById(R.id.tvAltcoinIndex);
        gaugeFearGreed = view.findViewById(R.id.gaugeFearGreed);
        pbAltcoinSeason = view.findViewById(R.id.pbAltcoinSeason);

        restoreOverviewCache();
        setupTabs();
        setupRecyclerViews();

        fetchMarketData();
        fetchFearAndGreedIndex();
        fetchGlobalMarketData();
        setupAltcoinSeasonMock();
        fetchFeaturedNews();

        return view;
    }

    private void restoreOverviewCache() {
        String cachedCap = homeCachePrefs.getString("global_cap", null);
        String cachedVol = homeCachePrefs.getString("global_vol", null);
        int cachedFg = homeCachePrefs.getInt("fg_score", -1);
        String cachedFgText = homeCachePrefs.getString("fg_text", null);

        if (cachedCap != null) tvGlobalMarketCap.setText(cachedCap);
        if (cachedVol != null) tvGlobalVolume.setText(cachedVol);
        if (cachedFg >= 0 && cachedFgText != null) {
            applyFearGreedUi(cachedFg, cachedFgText);
        }
    }

    private void setupTabs() {
        tabLayoutHome.addTab(tabLayoutHome.newTab().setText("Chỉ báo"));
        tabLayoutHome.addTab(tabLayoutHome.newTab().setText("Hợp đồng mở"));
        tabLayoutHome.addTab(tabLayoutHome.newTab().setText("Sổ lệnh"));
        tabLayoutHome.addTab(tabLayoutHome.newTab().setText("Long/Short"));
        tabLayoutHome.addTab(tabLayoutHome.newTab().setText("Funding"));
        tabLayoutHome.addTab(tabLayoutHome.newTab().setText("Cá voi"));
        tabLayoutHome.addTab(tabLayoutHome.newTab().setText("Tin tức"));

        tabLayoutHome.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                switchToTab(tab.getPosition());
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {}

            @Override
            public void onTabReselected(TabLayout.Tab tab) {}
        });

        // Phục hồi đúng tab nếu view được tạo lại sau khi Back từ DetailFragment
        if (currentTabPos != 0) {
            TabLayout.Tab savedTab = tabLayoutHome.getTabAt(currentTabPos);
            if (savedTab != null) {
                savedTab.select();
            }
            switchToTab(currentTabPos);
        }
    }

    private void switchToTab(int position) {
        currentTabPos = position;
        if (position == 0) {
            scrollOverview.setVisibility(View.VISIBLE);
            homeTabContainer.setVisibility(View.GONE);
            // Gỡ bỏ child fragment phái sinh để đóng ngay WebSocket/Timer khi quay lại Chỉ báo
            Fragment existing = getChildFragmentManager().findFragmentById(R.id.homeTabContainer);
            if (existing != null) {
                getChildFragmentManager().beginTransaction().remove(existing).commitAllowingStateLoss();
            }
            return;
        }

        scrollOverview.setVisibility(View.GONE);
        homeTabContainer.setVisibility(View.VISIBLE);

        Fragment target;
        switch (position) {
            case 1:
                target = new OpenInterestFragment();
                break;
            case 2:
                target = new OrderBookFragment();
                break;
            case 3:
                target = new LongShortFragment();
                break;
            case 4:
                target = new FundingFragment();
                break;
            case 5:
                target = new WhaleTrackerFragment();
                break;
            default:
                target = new NewsFragment();
                break;
        }

        getChildFragmentManager()
                .beginTransaction()
                .replace(R.id.homeTabContainer, target)
                .commitAllowingStateLoss();
    }

    private void setupRecyclerViews() {
        rvGainers.setLayoutManager(new LinearLayoutManager(getContext(), LinearLayoutManager.HORIZONTAL, false));
        gainersAdapter = new TrendingAdapter(new ArrayList<>());
        rvGainers.setAdapter(gainersAdapter);

        rvLosers.setLayoutManager(new LinearLayoutManager(getContext(), LinearLayoutManager.HORIZONTAL, false));
        losersAdapter = new TrendingAdapter(new ArrayList<>());
        rvLosers.setAdapter(losersAdapter);

        rvFeaturedNews.setLayoutManager(new LinearLayoutManager(getContext()));
        rvFeaturedNews.setNestedScrollingEnabled(false);
        featuredNewsAdapter = new NewsAdapter(new ArrayList<>());
        rvFeaturedNews.setAdapter(featuredNewsAdapter);
    }

    private void fetchFeaturedNews() {
        if (tvFeaturedNewsStatus != null) {
            tvFeaturedNewsStatus.setVisibility(View.VISIBLE);
            tvFeaturedNewsStatus.setText("Đang tải tin tức nổi bật...");
        }
        NewsRepository.fetchNews(false, new NewsRepository.NewsCallback() {
            @Override
            public void onSuccess(@NonNull List<NewsAdapter.NewsArticle> articles) {
                if (!isAdded()) return;
                List<NewsAdapter.NewsArticle> top = new ArrayList<>(articles.subList(0, Math.min(6, articles.size())));
                featuredNewsAdapter.updateData(top);
                if (tvFeaturedNewsStatus != null) {
                    tvFeaturedNewsStatus.setVisibility(top.isEmpty() ? View.VISIBLE : View.GONE);
                }
            }

            @Override
            public void onError(@NonNull String message) {
                if (!isAdded()) return;
                if (tvFeaturedNewsStatus != null) {
                    tvFeaturedNewsStatus.setVisibility(View.VISIBLE);
                    tvFeaturedNewsStatus.setText(message);
                }
            }
        });
    }

    private void fetchMarketData() {
        SharedViewModel viewModel = new androidx.lifecycle.ViewModelProvider(requireActivity()).get(SharedViewModel.class);

        viewModel.getCoinList().observe(getViewLifecycleOwner(), allCoins -> {
            if (allCoins != null && !allCoins.isEmpty()) {
                // Chỉ tính Top Gainers/Losers trên Top 100 vốn hóa đầu tiên
                int topLimit = Math.min(100, allCoins.size());
                List<CryptoCoin> top100 = new ArrayList<>(allCoins.subList(0, topLimit));

                List<CryptoCoin> sortedForGainers = new ArrayList<>(top100);
                Collections.sort(sortedForGainers, (c1, c2) ->
                        Double.compare(c2.getPriceChangePercentage24h(), c1.getPriceChangePercentage24h())
                );
                gainersAdapter.updateData(new ArrayList<>(sortedForGainers.subList(0, Math.min(8, sortedForGainers.size()))));

                List<CryptoCoin> sortedForLosers = new ArrayList<>(top100);
                Collections.sort(sortedForLosers, (c1, c2) ->
                        Double.compare(c1.getPriceChangePercentage24h(), c2.getPriceChangePercentage24h())
                );
                losersAdapter.updateData(new ArrayList<>(sortedForLosers.subList(0, Math.min(8, sortedForLosers.size()))));
            }
        });
    }

    private void fetchFearAndGreedIndex() {
        OkHttpClient client = RetrofitClient.getSharedHttpClient();
        Request request = new Request.Builder().url("https://api.alternative.me/fng/").build();

        client.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                Log.e("HomeFragment", "Lỗi tải F&G: " + e.getMessage());
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                if (response.isSuccessful() && response.body() != null) {
                    try {
                        JSONObject jsonObject = new JSONObject(response.body().string());
                        JSONObject dataObj = jsonObject.getJSONArray("data").getJSONObject(0);

                        int score = Integer.parseInt(dataObj.getString("value"));
                        String classification = dataObj.getString("value_classification");

                        homeCachePrefs.edit()
                                .putInt("fg_score", score)
                                .putString("fg_text", classification)
                                .apply();

                        if (getActivity() != null && isAdded()) {
                            getActivity().runOnUiThread(() -> {
                                if (isAdded()) applyFearGreedUi(score, classification);
                            });
                        }
                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                }
            }
        });
    }

    private void applyFearGreedUi(int score, String classification) {
        tvFearGreedValue.setText(String.valueOf(score));
        tvFearGreedText.setText(classification);
        if (gaugeFearGreed != null) {
            gaugeFearGreed.setScore(score);
        }
        if (score <= 25) tvFearGreedText.setTextColor(Color.parseColor("#E23C59"));
        else if (score <= 45) tvFearGreedText.setTextColor(Color.parseColor("#F59E0B"));
        else if (score <= 55) tvFearGreedText.setTextColor(Color.parseColor("#7E8696"));
        else if (score <= 75) tvFearGreedText.setTextColor(Color.parseColor("#4ADE80"));
        else tvFearGreedText.setTextColor(Color.parseColor("#26B070"));
    }

    private void fetchGlobalMarketData() {
        OkHttpClient client = RetrofitClient.getCoinGeckoHttpClient();
        Request request = new Request.Builder().url("https://api.coingecko.com/api/v3/global").build();

        client.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                Log.e("HomeFragment", "Lỗi tải Global Data: " + e.getMessage());
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                if (response.isSuccessful() && response.body() != null) {
                    try {
                        JSONObject jsonObject = new JSONObject(response.body().string());
                        JSONObject dataObj = jsonObject.getJSONObject("data");

                        double totalMarketCap = dataObj.getJSONObject("total_market_cap").getDouble("usd");
                        double totalVolume = dataObj.getJSONObject("total_volume").getDouble("usd");
                        String capStr = formatVolume(totalMarketCap);
                        String volStr = formatVolume(totalVolume);

                        homeCachePrefs.edit()
                                .putString("global_cap", capStr)
                                .putString("global_vol", volStr)
                                .apply();

                        if (getActivity() != null && isAdded()) {
                            getActivity().runOnUiThread(() -> {
                                if (isAdded()) {
                                    tvGlobalMarketCap.setText(capStr);
                                    tvGlobalVolume.setText(volStr);
                                }
                            });
                        }
                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                }
            }
        });
    }

    private void setupAltcoinSeasonMock() {
        int mockScore = 39;
        tvAltcoinIndex.setText(mockScore + " / 100");
        pbAltcoinSeason.setProgress(mockScore);
    }

    private String formatVolume(double volume) {
        if (volume >= 1_000_000_000_000L) {
            return String.format(Locale.US, "$%.2fT", volume / 1_000_000_000_000.0);
        } else if (volume >= 1_000_000_000) {
            return String.format(Locale.US, "$%.2fB", volume / 1_000_000_000.0);
        } else if (volume >= 1_000_000) {
            return String.format(Locale.US, "$%.2fM", volume / 1_000_000.0);
        } else {
            return String.format(Locale.US, "$%,.0f", volume);
        }
    }
}
