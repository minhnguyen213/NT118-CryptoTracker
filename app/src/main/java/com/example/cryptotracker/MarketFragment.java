package com.example.cryptotracker;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;

public class MarketFragment extends Fragment {

    private static final int TAB_ASSETS = 0;
    private static final int TAB_GAINERS = 1;
    private static final int TAB_LOSERS = 2;

    private static final int SORT_MCAP = 0;
    private static final int SORT_VOLUME = 1;
    private static final int SORT_PRICE = 2;
    private static final int SORT_CHANGE = 3;

    private RecyclerView rvCryptoList;
    private CryptoAdapter adapter;
    private EditText etSearch;
    private LinearLayout layoutSearchBar;
    private SwipeRefreshLayout swipeRefreshLayout;

    private TextView tabMarketWatchlist, tabMarketAssets, tabMarketGainers, tabMarketLosers;
    private TextView tvChipCategory, tvChipSortField, tvSortShort;

    private List<CryptoCoin> fullCoinList = new ArrayList<>();
    private int currentTab = TAB_ASSETS;
    private int categoryLimit = 100;
    private int currentSortField = SORT_MCAP;
    private boolean sortDescending = true;

    private WebSocket binanceWebSocket;
    private OkHttpClient client;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_market, container, false);

        rvCryptoList = view.findViewById(R.id.rvCryptoList);
        etSearch = view.findViewById(R.id.etSearch);
        layoutSearchBar = view.findViewById(R.id.layoutSearchBar);
        swipeRefreshLayout = view.findViewById(R.id.swipeRefreshLayout);

        tabMarketWatchlist = view.findViewById(R.id.tabMarketWatchlist);
        tabMarketAssets = view.findViewById(R.id.tabMarketAssets);
        tabMarketGainers = view.findViewById(R.id.tabMarketGainers);
        tabMarketLosers = view.findViewById(R.id.tabMarketLosers);

        tvChipCategory = view.findViewById(R.id.tvChipCategory);
        tvChipSortField = view.findViewById(R.id.tvChipSortField);
        tvSortShort = view.findViewById(R.id.tvSortShort);

        ImageView btnToggleSearch = view.findViewById(R.id.btnToggleSearch);
        ImageView btnClearSearch = view.findViewById(R.id.btnClearSearch);
        ImageView btnQuickWatchlist = view.findViewById(R.id.btnQuickWatchlist);
        LinearLayout chipCategory = view.findViewById(R.id.chipCategory);
        LinearLayout chipSortField = view.findViewById(R.id.chipSortField);
        LinearLayout btnSortDirection = view.findViewById(R.id.btnSortDirection);

        swipeRefreshLayout.setEnabled(false);

        rvCryptoList.setLayoutManager(new LinearLayoutManager(getContext()));
        adapter = new CryptoAdapter(new ArrayList<>());
        rvCryptoList.setAdapter(adapter);

        setupHeaderTabs();
        setupSearch(btnToggleSearch, btnClearSearch);
        setupFilterChips(btnQuickWatchlist, chipCategory, chipSortField, btnSortDirection);

        fetchInitialDataFromCoinGecko();

        return view;
    }

    private void setupHeaderTabs() {
        tabMarketWatchlist.setOnClickListener(v ->
                Toast.makeText(getContext(), "Watchlist sẽ được đồng bộ ở bước tiếp theo", Toast.LENGTH_SHORT).show()
        );

        tabMarketAssets.setOnClickListener(v -> {
            currentTab = TAB_ASSETS;
            updateHeaderTabStyles();
            applyFilterAndSort();
        });

        tabMarketGainers.setOnClickListener(v -> {
            currentTab = TAB_GAINERS;
            updateHeaderTabStyles();
            applyFilterAndSort();
        });

        tabMarketLosers.setOnClickListener(v -> {
            currentTab = TAB_LOSERS;
            updateHeaderTabStyles();
            applyFilterAndSort();
        });

        updateHeaderTabStyles();
    }

    private void updateHeaderTabStyles() {
        setTabStyle(tabMarketAssets, currentTab == TAB_ASSETS);
        setTabStyle(tabMarketGainers, currentTab == TAB_GAINERS);
        setTabStyle(tabMarketLosers, currentTab == TAB_LOSERS);
    }

    private void setTabStyle(TextView tab, boolean active) {
        if (active) {
            tab.setTextColor(Color.parseColor("#14171F"));
            tab.setTextSize(18f);
            tab.setTypeface(null, Typeface.BOLD);
        } else {
            tab.setTextColor(Color.parseColor("#7E8696"));
            tab.setTextSize(15f);
            tab.setTypeface(null, Typeface.NORMAL);
        }
    }

    private void setupSearch(ImageView btnToggleSearch, ImageView btnClearSearch) {
        btnToggleSearch.setOnClickListener(v -> {
            if (layoutSearchBar.getVisibility() == View.VISIBLE) {
                etSearch.setText("");
                layoutSearchBar.setVisibility(View.GONE);
                hideKeyboard(etSearch);
            } else {
                layoutSearchBar.setVisibility(View.VISIBLE);
                etSearch.requestFocus();
                showKeyboard(etSearch);
            }
        });

        btnClearSearch.setOnClickListener(v -> {
            if (etSearch.getText().length() > 0) {
                etSearch.setText("");
            } else {
                layoutSearchBar.setVisibility(View.GONE);
                hideKeyboard(etSearch);
            }
        });

        etSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                applyFilterAndSort();
            }
        });
    }

    private void setupFilterChips(ImageView btnQuickWatchlist, LinearLayout chipCategory, LinearLayout chipSortField, LinearLayout btnSortDirection) {
        btnQuickWatchlist.setOnClickListener(v ->
                Toast.makeText(getContext(), "Watchlist sẽ được đồng bộ ở bước tiếp theo", Toast.LENGTH_SHORT).show()
        );

        chipCategory.setOnClickListener(v -> {
            PopupMenu popup = new PopupMenu(requireContext(), v);
            popup.getMenu().add(0, 100, 0, "Top 100 coin");
            popup.getMenu().add(0, 50, 1, "Top 50 coin");
            popup.getMenu().add(0, 20, 2, "Top 20 coin");
            popup.setOnMenuItemClickListener(item -> {
                categoryLimit = item.getItemId();
                tvChipCategory.setText("Top " + categoryLimit);
                applyFilterAndSort();
                return true;
            });
            popup.show();
        });

        chipSortField.setOnClickListener(v -> {
            PopupMenu popup = new PopupMenu(requireContext(), v);
            popup.getMenu().add(0, SORT_MCAP, 0, "Vốn hóa (Mặc định)");
            popup.getMenu().add(0, SORT_VOLUME, 1, "Khối lượng 24h");
            popup.getMenu().add(0, SORT_PRICE, 2, "Giá (USD)");
            popup.getMenu().add(0, SORT_CHANGE, 3, "Biến động 24h%");
            popup.setOnMenuItemClickListener(item -> {
                currentSortField = item.getItemId();
                sortDescending = true;
                updateSortLabels();
                applyFilterAndSort();
                return true;
            });
            popup.show();
        });

        btnSortDirection.setOnClickListener(v -> {
            sortDescending = !sortDescending;
            updateSortLabels();
            applyFilterAndSort();
        });

        updateSortLabels();
    }

    private void updateSortLabels() {
        String arrow = sortDescending ? "↓" : "↑";
        switch (currentSortField) {
            case SORT_VOLUME:
                tvChipSortField.setText("Vol 24h");
                tvSortShort.setText("Vol " + arrow);
                break;
            case SORT_PRICE:
                tvChipSortField.setText("Giá");
                tvSortShort.setText("Giá " + arrow);
                break;
            case SORT_CHANGE:
                tvChipSortField.setText("24h%");
                tvSortShort.setText("24h " + arrow);
                break;
            default:
                tvChipSortField.setText("Vốn hóa");
                tvSortShort.setText("MCap " + arrow);
                break;
        }
    }

    private void fetchInitialDataFromCoinGecko() {
        SharedViewModel viewModel = new androidx.lifecycle.ViewModelProvider(requireActivity()).get(SharedViewModel.class);

        viewModel.getCoinList().observe(getViewLifecycleOwner(), allCoins -> {
            if (allCoins != null && !allCoins.isEmpty()) {
                swipeRefreshLayout.setRefreshing(false);
                fullCoinList = allCoins;
                applyFilterAndSort();

                if (binanceWebSocket == null) {
                    startBinanceWebSocket();
                }
            }
        });
    }

    private void applyFilterAndSort() {
        if (fullCoinList == null || fullCoinList.isEmpty()) return;

        String query = etSearch != null ? etSearch.getText().toString().trim().toLowerCase() : "";
        int maxCount = Math.min(categoryLimit, fullCoinList.size());

        List<CryptoCoin> filtered = new ArrayList<>();
        for (int i = 0; i < maxCount; i++) {
            CryptoCoin coin = fullCoinList.get(i);

            if (currentTab == TAB_GAINERS && coin.getPriceChangePercentage24h() < 0) continue;
            if (currentTab == TAB_LOSERS && coin.getPriceChangePercentage24h() >= 0) continue;

            if (!query.isEmpty()) {
                boolean matchName = coin.getName() != null && coin.getName().toLowerCase().contains(query);
                boolean matchSymbol = coin.getSymbol() != null && coin.getSymbol().toLowerCase().contains(query);
                if (!matchName && !matchSymbol) continue;
            }
            filtered.add(coin);
        }

        if (currentTab == TAB_GAINERS) {
            Collections.sort(filtered, (a, b) -> Double.compare(b.getPriceChangePercentage24h(), a.getPriceChangePercentage24h()));
        } else if (currentTab == TAB_LOSERS) {
            Collections.sort(filtered, (a, b) -> Double.compare(a.getPriceChangePercentage24h(), b.getPriceChangePercentage24h()));
        } else if (currentSortField == SORT_MCAP) {
            if (!sortDescending) {
                Collections.reverse(filtered);
            }
        } else {
            Collections.sort(filtered, (a, b) -> {
                int cmp;
                if (currentSortField == SORT_VOLUME) {
                    cmp = Double.compare(a.getTotalVolume(), b.getTotalVolume());
                } else if (currentSortField == SORT_PRICE) {
                    cmp = Double.compare(a.getCurrentPrice(), b.getCurrentPrice());
                } else {
                    cmp = Double.compare(a.getPriceChangePercentage24h(), b.getPriceChangePercentage24h());
                }
                return sortDescending ? -cmp : cmp;
            });
        }

        adapter.setFilteredList(filtered);
    }

    private void startBinanceWebSocket() {
        client = new OkHttpClient();
        Request request = new Request.Builder().url("wss://stream.binance.com:9443/ws/!miniTicker@arr").build();

        binanceWebSocket = client.newWebSocket(request, new WebSocketListener() {
            @Override
            public void onMessage(@NonNull WebSocket webSocket, @NonNull String text) {
                try {
                    JSONArray jsonArray = new JSONArray(text);
                    for (int i = 0; i < jsonArray.length(); i++) {
                        JSONObject obj = jsonArray.getJSONObject(i);
                        String symbol = obj.getString("s");
                        double price = obj.getDouble("c");

                        if (getActivity() != null) {
                            getActivity().runOnUiThread(() -> adapter.updatePriceRealTime(symbol, price));
                        }
                    }
                } catch (Exception e) {
                    Log.e("WebSocket", "Lỗi phân tích JSON: " + e.getMessage());
                }
            }

            @Override
            public void onFailure(@NonNull WebSocket webSocket, @NonNull Throwable t, okhttp3.Response response) {
                Log.e("WebSocket", "Mất kết nối WebSocket: " + t.getMessage());
            }
        });
    }

    private void showKeyboard(View view) {
        if (getContext() == null) return;
        InputMethodManager imm = (InputMethodManager) getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.showSoftInput(view, InputMethodManager.SHOW_IMPLICIT);
        }
    }

    private void hideKeyboard(View view) {
        if (getContext() == null) return;
        InputMethodManager imm = (InputMethodManager) getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.hideSoftInputFromWindow(view.getWindowToken(), 0);
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (binanceWebSocket != null) {
            binanceWebSocket.cancel();
            binanceWebSocket = null;
        }
    }
}
