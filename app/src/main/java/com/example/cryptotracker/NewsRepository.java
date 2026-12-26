package com.example.cryptotracker;

import android.os.Handler;
import android.os.Looper;
import android.text.Html;
import android.util.Log;
import android.util.Xml;

import androidx.annotation.NonNull;

import org.json.JSONArray;
import org.json.JSONObject;
import org.xmlpull.v1.XmlPullParser;

import java.io.IOException;
import java.io.StringReader;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * Multi-source Crypto News loader with automatic 3-tier fallback + in-memory cache:
 * 1) CoinTelegraph RSS (fast, free, no rate limit, includes thumbnails)
 * 2) CoinDesk RSS (secondary reliable RSS)
 * 3) CryptoCompare News JSON API
 */
public class NewsRepository {

    private static final String TAG = "NewsRepository";
    private static final String RSS_COINTELEGRAPH = "https://cointelegraph.com/rss";
    private static final String RSS_COINDESK = "https://www.coindesk.com/arc/outboundfeeds/rss/";
    private static final String API_CRYPTOCOMPARE = "https://min-api.cryptocompare.com/data/v2/news/?lang=EN";
    private static final long CACHE_TTL_MS = 3 * 60 * 1000L;

    public interface NewsCallback {
        void onSuccess(@NonNull List<NewsAdapter.NewsArticle> articles);
        void onError(@NonNull String message);
    }

    private static final Handler mainHandler = new Handler(Looper.getMainLooper());
    private static List<NewsAdapter.NewsArticle> cachedArticles = new ArrayList<>();
    private static long lastFetchMs = 0L;

    @NonNull
    public static List<NewsAdapter.NewsArticle> getCachedArticles() {
        return new ArrayList<>(cachedArticles);
    }

    public static void fetchNews(boolean forceRefresh, @NonNull NewsCallback callback) {
        long now = System.currentTimeMillis();
        if (!forceRefresh && !cachedArticles.isEmpty() && (now - lastFetchMs) < CACHE_TTL_MS) {
            mainHandler.post(() -> callback.onSuccess(new ArrayList<>(cachedArticles)));
            return;
        }
        tryRssSource(RSS_COINTELEGRAPH, "Cointelegraph", () ->
                tryRssSource(RSS_COINDESK, "CoinDesk", () ->
                        tryCryptoCompareJson(callback),
                        callback),
                callback);
    }

    private static void tryRssSource(String url, String defaultSource, Runnable onFallback, NewsCallback callback) {
        OkHttpClient client = RetrofitClient.getSharedHttpClient();
        Request request = new Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Android 14; Mobile) CryptoTracker/1.0")
                .header("Accept", "application/rss+xml, application/xml, text/xml, */*")
                .build();

        client.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                Log.w(TAG, defaultSource + " RSS failed: " + e.getMessage());
                onFallback.run();
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                try (Response res = response) {
                    if (!res.isSuccessful() || res.body() == null) {
                        Log.w(TAG, defaultSource + " RSS HTTP " + res.code());
                        onFallback.run();
                        return;
                    }
                    String xml = res.body().string();
                    List<NewsAdapter.NewsArticle> parsed = parseRssXml(xml, defaultSource);
                    if (parsed.isEmpty()) {
                        onFallback.run();
                        return;
                    }
                    cachedArticles = parsed;
                    lastFetchMs = System.currentTimeMillis();
                    mainHandler.post(() -> callback.onSuccess(new ArrayList<>(parsed)));
                } catch (Exception e) {
                    Log.w(TAG, defaultSource + " RSS parse error: " + e.getMessage());
                    onFallback.run();
                }
            }
        });
    }

    private static void tryCryptoCompareJson(NewsCallback callback) {
        OkHttpClient client = RetrofitClient.getSharedHttpClient();
        Request request = new Request.Builder()
                .url(API_CRYPTOCOMPARE)
                .header("User-Agent", "Mozilla/5.0 (Android 14; Mobile) CryptoTracker/1.0")
                .build();

        client.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                Log.w(TAG, "CryptoCompare failed: " + e.getMessage());
                mainHandler.post(() -> callback.onError("Không thể tải tin tức. Vui lòng kiểm tra mạng và kéo xuống thử lại."));
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                try (Response res = response) {
                    if (!res.isSuccessful() || res.body() == null) {
                        mainHandler.post(() -> callback.onError("Máy chủ tin tức tạm thời không phản hồi (HTTP " + res.code() + ")"));
                        return;
                    }
                    JSONObject root = new JSONObject(res.body().string());
                    JSONArray data = root.optJSONArray("Data");
                    List<NewsAdapter.NewsArticle> parsed = new ArrayList<>();
                    if (data != null) {
                        int limit = Math.min(35, data.length());
                        for (int i = 0; i < limit; i++) {
                            JSONObject item = data.optJSONObject(i);
                            if (item == null) continue;
                            String title = item.optString("title", "").trim();
                            if (title.isEmpty()) continue;
                            String summary = cleanHtml(item.optString("body", ""));
                            String source = item.optString("source", "CryptoNews");
                            JSONObject sourceInfo = item.optJSONObject("source_info");
                            if (sourceInfo != null && !sourceInfo.optString("name", "").isEmpty()) {
                                source = sourceInfo.optString("name");
                            }
                            String url = item.optString("url", "");
                            String img = item.optString("imageurl", "");
                            String cats = item.optString("categories", "");
                            long published = item.optLong("published_on", 0L);
                            parsed.add(new NewsAdapter.NewsArticle(
                                    title, summary, source, url, img, cats, published, detectSentiment(title + " " + summary)
                            ));
                        }
                    }
                    if (parsed.isEmpty()) {
                        mainHandler.post(() -> callback.onError("Hiện chưa có tin tức mới. Kéo xuống để tải lại."));
                        return;
                    }
                    cachedArticles = parsed;
                    lastFetchMs = System.currentTimeMillis();
                    mainHandler.post(() -> callback.onSuccess(new ArrayList<>(parsed)));
                } catch (Exception e) {
                    mainHandler.post(() -> callback.onError("Lỗi xử lý dữ liệu tin tức."));
                }
            }
        });
    }

    private static List<NewsAdapter.NewsArticle> parseRssXml(String xml, String defaultSource) {
        List<NewsAdapter.NewsArticle> list = new ArrayList<>();
        try {
            XmlPullParser parser = Xml.newPullParser();
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false);
            parser.setInput(new StringReader(xml));

            boolean insideItem = false;
            String title = "";
            String link = "";
            String description = "";
            String imageUrl = "";
            String pubDate = "";
            StringBuilder cats = new StringBuilder();

            int eventType = parser.getEventType();
            while (eventType != XmlPullParser.END_DOCUMENT && list.size() < 35) {
                String tagName = parser.getName();
                if (eventType == XmlPullParser.START_TAG) {
                    if ("item".equalsIgnoreCase(tagName)) {
                        insideItem = true;
                        title = "";
                        link = "";
                        description = "";
                        imageUrl = "";
                        pubDate = "";
                        cats.setLength(0);
                    } else if (insideItem) {
                        if ("title".equalsIgnoreCase(tagName)) {
                            title = safeNextText(parser);
                        } else if ("link".equalsIgnoreCase(tagName)) {
                            link = safeNextText(parser);
                        } else if ("description".equalsIgnoreCase(tagName)) {
                            description = safeNextText(parser);
                            if (imageUrl.isEmpty()) {
                                imageUrl = extractFirstImgSrc(description);
                            }
                        } else if ("pubDate".equalsIgnoreCase(tagName)) {
                            pubDate = safeNextText(parser);
                        } else if ("category".equalsIgnoreCase(tagName)) {
                            String c = safeNextText(parser);
                            if (!c.isEmpty()) cats.append(c).append(" ");
                        } else if ("media:content".equalsIgnoreCase(tagName)
                                || "media:thumbnail".equalsIgnoreCase(tagName)
                                || "enclosure".equalsIgnoreCase(tagName)) {
                            String u = parser.getAttributeValue(null, "url");
                            if (u != null && !u.isEmpty() && imageUrl.isEmpty()) {
                                imageUrl = u;
                            }
                        }
                    }
                } else if (eventType == XmlPullParser.END_TAG && "item".equalsIgnoreCase(tagName) && insideItem) {
                    insideItem = false;
                    String cleanTitle = cleanHtml(title);
                    if (!cleanTitle.isEmpty()) {
                        String cleanSummary = cleanHtml(description);
                        long publishedSec = parseRfc822DateSec(pubDate);
                        int sentiment = detectSentiment(cleanTitle + " " + cleanSummary);
                        list.add(new NewsAdapter.NewsArticle(
                                cleanTitle,
                                cleanSummary,
                                defaultSource,
                                link.trim(),
                                imageUrl.trim(),
                                cats.toString().trim(),
                                publishedSec,
                                sentiment
                        ));
                    }
                }
                eventType = parser.next();
            }
        } catch (Exception e) {
            Log.w(TAG, "XML parse warning: " + e.getMessage());
        }
        return list;
    }

    private static String safeNextText(XmlPullParser parser) {
        try {
            String t = parser.nextText();
            return t != null ? t.trim() : "";
        } catch (Exception e) {
            return "";
        }
    }

    private static String extractFirstImgSrc(String html) {
        if (html == null || html.isEmpty()) return "";
        Matcher m = Pattern.compile("<img[^>]+src\\s*=\\s*['\"]([^'\"]+)['\"]", Pattern.CASE_INSENSITIVE).matcher(html);
        return m.find() ? m.group(1) : "";
    }

    private static String cleanHtml(String raw) {
        if (raw == null || raw.isEmpty()) return "";
        String stripped = Html.fromHtml(raw, Html.FROM_HTML_MODE_LEGACY).toString();
        return stripped.replace('\uFFFC', ' ').replaceAll("\\s+", " ").trim();
    }

    private static long parseRfc822DateSec(String dateStr) {
        if (dateStr == null || dateStr.isEmpty()) return System.currentTimeMillis() / 1000L;
        String[] formats = {
                "EEE, dd MMM yyyy HH:mm:ss Z",
                "EEE, dd MMM yyyy HH:mm:ss zzz",
                "yyyy-MM-dd'T'HH:mm:ss'Z'"
        };
        for (String fmt : formats) {
            try {
                SimpleDateFormat sdf = new SimpleDateFormat(fmt, Locale.ENGLISH);
                Date d = sdf.parse(dateStr);
                if (d != null) return d.getTime() / 1000L;
            } catch (Exception ignored) {
            }
        }
        return System.currentTimeMillis() / 1000L;
    }

    private static int detectSentiment(String text) {
        String lower = text.toLowerCase(Locale.ROOT);
        int score = 0;
        String[] bullish = {"surge", "rally", "bull", "soar", "gain", "high", "inflow", "approve", "adoption", "breakout", "record", "jump", "rise", "etf"};
        String[] bearish = {"crash", "drop", "plunge", "bear", "hack", "exploit", "outflow", "ban", "lawsuit", "liquidat", "dump", "slump", "fall", "sec sues"};
        for (String b : bullish) if (lower.contains(b)) score++;
        for (String b : bearish) if (lower.contains(b)) score--;
        return Integer.compare(score, 0);
    }
}
