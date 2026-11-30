
package com.example.cryptotracker;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;

public class MarketFragment extends Fragment {

    private RecyclerView rvCryptoList;
    private CryptoAdapter adapter;
    private EditText etSearch;
    private SwipeRefreshLayout swipeRefreshLayout;

    private List<CryptoCoin> fullCoinList = new ArrayList<>();

    private WebSocket binanceWebSocket;
    private OkHttpClient client;

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        View view = inflater.inflate(
                R.layout.fragment_market,
                container,
                false
        );

        rvCryptoList = view.findViewById(R.id.rvCryptoList);
        etSearch = view.findViewById(R.id.etSearch);
        swipeRefreshLayout = view.findViewById(R.id.swipeRefreshLayout);

        swipeRefreshLayout.setEnabled(false);

        rvCryptoList.setLayoutManager(
                new LinearLayoutManager(requireContext())
        );

        // Giữ vị trí các dòng ổn định khi cập nhật giá
        rvCryptoList.setItemAnimator(null);

        adapter = new CryptoAdapter(new ArrayList<>());
        rvCryptoList.setAdapter(adapter);

        etSearch.addTextChangedListener(new TextWatcher() {

            @Override
            public void beforeTextChanged(
                    CharSequence s,
                    int start,
                    int count,
                    int after
            ) {
            }

            @Override
            public void onTextChanged(
                    CharSequence s,
                    int start,
                    int before,
                    int count
            ) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                filterList(s.toString());
            }
        });

        fetchInitialDataFromCoinGecko();

        return view;
    }

    // Lấy danh sách coin từ SharedViewModel
    private void fetchInitialDataFromCoinGecko() {

        SharedViewModel viewModel = new ViewModelProvider(
                requireActivity()
        ).get(SharedViewModel.class);

        viewModel.getCoinList().observe(
                getViewLifecycleOwner(),
                allCoins -> {

                    if (allCoins == null || allCoins.isEmpty()) {
                        return;
                    }

                    if (swipeRefreshLayout != null) {
                        swipeRefreshLayout.setRefreshing(false);
                    }

                    fullCoinList = new ArrayList<>(allCoins);

                    if (adapter != null) {
                        adapter.updateData(fullCoinList);
                    }

                    if (binanceWebSocket == null) {
                        startBinanceWebSocket();
                    }
                }
        );
    }

    // Kết nối Binance WebSocket
    private void startBinanceWebSocket() {

        client = new OkHttpClient();

        Request request = new Request.Builder()
                .url("wss://stream.binance.com:9443/ws/!miniTicker@arr")
                .build();

        binanceWebSocket = client.newWebSocket(
                request,
                new WebSocketListener() {

                    @Override
                    public void onMessage(
                            @NonNull WebSocket webSocket,
                            @NonNull String text
                    ) {
                        try {
                            JSONArray jsonArray = new JSONArray(text);

                            // Gom toàn bộ giá trong một gói dữ liệu
                            Map<String, Double> priceUpdates = new HashMap<>();

                            for (int i = 0; i < jsonArray.length(); i++) {

                                JSONObject obj = jsonArray.getJSONObject(i);

                                String symbol = obj.optString("s", "");
                                double price = obj.optDouble("c", 0);

                                if (!symbol.isEmpty()
                                        && Double.isFinite(price)
                                        && price > 0) {

                                    priceUpdates.put(symbol, price);
                                }
                            }

                            if (priceUpdates.isEmpty()) {
                                return;
                            }

                            // Chỉ chuyển sang UI một lần cho mỗi gói
                            if (isAdded()) {
                                requireActivity().runOnUiThread(() -> {

                                    if (!isAdded() || adapter == null) {
                                        return;
                                    }

                                    for (Map.Entry<String, Double> entry
                                            : priceUpdates.entrySet()) {

                                        adapter.updatePriceRealTime(
                                                entry.getKey(),
                                                entry.getValue()
                                        );
                                    }
                                });
                            }

                        } catch (Exception e) {
                            Log.e(
                                    "WebSocket",
                                    "Lỗi phân tích JSON: " + e.getMessage()
                            );
                        }
                    }

                    @Override
                    public void onFailure(
                            @NonNull WebSocket webSocket,
                            @NonNull Throwable t,
                            @Nullable okhttp3.Response response
                    ) {
                        Log.e(
                                "WebSocket",
                                "Mất kết nối WebSocket: " + t.getMessage()
                        );
                    }
                }
        );
    }

    // Tìm kiếm coin theo tên hoặc symbol
    private void filterList(String text) {

        if (adapter == null) {
            return;
        }

        List<CryptoCoin> filteredList = new ArrayList<>();

        String query = text.toLowerCase(Locale.ROOT);

        for (CryptoCoin coin : fullCoinList) {

            if (coin == null) {
                continue;
            }

            String name = coin.getName() == null
                    ? ""
                    : coin.getName().toLowerCase(Locale.ROOT);

            String symbol = coin.getSymbol() == null
                    ? ""
                    : coin.getSymbol().toLowerCase(Locale.ROOT);

            if (name.contains(query) || symbol.contains(query)) {
                filteredList.add(coin);
            }
        }

        adapter.setFilteredList(filteredList);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();

        if (binanceWebSocket != null) {
            binanceWebSocket.cancel();
            binanceWebSocket = null;
        }

        if (client != null) {
            client.dispatcher().cancelAll();
            client.dispatcher().executorService().shutdown();
            client.connectionPool().evictAll();
            client = null;
        }

        adapter = null;
        rvCryptoList = null;
        etSearch = null;
        swipeRefreshLayout = null;
    }
}
