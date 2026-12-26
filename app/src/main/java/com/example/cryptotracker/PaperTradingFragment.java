package com.example.cryptotracker;

import android.app.AlertDialog;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.Navigation;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;

public class PaperTradingFragment extends Fragment {

    private static final String TAG = "PaperTradingFragment";
    private static final String[] QUICK_SYMBOLS = { "BTC", "ETH", "SOL", "BNB", "XRP", "DOGE" };

    private PaperTradingRepository repository;
    private SharedViewModel sharedViewModel;

    private TextView tvTotalEquity, tvUsdtAvail, tvTotalPnl;
    private TextView tvSelectedPair, tvLivePrice, tvOrderPreview, tvListEmpty;
    private TextView btnSideBuy, btnSideSell, tabPositions, tabHistory;
    private EditText etAmount;
    private Button btnExecute;
    private LinearLayout layoutCoinChips;
    private RecyclerView rvList;
    private PaperTradeAdapter adapter;

    private final Map<String, Double> livePrices = new HashMap<>();
    private final Map<String, String> coinNames = new HashMap<>();
    private String selectedSymbol = "BTC";
    private boolean isBuyMode = true;
    private boolean showHistoryTab = false;

    private OkHttpClient wsClient;
    private WebSocket binanceWebSocket;
    private long lastWsUiUpdateMs = 0L;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_paper_trading, container, false);

        repository = new PaperTradingRepository(requireContext());
        sharedViewModel = new ViewModelProvider(requireActivity()).get(SharedViewModel.class);

        ImageView btnBack = view.findViewById(R.id.btnPaperBack);
        TextView btnReset = view.findViewById(R.id.btnPaperReset);
        View btnPickAllCoins = view.findViewById(R.id.btnPaperPickAllCoins);

        tvTotalEquity = view.findViewById(R.id.tvPaperTotalEquity);
        tvUsdtAvail = view.findViewById(R.id.tvPaperUsdtAvail);
        tvTotalPnl = view.findViewById(R.id.tvPaperTotalPnl);
        tvSelectedPair = view.findViewById(R.id.tvPaperSelectedPair);
        tvLivePrice = view.findViewById(R.id.tvPaperLivePrice);
        tvOrderPreview = view.findViewById(R.id.tvPaperOrderPreview);
        tvListEmpty = view.findViewById(R.id.tvPaperListEmpty);

        btnSideBuy = view.findViewById(R.id.btnSideBuy);
        btnSideSell = view.findViewById(R.id.btnSideSell);
        tabPositions = view.findViewById(R.id.tabPaperPositions);
        tabHistory = view.findViewById(R.id.tabPaperHistory);
        etAmount = view.findViewById(R.id.etPaperAmount);
        btnExecute = view.findViewById(R.id.btnPaperExecute);
        layoutCoinChips = view.findViewById(R.id.layoutPaperCoinChips);
        rvList = view.findViewById(R.id.rvPaperList);

        rvList.setLayoutManager(new LinearLayoutManager(requireContext()));
        adapter = new PaperTradeAdapter(pos -> {
            selectedSymbol = pos.symbol.toUpperCase(Locale.ROOT);
            isBuyMode = false;
            etAmount.setText(formatInputQty(pos.quantity));
            rebuildCoinChips();
            updateOrderUi();
        });
        rvList.setAdapter(adapter);

        btnBack.setOnClickListener(v -> Navigation.findNavController(v).navigateUp());
        btnReset.setOnClickListener(v -> confirmReset());
        if (btnPickAllCoins != null) {
            btnPickAllCoins.setOnClickListener(v -> openAllCoinsPicker());
        }

        btnSideBuy.setOnClickListener(v -> {
            isBuyMode = true;
            etAmount.setText("");
            updateOrderUi();
        });
        btnSideSell.setOnClickListener(v -> {
            isBuyMode = false;
            etAmount.setText("");
            updateOrderUi();
        });

        view.findViewById(R.id.btnPct25).setOnClickListener(v -> applyPercent(0.25));
        view.findViewById(R.id.btnPct50).setOnClickListener(v -> applyPercent(0.50));
        view.findViewById(R.id.btnPct75).setOnClickListener(v -> applyPercent(0.75));
        view.findViewById(R.id.btnPct100).setOnClickListener(v -> applyPercent(1.00));

        tabPositions.setOnClickListener(v -> {
            showHistoryTab = false;
            updateListTabs();
        });
        tabHistory.setOnClickListener(v -> {
            showHistoryTab = true;
            updateListTabs();
        });

        etAmount.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                updatePreviewText();
            }
        });

        btnExecute.setOnClickListener(v -> executeOrder());

        rebuildCoinChips();
        observeMarketCoins();
        startBinanceLivePriceWebSocket();
        refreshAllUi();

        return view;
    }

    /**
     * Mở BottomSheet chọn bất kỳ đồng coin nào trên toàn thị trường (tìm kiếm 2
     * tầng CoinGecko).
     */
    private void openAllCoinsPicker() {
        PortfolioCoinPickerDialog.show(requireContext(), sharedViewModel, coin -> {
            if (!isAdded() || coin.getSymbol() == null)
                return;
            String sym = coin.getSymbol().trim().toUpperCase(Locale.ROOT);
            selectedSymbol = sym;
            if (coin.getCurrentPrice() > 0) {
                livePrices.put(sym, coin.getCurrentPrice());
            }
            if (coin.getName() != null && !coin.getName().isEmpty()) {
                coinNames.put(sym, coin.getName());
            }
            etAmount.setText("");
            rebuildCoinChips();
            refreshAllUi();
        });
    }

    /**
     * Đồng bộ giá thật từ SharedViewModel (CoinGecko), ưu tiên coin vốn hóa cao
     * nhất khi trùng ticker.
     */
    private void observeMarketCoins() {
        sharedViewModel.getCoinList().observe(getViewLifecycleOwner(), coins -> {
            if (coins == null || coins.isEmpty())
                return;
            Set<String> seenInList = new HashSet<>();
            for (CryptoCoin c : coins) {
                if (c == null || c.getSymbol() == null)
                    continue;
                String sym = c.getSymbol().trim().toUpperCase(Locale.ROOT);
                // Chỉ lấy coin đầu tiên (vốn hóa lớn nhất) để tránh token trùng mã ghi đè giá
                // BTC/ETH/SOL
                if (!seenInList.add(sym))
                    continue;
                if (c.getCurrentPrice() > 0) {
                    livePrices.put(sym, c.getCurrentPrice());
                    coinNames.put(sym, c.getName() != null ? c.getName() : sym);
                }
            }
            refreshAllUi();
        });
    }

    /**
     * Kết nối Binance WebSocket realtime (!miniTicker@arr) để giá coin và PnL nhảy
     * trực tiếp theo thị trường.
     */
    private void startBinanceLivePriceWebSocket() {
        wsClient = new OkHttpClient();
        Request request = new Request.Builder()
                .url("wss://stream.binance.com:9443/ws/!miniTicker@arr")
                .build();

        binanceWebSocket = wsClient.newWebSocket(request, new WebSocketListener() {
            @Override
            public void onMessage(@NonNull WebSocket webSocket, @NonNull String text) {
                long now = System.currentTimeMillis();
                if (now - lastWsUiUpdateMs < 900L)
                    return;
                lastWsUiUpdateMs = now;
                try {
                    JSONArray arr = new JSONArray(text);
                    Map<String, Double> updates = new HashMap<>();
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject obj = arr.optJSONObject(i);
                        if (obj == null)
                            continue;
                        String raw = obj.optString("s", "");
                        if (!raw.endsWith("USDT"))
                            continue;
                        double closePrice = obj.optDouble("c", 0.0);
                        if (closePrice > 0 && Double.isFinite(closePrice)) {
                            String base = raw.substring(0, raw.length() - 4).toUpperCase(Locale.ROOT);
                            updates.put(base, closePrice);
                        }
                    }
                    if (updates.isEmpty() || !isAdded())
                        return;
                    requireActivity().runOnUiThread(() -> {
                        if (!isAdded())
                            return;
                        livePrices.putAll(updates);
                        refreshAllUi();
                    });
                } catch (Exception e) {
                    Log.w(TAG, "WS parse warning: " + e.getMessage());
                }
            }

            @Override
            public void onFailure(@NonNull WebSocket webSocket, @NonNull Throwable t, @Nullable Response response) {
                Log.w(TAG, "Binance WS closed: " + t.getMessage());
            }
        });
    }

    private void rebuildCoinChips() {
        layoutCoinChips.removeAllViews();
        float density = getResources().getDisplayMetrics().density;

        List<String> chipSymbols = new ArrayList<>(Arrays.asList(QUICK_SYMBOLS));
        if (!chipSymbols.contains(selectedSymbol)) {
            chipSymbols.add(0, selectedSymbol);
        }

        for (String sym : chipSymbols) {
            TextView chip = new TextView(requireContext());
            chip.setText(sym);
            chip.setTextSize(12);
            boolean active = sym.equalsIgnoreCase(selectedSymbol);
            chip.setBackgroundResource(active ? R.drawable.bg_pill_chip_active : R.drawable.bg_pill_chip);
            chip.setTextColor(
                    ContextCompat.getColor(requireContext(), active ? R.color.white : R.color.cg_text_secondary));
            int padH = (int) (11 * density);
            int padV = (int) (5 * density);
            chip.setPadding(padH, padV, padH, padV);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMarginEnd((int) (6 * density));
            chip.setLayoutParams(lp);
            chip.setOnClickListener(v -> {
                selectedSymbol = sym;
                rebuildCoinChips();
                updateOrderUi();
            });
            layoutCoinChips.addView(chip);
        }
    }

    private void applyPercent(double ratio) {
        if (isBuyMode) {
            double usdt = repository.getUsdtBalance() * ratio;
            etAmount.setText(String.format(Locale.US, "%.2f", usdt));
        } else {
            PaperTradingRepository.PaperPosition pos = repository.findPosition(selectedSymbol);
            double qty = pos != null ? pos.quantity * ratio : 0.0;
            etAmount.setText(formatInputQty(qty));
        }
    }

    private void executeOrder() {
        String raw = etAmount.getText().toString().trim();
        double val;
        try {
            val = Double.parseDouble(raw);
        } catch (Exception e) {
            Toast.makeText(getContext(), "Vui lòng nhập số lượng hợp lệ", Toast.LENGTH_SHORT).show();
            return;
        }
        double livePrice = livePrices.getOrDefault(selectedSymbol, 0.0);
        if (livePrice <= 0) {
            Toast.makeText(getContext(),
                    "Đang tải giá thị trường thực cho " + selectedSymbol + ", vui lòng đợi giây lát...",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        String name = coinNames.getOrDefault(selectedSymbol, selectedSymbol);
        String err = isBuyMode
                ? repository.executeBuy(selectedSymbol, name, livePrice, val)
                : repository.executeSell(selectedSymbol, livePrice, val);

        if (err != null) {
            Toast.makeText(getContext(), err, Toast.LENGTH_SHORT).show();
            return;
        }
        etAmount.setText("");
        Toast.makeText(getContext(),
                (isBuyMode ? "Đã khớp lệnh MUA " : "Đã khớp lệnh BÁN ") + selectedSymbol + " @ "
                        + formatLivePrice(livePrice),
                Toast.LENGTH_SHORT).show();
        refreshAllUi();
    }

    private void confirmReset() {
        new AlertDialog.Builder(requireContext())
                .setTitle("Khôi phục ví ảo?")
                .setMessage(
                        "Số dư sẽ đặt lại về $10,000.00 USDT và xóa toàn bộ vị thế / lịch sử giao dịch giả lập hiện tại.")
                .setPositiveButton("Reset $10K", (d, w) -> {
                    repository.resetAccount();
                    refreshAllUi();
                    Toast.makeText(getContext(), "Đã khôi phục $10,000 USDT ảo", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Hủy", null)
                .show();
    }

    private void refreshAllUi() {
        double usdt = repository.getUsdtBalance();
        double holdingsValue = 0.0;
        List<PaperTradingRepository.PaperPosition> positions = repository.getPositions();
        for (PaperTradingRepository.PaperPosition p : positions) {
            double price = livePrices.getOrDefault(p.symbol.toUpperCase(Locale.ROOT), p.avgEntryPrice);
            holdingsValue += p.quantity * price;
        }
        double totalEquity = usdt + holdingsValue;
        double totalPnl = totalEquity - PaperTradingRepository.INITIAL_USDT;
        double totalPnlPct = (totalPnl / PaperTradingRepository.INITIAL_USDT) * 100.0;

        tvTotalEquity.setText(String.format(Locale.US, "$%,.2f", totalEquity));
        tvUsdtAvail.setText(String.format(Locale.US, "Khả dụng: $%,.2f USDT", usdt));
        tvTotalPnl.setText(String.format(Locale.US, "PnL: %+,.2f$ (%+.2f%%)", totalPnl, totalPnlPct));
        tvTotalPnl.setTextColor(ContextCompat.getColor(
                requireContext(),
                totalPnl >= 0 ? R.color.cg_green : R.color.cg_red));

        updateOrderUi();
        updateListTabs();
    }

    private void updateOrderUi() {
        double livePrice = livePrices.getOrDefault(selectedSymbol, 0.0);
        String name = coinNames.getOrDefault(selectedSymbol, selectedSymbol);
        tvSelectedPair.setText(selectedSymbol + "/USDT · " + name);
        tvLivePrice.setText(livePrice > 0 ? formatLivePrice(livePrice) : "Đang tải giá...");

        if (isBuyMode) {
            btnSideBuy.setBackgroundResource(R.drawable.bg_change_up);
            btnSideBuy.setTextColor(ContextCompat.getColor(requireContext(), R.color.white));
            btnSideSell.setBackgroundResource(R.drawable.bg_pill_chip);
            btnSideSell.setTextColor(ContextCompat.getColor(requireContext(), R.color.cg_text_secondary));
            etAmount.setHint("Nhập số USDT muốn mua (VD: 1000)");
            btnExecute.setBackgroundResource(R.drawable.bg_change_up);
            btnExecute.setText("Đặt lệnh MUA " + selectedSymbol);
        } else {
            btnSideSell.setBackgroundResource(R.drawable.bg_change_down);
            btnSideSell.setTextColor(ContextCompat.getColor(requireContext(), R.color.white));
            btnSideBuy.setBackgroundResource(R.drawable.bg_pill_chip);
            btnSideBuy.setTextColor(ContextCompat.getColor(requireContext(), R.color.cg_text_secondary));
            etAmount.setHint("Nhập số lượng " + selectedSymbol + " muốn bán");
            btnExecute.setBackgroundResource(R.drawable.bg_change_down);
            btnExecute.setText("Đặt lệnh BÁN " + selectedSymbol);
        }
        updatePreviewText();
    }

    private void updatePreviewText() {
        double livePrice = livePrices.getOrDefault(selectedSymbol, 0.0);
        double val = 0.0;
        try {
            val = Double.parseDouble(etAmount.getText().toString().trim());
        } catch (Exception ignored) {
        }
        if (isBuyMode) {
            double estQty = livePrice > 0 ? val / livePrice : 0.0;
            tvOrderPreview.setText("Ước tính nhận: " + formatInputQty(estQty) + " " + selectedSymbol);
        } else {
            PaperTradingRepository.PaperPosition pos = repository.findPosition(selectedSymbol);
            double avail = pos != null ? pos.quantity : 0.0;
            double estUsd = val * livePrice;
            tvOrderPreview.setText(String.format(Locale.US, "Đang giữ: %s %s · Thu về: $%,.2f", formatInputQty(avail),
                    selectedSymbol, estUsd));
        }
    }

    private void updateListTabs() {
        tabPositions.setBackgroundResource(!showHistoryTab ? R.drawable.bg_pill_chip_active : R.drawable.bg_pill_chip);
        tabPositions.setTextColor(
                ContextCompat.getColor(requireContext(), !showHistoryTab ? R.color.white : R.color.cg_text_secondary));
        tabHistory.setBackgroundResource(showHistoryTab ? R.drawable.bg_pill_chip_active : R.drawable.bg_pill_chip);
        tabHistory.setTextColor(
                ContextCompat.getColor(requireContext(), showHistoryTab ? R.color.white : R.color.cg_text_secondary));

        List<PaperTradingRepository.PaperPosition> posList = repository.getPositions();
        List<PaperTradingRepository.PaperOrder> histList = repository.getHistory();
        adapter.update(showHistoryTab, posList, histList, livePrices);

        boolean empty = showHistoryTab ? histList.isEmpty() : posList.isEmpty();
        tvListEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
        if (empty) {
            tvListEmpty.setText(showHistoryTab
                    ? "Chưa có lịch sử lệnh giả lập nào."
                    : "Chưa có vị thế nào. Hãy đặt lệnh MUA đầu tiên phía trên!");
        }
    }

    private String formatLivePrice(double p) {
        if (p >= 1.0)
            return String.format(Locale.US, "$%,.2f", p);
        if (p >= 0.01)
            return String.format(Locale.US, "$%.4f", p);
        if (p >= 0.0001)
            return String.format(Locale.US, "$%.6f", p);
        return String.format(Locale.US, "$%.8f", p);
    }

    private String formatInputQty(double q) {
        if (q >= 1000)
            return String.format(Locale.US, "%.2f", q);
        if (q >= 1)
            return String.format(Locale.US, "%.4f", q);
        return String.format(Locale.US, "%.6f", q);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (binanceWebSocket != null) {
            binanceWebSocket.cancel();
            binanceWebSocket = null;
        }
        if (wsClient != null) {
            wsClient.dispatcher().cancelAll();
            wsClient = null;
        }
    }
}
