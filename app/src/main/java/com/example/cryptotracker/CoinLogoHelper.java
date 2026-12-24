package com.example.cryptotracker;

import android.graphics.drawable.Drawable;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.annotation.Nullable;
import com.bumptech.glide.Glide;
import com.bumptech.glide.load.DataSource;
import com.bumptech.glide.load.engine.GlideException;
import com.bumptech.glide.request.RequestListener;
import com.bumptech.glide.request.target.Target;
import java.util.Locale;

/**
 * Tải logo token gọn nhẹ, tiết kiệm tài nguyên (chỉ dùng URL đã có sẵn từ SharedViewModel):
 * - Có URL: tải bằng Glide, khi tải xong ẩn hẳn chữ fallback & nền xám để không lộ xuyên PNG trong suốt.
 * - Chưa có URL hoặc tải lỗi: hiển thị vòng tròn 2 ký tự sạch sẽ (KHÔNG gọi Glide.clear bên trong callback).
 */
public final class CoinLogoHelper {

    private CoinLogoHelper() {}

    public static void bindLogo(View container, ImageView ivLogo, TextView tvFallback,
                                String symbol, @Nullable String primaryUrl) {
        String safeSym = symbol != null ? symbol.trim().toUpperCase(Locale.US) : "?";
        String shortText = safeSym.substring(0, Math.min(2, safeSym.length()));
        tvFallback.setText(shortText);
        ivLogo.setTag(safeSym);

        if (primaryUrl == null || primaryUrl.isEmpty()) {
            // Gọi ngoài callback Glide -> hoàn toàn an toàn để xóa ảnh cũ của ViewHolder tái sử dụng
            Glide.with(ivLogo.getContext()).clear(ivLogo);
            ivLogo.setVisibility(View.GONE);
            container.setBackgroundResource(R.drawable.bg_pill_chip);
            tvFallback.setVisibility(View.VISIBLE);
            return;
        }

        container.setBackgroundResource(R.drawable.bg_pill_chip);
        tvFallback.setVisibility(View.VISIBLE);
        ivLogo.setVisibility(View.VISIBLE);

        Glide.with(ivLogo.getContext())
                .load(primaryUrl)
                .circleCrop()
                .listener(new RequestListener<Drawable>() {
                    @Override
                    public boolean onLoadFailed(@Nullable GlideException e, Object model, Target<Drawable> target, boolean isFirstResource) {
                        // Tuyệt đối KHÔNG gọi Glide.clear() bên trong onLoadFailed
                        if (safeSym.equals(ivLogo.getTag())) {
                            ivLogo.setVisibility(View.GONE);
                            container.setBackgroundResource(R.drawable.bg_pill_chip);
                            tvFallback.setVisibility(View.VISIBLE);
                        }
                        return true;
                    }

                    @Override
                    public boolean onResourceReady(Drawable resource, Object model, Target<Drawable> target, DataSource dataSource, boolean isFirstResource) {
                        if (safeSym.equals(ivLogo.getTag())) {
                            tvFallback.setVisibility(View.GONE);
                            container.setBackground(null);
                        }
                        return false;
                    }
                })
                .into(ivLogo);
    }
}
