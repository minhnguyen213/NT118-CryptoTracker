package com.example.cryptotracker;

import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.Navigation;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;

public class WatchlistFragment extends Fragment {

    private static final String TAG = "WatchlistFragment";

    private SharedViewModel sharedViewModel;
    private WatchlistAdapter adapter;
    private RecyclerView rvWatchlist;
    private LinearLayout layoutWatchlistEmpty, layoutWatchlistHeaders;
    private TextView tvWatchlistCount;
    private ProgressBar progressWatchlist;

    private WebSocket binanceWebSocket;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_watchlist, container, false);

        sharedViewModel = new ViewModelProvider(requireActivity()).get(SharedViewModel.class);

        ImageView btnBack = view.findViewById(R.id.btnBackWatchlist);
        tvWatchlistCount = view.findViewById(R.id.tvWatchlistCount);
        progressWatchlist = view.findViewById(R.id.progressWatchlist);
        layoutWatchlistHeaders = view.findViewById(R.id.layoutWatchlistHeaders);
        layoutWatchlistEmpty = view.findViewById(R.id.layoutWatchlistEmpty);
        rvWatchlist = view.findViewById(R.id.rvWatchlist);
        Button btnExploreMarket = view.findViewById(R.id.btnExploreMarket);

        rvWatchlist.setLayoutManager(new LinearLayoutManager(getContext()));
        adapter = new WatchlistAdapter(coin -> {
            String coinId = coin.getId() != null ? coin.getId() : "";
            String symbol = coin.getSymbol() != null ? coin.getSymbol().toUpperCase(Locale.US) : "";
            sharedViewModel.removeFromWatchlist(coinId, symbol, (nowInWatchlist, message) -> {
                if (isAdded() && message != null && !message.isEmpty()) {
                    Toast.makeText(getContext(), message, Toast.LENGTH_SHORT).show();
                }
            });
        });
        rvWatchlist.setAdapter(adapter);

        btnBack.setOnClickListener(v -> Navigation.findNavController(v).navigateUp());

        btnExploreMarket.setOnClickListener(v -> {
            if (getActivity() != null) {
                BottomNavigationView bottomNav = getActivity().findViewById(R.id.bottom_navigation);
                if (bottomNav != null) {
                    bottomNav.setSelectedItemId(R.id.marketFragment);
                }
            }
        });

        observeViewModel();
        sharedViewModel.syncWatchlistIfLoggedIn(true);

        return view;
    }

    private void observeViewModel() {
        sharedViewModel.getWatchlistCoins().observe(getViewLifecycleOwner(), this::renderWatchlist);

        sharedViewModel.getIsWatchlistLoading().observe(getViewLifecycleOwner(), loading -> {
            if (progressWatchlist != null) {
                progressWatchlist.setVisibility(Boolean.TRUE.equals(loading) ? View.VISIBLE : View.GONE);
            }
        });

        sharedViewModel.getStatusMessage().observe(getViewLifecycleOwner(), msg -> {
            if (msg != null && !msg.isEmpty() && getContext() != null) {
                Toast.makeText(getContext(), msg, Toast.LENGTH_SHORT).show();
                sharedViewModel.clearStatusMessage();
            }
        });

        sharedViewModel.getSessionExpiredEvent().observe(getViewLifecycleOwner(), expired -> {
            if (Boolean.TRUE.equals(expired) && isAdded()) {
                View root = getView();
                if (root != null) {
                    Navigation.findNavController(root).navigateUp();
                }
            }
        });
    }

    private void renderWatchlist(List<CryptoCoin> coins) {
        int count = coins != null ? coins.size() : 0;
        tvWatchlistCount.setText(count + " coin");

        if (count == 0) {
            rvWatchlist.setVisibility(View.GONE);
            layoutWatchlistHeaders.setVisibility(View.GONE);
            layoutWatchlistEmpty.setVisibility(View.VISIBLE);
            stopBinanceWebSocket();
        } else {
            layoutWatchlistEmpty.setVisibility(View.GONE);
            layoutWatchlistHeaders.setVisibility(View.VISIBLE);
            rvWatchlist.setVisibility(View.VISIBLE);
            adapter.submitList(coins);
            if (binanceWebSocket == null
                    && getLifecycle().getCurrentState().isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) {
                startBinanceWebSocket();
            }
        }
    }

    private void startBinanceWebSocket() {
        OkHttpClient sharedClient = RetrofitClient.getSharedHttpClient();
        Request request = new Request.Builder()
                .url("wss://stream.binance.com:9443/ws/!miniTicker@arr")
                .build();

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
                    Log.w(TAG, "WebSocket parse error: " + e.getMessage());
                }
            }

            @Override
            public void onFailure(@NonNull WebSocket webSocket, @NonNull Throwable t, @Nullable okhttp3.Response response) {
                Log.w(TAG, "Watchlist WS error: " + t.getMessage());
            }
        });
    }

    private void stopBinanceWebSocket() {
        if (binanceWebSocket != null) {
            binanceWebSocket.cancel();
            binanceWebSocket = null;
        }
    }

    @Override
    public void onStart() {
        super.onStart();
        if (binanceWebSocket == null && adapter != null && adapter.getItemCount() > 0) {
            startBinanceWebSocket();
        }
    }

    @Override
    public void onStop() {
        super.onStop();
        stopBinanceWebSocket();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        stopBinanceWebSocket();
    }
}
