package com.example.cryptotracker;

import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.InputType;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.Navigation;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

public class AiAssistantFragment extends Fragment {

    private static final String AI_PREFS = "AiAssistantPrefs";
    private static final String KEY_GEMINI_API_KEY = "gemini_api_key";
    private static final String GEMINI_ENDPOINT =
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=";
    private static final MediaType JSON_MEDIA = MediaType.parse("application/json; charset=utf-8");

    public static final String ARG_AUTO_PROMPT = "ai_auto_prompt";
    public static final String ARG_CONTEXT_DATA = "ai_context_data";
    public static final String ARG_ARTICLE_TITLE = "ai_article_title";
    public static final String ARG_ARTICLE_SUMMARY = "ai_article_summary";
    public static final String ARG_ARTICLE_SOURCE = "ai_article_source";
    public static final String ARG_ARTICLE_URL = "ai_article_url";
    public static final String ARG_ARTICLE_SENTIMENT = "ai_article_sentiment";

    private RecyclerView rvMessages;
    private EditText etInput;
    private Button btnSend;
    private TextView tvSubtitle;

    private final List<AiChatAdapter.ChatMessage> messageList = new ArrayList<>();
    private AiChatAdapter adapter;
    private SharedViewModel sharedViewModel;
    private SharedPreferences aiPrefs;
    private Call activeCall;
    private String extraContextData = "";
    private String pendingArticleTitle = "";
    private String pendingArticleSummary = "";
    private String pendingArticleSource = "";
    private int pendingArticleSentiment = 0;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_ai_assistant, container, false);

        aiPrefs = requireContext().getSharedPreferences(AI_PREFS, Context.MODE_PRIVATE);
        sharedViewModel = new ViewModelProvider(requireActivity()).get(SharedViewModel.class);

        ImageView btnBack = view.findViewById(R.id.btnAiBack);
        TextView btnApiKey = view.findViewById(R.id.btnAiApiKey);
        tvSubtitle = view.findViewById(R.id.tvAiModeSubtitle);
        rvMessages = view.findViewById(R.id.rvAiMessages);
        etInput = view.findViewById(R.id.etAiInput);
        btnSend = view.findViewById(R.id.btnAiSend);

        LinearLayoutManager lm = new LinearLayoutManager(requireContext());
        lm.setStackFromEnd(true);
        rvMessages.setLayoutManager(lm);
        adapter = new AiChatAdapter(messageList);
        rvMessages.setAdapter(adapter);

        btnBack.setOnClickListener(v -> Navigation.findNavController(v).navigateUp());
        btnApiKey.setOnClickListener(v -> showApiKeyDialog());

        view.findViewById(R.id.chipAiPromptNews).setOnClickListener(v -> sendUserPrompt("Tóm tắt tin nóng thị trường crypto hôm nay và đánh giá tác động"));
        view.findViewById(R.id.chipAiPromptBtc).setOnClickListener(v -> sendUserPrompt("Phân tích nhanh BTC hôm nay"));
        view.findViewById(R.id.chipAiPromptTop).setOnClickListener(v -> sendUserPrompt("Top coin tăng mạnh và giảm mạnh hiện tại"));
        view.findViewById(R.id.chipAiPromptPortfolio).setOnClickListener(v -> sendUserPrompt("Đánh giá rủi ro danh mục đầu tư của tôi"));
        view.findViewById(R.id.chipAiPromptFunding).setOnClickListener(v -> sendUserPrompt("Giải thích Funding Rate và cách đọc chỉ số này"));

        btnSend.setOnClickListener(v -> {
            String text = etInput.getText().toString().trim();
            if (!text.isEmpty()) {
                etInput.setText("");
                sendUserPrompt(text);
            }
        });

        updateModeSubtitle();

        if (messageList.isEmpty()) {
            appendMessage(false, "Xin chào! Mình là Trợ lý AI Crypto.\nBạn có thể hỏi về xu hướng thị trường, phân tích coin cụ thể hoặc đánh giá danh mục đầu tư.");
        }

        if (getArguments() != null) {
            extraContextData = getArguments().getString(ARG_CONTEXT_DATA, "");
            pendingArticleTitle = getArguments().getString(ARG_ARTICLE_TITLE, "");
            pendingArticleSummary = getArguments().getString(ARG_ARTICLE_SUMMARY, "");
            pendingArticleSource = getArguments().getString(ARG_ARTICLE_SOURCE, "");
            pendingArticleSentiment = getArguments().getInt(ARG_ARTICLE_SENTIMENT, 0);
            String autoPrompt = getArguments().getString(ARG_AUTO_PROMPT, "");
            if (!autoPrompt.isEmpty()) {
                sendUserPrompt(autoPrompt);
            }
        }

        return view;
    }

    private void updateModeSubtitle() {
        String key = getGeminiApiKey();
        if (key.isEmpty()) {
            tvSubtitle.setText("Chế độ phân tích thông minh (Nhấn API Key để dùng Gemini)");
        } else {
            tvSubtitle.setText("Đã kết nối Gemini 2.5 Flash · Dữ liệu trực tiếp");
        }
    }

    private String getGeminiApiKey() {
        return aiPrefs.getString(KEY_GEMINI_API_KEY, "").trim();
    }

    private void showApiKeyDialog() {
        EditText input = new EditText(requireContext());
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        input.setHint("Dán Gemini API Key (AIza...)");
        input.setText(getGeminiApiKey());
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        input.setPadding(pad, pad, pad, pad);

        new AlertDialog.Builder(requireContext())
                .setTitle("Cấu hình Gemini API Key")
                .setMessage("Lấy key miễn phí tại aistudio.google.com để bật Trợ lý AI tạo sinh đầy đủ. Để trống để dùng bộ phân tích nội bộ.")
                .setView(input)
                .setPositiveButton("Lưu", (d, w) -> {
                    aiPrefs.edit().putString(KEY_GEMINI_API_KEY, input.getText().toString().trim()).apply();
                    updateModeSubtitle();
                    Toast.makeText(getContext(), "Đã cập nhật cấu hình AI", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Hủy", null)
                .show();
    }

    private void sendUserPrompt(String prompt) {
        appendMessage(true, prompt);
        String apiKey = getGeminiApiKey();
        String liveContext = buildLiveMarketContext();

        if (apiKey.isEmpty()) {
            String localReply = buildSmartLocalAnalysis(prompt);
            appendMessage(false, localReply);
            return;
        }

        btnSend.setEnabled(false);
        btnSend.setText("...");
        callGeminiApi(apiKey, prompt, liveContext);
    }

    private void callGeminiApi(String apiKey, String userPrompt, String liveContext) {
        if (activeCall != null) activeCall.cancel();
        try {
            String fullPrompt = "Bạn là chuyên gia phân tích thị trường tiền mã hóa nói tiếng Việt ngắn gọn, có cấu trúc gạch đầu dòng rõ ràng, khách quan.\n"
                    + "Nếu người dùng yêu cầu tóm tắt báo/tin tức, hãy trả lời theo 4 mục: 1) Tóm tắt 3 ý chính, 2) Đánh giá tác động thị trường (Tích cực/Tiêu cực/Trung lập), 3) Các đồng coin/nhóm ngành bị ảnh hưởng, 4) Lưu ý quản trị rủi ro.\n"
                    + "Dữ liệu trực tiếp từ ứng dụng hiện tại:\n" + liveContext + "\n"
                    + (extraContextData.isEmpty() ? "" : ("Ngữ cảnh bài viết / màn hình:\n" + extraContextData + "\n"))
                    + "\nCâu hỏi người dùng: " + userPrompt;

            JSONObject textPart = new JSONObject().put("text", fullPrompt);
            JSONObject content = new JSONObject().put("parts", new JSONArray().put(textPart));
            JSONObject bodyJson = new JSONObject().put("contents", new JSONArray().put(content));

            RequestBody body = RequestBody.create(JSON_MEDIA, bodyJson.toString());
            Request request = new Request.Builder()
                    .url(GEMINI_ENDPOINT + apiKey)
                    .post(body)
                    .build();

            OkHttpClient client = RetrofitClient.getSharedHttpClient();
            activeCall = client.newCall(request);
            activeCall.enqueue(new Callback() {
                @Override
                public void onFailure(@NonNull Call call, @NonNull IOException e) {
                    if (call.isCanceled()) return;
                    postAiResult("Không kết nối được Gemini (" + e.getMessage() + ").\n\n" + buildSmartLocalAnalysis(userPrompt));
                }

                @Override
                public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                    try (Response res = response) {
                        String raw = res.body() != null ? res.body().string() : "";
                        if (!res.isSuccessful()) {
                            postAiResult("Gemini API trả về HTTP " + res.code() + " (kiểm tra lại API Key).\n\n" + buildSmartLocalAnalysis(userPrompt));
                            return;
                        }
                        JSONObject root = new JSONObject(raw);
                        JSONArray candidates = root.optJSONArray("candidates");
                        String answer = "";
                        if (candidates != null && candidates.length() > 0) {
                            JSONObject cand = candidates.getJSONObject(0);
                            JSONObject contentObj = cand.optJSONObject("content");
                            if (contentObj != null) {
                                JSONArray parts = contentObj.optJSONArray("parts");
                                if (parts != null && parts.length() > 0) {
                                    answer = parts.getJSONObject(0).optString("text", "").trim();
                                }
                            }
                        }
                        if (answer.isEmpty()) {
                            answer = buildSmartLocalAnalysis(userPrompt);
                        }
                        postAiResult(answer);
                    } catch (Exception e) {
                        postAiResult(buildSmartLocalAnalysis(userPrompt));
                    }
                }
            });
        } catch (Exception e) {
            postAiResult(buildSmartLocalAnalysis(userPrompt));
        }
    }

    private void postAiResult(String reply) {
        if (!isAdded()) return;
        requireActivity().runOnUiThread(() -> {
            if (!isAdded()) return;
            btnSend.setEnabled(true);
            btnSend.setText("Gửi");
            appendMessage(false, reply);
        });
    }

    private String buildLiveMarketContext() {
        StringBuilder sb = new StringBuilder();
        List<CryptoCoin> coins = sharedViewModel.getCoinList().getValue();
        if (coins != null && !coins.isEmpty()) {
            sb.append("Top coin hiện tại:\n");
            int limit = Math.min(8, coins.size());
            for (int i = 0; i < limit; i++) {
                CryptoCoin c = coins.get(i);
                sb.append(String.format(Locale.US, "- %s (%s): $%,.4f (24h: %+.2f%%)\n",
                        c.getName(), c.getSymbol().toUpperCase(Locale.ROOT), c.getCurrentPrice(), c.getPriceChangePercentage24h()));
            }
        }
        List<PortfolioAsset> assets = sharedViewModel.getPortfolioAssets().getValue();
        if (assets != null && !assets.isEmpty()) {
            sb.append("Danh mục người dùng: ").append(assets.size()).append(" tài sản.\n");
        }
        List<NewsAdapter.NewsArticle> news = NewsRepository.getCachedArticles();
        if (!news.isEmpty()) {
            sb.append("Tin tức mới nhất:\n");
            for (int i = 0; i < Math.min(6, news.size()); i++) {
                NewsAdapter.NewsArticle n = news.get(i);
                sb.append("- [").append(n.source).append("] ").append(n.title).append("\n");
            }
        }
        return sb.toString();
    }

    /**
     * Bộ phân tích nội bộ thông minh bằng dữ liệu thật của app khi người dùng chưa nhập Gemini API Key.
     */
    private String buildSmartLocalAnalysis(String prompt) {
        String lower = prompt.toLowerCase(Locale.ROOT);
        List<CryptoCoin> coins = sharedViewModel.getCoinList().getValue();

        // 1. Tóm tắt & phân tích 1 bài báo cụ thể được bấm từ màn hình Tin tức
        if (!pendingArticleTitle.isEmpty() && (lower.contains("bài báo") || lower.contains("tóm tắt"))) {
            String title = pendingArticleTitle;
            String summary = pendingArticleSummary;
            String source = pendingArticleSource;
            int sentiment = pendingArticleSentiment;
            pendingArticleTitle = "";
            pendingArticleSummary = "";
            return analyzeSingleArticleLocally(title, summary, source, sentiment);
        }

        // 2. Tóm tắt tổng hợp tin nóng thị trường hôm nay
        if (lower.contains("tin nóng") || lower.contains("tin tức") || lower.contains("tóm tắt báo") || lower.contains("điểm tin")) {
            List<NewsAdapter.NewsArticle> articles = NewsRepository.getCachedArticles();
            if (articles.isEmpty()) {
                NewsRepository.fetchNews(false, new NewsRepository.NewsCallback() {
                    @Override
                    public void onSuccess(@NonNull List<NewsAdapter.NewsArticle> loaded) {
                        if (isAdded()) {
                            appendMessage(false, buildDailyNewsDigest(loaded));
                        }
                    }
                    @Override
                    public void onError(@NonNull String message) {
                        if (isAdded()) {
                            appendMessage(false, "Chưa tải được tin tức mới (" + message + "). Bạn hãy mở tab Tin tức rồi thử lại nhé.");
                        }
                    }
                });
                return "⏳ Đang thu thập các bài báo mới nhất để tóm tắt cho bạn...";
            }
            return buildDailyNewsDigest(articles);
        }

        if (lower.contains("funding")) {
            return "📘 Giải thích nhanh về Funding Rate:\n"
                    + "• Funding Rate dương (+): Bên Long đang trả phí cho bên Short → tâm lý thị trường thiên về tăng (nhưng nếu quá cao > +0.05% dễ bị quét Long).\n"
                    + "• Funding Rate âm (-): Bên Short trả phí cho bên Long → phe bán chiếm ưu thế, có khả năng xảy ra Short Squeeze.\n"
                    + "• Bạn có thể đối chiếu Funding Rate 3 sàn Binance, Bybit, OKX ngay tại tab Funding trên Trang chủ.";
        }

        if (lower.contains("danh mục") || lower.contains("portfolio")) {
            List<PortfolioAsset> assets = sharedViewModel.getPortfolioAssets().getValue();
            if (assets == null || assets.isEmpty()) {
                return "📊 Đánh giá Danh mục:\nHiện danh mục của bạn chưa có tài sản nào (hoặc chưa đăng nhập).\n"
                        + "Gợi ý: Bạn có thể thêm coin ở tab Danh mục hoặc thử ngay tính năng Giao dịch giả lập với 10,000 USDT ảo để thực hành quản lý vốn.";
            }
            double totalVal = 0;
            double totalCost = 0;
            PortfolioAsset largest = assets.get(0);
            for (PortfolioAsset a : assets) {
                totalVal += a.getCurrentValue();
                totalCost += a.getCostBasis();
                if (a.getCurrentValue() > largest.getCurrentValue()) largest = a;
            }
            double pnl = totalVal - totalCost;
            double pnlPct = totalCost > 0 ? (pnl / totalCost) * 100.0 : 0.0;
            double topShare = totalVal > 0 ? (largest.getCurrentValue() / totalVal) * 100.0 : 0.0;
            String riskNote = topShare > 65
                    ? "⚠️ Mức độ tập trung cao (" + String.format(Locale.US, "%.1f%%", topShare) + " vào " + largest.getCoinSymbol().toUpperCase(Locale.ROOT) + "). Nên cân nhắc đa dạng hóa."
                    : "✅ Phân bổ danh mục tương đối cân bằng.";
            return String.format(Locale.US,
                    "📊 Phân tích nhanh Danh mục:\n• Tổng giá trị: $%,.2f\n• Lời/Lỗ tạm tính: %+,.2f USD (%+.2f%%)\n• Số tài sản nắm giữ: %d\n• Tài sản lớn nhất: %s (%.1f%%)\n%s",
                    totalVal, pnl, pnlPct, assets.size(), largest.getCoinSymbol().toUpperCase(Locale.ROOT), topShare, riskNote);
        }

        if (lower.contains("top") || lower.contains("nổi bật") || lower.contains("tăng mạnh")) {
            if (coins != null && !coins.isEmpty()) {
                List<CryptoCoin> sorted = new ArrayList<>(coins.subList(0, Math.min(100, coins.size())));
                Collections.sort(sorted, (a, b) -> Double.compare(b.getPriceChangePercentage24h(), a.getPriceChangePercentage24h()));
                StringBuilder sb = new StringBuilder("🔥 Top coin biến động mạnh nhất (Top 100):\n\n📈 Tăng mạnh:\n");
                for (int i = 0; i < Math.min(3, sorted.size()); i++) {
                    CryptoCoin c = sorted.get(i);
                    sb.append(String.format(Locale.US, "• %s: $%,.4f (%+.2f%%)\n", c.getSymbol().toUpperCase(Locale.ROOT), c.getCurrentPrice(), c.getPriceChangePercentage24h()));
                }
                sb.append("\n📉 Giảm mạnh:\n");
                for (int i = sorted.size() - 1; i >= Math.max(0, sorted.size() - 3); i--) {
                    CryptoCoin c = sorted.get(i);
                    sb.append(String.format(Locale.US, "• %s: $%,.4f (%+.2f%%)\n", c.getSymbol().toUpperCase(Locale.ROOT), c.getCurrentPrice(), c.getPriceChangePercentage24h()));
                }
                return sb.toString();
            }
        }

        // Check if user mentioned any specific coin symbol in prompt or extraContextData
        if (coins != null && !coins.isEmpty()) {
            String searchHay = (prompt + " " + extraContextData).toUpperCase(Locale.ROOT);
            for (CryptoCoin c : coins.subList(0, Math.min(50, coins.size()))) {
                String sym = c.getSymbol() != null ? c.getSymbol().toUpperCase(Locale.ROOT) : "";
                if (sym.length() >= 2 && (searchHay.contains(" " + sym) || searchHay.contains(sym + "/") || searchHay.startsWith(sym) || lower.contains(c.getName().toLowerCase(Locale.ROOT)))) {
                    double chg = c.getPriceChangePercentage24h();
                    String trend = chg >= 3 ? "Đà tăng mạnh (Bullish) – lưu ý tránh FOMO vùng đỉnh ngắn hạn."
                            : chg >= 0 ? "Xu hướng tích lũy tăng nhẹ – theo dõi thêm khối lượng giao dịch."
                            : chg <= -3 ? "Áp lực bán rõ rệt (Bearish) – ưu tiên quản trị rủi ro, chờ vùng hỗ trợ."
                            : "Biến động điều chỉnh nhẹ trong biên độ hẹp.";
                    return String.format(Locale.US,
                            "🔎 Phân tích nhanh %s (%s):\n• Giá hiện tại: $%,.4f\n• Biến động 24h: %+.2f%%\n• Khối lượng 24h: $%,.0f\n• Nhận định ngắn hạn: %s\n\n💡 Mẹo: Nhấn nút \"API Key\" ở góc trên để dán Gemini API Key miễn phí cho phân tích chuyên sâu hơn.",
                            c.getName(), sym, c.getCurrentPrice(), chg, c.getTotalVolume(), trend);
                }
            }
        }

        return "🤖 Mình đã nhận câu hỏi của bạn!\nHiện app đang chạy chế độ phân tích nội bộ (chưa cài Gemini API Key).\n"
                + "• Bạn có thể bấm các gợi ý nhanh phía trên (Tóm tắt tin nóng, Phân tích BTC, Top coin, Đánh giá danh mục) hoặc bấm \"✨ Tóm tắt & Phân tích AI\" ngay trên bất kỳ bài báo nào.\n"
                + "• Hoặc nhấn nút \"API Key\" ở góc trên để dán Gemini API Key miễn phí (aistudio.google.com) để tóm tắt dịch tiếng Việt chuyên sâu hơn.";
    }

    private String analyzeSingleArticleLocally(String title, String summary, String source, int sentiment) {
        String combined = (title + " " + summary).toUpperCase(Locale.ROOT);
        List<String> tags = new ArrayList<>();
        if (combined.contains("BTC") || combined.contains("BITCOIN")) tags.add("BTC");
        if (combined.contains("ETH") || combined.contains("ETHEREUM")) tags.add("ETH");
        if (combined.contains("SOL") || combined.contains("SOLANA")) tags.add("SOL");
        if (combined.contains("XRP") || combined.contains("RIPPLE")) tags.add("XRP");
        if (combined.contains("ETF")) tags.add("Quỹ ETF");
        if (combined.contains("FED") || combined.contains("CPI") || combined.contains("RATE")) tags.add("Vĩ mô / Fed");
        if (combined.contains("SEC") || combined.contains("REGULAT")) tags.add("Pháp lý / SEC");
        if (combined.contains("DEFI") || combined.contains("STABLECOIN") || combined.contains("USDT")) tags.add("DeFi / Stablecoin");
        if (tags.isEmpty()) tags.add("Toàn thị trường Crypto");

        String impact = sentiment > 0
                ? "🟢 Tích cực (Bullish) – Tin hỗ trợ tâm lý mua và dòng tiền ngắn hạn."
                : sentiment < 0
                ? "🔴 Tiêu cực (Bearish) – Có thể tạo áp lực chốt lời hoặc rung lắc ngắn hạn."
                : "🟡 Trung lập – Cần theo dõi thêm phản ứng giá và khối lượng khớp lệnh.";

        String shortBody = summary.length() > 260 ? summary.substring(0, 260).trim() + "..." : summary;
        return "📰 Tóm tắt & Phân tích bài báo (" + source + ")\n\n"
                + "• Tiêu đề: " + title + "\n"
                + "• Ý chính: " + (shortBody.isEmpty() ? "Xem chi tiết nội dung trên trang nguồn." : shortBody) + "\n"
                + "• Tác động dự kiến: " + impact + "\n"
                + "• Nhóm chịu ảnh hưởng: " + android.text.TextUtils.join(", ", tags) + "\n\n"
                + "💡 Dán Gemini API Key ở nút \"API Key\" góc trên để AI dịch & phân tích bài báo bằng Tiếng Việt chuyên sâu hơn.";
    }

    private String buildDailyNewsDigest(List<NewsAdapter.NewsArticle> articles) {
        int bull = 0, bear = 0, neutral = 0;
        int limit = Math.min(15, articles.size());
        for (int i = 0; i < limit; i++) {
            int s = articles.get(i).sentiment;
            if (s > 0) bull++;
            else if (s < 0) bear++;
            else neutral++;
        }
        String mood = bull > bear
                ? "🟢 Thiên hướng Tích cực (" + bull + " tin tốt / " + bear + " tin xấu)"
                : bear > bull
                ? "🔴 Thiên hướng Thận trọng (" + bear + " tin xấu / " + bull + " tin tốt)"
                : "🟡 Cân bằng / Trung lập (" + bull + " tốt · " + bear + " xấu · " + neutral + " trung lập)";

        StringBuilder sb = new StringBuilder("🗞️ Điểm tin nóng thị trường hôm nay:\n");
        sb.append("• Tâm lý tin tức: ").append(mood).append("\n\n");
        sb.append("📌 5 tiêu điểm mới nhất:\n");
        for (int i = 0; i < Math.min(5, articles.size()); i++) {
            NewsAdapter.NewsArticle a = articles.get(i);
            String dot = a.sentiment > 0 ? "🟢 " : (a.sentiment < 0 ? "🔴 " : "⚪ ");
            sb.append(dot).append(a.title).append(" (").append(a.source).append(")\n");
        }
        sb.append("\n💡 Bấm \"✨ Tóm tắt & Phân tích AI\" dưới bất kỳ bài báo nào để phân tích sâu hơn.");
        return sb.toString();
    }

    private void appendMessage(boolean isUser, String text) {
        messageList.add(new AiChatAdapter.ChatMessage(isUser, text));
        adapter.notifyItemInserted(messageList.size() - 1);
        rvMessages.scrollToPosition(messageList.size() - 1);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (activeCall != null) {
            activeCall.cancel();
            activeCall = null;
        }
    }
}
