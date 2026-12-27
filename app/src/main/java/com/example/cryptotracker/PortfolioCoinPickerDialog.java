package com.example.cryptotracker;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.lifecycle.Observer;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * BottomSheet chọn đồng coin để thêm vào Danh mục, tái sử dụng trọn bộ tìm kiếm 2 tầng
 * của SharedViewModel (Tầng 1 lọc tức thì trên RAM + Tầng 2 debounce 700ms toàn thị trường CoinGecko).
 */
public class PortfolioCoinPickerDialog {

    private static final long SEARCH_DEBOUNCE_MS = 700L;

    public interface OnCoinPickedListener {
        void onCoinPicked(@NonNull CryptoCoin coin);
    }

    public static void show(@NonNull Context context,
                            @NonNull SharedViewModel sharedViewModel,
                            @NonNull OnCoinPickedListener listener) {
        BottomSheetDialog dialog = new BottomSheetDialog(context);
        View view = LayoutInflater.from(context).inflate(R.layout.dialog_portfolio_coin_picker, null);
        dialog.setContentView(view);

        EditText etSearch = view.findViewById(R.id.etPickerSearch);
        ImageView btnClear = view.findViewById(R.id.btnClearPickerSearch);
        ImageView btnClose = view.findViewById(R.id.btnCloseCoinPicker);
        TextView tvStatus = view.findViewById(R.id.tvPickerStatus);
        LinearLayout layoutLoadMore = view.findViewById(R.id.layoutPickerLoadMore);
        RecyclerView rvPicker = view.findViewById(R.id.rvCoinPicker);

        List<CryptoCoin> localCoins = sharedViewModel.getCoinList().getValue();
        final List<CryptoCoin> ramCoins = localCoins != null ? new ArrayList<>(localCoins) : new ArrayList<>();
        final List<CryptoCoin> remoteResults = new ArrayList<>();
        final String[] lastRemoteQuery = {""};

        Set<String> ownedIds = new HashSet<>();
        List<PortfolioHolding> holdings = sharedViewModel.getPortfolioHoldings().getValue();
        if (holdings != null) {
            for (PortfolioHolding h : holdings) {
                ownedIds.add(h.getCoinId());
            }
        }

        Handler handler = new Handler(Looper.getMainLooper());
        final Runnable[] pendingRemoteSearch = {null};
        final boolean[] isDismissed = {false};

        PickerAdapter adapter = new PickerAdapter(ownedIds, coin -> {
            sharedViewModel.cacheExternalMarketCoin(coin);
            dialog.dismiss();
            listener.onCoinPicked(coin);
        });
        LinearLayoutManager layoutManager = new LinearLayoutManager(context);
        rvPicker.setLayoutManager(layoutManager);
        rvPicker.setAdapter(adapter);

        Runnable applyFilter = () -> {
            String query = etSearch.getText().toString().trim().toLowerCase(Locale.US);
            boolean isSearching = !query.isEmpty();
            List<CryptoCoin> merged = new ArrayList<>();
            Set<String> addedIds = new HashSet<>();

            for (int i = 0; i < ramCoins.size(); i++) {
                CryptoCoin c = ramCoins.get(i);
                if (isSearching) {
                    boolean matchName = c.getName() != null && c.getName().toLowerCase(Locale.US).contains(query);
                    boolean matchSym = c.getSymbol() != null && c.getSymbol().toLowerCase(Locale.US).contains(query);
                    if (!matchName && !matchSym) continue;
                }
                if (c.getId() == null || addedIds.add(c.getId())) {
                    merged.add(c);
                }
            }

            if (isSearching && !remoteResults.isEmpty()) {
                for (CryptoCoin rc : remoteResults) {
                    if (rc.getId() == null || addedIds.add(rc.getId())) {
                        merged.add(rc);
                    }
                }
            }
            adapter.submitList(merged);
        };

        // Dùng chung Infinite Scroll với MarketFragment qua SharedViewModel (2 chiều, 0 gọi trùng API)
        rvPicker.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                if (dy <= 0) return;
                String query = etSearch.getText().toString().trim();
                if (!query.isEmpty()) return;

                int totalItemCount = layoutManager.getItemCount();
                int lastVisiblePosition = layoutManager.findLastVisibleItemPosition();
                if (totalItemCount > 0 && lastVisiblePosition >= totalItemCount - 8) {
                    if (sharedViewModel.canLoadMore()) {
                        sharedViewModel.loadNextPage();
                    }
                }
            }
        });

        Observer<List<CryptoCoin>> coinListObserver = updatedCoins -> {
            if (isDismissed[0] || updatedCoins == null) return;
            ramCoins.clear();
            ramCoins.addAll(updatedCoins);
            applyFilter.run();
        };

        Observer<Boolean> loadingMoreObserver = loading -> {
            if (isDismissed[0]) return;
            boolean searching = !etSearch.getText().toString().trim().isEmpty();
            layoutLoadMore.setVisibility(Boolean.TRUE.equals(loading) && !searching ? View.VISIBLE : View.GONE);
        };

        if (context instanceof androidx.lifecycle.LifecycleOwner) {
            androidx.lifecycle.LifecycleOwner owner = (androidx.lifecycle.LifecycleOwner) context;
            sharedViewModel.getCoinList().observe(owner, coinListObserver);
            sharedViewModel.getIsLoadingMore().observe(owner, loadingMoreObserver);
        } else {
            sharedViewModel.getCoinList().observeForever(coinListObserver);
            sharedViewModel.getIsLoadingMore().observeForever(loadingMoreObserver);
        }

        Runnable triggerRemote = () -> {
            if (isDismissed[0]) return;
            String q = etSearch.getText().toString().trim();
            if (q.length() < 2) return;
            tvStatus.setVisibility(View.VISIBLE);
            tvStatus.setText("Đang tìm \"" + q + "\" trên toàn thị trường...");

            sharedViewModel.searchRemoteCoins(q, new SharedViewModel.RemoteSearchCallback() {
                @Override
                public void onResults(List<CryptoCoin> results, String returnedQuery) {
                    if (isDismissed[0]) return;
                    if (!etSearch.getText().toString().trim().equalsIgnoreCase(returnedQuery)) return;
                    remoteResults.clear();
                    if (results != null) remoteResults.addAll(results);
                    lastRemoteQuery[0] = returnedQuery;
                    applyFilter.run();

                    if (adapter.getItemCount() == 0) {
                        tvStatus.setVisibility(View.VISIBLE);
                        tvStatus.setText("Không tìm thấy token phù hợp với \"" + returnedQuery + "\"");
                    } else if (!remoteResults.isEmpty()) {
                        tvStatus.setVisibility(View.VISIBLE);
                        tvStatus.setText("Đã mở rộng kết quả toàn thị trường cho \"" + returnedQuery + "\"");
                    } else {
                        tvStatus.setVisibility(View.GONE);
                    }
                }

                @Override
                public void onError(String message, String returnedQuery) {
                    if (isDismissed[0]) return;
                    if (!etSearch.getText().toString().trim().equalsIgnoreCase(returnedQuery)) return;
                    if (adapter.getItemCount() == 0) {
                        tvStatus.setVisibility(View.VISIBLE);
                        tvStatus.setText(message);
                    } else {
                        tvStatus.setVisibility(View.GONE);
                    }
                }
            });
        };

        btnClose.setOnClickListener(v -> {
            if (AuthPasswordDialogs.isContextValid(context) && dialog.isShowing()) {
                dialog.dismiss();
            }
        });
        btnClear.setOnClickListener(v -> etSearch.setText(""));

        etSearch.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                if (pendingRemoteSearch[0] != null) handler.removeCallbacks(pendingRemoteSearch[0]);
                triggerRemote.run();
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
                String q = s.toString().trim();
                btnClear.setVisibility(q.isEmpty() ? View.GONE : View.VISIBLE);

                if (pendingRemoteSearch[0] != null) {
                    handler.removeCallbacks(pendingRemoteSearch[0]);
                }
                sharedViewModel.cancelRemoteSearch();

                if (q.isEmpty()) {
                    remoteResults.clear();
                    lastRemoteQuery[0] = "";
                    tvStatus.setVisibility(View.GONE);
                    applyFilter.run();
                    return;
                }

                if (!q.equalsIgnoreCase(lastRemoteQuery[0])) {
                    remoteResults.clear();
                }
                applyFilter.run();

                if (q.length() >= 2) {
                    tvStatus.setVisibility(View.VISIBLE);
                    tvStatus.setText("Đang tìm \"" + q + "\" trên toàn thị trường...");
                    pendingRemoteSearch[0] = triggerRemote;
                    handler.postDelayed(triggerRemote, SEARCH_DEBOUNCE_MS);
                } else {
                    tvStatus.setVisibility(View.GONE);
                }
            }
        });

        dialog.setOnDismissListener(d -> {
            isDismissed[0] = true;
            sharedViewModel.getCoinList().removeObserver(coinListObserver);
            sharedViewModel.getIsLoadingMore().removeObserver(loadingMoreObserver);
            if (pendingRemoteSearch[0] != null) {
                handler.removeCallbacks(pendingRemoteSearch[0]);
            }
            sharedViewModel.cancelRemoteSearch();
        });

        applyFilter.run();
        dialog.show();
    }

    private static class PickerAdapter extends RecyclerView.Adapter<PickerAdapter.VH> {
        private final Set<String> ownedIds;
        private final OnCoinPickedListener listener;
        private List<CryptoCoin> list = new ArrayList<>();

        PickerAdapter(Set<String> ownedIds, OnCoinPickedListener listener) {
            this.ownedIds = ownedIds;
            this.listener = listener;
        }

        void submitList(List<CryptoCoin> newList) {
            this.list = newList != null ? newList : new ArrayList<>();
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_coin_picker, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH holder, int position) {
            CryptoCoin coin = list.get(position);
            String sym = coin.getSymbol() != null ? coin.getSymbol().toUpperCase(Locale.US) : "";
            holder.tvSymbol.setText(sym);
            holder.tvName.setText(coin.getName() != null ? coin.getName() : sym);
            holder.tvPrice.setText(PortfolioAdapter.formatPrice(coin.getCurrentPrice()));
            holder.tvOwned.setVisibility(coin.getId() != null && ownedIds.contains(coin.getId())
                    ? View.VISIBLE : View.GONE);

            CoinLogoHelper.bindLogo(
                    holder.logoBox,
                    holder.ivLogo,
                    holder.tvFallback,
                    sym,
                    coin.getImageUrl()
            );

            holder.itemView.setOnClickListener(v -> listener.onCoinPicked(coin));
        }

        @Override
        public int getItemCount() {
            return list.size();
        }

        static class VH extends RecyclerView.ViewHolder {
            View logoBox;
            ImageView ivLogo;
            TextView tvFallback, tvSymbol, tvOwned, tvName, tvPrice;

            VH(@NonNull View itemView) {
                super(itemView);
                logoBox = itemView.findViewById(R.id.layoutPickerLogoBox);
                ivLogo = itemView.findViewById(R.id.ivPickerLogo);
                tvFallback = itemView.findViewById(R.id.tvPickerLogoFallback);
                tvSymbol = itemView.findViewById(R.id.tvPickerSymbol);
                tvOwned = itemView.findViewById(R.id.tvPickerOwnedBadge);
                tvName = itemView.findViewById(R.id.tvPickerName);
                tvPrice = itemView.findViewById(R.id.tvPickerPrice);
            }
        }
    }
}
