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
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Locale;

/**
 * BottomSheet Thêm mới (BUY) / Mua thêm (BUY tính giá vốn TB) / Bán (SELL tính Realized PnL) /
 * Chỉnh sửa trực tiếp / Xóa tài sản, hỗ trợ nhập 2 chiều Số lượng <-> Tổng tiền (USD) và chọn Danh mục đích.
 */
public class PortfolioEditDialog {

    private static final int MODE_BUY_MORE = 0;
    private static final int MODE_SELL = 1;
    private static final int MODE_DIRECT_EDIT = 2;

    private static final int COLOR_SECONDARY = Color.parseColor("#7E8696");
    private static final int COLOR_UP = Color.parseColor("#26B070");
    private static final int COLOR_DOWN = Color.parseColor("#E23C59");

    public static void showForCoin(@NonNull Context context,
                                   @NonNull SharedViewModel sharedViewModel,
                                   long targetPortfolioId,
                                   @NonNull String coinId,
                                   @NonNull String coinSymbol,
                                   @NonNull String coinName,
                                   @Nullable String coinImage,
                                   double currentMarketPrice,
                                   boolean defaultDirectEdit) {
        long resolvedPortfolioId = targetPortfolioId > 0
                ? targetPortfolioId
                : sharedViewModel.getTargetPortfolioIdForNewTrade();
        if (resolvedPortfolioId <= 0) {
            Toast.makeText(context, "Đang đồng bộ danh mục, vui lòng thử lại sau giây lát", Toast.LENGTH_SHORT).show();
            return;
        }
        showInternal(context, sharedViewModel, resolvedPortfolioId, coinId, coinSymbol, coinName,
                coinImage != null ? coinImage : "", currentMarketPrice, defaultDirectEdit);
    }

    private static void showInternal(@NonNull Context context,
                                     @NonNull SharedViewModel sharedViewModel,
                                     long initialPortfolioId,
                                     @NonNull String coinId,
                                     @NonNull String rawSymbol,
                                     @NonNull String rawName,
                                     @NonNull String coinImage,
                                     double currentMarketPrice,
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

        LinearLayout layoutTargetPortfolioChip = view.findViewById(R.id.layoutTargetPortfolioChip);
        TextView tvTargetPortfolioName = view.findViewById(R.id.tvTargetPortfolioName);
        ImageView ivTargetPortfolioChevron = view.findViewById(R.id.ivTargetPortfolioChevron);

        LinearLayout layoutModeToggle = view.findViewById(R.id.layoutEditModeToggle);
        TextView btnModeBuyMore = view.findViewById(R.id.btnModeBuyMore);
        TextView btnModeSell = view.findViewById(R.id.btnModeSell);
        TextView btnModeDirectEdit = view.findViewById(R.id.btnModeDirectEdit);
        TextView tvExistingSummary = view.findViewById(R.id.tvExistingSummary);

        TextView tvQtyLabel = view.findViewById(R.id.tvQuantityLabel);
        EditText etQty = view.findViewById(R.id.etHoldingQuantity);
        LinearLayout layoutSellPercentChips = view.findViewById(R.id.layoutSellPercentChips);
        TextView chipSell25 = view.findViewById(R.id.chipSell25);
        TextView chipSell50 = view.findViewById(R.id.chipSell50);
        TextView chipSell75 = view.findViewById(R.id.chipSell75);
        TextView chipSell100 = view.findViewById(R.id.chipSell100);

        TextView tvPriceLabel = view.findViewById(R.id.tvPriceLabel);
        TextView btnUseMarketPrice = view.findViewById(R.id.btnUseMarketPrice);
        EditText etPrice = view.findViewById(R.id.etHoldingPrice);

        TextView tvTotalCostLabel = view.findViewById(R.id.tvTotalCostLabel);
        EditText etTotalCost = view.findViewById(R.id.etHoldingTotalCost);

        LinearLayout layoutNoteSection = view.findViewById(R.id.layoutNoteSection);
        EditText etNote = view.findViewById(R.id.etHoldingNote);
        TextView tvPreviewHint = view.findViewById(R.id.tvPreviewWeightedHint);

        Button btnSave = view.findViewById(R.id.btnSaveHolding);
        Button btnDelete = view.findViewById(R.id.btnDeleteHolding);

        CoinLogoHelper.bindLogo(logoBox, ivLogo, tvLogoFallback, symbol, coinImage);
        tvCoinTitle.setText(symbol + " · " + name);
        tvMarketPrice.setText(currentMarketPrice > 0
                ? ("Giá thị trường: " + PortfolioAdapter.formatPrice(currentMarketPrice))
                : "Giá thị trường: --");
        btnUseMarketPrice.setVisibility(currentMarketPrice > 0 ? View.VISIBLE : View.GONE);

        final long[] activePortfolioId = {initialPortfolioId};
        final PortfolioHolding[] activeExisting = {sharedViewModel.findPortfolioHolding(activePortfolioId[0], coinId)};
        final int[] activeMode = {
                (activeExisting[0] != null && defaultDirectEdit) ? MODE_DIRECT_EDIT : MODE_BUY_MORE
        };

        final boolean[] isProgrammaticUpdate = {false};
        final boolean[] totalCostAsDriver = {false};

        List<Portfolio> allPortfolios = sharedViewModel.getPortfolioList().getValue();
        boolean canSwitchPortfolio = (allPortfolios != null && allPortfolios.size() > 1 && !defaultDirectEdit);
        ivTargetPortfolioChevron.setVisibility(canSwitchPortfolio ? View.VISIBLE : View.GONE);

        Runnable updateHint = () -> {
            PortfolioHolding existing = activeExisting[0];
            double qty = parseDoubleSafe(etQty.getText().toString());
            double price = parseDoubleSafe(etPrice.getText().toString());
            if (existing != null && activeMode[0] == MODE_BUY_MORE && qty > 0 && price >= 0) {
                double newQty = existing.getQuantity() + qty;
                double newAvg = ((existing.getQuantity() * existing.getAvgBuyPrice()) + (qty * price)) / newQty;
                tvPreviewHint.setVisibility(View.VISIBLE);
                tvPreviewHint.setTextColor(COLOR_SECONDARY);
                tvPreviewHint.setText(String.format(
                        Locale.US,
                        "Sau khi mua: %s %s  ·  Giá vốn TB mới: %s",
                        PortfolioAdapter.formatQuantity(newQty),
                        symbol,
                        PortfolioAdapter.formatPrice(newAvg)
                ));
            } else if (existing != null && activeMode[0] == MODE_SELL && qty > 0 && price >= 0) {
                double sellQty = Math.min(qty, existing.getQuantity());
                double realized = sellQty * (price - existing.getAvgBuyPrice());
                double remain = Math.max(0.0, existing.getQuantity() - sellQty);
                tvPreviewHint.setVisibility(View.VISIBLE);
                tvPreviewHint.setTextColor(realized >= 0 ? COLOR_UP : COLOR_DOWN);
                tvPreviewHint.setText(String.format(
                        Locale.US,
                        "Ước tính chốt lời/lỗ: %s  ·  Còn lại: %s %s",
                        PortfolioAdapter.formatSignedMoney(realized),
                        PortfolioAdapter.formatQuantity(remain),
                        symbol
                ));
            } else {
                tvPreviewHint.setVisibility(View.GONE);
            }
        };

        Runnable applyModeUi = () -> {
            activeExisting[0] = sharedViewModel.findPortfolioHolding(activePortfolioId[0], coinId);
            PortfolioHolding existing = activeExisting[0];

            tvTargetPortfolioName.setText("Danh mục: " + sharedViewModel.getPortfolioNameById(activePortfolioId[0]));

            isProgrammaticUpdate[0] = true;
            totalCostAsDriver[0] = false;
            try {
                if (existing == null) {
                    layoutModeToggle.setVisibility(View.GONE);
                    tvExistingSummary.setVisibility(View.GONE);
                    layoutSellPercentChips.setVisibility(View.GONE);
                    layoutNoteSection.setVisibility(View.VISIBLE);
                    btnDelete.setVisibility(View.GONE);

                    tvQtyLabel.setText("Số lượng mua (" + symbol + ")");
                    tvPriceLabel.setText("Giá mua (USD)");
                    tvTotalCostLabel.setText("Tổng vốn đầu tư (USD)");
                    btnSave.setText("Lưu giao dịch mua");
                    btnSave.setBackgroundResource(R.drawable.bg_btn_primary);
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

                    int mode = activeMode[0];
                    styleSegment(btnModeBuyMore, mode == MODE_BUY_MORE);
                    styleSegment(btnModeSell, mode == MODE_SELL);
                    styleSegment(btnModeDirectEdit, mode == MODE_DIRECT_EDIT);

                    if (mode == MODE_BUY_MORE) {
                        layoutSellPercentChips.setVisibility(View.GONE);
                        layoutNoteSection.setVisibility(View.VISIBLE);
                        tvQtyLabel.setText("Số lượng mua thêm (" + symbol + ")");
                        tvPriceLabel.setText("Giá mua lần này (USD)");
                        tvTotalCostLabel.setText("Số tiền mua thêm (USD)");
                        btnSave.setText("Xác nhận mua thêm");
                        btnSave.setBackgroundResource(R.drawable.bg_btn_primary);
                        etQty.setText("");
                        etPrice.setText(currentMarketPrice > 0 ? formatPlainDecimal(currentMarketPrice, 8) : "");
                        etTotalCost.setText("");
                    } else if (mode == MODE_SELL) {
                        layoutSellPercentChips.setVisibility(View.VISIBLE);
                        layoutNoteSection.setVisibility(View.VISIBLE);
                        tvQtyLabel.setText("Số lượng bán (" + symbol + ")");
                        tvPriceLabel.setText("Giá bán (USD)");
                        tvTotalCostLabel.setText("Số tiền thu về (USD)");
                        btnSave.setText("Xác nhận bán");
                        btnSave.setBackgroundResource(R.drawable.bg_btn_primary);
                        etQty.setText("");
                        etPrice.setText(currentMarketPrice > 0 ? formatPlainDecimal(currentMarketPrice, 8) : "");
                        etTotalCost.setText("");
                    } else {
                        layoutSellPercentChips.setVisibility(View.GONE);
                        layoutNoteSection.setVisibility(View.GONE);
                        tvQtyLabel.setText("Tổng số lượng nắm giữ (" + symbol + ")");
                        tvPriceLabel.setText("Giá mua trung bình (USD)");
                        tvTotalCostLabel.setText("Tổng vốn đầu tư (USD)");
                        btnSave.setText("Lưu thay đổi");
                        btnSave.setBackgroundResource(R.drawable.bg_btn_primary);
                        etQty.setText(formatPlainDecimal(existing.getQuantity(), 8));
                        etPrice.setText(formatPlainDecimal(existing.getAvgBuyPrice(), 8));
                        etTotalCost.setText(formatTotalUsdInput(existing.getCostBasis()));
                    }
                }
            } finally {
                isProgrammaticUpdate[0] = false;
            }
            updateHint.run();
        };

        if (canSwitchPortfolio) {
            layoutTargetPortfolioChip.setOnClickListener(v -> {
                PopupMenu popup = new PopupMenu(context, v);
                for (int i = 0; i < allPortfolios.size(); i++) {
                    popup.getMenu().add(0, i, i, allPortfolios.get(i).getName());
                }
                popup.setOnMenuItemClickListener(menuItem -> {
                    Portfolio chosen = allPortfolios.get(menuItem.getItemId());
                    activePortfolioId[0] = chosen.getId();
                    activeMode[0] = MODE_BUY_MORE;
                    applyModeUi.run();
                    return true;
                });
                popup.show();
            });
        }

        btnClose.setOnClickListener(v -> dialog.dismiss());

        btnModeBuyMore.setOnClickListener(v -> {
            if (activeMode[0] != MODE_BUY_MORE) {
                activeMode[0] = MODE_BUY_MORE;
                applyModeUi.run();
            }
        });

        btnModeSell.setOnClickListener(v -> {
            if (activeMode[0] != MODE_SELL) {
                activeMode[0] = MODE_SELL;
                applyModeUi.run();
            }
        });

        btnModeDirectEdit.setOnClickListener(v -> {
            if (activeMode[0] != MODE_DIRECT_EDIT) {
                activeMode[0] = MODE_DIRECT_EDIT;
                applyModeUi.run();
            }
        });

        View.OnClickListener sellPctClick = v -> {
            PortfolioHolding existing = activeExisting[0];
            if (existing == null) return;
            double ratio = 1.0;
            int id = v.getId();
            if (id == R.id.chipSell25) ratio = 0.25;
            else if (id == R.id.chipSell50) ratio = 0.50;
            else if (id == R.id.chipSell75) ratio = 0.75;
            if (ratio >= 0.999999) {
                String exactFull = BigDecimal.valueOf(existing.getQuantity())
                        .stripTrailingZeros()
                        .toPlainString();
                etQty.setText(exactFull);
            } else {
                double sellQty = existing.getQuantity() * ratio;
                etQty.setText(BigDecimal.valueOf(sellQty)
                        .setScale(8, RoundingMode.DOWN)
                        .stripTrailingZeros()
                        .toPlainString());
            }
            etQty.setSelection(etQty.getText().length());
        };
        chipSell25.setOnClickListener(sellPctClick);
        chipSell50.setOnClickListener(sellPctClick);
        chipSell75.setOnClickListener(sellPctClick);
        chipSell100.setOnClickListener(sellPctClick);

        btnUseMarketPrice.setOnClickListener(v -> {
            if (currentMarketPrice > 0) {
                etPrice.setText(formatPlainDecimal(currentMarketPrice, 8));
                etPrice.setSelection(etPrice.getText().length());
            }
        });

        // 1. Gõ Số lượng -> tự cập nhật Tổng tiền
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
                updateHint.run();
            }
        });

        // 2. Gõ Tổng tiền (USD) -> tự tính ngược Số lượng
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
                updateHint.run();
            }
        });

        // 3. Gõ Giá -> cập nhật theo ô driver gần nhất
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
                        if (price > 0) etQty.setText(formatPlainDecimal(totalCost / price, 8));
                    } else if (qty > 0) {
                        if (price > 0) etTotalCost.setText(formatTotalUsdInput(qty * price));
                        else etTotalCost.setText("");
                    }
                } finally {
                    isProgrammaticUpdate[0] = false;
                }
                updateHint.run();
            }
        });

        btnSave.setOnClickListener(v -> {
            PortfolioHolding existing = activeExisting[0];
            double qty = parseDoubleSafe(etQty.getText().toString());
            double price = parseDoubleSafe(etPrice.getText().toString());
            String note = etNote.getText().toString().trim();

            if (qty <= 0) {
                Toast.makeText(context, "Vui lòng nhập số lượng lớn hơn 0", Toast.LENGTH_SHORT).show();
                return;
            }
            if (price < 0 || etPrice.getText().toString().trim().isEmpty()) {
                Toast.makeText(context, "Vui lòng nhập giá hợp lệ", Toast.LENGTH_SHORT).show();
                return;
            }

            if (existing != null && activeMode[0] == MODE_SELL) {
                if (qty > existing.getQuantity() * 1.000001) {
                    Toast.makeText(context, "Số lượng bán không được vượt quá số lượng đang giữ", Toast.LENGTH_SHORT).show();
                    return;
                }
                btnSave.setEnabled(false);
                sharedViewModel.recordSellTransaction(
                        activePortfolioId[0], coinId, qty, price, note,
                        (success, message) -> {
                            if (!AuthPasswordDialogs.isContextValid(context)) return;
                            if (message != null && !message.isEmpty()) {
                                Toast.makeText(context, message, Toast.LENGTH_SHORT).show();
                            }
                            if (success) {
                                if (dialog.isShowing()) dialog.dismiss();
                            } else {
                                btnSave.setEnabled(true);
                            }
                        }
                );
            } else if (existing != null && activeMode[0] == MODE_DIRECT_EDIT) {
                btnSave.setEnabled(false);
                sharedViewModel.updateHoldingDirect(
                        activePortfolioId[0], coinId, symbol, name, coinImage, qty, price,
                        (success, message) -> {
                            if (!AuthPasswordDialogs.isContextValid(context)) return;
                            if (message != null && !message.isEmpty()) {
                                Toast.makeText(context, message, Toast.LENGTH_SHORT).show();
                            }
                            if (success) {
                                if (dialog.isShowing()) dialog.dismiss();
                            } else {
                                btnSave.setEnabled(true);
                            }
                        }
                );
            } else {
                // Thêm mới hoặc Mua thêm -> ghi giao dịch BUY + cập nhật holdings
                btnSave.setEnabled(false);
                sharedViewModel.recordBuyTransaction(
                        activePortfolioId[0], coinId, symbol, name, coinImage, qty, price, note,
                        (success, message) -> {
                            if (!AuthPasswordDialogs.isContextValid(context)) return;
                            if (message != null && !message.isEmpty()) {
                                Toast.makeText(context, message, Toast.LENGTH_SHORT).show();
                            }
                            if (success) {
                                if (dialog.isShowing()) dialog.dismiss();
                            } else {
                                btnSave.setEnabled(true);
                            }
                        }
                );
            }
        });

        btnDelete.setOnClickListener(v -> {
            PortfolioHolding existing = activeExisting[0];
            if (existing == null) return;
            new AlertDialog.Builder(context)
                    .setTitle("Xóa " + symbol + " khỏi danh mục?")
                    .setMessage("Thao tác này sẽ xóa toàn bộ vị thế " + symbol + " khỏi danh mục \""
                            + sharedViewModel.getPortfolioNameById(activePortfolioId[0]) + "\".")
                    .setNegativeButton("Hủy", null)
                    .setPositiveButton("Xóa", (d, which) -> {
                        btnDelete.setEnabled(false);
                        sharedViewModel.deletePortfolioHolding(activePortfolioId[0], coinId, symbol, (success, message) -> {
                            if (!AuthPasswordDialogs.isContextValid(context)) return;
                            if (message != null && !message.isEmpty()) {
                                Toast.makeText(context, message, Toast.LENGTH_SHORT).show();
                            }
                            if (success) {
                                if (dialog.isShowing()) dialog.dismiss();
                            } else {
                                btnDelete.setEnabled(true);
                            }
                        });
                    })
                    .show();
        });

        applyModeUi.run();
        dialog.show();
    }

    private static void styleSegment(TextView tv, boolean active) {
        tv.setBackgroundResource(active ? R.drawable.bg_pill_chip_active : 0);
        tv.setTextColor(active ? Color.WHITE : COLOR_SECONDARY);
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
