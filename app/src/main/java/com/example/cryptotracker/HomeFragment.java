package com.example.cryptotracker;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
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
    private TextView tvGlobalMarketCap, tvGlobalCapChange, tvGlobalVolume;
    private TextView tvBtcDominanceHeadline, tvDomBtcPct, tvDomEthPct, tvDomAltPct;
    private View barDomBtc, barDomEth, barDomAlt;
    private FearGreedGaugeView gaugeFearGreed;
    private RecyclerView rvGainers, rvLosers;
    private TrendingAdapter gainersAdapter, losersAdapter;

    private static final String KEY_CURRENT_TAB = "home_current_tab";
    private static final long OVERVIEW_CACHE_TTL_MS = 180_000L; // 3 phút chống gọi trùng /global khi chuyển tab

    private SharedPreferences homeCachePrefs;
    private int currentTabPos = 0;
    private Call fgCall, globalCall;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_home, container, false);

        if (savedInstanceState != null) {
            currentTabPos = savedInstanceState.getInt(KEY_CURRENT_TAB, currentTabPos);
        }

        homeCachePrefs = requireContext().getSharedPreferences(HOME_CACHE_PREFS, Context.MODE_PRIVATE);

        tabLayoutHome = view.findViewById(R.id.tabLayoutHome);
        scrollOverview = view.findViewById(R.id.scrollOverview);
        homeTabContainer = view.findViewById(R.id.homeTabContainer);

        tvFearGreedValue = view.findViewById(R.id.tvFearGreedValue);
        tvFearGreedText = view.findViewById(R.id.tvFearGreedText);
        rvGainers = view.findViewById(R.id.rvGainers);
        rvLosers = view.findViewById(R.id.rvLosers);

        tvGlobalMarketCap = view.findViewById(R.id.tvGlobalMarketCap);
        tvGlobalCapChange = view.findViewById(R.id.tvGlobalCapChange);
        tvGlobalVolume = view.findViewById(R.id.tvGlobalVolume);
        tvBtcDominanceHeadline = view.findViewById(R.id.tvBtcDominanceHeadline);
        tvDomBtcPct = view.findViewById(R.id.tvDomBtcPct);
        tvDomEthPct = view.findViewById(R.id.tvDomEthPct);
        tvDomAltPct = view.findViewById(R.id.tvDomAltPct);
        barDomBtc = view.findViewById(R.id.barDomBtc);
        barDomEth = view.findViewById(R.id.barDomEth);
        barDomAlt = view.findViewById(R.id.barDomAlt);
        gaugeFearGreed = view.findViewById(R.id.gaugeFearGreed);

        View dotDomEth = view.findViewById(R.id.dotDomEth);
        if (dotDomEth != null) {
            GradientDrawable goldDot = new GradientDrawable();
            goldDot.setShape(GradientDrawable.OVAL);
            goldDot.setColor(Color.parseColor("#D4A017"));
            dotDomEth.setBackground(goldDot);
        }

        restoreOverviewCache();
        setupTabs();
        setupRecyclerViews();

        fetchMarketData();
        fetchFearAndGreedIndex();
        fetchGlobalMarketData();

        return view;
    }

    private void restoreOverviewCache() {
        String cachedCap = homeCachePrefs.getString("global_cap", null);
        String cachedVol = homeCachePrefs.getString("global_vol", null);
        int cachedFg = homeCachePrefs.getInt("fg_score", -1);
        String cachedFgText = homeCachePrefs.getString("fg_text", null);
        float cachedCapChg = homeCachePrefs.getFloat("global_cap_chg", Float.NaN);
        float cachedDomBtc = homeCachePrefs.getFloat("dom_btc", -1f);
        float cachedDomEth = homeCachePrefs.getFloat("dom_eth", -1f);

        if (cachedCap != null) tvGlobalMarketCap.setText(cachedCap);
        if (cachedVol != null) tvGlobalVolume.setText(cachedVol);
        if (!Float.isNaN(cachedCapChg)) applyGlobalCapChangeUi(cachedCapChg);
        if (cachedFg >= 0) {
            applyFearGreedUi(cachedFg, cachedFgText);
        }
        if (cachedDomBtc >= 0f && cachedDomEth >= 0f) {
            applyMarketDominanceUi(cachedDomBtc, cachedDomEth);
        }
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(KEY_CURRENT_TAB, currentTabPos);
    }

    private void setupTabs() {
        tabLayoutHome.addTab(tabLayoutHome.newTab().setText("Tổng quan"));
        tabLayoutHome.addTab(tabLayoutHome.newTab().setText("Hợp đồng mở"));
        tabLayoutHome.addTab(tabLayoutHome.newTab().setText("Sổ lệnh"));
        tabLayoutHome.addTab(tabLayoutHome.newTab().setText("Long/Short"));
        tabLayoutHome.addTab(tabLayoutHome.newTab().setText("Funding"));

        // Chọn lại đúng tab đã lưu TRƯỚC khi gắn listener để tránh kích hoạt switchToTab lặp 2-3 lần
        if (currentTabPos != 0) {
            TabLayout.Tab savedTab = tabLayoutHome.getTabAt(currentTabPos);
            if (savedTab != null) {
                savedTab.select();
            }
        }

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

        // Đồng bộ trạng thái container & child fragment đúng 1 lần duy nhất
        if (currentTabPos == 0) {
            scrollOverview.setVisibility(View.VISIBLE);
            homeTabContainer.setVisibility(View.GONE);
            Fragment stray = getChildFragmentManager().findFragmentById(R.id.homeTabContainer);
            if (stray != null) {
                getChildFragmentManager().beginTransaction().remove(stray).commitAllowingStateLoss();
            }
        } else {
            scrollOverview.setVisibility(View.GONE);
            homeTabContainer.setVisibility(View.VISIBLE);
            if (getChildFragmentManager().findFragmentById(R.id.homeTabContainer) == null) {
                switchToTab(currentTabPos);
            }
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
            default:
                target = new FundingFragment();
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
        if (fgCall != null) fgCall.cancel();
        long lastFgFetch = homeCachePrefs.getLong("fg_saved_at_ms", 0L);
        if (homeCachePrefs.getInt("fg_score", -1) >= 0
                && (System.currentTimeMillis() - lastFgFetch) < OVERVIEW_CACHE_TTL_MS) {
            return;
        }
        OkHttpClient client = RetrofitClient.getSharedHttpClient();
        Request request = new Request.Builder().url("https://api.alternative.me/fng/").build();

        fgCall = client.newCall(request);
        fgCall.enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                if (!call.isCanceled()) {
                    Log.e("HomeFragment", "Lỗi tải F&G: " + e.getMessage());
                }
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                String rawBody;
                boolean ok;
                try (Response res = response) {
                    if (call.isCanceled()) return;
                    ok = res.isSuccessful();
                    rawBody = res.body() != null ? res.body().string() : "";
                }
                if (ok && !rawBody.isEmpty()) {
                    try {
                        JSONObject jsonObject = new JSONObject(rawBody);
                        JSONObject dataObj = jsonObject.getJSONArray("data").getJSONObject(0);

                        int score = Integer.parseInt(dataObj.getString("value"));
                        String classification = dataObj.getString("value_classification");

                        homeCachePrefs.edit()
                                .putInt("fg_score", score)
                                .putString("fg_text", classification)
                                .putLong("fg_saved_at_ms", System.currentTimeMillis())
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

    private void applyFearGreedUi(int score, String rawClassification) {
        tvFearGreedValue.setText(String.valueOf(score));
        tvFearGreedText.setText(localizeFearGreedLabel(score, rawClassification));
        if (gaugeFearGreed != null) {
            gaugeFearGreed.setScore(score);
        }
        if (score <= 25) tvFearGreedText.setTextColor(Color.parseColor("#E23C59"));
        else if (score <= 45) tvFearGreedText.setTextColor(Color.parseColor("#F59E0B"));
        else if (score <= 55) tvFearGreedText.setTextColor(Color.parseColor("#7E8696"));
        else if (score <= 75) tvFearGreedText.setTextColor(Color.parseColor("#4ADE80"));
        else tvFearGreedText.setTextColor(Color.parseColor("#26B070"));
    }

    private String localizeFearGreedLabel(int score, String raw) {
        if (raw != null) {
            String normalized = raw.trim().toLowerCase(Locale.US);
            if (normalized.contains("extreme fear")) return "Cực kỳ sợ hãi";
            if (normalized.equals("fear")) return "Sợ hãi";
            if (normalized.contains("neutral")) return "Trung lập";
            if (normalized.contains("extreme greed")) return "Cực kỳ tham lam";
            if (normalized.equals("greed")) return "Tham lam";
        }
        if (score <= 25) return "Cực kỳ sợ hãi";
        if (score <= 45) return "Sợ hãi";
        if (score <= 55) return "Trung lập";
        if (score <= 75) return "Tham lam";
        return "Cực kỳ tham lam";
    }

    private void fetchGlobalMarketData() {
        long lastGlobalFetch = homeCachePrefs.getLong("global_saved_at_ms", 0L);
        if (homeCachePrefs.getString("global_cap", null) != null
                && (System.currentTimeMillis() - lastGlobalFetch) < OVERVIEW_CACHE_TTL_MS) {
            return;
        }
        if (globalCall != null) globalCall.cancel();
        OkHttpClient client = RetrofitClient.getCoinGeckoHttpClient();
        Request request = new Request.Builder().url("https://api.coingecko.com/api/v3/global").build();

        globalCall = client.newCall(request);
        globalCall.enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                if (!call.isCanceled()) {
                    Log.e("HomeFragment", "Lỗi tải Global Data: " + e.getMessage());
                }
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                String rawBody;
                boolean ok;
                try (Response res = response) {
                    if (call.isCanceled()) return;
                    ok = res.isSuccessful();
                    rawBody = res.body() != null ? res.body().string() : "";
                }
                if (ok && !rawBody.isEmpty()) {
                    try {
                        JSONObject jsonObject = new JSONObject(rawBody);
                        JSONObject dataObj = jsonObject.getJSONObject("data");

                        double totalMarketCap = dataObj.getJSONObject("total_market_cap").getDouble("usd");
                        double totalVolume = dataObj.getJSONObject("total_volume").getDouble("usd");
                        double capChange24h = dataObj.optDouble("market_cap_change_percentage_24h_usd", Double.NaN);
                        JSONObject domObj = dataObj.optJSONObject("market_cap_percentage");
                        double btcDom = domObj != null ? domObj.optDouble("btc", -1.0) : -1.0;
                        double ethDom = domObj != null ? domObj.optDouble("eth", -1.0) : -1.0;

                        String capStr = formatVolume(totalMarketCap);
                        String volStr = formatVolume(totalVolume);

                        SharedPreferences.Editor editor = homeCachePrefs.edit()
                                .putString("global_cap", capStr)
                                .putString("global_vol", volStr)
                                .putLong("global_saved_at_ms", System.currentTimeMillis());
                        if (!Double.isNaN(capChange24h)) {
                            editor.putFloat("global_cap_chg", (float) capChange24h);
                        }
                        if (btcDom >= 0 && ethDom >= 0) {
                            editor.putFloat("dom_btc", (float) btcDom);
                            editor.putFloat("dom_eth", (float) ethDom);
                        }
                        editor.apply();

                        if (getActivity() != null && isAdded()) {
                            getActivity().runOnUiThread(() -> {
                                if (isAdded()) {
                                    tvGlobalMarketCap.setText(capStr);
                                    tvGlobalVolume.setText(volStr);
                                    if (!Double.isNaN(capChange24h)) {
                                        applyGlobalCapChangeUi(capChange24h);
                                    }
                                    if (btcDom >= 0 && ethDom >= 0) {
                                        applyMarketDominanceUi(btcDom, ethDom);
                                    }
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

    private void applyGlobalCapChangeUi(double change24hPct) {
        if (tvGlobalCapChange == null) return;
        tvGlobalCapChange.setText(String.format(Locale.US, "%s%.2f%%", change24hPct >= 0 ? "+" : "", change24hPct));
        tvGlobalCapChange.setTextColor(Color.parseColor(change24hPct >= 0 ? "#26B070" : "#E23C59"));
    }

    private void applyMarketDominanceUi(double btcDom, double ethDom) {
        double safeBtc = Math.max(0.0, Math.min(100.0, btcDom));
        double safeEth = Math.max(0.0, Math.min(100.0 - safeBtc, ethDom));
        double safeAlt = Math.max(0.0, 100.0 - safeBtc - safeEth);

        if (tvBtcDominanceHeadline != null) {
            tvBtcDominanceHeadline.setText(String.format(Locale.US, "BTC.D %.1f%%", safeBtc));
        }
        if (tvDomBtcPct != null) {
            tvDomBtcPct.setText(String.format(Locale.US, "BTC %.1f%%", safeBtc));
        }
        if (tvDomEthPct != null) {
            tvDomEthPct.setText(String.format(Locale.US, "ETH %.1f%%", safeEth));
        }
        if (tvDomAltPct != null) {
            tvDomAltPct.setText(String.format(Locale.US, "Altcoin %.1f%%", safeAlt));
        }

        setSegmentWeight(barDomBtc, (float) Math.max(1.0, safeBtc));
        setSegmentWeight(barDomEth, (float) Math.max(1.0, safeEth));
        setSegmentWeight(barDomAlt, (float) Math.max(1.0, safeAlt));
    }

    private void setSegmentWeight(View segment, float weight) {
        if (segment == null) return;
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) segment.getLayoutParams();
        lp.weight = weight;
        segment.setLayoutParams(lp);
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

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (fgCall != null) {
            fgCall.cancel();
            fgCall = null;
        }
        if (globalCall != null) {
            globalCall.cancel();
            globalCall = null;
        }
    }
}
