package com.example.cryptotracker;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;

public class MarketFragment extends Fragment {

    private static final int TAB_ASSETS = 0;
    private static final int TAB_GAINERS = 1;
    private static final int TAB_LOSERS = 2;
    private static final int TAB_WATCHLIST = 3;

    private static final int SORT_MCAP = 0;
    private static final int SORT_VOLUME = 1;
    private static final int SORT_PRICE = 2;
    private static final int SORT_CHANGE = 3;

    private static final long SEARCH_DEBOUNCE_MS = 700L;

    private SharedViewModel sharedViewModel;
    private RecyclerView rvCryptoList;
    private LinearLayoutManager layoutManager;
    private CryptoAdapter adapter;
    private EditText etSearch;
    private LinearLayout layoutSearchBar, layoutLoadMore, layoutMarketEmptyState;
    private TextView tvSearchStatus, tvMarketEmptyTitle, tvMarketEmptyDesc;
    private Button btnMarketEmptyAction;
    private ImageView btnQuickWatchlist;

    private TextView tabMarketWatchlist, tabMarketAssets, tabMarketGainers, tabMarketLosers;
    private TextView tvChipCategory, tvChipSortField, tvSortShort;

    private List<CryptoCoin> fullCoinList = new ArrayList<>();
    private List<CryptoCoin> watchlistCoinList = new ArrayList<>();
    private List<CryptoCoin> remoteSearchResults = new ArrayList<>();
    private String lastRemoteQuery = "";

    private int currentTab = TAB_ASSETS;
    private int categoryLimit = 0; // 0 = Tất cả (tự tải thêm khi cuộn)
    private int currentSortField = SORT_MCAP;
    private boolean sortDescending = true;

    private final Handler searchHandler = new Handler(Looper.getMainLooper());
    private Runnable pendingRemoteSearch;

    private WebSocket binanceWebSocket;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_market, container, false);

        sharedViewModel = new ViewModelProvider(requireActivity()).get(SharedViewModel.class);

        rvCryptoList = view.findViewById(R.id.rvCryptoList);
        etSearch = view.findViewById(R.id.etSearch);
        layoutSearchBar = view.findViewById(R.id.layoutSearchBar);
        layoutLoadMore = view.findViewById(R.id.layoutLoadMore);
        layoutMarketEmptyState = view.findViewById(R.id.layoutMarketEmptyState);
        tvSearchStatus = view.findViewById(R.id.tvSearchStatus);
        tvMarketEmptyTitle = view.findViewById(R.id.tvMarketEmptyTitle);
        tvMarketEmptyDesc = view.findViewById(R.id.tvMarketEmptyDesc);
        btnMarketEmptyAction = view.findViewById(R.id.btnMarketEmptyAction);

        tabMarketWatchlist = view.findViewById(R.id.tabMarketWatchlist);
        tabMarketAssets = view.findViewById(R.id.tabMarketAssets);
        tabMarketGainers = view.findViewById(R.id.tabMarketGainers);
        tabMarketLosers = view.findViewById(R.id.tabMarketLosers);

        tvChipCategory = view.findViewById(R.id.tvChipCategory);
        tvChipSortField = view.findViewById(R.id.tvChipSortField);
        tvSortShort = view.findViewById(R.id.tvSortShort);

        ImageView btnToggleSearch = view.findViewById(R.id.btnToggleSearch);
        ImageView btnClearSearch = view.findViewById(R.id.btnClearSearch);
        btnQuickWatchlist = view.findViewById(R.id.btnQuickWatchlist);
        LinearLayout chipCategory = view.findViewById(R.id.chipCategory);
        LinearLayout chipSortField = view.findViewById(R.id.chipSortField);
        LinearLayout btnSortDirection = view.findViewById(R.id.btnSortDirection);

        layoutManager = new LinearLayoutManager(getContext());
        rvCryptoList.setLayoutManager(layoutManager);
        adapter = new CryptoAdapter(new ArrayList<>());
        rvCryptoList.setAdapter(adapter);

        setupHeaderTabs();
        setupSearch(btnToggleSearch, btnClearSearch);
        setupFilterChips(btnQuickWatchlist, chipCategory, chipSortField, btnSortDirection);
        setupInfiniteScroll();
        observeViewModel();

        return view;
    }

    private void setupInfiniteScroll() {
        rvCryptoList.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                if (dy <= 0) return;

                String query = etSearch != null ? etSearch.getText().toString().trim() : "";
                if (!query.isEmpty()) return; // Đang search thì không trigger pagination
                if (currentTab == TAB_WATCHLIST) return; // Tab Yêu thích không tải phân trang CoinGecko
                if (categoryLimit > 0) return; // Đang lọc cố định Top 20/50/100

                int totalItemCount = layoutManager.getItemCount();
                int lastVisiblePosition = layoutManager.findLastVisibleItemPosition();

                if (totalItemCount > 0 && lastVisiblePosition >= totalItemCount - 8) {
                    if (sharedViewModel.canLoadMore()) {
                        sharedViewModel.loadNextPage();
                    }
                }
            }
        });
    }

    private void observeViewModel() {
        sharedViewModel.getCoinList().observe(getViewLifecycleOwner(), allCoins -> {
            if (allCoins != null && !allCoins.isEmpty()) {
                fullCoinList = allCoins;
                applyFilterAndSort();

                if (binanceWebSocket == null
                        && getLifecycle().getCurrentState().isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) {
                    startBinanceWebSocket();
                }
            }
        });

        sharedViewModel.getIsLoadingMore().observe(getViewLifecycleOwner(), loading -> {
            if (layoutLoadMore != null) {
                layoutLoadMore.setVisibility(Boolean.TRUE.equals(loading) ? View.VISIBLE : View.GONE);
            }
        });

        sharedViewModel.getStatusMessage().observe(getViewLifecycleOwner(), msg -> {
            if (msg != null && !msg.isEmpty() && getContext() != null) {
                Toast.makeText(getContext(), msg, Toast.LENGTH_SHORT).show();
                sharedViewModel.clearStatusMessage();
            }
        });

        sharedViewModel.getWatchlistCoins().observe(getViewLifecycleOwner(), coins -> {
            watchlistCoinList = coins != null ? coins : new ArrayList<>();
            if (currentTab == TAB_WATCHLIST) {
                applyFilterAndSort();
                if (!watchlistCoinList.isEmpty() && binanceWebSocket == null
                        && getLifecycle().getCurrentState().isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) {
                    startBinanceWebSocket();
                }
            }
        });

        sharedViewModel.getSessionExpiredEvent().observe(getViewLifecycleOwner(), expired -> {
            if (Boolean.TRUE.equals(expired) && currentTab == TAB_WATCHLIST) {
                applyFilterAndSort();
            }
        });
    }

    private void setupHeaderTabs() {
        tabMarketWatchlist.setOnClickListener(v -> {
            currentTab = TAB_WATCHLIST;
            sharedViewModel.syncWatchlistIfLoggedIn(false);
            updateHeaderTabStyles();
            applyFilterAndSort();
        });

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
        setTabStyle(tabMarketWatchlist, currentTab == TAB_WATCHLIST);
        setTabStyle(tabMarketAssets, currentTab == TAB_ASSETS);
        setTabStyle(tabMarketGainers, currentTab == TAB_GAINERS);
        setTabStyle(tabMarketLosers, currentTab == TAB_LOSERS);

        if (btnQuickWatchlist != null) {
            boolean isWatchlist = (currentTab == TAB_WATCHLIST);
            btnQuickWatchlist.setBackgroundResource(isWatchlist ? R.drawable.bg_pill_gold : R.drawable.bg_pill_chip);
            btnQuickWatchlist.setImageResource(isWatchlist ? R.drawable.ic_star_filled : R.drawable.ic_star_outline);
        }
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

        etSearch.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                String q = etSearch.getText().toString().trim();
                if (currentTab != TAB_WATCHLIST && q.length() >= 2) {
                    if (pendingRemoteSearch != null) {
                        searchHandler.removeCallbacks(pendingRemoteSearch);
                    }
                    triggerRemoteSearch(q);
                }
                hideKeyboard(etSearch);
                return true;
            }
            return false;
        });

        etSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                String query = s.toString().trim();

                if (pendingRemoteSearch != null) {
                    searchHandler.removeCallbacks(pendingRemoteSearch);
                }
                sharedViewModel.cancelRemoteSearch();

                if (query.isEmpty()) {
                    remoteSearchResults.clear();
                    lastRemoteQuery = "";
                    tvSearchStatus.setVisibility(View.GONE);
                    applyFilterAndSort();
                    return;
                }

                // Tầng 1: Lọc tức thì trên RAM (0ms)
                if (!query.equalsIgnoreCase(lastRemoteQuery)) {
                    remoteSearchResults.clear();
                }
                applyFilterAndSort();

                // Tầng 2: Debounce 700ms để tìm trên toàn bộ thị trường CoinGecko (chỉ áp dụng ngoài tab Yêu thích)
                if (currentTab != TAB_WATCHLIST && query.length() >= 2) {
                    tvSearchStatus.setVisibility(View.VISIBLE);
                    tvSearchStatus.setText("Đang tìm \"" + query + "\" trên toàn thị trường...");
                    pendingRemoteSearch = () -> triggerRemoteSearch(query);
                    searchHandler.postDelayed(pendingRemoteSearch, SEARCH_DEBOUNCE_MS);
                } else if (currentTab != TAB_WATCHLIST) {
                    tvSearchStatus.setVisibility(View.GONE);
                }
            }
        });
    }

    private void triggerRemoteSearch(String query) {
        if (!isAdded()) return;
        tvSearchStatus.setVisibility(View.VISIBLE);
        tvSearchStatus.setText("Đang tìm \"" + query + "\" trên toàn thị trường...");

        sharedViewModel.searchRemoteCoins(query, new SharedViewModel.RemoteSearchCallback() {
            @Override
            public void onResults(List<CryptoCoin> results, String returnedQuery) {
                if (!isAdded() || etSearch == null) return;
                String currentQuery = etSearch.getText().toString().trim();
                if (!currentQuery.equalsIgnoreCase(returnedQuery)) return;

                remoteSearchResults = results != null ? results : new ArrayList<>();
                lastRemoteQuery = returnedQuery;
                applyFilterAndSort();

                if (adapter.getItemCount() == 0) {
                    tvSearchStatus.setVisibility(View.VISIBLE);
                    tvSearchStatus.setText("Không tìm thấy token phù hợp với \"" + returnedQuery + "\"");
                } else if (!remoteSearchResults.isEmpty()) {
                    tvSearchStatus.setVisibility(View.VISIBLE);
                    tvSearchStatus.setText("Đã mở rộng kết quả toàn thị trường cho \"" + returnedQuery + "\"");
                } else {
                    tvSearchStatus.setVisibility(View.GONE);
                }
            }

            @Override
            public void onError(String message, String returnedQuery) {
                if (!isAdded() || etSearch == null) return;
                String currentQuery = etSearch.getText().toString().trim();
                if (!currentQuery.equalsIgnoreCase(returnedQuery)) return;

                if (adapter.getItemCount() == 0) {
                    tvSearchStatus.setVisibility(View.VISIBLE);
                    tvSearchStatus.setText(message);
                } else {
                    tvSearchStatus.setVisibility(View.GONE);
                }
            }
        });
    }

    private void setupFilterChips(ImageView btnQuickWatchlist, LinearLayout chipCategory, LinearLayout chipSortField, LinearLayout btnSortDirection) {
        btnQuickWatchlist.setOnClickListener(v -> {
            if (currentTab == TAB_WATCHLIST) {
                currentTab = TAB_ASSETS;
            } else {
                currentTab = TAB_WATCHLIST;
                sharedViewModel.syncWatchlistIfLoggedIn(false);
            }
            updateHeaderTabStyles();
            applyFilterAndSort();
        });

        chipCategory.setOnClickListener(v -> {
            PopupMenu popup = new PopupMenu(requireContext(), v);
            popup.getMenu().add(0, 0, 0, "Tất cả (Vuốt tải thêm)");
            popup.getMenu().add(0, 100, 1, "Top 100 coin");
            popup.getMenu().add(0, 50, 2, "Top 50 coin");
            popup.getMenu().add(0, 20, 3, "Top 20 coin");
            popup.setOnMenuItemClickListener(item -> {
                categoryLimit = item.getItemId();
                tvChipCategory.setText(categoryLimit == 0 ? "Tất cả" : "Top " + categoryLimit);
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

    private void applyFilterAndSort() {
        String query = etSearch != null ? etSearch.getText().toString().trim().toLowerCase() : "";
        boolean isSearching = !query.isEmpty();

        if (currentTab == TAB_WATCHLIST) {
            applyWatchlistFilterAndSort(query, isSearching);
            return;
        }

        if (layoutMarketEmptyState != null) {
            layoutMarketEmptyState.setVisibility(View.GONE);
        }
        rvCryptoList.setVisibility(View.VISIBLE);

        List<CryptoCoin> filtered = new ArrayList<>();
        Set<String> addedIds = new HashSet<>();

        int maxCount = (categoryLimit > 0 && !isSearching)
                ? Math.min(categoryLimit, fullCoinList.size())
                : fullCoinList.size();

        for (int i = 0; i < maxCount; i++) {
            CryptoCoin coin = fullCoinList.get(i);

            if (!isSearching) {
                if (currentTab == TAB_GAINERS && coin.getPriceChangePercentage24h() < 0) continue;
                if (currentTab == TAB_LOSERS && coin.getPriceChangePercentage24h() >= 0) continue;
            } else {
                boolean matchName = coin.getName() != null && coin.getName().toLowerCase().contains(query);
                boolean matchSymbol = coin.getSymbol() != null && coin.getSymbol().toLowerCase().contains(query);
                if (!matchName && !matchSymbol) continue;
            }

            if (coin.getId() == null || addedIds.add(coin.getId())) {
                filtered.add(coin);
            }
        }

        // Gộp thêm kết quả tìm kiếm toàn thị trường (Tầng 2) nếu đang search
        if (isSearching && !remoteSearchResults.isEmpty()) {
            for (CryptoCoin remoteCoin : remoteSearchResults) {
                if (remoteCoin.getId() == null || addedIds.add(remoteCoin.getId())) {
                    filtered.add(remoteCoin);
                }
            }
        }

        if (!isSearching) {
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
        }

        adapter.setFilteredList(filtered);
    }

    private void applyWatchlistFilterAndSort(String query, boolean isSearching) {
        if (!sharedViewModel.isUserLoggedIn()) {
            rvCryptoList.setVisibility(View.GONE);
            tvSearchStatus.setVisibility(View.GONE);
            if (layoutLoadMore != null) layoutLoadMore.setVisibility(View.GONE);
            layoutMarketEmptyState.setVisibility(View.VISIBLE);
            tvMarketEmptyTitle.setText("Đăng nhập để xem Watchlist");
            tvMarketEmptyDesc.setText("Đồng bộ danh sách đồng coin theo dõi trên tài khoản CryptoTracker của bạn.");
            btnMarketEmptyAction.setText("Đăng nhập ngay");
            btnMarketEmptyAction.setOnClickListener(v -> {
                sharedViewModel.requestOpenLoginForm();
                if (getActivity() != null) {
                    BottomNavigationView bottomNav = getActivity().findViewById(R.id.bottom_navigation);
                    if (bottomNav != null) {
                        bottomNav.setSelectedItemId(R.id.profileFragment);
                    }
                }
            });
            adapter.setFilteredList(new ArrayList<>());
            return;
        }

        if (watchlistCoinList.isEmpty()) {
            rvCryptoList.setVisibility(View.GONE);
            tvSearchStatus.setVisibility(View.GONE);
            if (layoutLoadMore != null) layoutLoadMore.setVisibility(View.GONE);
            layoutMarketEmptyState.setVisibility(View.VISIBLE);
            tvMarketEmptyTitle.setText("Danh sách theo dõi trống");
            tvMarketEmptyDesc.setText("Nhấn biểu tượng ngôi sao ở trang chi tiết coin để thêm vào Watchlist.");
            btnMarketEmptyAction.setText("Khám phá tài sản");
            btnMarketEmptyAction.setOnClickListener(v -> {
                currentTab = TAB_ASSETS;
                updateHeaderTabStyles();
                applyFilterAndSort();
            });
            adapter.setFilteredList(new ArrayList<>());
            return;
        }

        layoutMarketEmptyState.setVisibility(View.GONE);
        rvCryptoList.setVisibility(View.VISIBLE);

        List<CryptoCoin> filtered = new ArrayList<>();
        for (CryptoCoin coin : watchlistCoinList) {
            if (isSearching) {
                boolean matchName = coin.getName() != null && coin.getName().toLowerCase().contains(query);
                boolean matchSymbol = coin.getSymbol() != null && coin.getSymbol().toLowerCase().contains(query);
                if (!matchName && !matchSymbol) continue;
            }
            filtered.add(coin);
        }

        if (currentSortField == SORT_MCAP) {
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

        if (isSearching && filtered.isEmpty()) {
            tvSearchStatus.setVisibility(View.VISIBLE);
            tvSearchStatus.setText("Không tìm thấy coin phù hợp trong Watchlist");
        } else {
            tvSearchStatus.setVisibility(View.GONE);
        }

        adapter.setFilteredList(filtered);
    }

    @Override
    public void onResume() {
        super.onResume();
        if (currentTab == TAB_WATCHLIST) {
            sharedViewModel.syncWatchlistIfLoggedIn(false);
            applyFilterAndSort();
        }
    }

    private void startBinanceWebSocket() {
        OkHttpClient sharedClient = RetrofitClient.getSharedHttpClient();
        Request request = new Request.Builder().url("wss://stream.binance.com:9443/ws/!miniTicker@arr").build();

        binanceWebSocket = sharedClient.newWebSocket(request, new WebSocketListener() {
            @Override
            public void onMessage(@NonNull WebSocket webSocket, @NonNull String text) {
                try {
                    JSONArray jsonArray = new JSONArray(text);
                    Map<String, Double> batchUpdates = new HashMap<>();
                    for (int i = 0; i < jsonArray.length(); i++) {
                        JSONObject obj = jsonArray.getJSONObject(i);
                        String symbol = obj.getString("s");
                        if (!symbol.endsWith("USDT")) continue;
                        double price = obj.getDouble("c");
                        sharedViewModel.registerBinanceSymbol(symbol);
                        batchUpdates.put(symbol, price);
                    }
                    if (!batchUpdates.isEmpty() && getActivity() != null && isAdded()) {
                        getActivity().runOnUiThread(() -> {
                            if (isAdded() && adapter != null) {
                                adapter.updatePricesBatch(batchUpdates);
                            }
                        });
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
            imm.showSoftInput(view, 0);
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
    public void onStart() {
        super.onStart();
        if (binanceWebSocket == null && (!fullCoinList.isEmpty() || !watchlistCoinList.isEmpty())) {
            startBinanceWebSocket();
        }
    }

    @Override
    public void onStop() {
        super.onStop();
        if (binanceWebSocket != null) {
            binanceWebSocket.cancel();
            binanceWebSocket = null;
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (pendingRemoteSearch != null) {
            searchHandler.removeCallbacks(pendingRemoteSearch);
        }
        sharedViewModel.cancelRemoteSearch();
        if (binanceWebSocket != null) {
            binanceWebSocket.cancel();
            binanceWebSocket = null;
        }
    }
}
