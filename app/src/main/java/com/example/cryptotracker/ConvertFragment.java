package com.example.cryptotracker;

import android.graphics.Color;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.cardview.widget.CardView;
import androidx.fragment.app.Fragment;
import org.json.JSONObject;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

public class ConvertFragment extends Fragment {

    private Spinner spinnerFrom, spinnerTo;
    private EditText etAmountFrom;
    private TextView tvAmountTo, tvExchangeRate;
    private CardView btnSwap;
    private LinearLayout layoutFiatRates;

    private Map<String, Double> ratesMap = new HashMap<>();
    private List<String> currencyList = new ArrayList<>();
    private ArrayAdapter<String> spinnerAdapter;
    private boolean isDataLoaded = false;
    private Call fiatRatesCall;

    private final String[] targetFiats = {"EUR", "GBP", "JPY", "AUD", "SGD", "CAD"};

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_convert, container, false);

        spinnerFrom = view.findViewById(R.id.spinnerFrom);
        spinnerTo = view.findViewById(R.id.spinnerTo);
        etAmountFrom = view.findViewById(R.id.etAmountFrom);
        tvAmountTo = view.findViewById(R.id.tvAmountTo);
        tvExchangeRate = view.findViewById(R.id.tvExchangeRate);
        btnSwap = view.findViewById(R.id.btnSwap);
        layoutFiatRates = view.findViewById(R.id.layoutFiatRates);

        spinnerAdapter = new ArrayAdapter<>(getContext(), android.R.layout.simple_spinner_dropdown_item, currencyList);
        spinnerFrom.setAdapter(spinnerAdapter);
        spinnerTo.setAdapter(spinnerAdapter);

        setupListeners();
        fetchAllRates();

        return view;
    }

    private void setupListeners() {
        btnSwap.setOnClickListener(v -> {
            int fromIndex = spinnerFrom.getSelectedItemPosition();
            int toIndex = spinnerTo.getSelectedItemPosition();
            spinnerFrom.setSelection(toIndex);
            spinnerTo.setSelection(fromIndex);
            calculateConversion();
        });

        etAmountFrom.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                calculateConversion();
            }
        });

        AdapterView.OnItemSelectedListener spinnerListener = new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                calculateConversion();
            }
            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        };
        spinnerFrom.setOnItemSelectedListener(spinnerListener);
        spinnerTo.setOnItemSelectedListener(spinnerListener);
    }

    private void fetchAllRates() {
        tvExchangeRate.setText("Đang tải dữ liệu tỷ giá...");
        ratesMap.put("USD", 1.0);

        SharedViewModel viewModel = new androidx.lifecycle.ViewModelProvider(requireActivity()).get(SharedViewModel.class);
        viewModel.getCoinList().observe(getViewLifecycleOwner(), allCoins -> {
            if (allCoins != null) {
                // Chỉ lấy giá của đồng coin vốn hóa cao nhất nếu có token nhỏ trùng symbol ở các trang sau
                Set<String> seenCrypto = new HashSet<>();
                for (CryptoCoin coin : allCoins) {
                    if (coin.getSymbol() == null) continue;
                    String symbol = coin.getSymbol().toUpperCase(Locale.US);
                    if (seenCrypto.add(symbol)) {
                        if (coin.getCurrentPrice() > 0) {
                            ratesMap.put(symbol, coin.getCurrentPrice());
                        }
                        if (!currencyList.contains(symbol)) currencyList.add(symbol);
                    }
                }
                updateUIOnDataLoaded();
            }
        });

        OkHttpClient client = RetrofitClient.getSharedHttpClient();
        Request request = new Request.Builder().url("https://api.exchangerate-api.com/v4/latest/USD").build();
        fiatRatesCall = client.newCall(request);
        fiatRatesCall.enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                if (!call.isCanceled()) {
                    Log.e("Convert", "Lỗi tải Ngoại tệ: " + e.getMessage());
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
                        JSONObject obj = new JSONObject(rawBody);
                        JSONObject ratesObj = obj.getJSONObject("rates");

                        double vndRate = ratesObj.getDouble("VND");
                        if (vndRate <= 0) return;

                        Map<String, Double> parsedFiats = new HashMap<>();
                        parsedFiats.put("VND", 1.0 / vndRate);
                        for (String fiat : targetFiats) {
                            if (ratesObj.has(fiat)) {
                                double r = ratesObj.getDouble(fiat);
                                if (r > 0) parsedFiats.put(fiat, 1.0 / r);
                            }
                        }

                        if (getActivity() != null && isAdded()) {
                            getActivity().runOnUiThread(() -> {
                                if (!isAdded() || getContext() == null) return;
                                String prevFrom = spinnerFrom.getSelectedItem() != null
                                        ? spinnerFrom.getSelectedItem().toString() : null;
                                String prevTo = spinnerTo.getSelectedItem() != null
                                        ? spinnerTo.getSelectedItem().toString() : null;

                                ratesMap.putAll(parsedFiats);
                                if (!currencyList.contains("USD")) currencyList.add(0, "USD");
                                if (!currencyList.contains("VND")) currencyList.add(1, "VND");

                                for (String fiat : targetFiats) {
                                    if (!currencyList.contains(fiat)) currencyList.add(fiat);
                                }

                                spinnerAdapter.notifyDataSetChanged();
                                if (!isDataLoaded && currencyList.contains("BTC") && currencyList.contains("VND")) {
                                    spinnerFrom.setSelection(currencyList.indexOf("BTC"));
                                    spinnerTo.setSelection(currencyList.indexOf("VND"));
                                    isDataLoaded = true;
                                } else {
                                    if (prevFrom != null && currencyList.contains(prevFrom)) {
                                        spinnerFrom.setSelection(currencyList.indexOf(prevFrom));
                                    }
                                    if (prevTo != null && currencyList.contains(prevTo)) {
                                        spinnerTo.setSelection(currencyList.indexOf(prevTo));
                                    }
                                }
                                calculateConversion();
                                buildFiatRatesTable(vndRate);
                            });
                        }
                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                }
            }
        });
    }

    private void updateUIOnDataLoaded() {
        spinnerAdapter.notifyDataSetChanged();
        if (!isDataLoaded && currencyList.contains("BTC") && currencyList.contains("VND")) {
            spinnerFrom.setSelection(currencyList.indexOf("BTC"));
            spinnerTo.setSelection(currencyList.indexOf("VND"));
            isDataLoaded = true;
        }
        calculateConversion();
    }

    private void calculateConversion() {
        if (spinnerFrom.getSelectedItem() == null || spinnerTo.getSelectedItem() == null) return;

        String fromSymbol = spinnerFrom.getSelectedItem().toString();
        String toSymbol = spinnerTo.getSelectedItem().toString();
        String amountStr = etAmountFrom.getText().toString();

        if (amountStr.isEmpty() || !ratesMap.containsKey(fromSymbol) || !ratesMap.containsKey(toSymbol)) {
            tvAmountTo.setText("0.00");
            tvExchangeRate.setText("Sẵn sàng quy đổi");
            return;
        }

        try {
            double amount = Double.parseDouble(amountStr.trim().replace(",", "."));
            Double priceFromObj = ratesMap.get(fromSymbol);
            Double priceToObj = ratesMap.get(toSymbol);
            if (priceFromObj == null || priceToObj == null || priceToObj <= 0) {
                tvAmountTo.setText("0.00");
                return;
            }
            double priceFromInUsd = priceFromObj;
            double priceToInUsd = priceToObj;

            double result = (amount * priceFromInUsd) / priceToInUsd;
            tvAmountTo.setText(formatConversionValue(result));

            double rate1To1 = priceFromInUsd / priceToInUsd;
            tvExchangeRate.setText(String.format(Locale.US, "Tỷ giá: 1 %s ≈ %s %s",
                    fromSymbol, formatConversionValue(rate1To1), toSymbol));
        } catch (NumberFormatException e) {
            tvAmountTo.setText("0.00");
        }
    }

    private String formatConversionValue(double val) {
        if (val <= 0) return "0.00";
        if (val < 0.000001) return String.format(Locale.US, "%.10f", val);
        if (val < 0.0001) return String.format(Locale.US, "%.8f", val);
        if (val < 0.01) return String.format(Locale.US, "%.6f", val);
        if (val < 1.0) return String.format(Locale.US, "%.4f", val);
        return String.format(Locale.US, "%,.2f", val);
    }

    private void buildFiatRatesTable(double vndRatePerUsd) {
        layoutFiatRates.removeAllViews();

        addFiatRow("USD", "Đô la Mỹ", vndRatePerUsd);

        for (String fiat : targetFiats) {
            if (ratesMap.containsKey(fiat)) {
                double priceInUsd = ratesMap.get(fiat);
                double priceInVnd = priceInUsd * vndRatePerUsd;
                addFiatRow(fiat, getFiatFullName(fiat), priceInVnd);
            }
        }
    }

    private void addFiatRow(String symbol, String fullName, double rateInVnd) {
        LinearLayout row = new LinearLayout(getContext());
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, 16, 0, 16);
        row.setWeightSum(1f);

        LinearLayout leftCol = new LinearLayout(getContext());
        leftCol.setOrientation(LinearLayout.VERTICAL);
        leftCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.5f));

        TextView tvSymbol = new TextView(getContext());
        tvSymbol.setText(symbol);
        tvSymbol.setTextSize(15);
        tvSymbol.setTextColor(Color.parseColor("#14171F"));
        tvSymbol.setTypeface(null, android.graphics.Typeface.BOLD);

        TextView tvName = new TextView(getContext());
        tvName.setText(fullName);
        tvName.setTextSize(12);
        tvName.setTextColor(Color.parseColor("#7E8696"));

        leftCol.addView(tvSymbol);
        leftCol.addView(tvName);

        TextView tvRate = new TextView(getContext());
        tvRate.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.5f));
        tvRate.setText(String.format(Locale.US, "%,.0f ₫", rateInVnd));
        tvRate.setTextSize(15);
        tvRate.setTextColor(Color.parseColor("#26B070"));
        tvRate.setTypeface(null, android.graphics.Typeface.BOLD);
        tvRate.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_END);

        row.addView(leftCol);
        row.addView(tvRate);

        layoutFiatRates.addView(row);

        View divider = new View(getContext());
        divider.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1));
        divider.setBackgroundColor(Color.parseColor("#E8ECF2"));
        layoutFiatRates.addView(divider);
    }

    private String getFiatFullName(String symbol) {
        switch (symbol) {
            case "EUR": return "Euro";
            case "GBP": return "Bảng Anh";
            case "JPY": return "Yên Nhật";
            case "AUD": return "Đô la Úc";
            case "SGD": return "Đô la Singapore";
            case "CAD": return "Đô la Canada";
            default: return "Ngoại tệ";
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (fiatRatesCall != null) {
            fiatRatesCall.cancel();
            fiatRatesCall = null;
        }
    }
}