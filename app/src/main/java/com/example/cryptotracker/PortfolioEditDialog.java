package com.example.cryptotracker;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;

/**
 * BottomSheet Thêm mới / Mua thêm (tính giá vốn trung bình gia quyền) / Chỉnh sửa trực tiếp / Xóa tài sản.
 */
public class PortfolioEditDialog {

    private static final int COLOR_SECONDARY = Color.parseColor("#7E8696");

    public static void showForCoin(@NonNull Context context,
                                   @NonNull SharedViewModel sharedViewModel,
                                   @NonNull String coinId,
                                   @NonNull String coinSymbol,
                                   @NonNull String coinName,
                                   @Nullable String coinImage,
                                   double currentMarketPrice,
                                   boolean defaultDirectEdit) {
        PortfolioHolding existing = sharedViewModel.findPortfolioHolding(coinId);
        showInternal(context, sharedViewModel, coinId, coinSymbol, coinName,
                coinImage != null ? coinImage : "", currentMarketPrice, existing, defaultDirectEdit);
    }

    private static void showInternal(@NonNull Context context,
                                     @NonNull SharedViewModel sharedViewModel,
                                     @NonNull String coinId,
                                     @NonNull String rawSymbol,
                                     @NonNull String rawName,
                                     @NonNull String coinImage,
                                     double currentMarketPrice,
                                     @Nullable PortfolioHolding existing,
                                     boolean defaultDirectEdit) {
        String symbol = rawSymbol.trim().toUpperCase(Locale.US);
        String name = rawName.trim().isEmpty() ? symbol : rawName.trim();

        BottomSheetDialog dialog = new BottomSheetDialog(context);
        View view = LayoutInflater.from(context).inflate(R.layout.dialog_portfolio_edit_holding, null);
        dialog.setContentView(view);

        View logoBox = view.findViewById(R.id.layoutEditLogoBox);
        ImageView ivLogo = view.findViewById(R.id.ivEditLogo);
        TextView tvLogoFallback = view.findViewById(R.id.tvEditLogoFallback);
        TextView tvCoinTitle = view.findViewById(R.id.tvEditCoinTitle);
        TextView tvMarketPrice = view.findViewById(R.id.tvEditCurrentMarketPrice);
        ImageView btnClose = view.findViewById(R.id.btnCloseEditDialog);

        LinearLayout layoutModeToggle = view.findViewById(R.id.layoutEditModeToggle);
        TextView btnModeBuyMore = view.findViewById(R.id.btnModeBuyMore);
        TextView btnModeDirectEdit = view.findViewById(R.id.btnModeDirectEdit);
        TextView tvExistingSummary = view.findViewById(R.id.tvExistingSummary);

        TextView tvQtyLabel = view.findViewById(R.id.tvQuantityLabel);
        EditText etQty = view.findViewById(R.id.etHoldingQuantity);
        TextView tvPriceLabel = view.findViewById(R.id.tvPriceLabel);
        TextView btnUseMarketPrice = view.findViewById(R.id.btnUseMarketPrice);
        EditText etPrice = view.findViewById(R.id.etHoldingPrice);

        TextView tvTotalCostLabel = view.findViewById(R.id.tvTotalCostLabel);
        EditText etTotalCost = view.findViewById(R.id.etHoldingTotalCost);
        TextView tvPreviewWeightedHint = view.findViewById(R.id.tvPreviewWeightedHint);

        Button btnSave = view.findViewById(R.id.btnSaveHolding);
        Button btnDelete = view.findViewById(R.id.btnDeleteHolding);

        CoinLogoHelper.bindLogo(logoBox, ivLogo, tvLogoFallback, symbol, coinImage);
        tvCoinTitle.setText(symbol + " · " + name);
        tvMarketPrice.setText(currentMarketPrice > 0
                ? ("Giá thị trường: " + PortfolioAdapter.formatPrice(currentMarketPrice))
                : "Giá thị trường: --");
        btnUseMarketPrice.setVisibility(currentMarketPrice > 0 ? View.VISIBLE : View.GONE);

        // Chế độ: true = Mua thêm (cộng dồn & tính giá TB gia quyền), false = Chỉnh sửa trực tiếp / Thêm mới
        final boolean[] isBuyMoreMode = {existing != null && !defaultDirectEdit};
        // Cờ chống vòng lặp vô hạn giữa 3 ô EditText (Số lượng <-> Giá mua <-> Tổng vốn)
        final boolean[] isProgrammaticUpdate = {false};
        // Ghi nhớ ô người dùng nhập gần nhất: true = Tổng vốn, false = Số lượng
        final boolean[] totalCostAsDriver = {false};

        Runnable updateWeightedHint = () -> {
            double qty = parseDoubleSafe(etQty.getText().toString());
            double price = parseDoubleSafe(etPrice.getText().toString());
            if (existing != null && isBuyMoreMode[0] && qty > 0 && price >= 0) {
                double newQty = existing.getQuantity() + qty;
                double newAvg = ((existing.getQuantity() * existing.getAvgBuyPrice()) + (qty * price)) / newQty;
                tvPreviewWeightedHint.setVisibility(View.VISIBLE);
                tvPreviewWeightedHint.setText(String.format(
                        Locale.US,
                        "Sau khi mua: %s %s  ·  Giá vốn TB mới: %s",
                        PortfolioAdapter.formatQuantity(newQty),
                        symbol,
                        PortfolioAdapter.formatPrice(newAvg)
                ));
            } else {
                tvPreviewWeightedHint.setVisibility(View.GONE);
            }
        };

        Runnable applyModeUi = () -> {
            isProgrammaticUpdate[0] = true;
            totalCostAsDriver[0] = false;
            try {
                if (existing == null) {
                    layoutModeToggle.setVisibility(View.GONE);
                    tvExistingSummary.setVisibility(View.GONE);
                    btnDelete.setVisibility(View.GONE);
                    tvQtyLabel.setText("Số lượng (" + symbol + ")");
                    tvPriceLabel.setText("Giá mua (USD)");
                    tvTotalCostLabel.setText("Tổng vốn đầu tư (USD)");
                    btnSave.setText("Lưu vào danh mục");
                    if (etPrice.getText().length() == 0 && currentMarketPrice > 0) {
                        etPrice.setText(formatPlainDecimal(currentMarketPrice, 8));
                    }
                } else {
                    layoutModeToggle.setVisibility(View.VISIBLE);
                    tvExistingSummary.setVisibility(View.VISIBLE);
                    btnDelete.setVisibility(View.VISIBLE);
                    tvExistingSummary.setText(String.format(
                            Locale.US,
                            "Đang giữ: %s %s  ·  Giá vốn TB: %s",
                            PortfolioAdapter.formatQuantity(existing.getQuantity()),
                            symbol,
                            PortfolioAdapter.formatPrice(existing.getAvgBuyPrice())
                    ));

                    boolean buyMore = isBuyMoreMode[0];
                    btnModeBuyMore.setBackgroundResource(buyMore ? R.drawable.bg_pill_chip_active : 0);
                    btnModeBuyMore.setTextColor(buyMore ? Color.WHITE : COLOR_SECONDARY);
                    btnModeDirectEdit.setBackgroundResource(!buyMore ? R.drawable.bg_pill_chip_active : 0);
                    btnModeDirectEdit.setTextColor(!buyMore ? Color.WHITE : COLOR_SECONDARY);

                    if (buyMore) {
                        tvQtyLabel.setText("Số lượng mua thêm (" + symbol + ")");
                        tvPriceLabel.setText("Giá mua lần này (USD)");
                        tvTotalCostLabel.setText("Số tiền mua thêm (USD)");
                        btnSave.setText("Xác nhận mua thêm");
                        etQty.setText("");
                        etPrice.setText(currentMarketPrice > 0 ? formatPlainDecimal(currentMarketPrice, 8) : "");
                        etTotalCost.setText("");
                    } else {
                        tvQtyLabel.setText("Tổng số lượng nắm giữ (" + symbol + ")");
                        tvPriceLabel.setText("Giá mua trung bình (USD)");
                        tvTotalCostLabel.setText("Tổng vốn đầu tư (USD)");
                        btnSave.setText("Lưu thay đổi");
                        etQty.setText(formatPlainDecimal(existing.getQuantity(), 8));
                        etPrice.setText(formatPlainDecimal(existing.getAvgBuyPrice(), 8));
                        etTotalCost.setText(formatTotalUsdInput(existing.getCostBasis()));
                    }
                }
            } finally {
                isProgrammaticUpdate[0] = false;
            }
            updateWeightedHint.run();
        };

        btnClose.setOnClickListener(v -> dialog.dismiss());

        btnModeBuyMore.setOnClickListener(v -> {
            if (!isBuyMoreMode[0]) {
                isBuyMoreMode[0] = true;
                applyModeUi.run();
            }
        });

        btnModeDirectEdit.setOnClickListener(v -> {
            if (isBuyMoreMode[0]) {
                isBuyMoreMode[0] = false;
                applyModeUi.run();
            }
        });

        btnUseMarketPrice.setOnClickListener(v -> {
            if (currentMarketPrice > 0) {
                etPrice.setText(formatPlainDecimal(currentMarketPrice, 8));
                etPrice.setSelection(etPrice.getText().length());
            }
        });

        // 1. Gõ Số lượng -> tự cập nhật Tổng vốn = Số lượng * Giá mua
        etQty.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                if (isProgrammaticUpdate[0]) return;
                totalCostAsDriver[0] = false;
                double qty = parseDoubleSafe(s.toString());
                double price = parseDoubleSafe(etPrice.getText().toString());
                isProgrammaticUpdate[0] = true;
                try {
                    if (qty > 0 && price > 0) {
                        etTotalCost.setText(formatTotalUsdInput(qty * price));
                    } else if (qty <= 0) {
                        etTotalCost.setText("");
                    }
                } finally {
                    isProgrammaticUpdate[0] = false;
                }
                updateWeightedHint.run();
            }
        });

        // 2. Gõ Tổng vốn (USD) -> tự tính ngược Số lượng = Tổng vốn / Giá mua (hoặc Giá mua nếu Giá mua đang = 0)
        etTotalCost.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                if (isProgrammaticUpdate[0]) return;
                totalCostAsDriver[0] = true;
                double totalCost = parseDoubleSafe(s.toString());
                double price = parseDoubleSafe(etPrice.getText().toString());
                double qty = parseDoubleSafe(etQty.getText().toString());
                isProgrammaticUpdate[0] = true;
                try {
                    if (totalCost <= 0) {
                        etQty.setText("");
                    } else if (price > 0) {
                        etQty.setText(formatPlainDecimal(totalCost / price, 8));
                    } else if (qty > 0) {
                        etPrice.setText(formatPlainDecimal(totalCost / qty, 8));
                    }
                } finally {
                    isProgrammaticUpdate[0] = false;
                }
                updateWeightedHint.run();
            }
        });

        // 3. Gõ Giá mua -> cập nhật Tổng vốn (nếu vừa nhập Số lượng) hoặc cập nhật Số lượng (nếu vừa nhập Tổng vốn)
        etPrice.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                if (isProgrammaticUpdate[0]) return;
                double price = parseDoubleSafe(s.toString());
                double qty = parseDoubleSafe(etQty.getText().toString());
                double totalCost = parseDoubleSafe(etTotalCost.getText().toString());
                isProgrammaticUpdate[0] = true;
                try {
                    if (totalCostAsDriver[0] && totalCost > 0) {
                        if (price > 0) {
                            etQty.setText(formatPlainDecimal(totalCost / price, 8));
                        }
                    } else if (qty > 0) {
                        if (price > 0) {
                            etTotalCost.setText(formatTotalUsdInput(qty * price));
                        } else {
                            etTotalCost.setText("");
                        }
                    }
                } finally {
                    isProgrammaticUpdate[0] = false;
                }
                updateWeightedHint.run();
            }
        });

        btnSave.setOnClickListener(v -> {
            double qty = parseDoubleSafe(etQty.getText().toString());
            double price = parseDoubleSafe(etPrice.getText().toString());

            if (qty <= 0) {
                Toast.makeText(context, "Vui lòng nhập số lượng lớn hơn 0", Toast.LENGTH_SHORT).show();
                return;
            }
            if (price < 0 || etPrice.getText().toString().trim().isEmpty()) {
                Toast.makeText(context, "Vui lòng nhập giá mua hợp lệ", Toast.LENGTH_SHORT).show();
                return;
            }

            btnSave.setEnabled(false);
            if (existing != null && isBuyMoreMode[0]) {
                sharedViewModel.buyMorePortfolioHolding(
                        coinId, symbol, name, coinImage, qty, price,
                        (success, message) -> {
                            if (message != null && !message.isEmpty()) {
                                Toast.makeText(context, message, Toast.LENGTH_SHORT).show();
                            }
                            if (success) dialog.dismiss();
                            else btnSave.setEnabled(true);
                        }
                );
            } else {
                sharedViewModel.savePortfolioHolding(
                        coinId, symbol, name, coinImage, qty, price,
                        existing != null,
                        (success, message) -> {
                            if (message != null && !message.isEmpty()) {
                                Toast.makeText(context, message, Toast.LENGTH_SHORT).show();
                            }
                            if (success) dialog.dismiss();
                            else btnSave.setEnabled(true);
                        }
                );
            }
        });

        btnDelete.setOnClickListener(v -> {
            if (existing == null) return;
            new AlertDialog.Builder(context)
                    .setTitle("Xóa " + symbol + " khỏi danh mục?")
                    .setMessage("Thao tác này sẽ xóa toàn bộ vị thế " + symbol + " đã lưu khỏi tài khoản của bạn.")
                    .setNegativeButton("Hủy", null)
                    .setPositiveButton("Xóa", (d, which) -> {
                        btnDelete.setEnabled(false);
                        sharedViewModel.deletePortfolioHolding(coinId, symbol, (success, message) -> {
                            if (message != null && !message.isEmpty()) {
                                Toast.makeText(context, message, Toast.LENGTH_SHORT).show();
                            }
                            if (success) dialog.dismiss();
                            else btnDelete.setEnabled(true);
                        });
                    })
                    .show();
        });

        applyModeUi.run();
        dialog.show();
    }

    private static double parseDoubleSafe(String raw) {
        if (raw == null) return 0.0;
        String clean = raw.trim().replace(",", ".");
        if (clean.isEmpty()) return 0.0;
        try {
            double v = Double.parseDouble(clean);
            return (Double.isNaN(v) || Double.isInfinite(v)) ? 0.0 : v;
        } catch (NumberFormatException e) {
            return 0.0;
        }
    }

    /**
     * Chuyển double sang chuỗi thập phân phẳng, làm tròn sạch tối đa maxScale chữ số thập phân
     * (không bao giờ hiện ký hiệu khoa học 2.8E-4 trong EditText).
     */
    private static String formatPlainDecimal(double val, int maxScale) {
        if (val <= 0 || Double.isNaN(val) || Double.isInfinite(val)) return "";
        return BigDecimal.valueOf(val)
                .setScale(maxScale, RoundingMode.HALF_UP)
                .stripTrailingZeros()
                .toPlainString();
    }

    private static String formatTotalUsdInput(double usd) {
        if (usd <= 0 || Double.isNaN(usd) || Double.isInfinite(usd)) return "";
        int scale = usd < 1.0 ? 4 : 2;
        return formatPlainDecimal(usd, scale);
    }
}
