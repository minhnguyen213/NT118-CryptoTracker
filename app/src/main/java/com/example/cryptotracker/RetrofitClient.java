package com.example.cryptotracker;

import java.util.concurrent.TimeUnit;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

public class RetrofitClient {
    private static Retrofit retrofit = null;
    private static OkHttpClient sharedHttpClient = null;
    private static OkHttpClient coinGeckoHttpClient = null;

    /**
     * Singleton OkHttpClient dùng chung ConnectionPool & Dispatcher cho toàn app
     * (WebSocket, Binance/OKX REST, ExchangeRate, Alternative.me, Supabase).
     */
    public static synchronized OkHttpClient getSharedHttpClient() {
        if (sharedHttpClient == null) {
            sharedHttpClient = new OkHttpClient.Builder()
                    .connectTimeout(15, TimeUnit.SECONDS)
                    .readTimeout(20, TimeUnit.SECONDS)
                    .pingInterval(25, TimeUnit.SECONDS)
                    .build();
        }
        return sharedHttpClient;
    }

    /**
     * Chia sẻ chung ConnectionPool/Dispatcher với sharedHttpClient qua newBuilder(),
     * chỉ gắn thêm header CoinGecko Demo API Key.
     */
    public static synchronized OkHttpClient getCoinGeckoHttpClient() {
        if (coinGeckoHttpClient == null) {
            coinGeckoHttpClient = getSharedHttpClient().newBuilder()
                    .addInterceptor(chain -> {
                        Request original = chain.request();
                        Request.Builder builder = original.newBuilder()
                                .header("Accept", "application/json");
                        if (ApiConfig.COINGECKO_DEMO_API_KEY != null && !ApiConfig.COINGECKO_DEMO_API_KEY.isEmpty()) {
                            builder.header("x-cg-demo-api-key", ApiConfig.COINGECKO_DEMO_API_KEY);
                        }
                        return chain.proceed(builder.build());
                    })
                    .build();
        }
        return coinGeckoHttpClient;
    }

    public static synchronized Retrofit getClient() {
        if (retrofit == null) {
            retrofit = new Retrofit.Builder()
                    .baseUrl(ApiConfig.COINGECKO_BASE_URL)
                    .client(getCoinGeckoHttpClient())
                    .addConverterFactory(GsonConverterFactory.create())
                    .build();
        }
        return retrofit;
    }
}
