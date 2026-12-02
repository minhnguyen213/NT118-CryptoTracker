
package com.example.cryptotracker;

import android.annotation.SuppressLint;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.util.Log;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.res.ResourcesCompat;
import androidx.fragment.app.Fragment;
import androidx.navigation.Navigation;

import com.bumptech.glide.Glide;

import org.json.JSONObject;

import java.util.Locale;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;

public class DetailFragment extends Fragment {

    private static final String TAG = "DetailFragment";

    private static final int COLOR_PRIMARY =
            Color.parseColor("#172033");

    private static final int COLOR_GREEN =
            Color.parseColor("#168A65");

    private static final int COLOR_RED =
            Color.parseColor("#D65462");

    private WebSocket detailWebSocket;
    private OkHttpClient webSocketClient;

    private TextView tvDetailPrice;
    private WebView wvChart;

    private volatile double lastPrice = 0.0;

    private final Runnable resetPriceColorRunnable = () -> {
        if (tvDetailPrice != null) {
            tvDetailPrice.setTextColor(COLOR_PRIMARY);
        }
    };

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {

        View view = inflater.inflate(
                R.layout.fragment_detail,
                container,
                false
        );

        // Ánh xạ giao diện
        ImageView btnBack =
                view.findViewById(R.id.btnBack);

        ImageView ivDetailLogo =
                view.findViewById(R.id.ivDetailLogo);

        TextView tvDetailName =
                view.findViewById(R.id.tvDetailName);

        TextView tvDetailSymbol =
                view.findViewById(R.id.tvDetailSymbol);

        tvDetailPrice =
                view.findViewById(R.id.tvDetailPrice);

        wvChart =
                view.findViewById(R.id.wvChart);

        // Tối ưu hiển thị giá
        tvDetailPrice.setTextSize(
                TypedValue.COMPLEX_UNIT_SP,
                24
        );

        Typeface interTypeface = ResourcesCompat.getFont(
                requireContext(),
                R.font.inter_regular
        );
        tvDetailPrice.setTypeface(
                Typeface.create(interTypeface, Typeface.BOLD)
        );

        tvDetailPrice.setSingleLine(true);
        tvDetailPrice.setIncludeFontPadding(false);
        tvDetailPrice.setTextColor(COLOR_PRIMARY);

        // Nút quay lại
        btnBack.setOnClickListener(v ->
                Navigation.findNavController(v).navigateUp()
        );

        // Nhận dữ liệu coin từ màn hình trước
        if (getArguments() != null) {

            String name =
                    getArguments().getString("coinName", "Unknown");

            String symbol =
                    getArguments().getString("coinSymbol", "");

            lastPrice =
                    getArguments().getDouble("coinPrice", 0.0);

            String image =
                    getArguments().getString("coinImage", "");

            tvDetailName.setText(name);

            tvDetailSymbol.setText(
                    symbol.toUpperCase(Locale.ROOT)
            );

            tvDetailPrice.setText(formatCoinPrice(lastPrice));

            // Tải logo coin
            Glide.with(this)
                    .load(image)
                    .into(ivDetailLogo);

            // Khởi tạo biểu đồ và WebSocket
            if (!symbol.trim().isEmpty()) {
                setupTradingViewChart(wvChart, symbol);
                startSingleCoinWebSocket(symbol);
            }

        } else {

            tvDetailName.setText("Unknown Coin");
            tvDetailSymbol.setText("--");
            tvDetailPrice.setText("$0.00");
        }

        return view;
    }

    // ==============================
    // FORMAT COIN PRICE
    // ==============================

    private String formatCoinPrice(double price) {

        int decimals;

        if (price >= 1) {
            decimals = 2;
        } else if (price >= 0.01) {
            decimals = 4;
        } else if (price >= 0.0001) {
            decimals = 6;
        } else {
            decimals = 8;
        }

        return String.format(
                Locale.US,
                "$%,." + decimals + "f",
                price
        );
    }

    // ==============================
    // TRADINGVIEW LIGHT CHART
    // ==============================

    @SuppressLint("SetJavaScriptEnabled")
    private void setupTradingViewChart(
            WebView webView,
            String symbol
    ) {

        WebSettings webSettings = webView.getSettings();

        webSettings.setJavaScriptEnabled(true);
        webSettings.setDomStorageEnabled(true);
        webSettings.setLoadWithOverviewMode(true);
        webSettings.setUseWideViewPort(true);

        webView.setBackgroundColor(Color.WHITE);
        webView.setWebViewClient(new WebViewClient());

        String chartSymbol =
                "BINANCE:" + symbol.toUpperCase(Locale.ROOT) + "USDT";

        String htmlData =
                "<!DOCTYPE html><html><head>" +

                        "<meta name=\"viewport\" " +
                        "content=\"width=device-width, initial-scale=1.0, " +
                        "maximum-scale=1.0, user-scalable=no\"/>" +

                        "<style>" +
                        "html, body {" +
                        "margin: 0;" +
                        "padding: 0;" +
                        "width: 100%;" +
                        "height: 100%;" +
                        "overflow: hidden;" +
                        "background-color: #FFFFFF;" +
                        "}" +
                        "</style>" +

                        "</head><body>" +

                        "<div class=\"tradingview-widget-container\" " +
                        "style=\"height:100%;width:100%\">" +

                        "<div id=\"tradingview_chart\" " +
                        "style=\"height:100%;width:100%\"></div>" +

                        "<script type=\"text/javascript\" " +
                        "src=\"https://s3.tradingview.com/tv.js\">" +
                        "</script>" +

                        "<script type=\"text/javascript\">" +

                        "new TradingView.widget({" +

                        "\"autosize\": true," +
                        "\"symbol\": \"" + chartSymbol + "\"," +
                        "\"interval\": \"15\"," +
                        "\"timezone\": \"Asia/Ho_Chi_Minh\"," +
                        "\"theme\": \"light\"," +
                        "\"style\": \"1\"," +
                        "\"locale\": \"vi\"," +
                        "\"enable_publishing\": false," +
                        "\"hide_top_toolbar\": false," +
                        "\"hide_legend\": true," +
                        "\"save_image\": false," +
                        "\"backgroundColor\": \"#FFFFFF\"," +
                        "\"gridColor\": \"rgba(226,232,240,0.7)\"," +
                        "\"container_id\": \"tradingview_chart\"" +

                        "});" +

                        "</script>" +

                        "</div></body></html>";

        webView.loadDataWithBaseURL(
                "https://www.tradingview.com",
                htmlData,
                "text/html",
                "UTF-8",
                null
        );
    }

    // ==============================
    // BINANCE WEBSOCKET REALTIME
    // ==============================

    private void startSingleCoinWebSocket(String symbol) {

        webSocketClient = new OkHttpClient();

        String streamSymbol =
                symbol.toLowerCase(Locale.ROOT) + "usdt";

        String wsUrl =
                "wss://stream.binance.com:9443/ws/" +
                        streamSymbol + "@miniTicker";

        Request request = new Request.Builder()
                .url(wsUrl)
                .build();

        detailWebSocket = webSocketClient.newWebSocket(
                request,
                new WebSocketListener() {

                    @Override
                    public void onMessage(
                            @NonNull WebSocket webSocket,
                            @NonNull String text
                    ) {

                        try {

                            JSONObject obj = new JSONObject(text);

                            double newPrice = obj.getDouble("c");

                            if (!Double.isFinite(newPrice) || newPrice <= 0) {
                                return;
                            }

                            double oldPrice = lastPrice;

                            if (!isAdded()) {
                                return;
                            }

                            requireActivity().runOnUiThread(() -> {

                                if (tvDetailPrice == null || !isAdded()) {
                                    return;
                                }

                                // Màu giá theo biến động
                                if (newPrice > oldPrice) {
                                    tvDetailPrice.setTextColor(COLOR_GREEN);
                                } else if (newPrice < oldPrice) {
                                    tvDetailPrice.setTextColor(COLOR_RED);
                                }

                                // Cập nhật giá
                                tvDetailPrice.setText(
                                        formatCoinPrice(newPrice)
                                );

                                lastPrice = newPrice;

                                // Đưa màu về mặc định sau 500ms
                                tvDetailPrice.removeCallbacks(
                                        resetPriceColorRunnable
                                );

                                tvDetailPrice.postDelayed(
                                        resetPriceColorRunnable,
                                        500
                                );
                            });

                        } catch (Exception e) {

                            Log.e(
                                    TAG,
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
                                TAG,
                                "WebSocket lỗi: " + t.getMessage()
                        );
                    }
                }
        );
    }

    // ==============================
    // CLEAN UP
    // ==============================

    @Override
    public void onDestroyView() {
        super.onDestroyView();

        // Hủy callback đổi màu
        if (tvDetailPrice != null) {
            tvDetailPrice.removeCallbacks(
                    resetPriceColorRunnable
            );
        }

        // Đóng WebSocket
        if (detailWebSocket != null) {
            detailWebSocket.cancel();
            detailWebSocket = null;
        }

        // Dừng OkHttp
        if (webSocketClient != null) {
            webSocketClient.dispatcher().cancelAll();
            webSocketClient = null;
        }

        // Giải phóng WebView
        if (wvChart != null) {
            wvChart.stopLoading();
            wvChart.loadUrl("about:blank");
            wvChart.setWebViewClient(null);
            wvChart.destroy();
            wvChart = null;
        }

        tvDetailPrice = null;
    }
}
