package com.example.cryptotracker;

import android.app.AlertDialog;
import android.content.Context;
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
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import java.util.ArrayList;
import java.util.List;

/**
 * BottomSheet chọn / tạo mới / đổi tên / xóa Danh mục đầu tư (hỗ trợ chế độ "Tất cả danh mục").
 */
public class PortfolioSelectorDialog {

    public static void show(@NonNull Context context,
                            @NonNull SharedViewModel sharedViewModel,
                            boolean privacyHidden) {
        BottomSheetDialog dialog = new BottomSheetDialog(context);
        View view = LayoutInflater.from(context).inflate(R.layout.dialog_portfolio_selector, null);
        dialog.setContentView(view);

        ImageView btnClose = view.findViewById(R.id.btnClosePortfolioSelector);
        RecyclerView rvOptions = view.findViewById(R.id.rvPortfolioOptions);
        Button btnCreate = view.findViewById(R.id.btnCreateNewPortfolio);

        btnClose.setOnClickListener(v -> dialog.dismiss());

        rvOptions.setLayoutManager(new LinearLayoutManager(context));

        Runnable[] refreshListHolder = new Runnable[1];

        OptionAdapter adapter = new OptionAdapter(
                sharedViewModel,
                privacyHidden,
                portfolioId -> {
                    sharedViewModel.selectPortfolio(portfolioId);
                    if (AuthPasswordDialogs.isContextValid(context) && dialog.isShowing()) {
                        dialog.dismiss();
                    }
                },
                portfolio -> showNameDialog(context, "Đổi tên danh mục", portfolio.getName(), portfolio.getDescription(),
                        (name, desc) -> sharedViewModel.renamePortfolio(portfolio.getId(), name, desc, (ok, msg) -> {
                            if (msg != null && !msg.isEmpty()) {
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show();
                            }
                            if (ok && refreshListHolder[0] != null) refreshListHolder[0].run();
                        })),
                portfolio -> new AlertDialog.Builder(context)
                        .setTitle("Xóa danh mục \"" + portfolio.getName() + "\"?")
                        .setMessage("Toàn bộ tài sản và lịch sử giao dịch trong danh mục này cũng sẽ bị xóa vĩnh viễn (ON DELETE CASCADE).")
                        .setNegativeButton("Hủy", null)
                        .setPositiveButton("Xóa", (d, which) ->
                                sharedViewModel.deletePortfolio(portfolio.getId(), (ok, msg) -> {
                                    if (msg != null && !msg.isEmpty()) {
                                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show();
                                    }
                                    if (ok && refreshListHolder[0] != null) refreshListHolder[0].run();
                                })
                        )
                        .show()
        );
        rvOptions.setAdapter(adapter);

        refreshListHolder[0] = () -> {
            List<Portfolio> portfolios = sharedViewModel.getPortfolioList().getValue();
            List<Portfolio> items = new ArrayList<>();
            if (portfolios != null && portfolios.size() > 1) {
                items.add(new Portfolio(
                        Portfolio.ALL_PORTFOLIOS_ID,
                        "Tất cả danh mục",
                        "Tổng hợp toàn bộ tài sản",
                        false, "", ""
                ));
            }
            if (portfolios != null) {
                items.addAll(portfolios);
            }
            int realPortfolioCount = portfolios != null ? portfolios.size() : 0;
            android.view.ViewGroup.LayoutParams lp = rvOptions.getLayoutParams();
            if (lp != null) {
                int maxPx = Math.round(320f * context.getResources().getDisplayMetrics().density);
                lp.height = items.size() > 5 ? maxPx : android.view.ViewGroup.LayoutParams.WRAP_CONTENT;
                rvOptions.setLayoutParams(lp);
            }
            adapter.submitList(items, sharedViewModel.getCurrentSelectedPortfolioIdValue(), realPortfolioCount);
        };

        btnCreate.setOnClickListener(v ->
                showNameDialog(context, "Tạo danh mục mới", "", "", (name, desc) ->
                        sharedViewModel.createPortfolio(name, desc, (ok, msg) -> {
                            if (!AuthPasswordDialogs.isContextValid(context)) return;
                            if (msg != null && !msg.isEmpty()) {
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show();
                            }
                            if (ok && dialog.isShowing()) dialog.dismiss();
                        })
                )
        );

        refreshListHolder[0].run();
        dialog.show();
    }

    private interface OnNameSubmitted {
        void onSubmit(@NonNull String name, @NonNull String description);
    }

    private static void showNameDialog(@NonNull Context context,
                                       @NonNull String title,
                                       @Nullable String initialName,
                                       @Nullable String initialDesc,
                                       @NonNull OnNameSubmitted callback) {
        float density = context.getResources().getDisplayMetrics().density;
        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.VERTICAL);
        int padH = (int) (20 * density);
        int padV = (int) (12 * density);
        container.setPadding(padH, padV, padH, padV / 2);

        EditText etName = new EditText(context);
        etName.setHint("Tên danh mục (vd: Hold dài hạn, Lướt sóng...)");
        etName.setSingleLine(true);
        etName.setBackgroundResource(R.drawable.bg_input_field);
        etName.setPadding((int) (14 * density), (int) (12 * density), (int) (14 * density), (int) (12 * density));
        if (initialName != null) {
            etName.setText(initialName);
            etName.setSelection(initialName.length());
        }
        container.addView(etName);

        EditText etDesc = new EditText(context);
        etDesc.setHint("Mô tả ngắn (tùy chọn)");
        etDesc.setSingleLine(true);
        etDesc.setBackgroundResource(R.drawable.bg_input_field);
        etDesc.setPadding((int) (14 * density), (int) (12 * density), (int) (14 * density), (int) (12 * density));
        LinearLayout.LayoutParams lpDesc = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpDesc.topMargin = (int) (10 * density);
        etDesc.setLayoutParams(lpDesc);
        if (initialDesc != null) etDesc.setText(initialDesc);
        container.addView(etDesc);

        new AlertDialog.Builder(context)
                .setTitle(title)
                .setView(container)
                .setNegativeButton("Hủy", null)
                .setPositiveButton("Lưu", (d, which) -> {
                    String name = etName.getText().toString().trim();
                    String desc = etDesc.getText().toString().trim();
                    if (name.isEmpty()) {
                        Toast.makeText(context, "Vui lòng nhập tên danh mục", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    callback.onSubmit(name, desc);
                })
                .show();
    }

    private interface OnSelectListener {
        void onSelect(long portfolioId);
    }

    private interface OnPortfolioAction {
        void onAction(@NonNull Portfolio portfolio);
    }

    private static class OptionAdapter extends RecyclerView.Adapter<OptionAdapter.VH> {
        private final SharedViewModel sharedViewModel;
        private final boolean privacyHidden;
        private final OnSelectListener selectListener;
        private final OnPortfolioAction renameListener;
        private final OnPortfolioAction deleteListener;

        private List<Portfolio> items = new ArrayList<>();
        private long selectedId = Portfolio.ALL_PORTFOLIOS_ID;
        private int realPortfolioCount = 1;

        OptionAdapter(SharedViewModel sharedViewModel,
                      boolean privacyHidden,
                      OnSelectListener selectListener,
                      OnPortfolioAction renameListener,
                      OnPortfolioAction deleteListener) {
            this.sharedViewModel = sharedViewModel;
            this.privacyHidden = privacyHidden;
            this.selectListener = selectListener;
            this.renameListener = renameListener;
            this.deleteListener = deleteListener;
        }

        void submitList(List<Portfolio> list, long selectedId, int realPortfolioCount) {
            this.items = list != null ? list : new ArrayList<>();
            this.selectedId = selectedId;
            this.realPortfolioCount = realPortfolioCount;
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_portfolio_option, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH holder, int position) {
            Portfolio item = items.get(position);
            boolean isAll = item.getId() == Portfolio.ALL_PORTFOLIOS_ID;
            boolean isSelected = item.getId() == selectedId;

            holder.tvName.setText(item.getName());
            holder.tvActiveBadge.setVisibility(isSelected ? View.VISIBLE : View.GONE);

            int coinCount = sharedViewModel.getHoldingCountForPortfolio(item.getId());
            double totalVal = sharedViewModel.getTotalValueForPortfolio(item.getId());
            String valStr = privacyHidden ? "••••" : PortfolioAdapter.formatMoney(totalVal);
            holder.tvSub.setText(coinCount + " tài sản  ·  " + valStr);

            holder.btnRename.setVisibility(isAll ? View.GONE : View.VISIBLE);
            holder.btnDelete.setVisibility(!isAll && realPortfolioCount > 1 ? View.VISIBLE : View.GONE);

            holder.itemView.setOnClickListener(v -> selectListener.onSelect(item.getId()));
            holder.btnRename.setOnClickListener(v -> renameListener.onAction(item));
            holder.btnDelete.setOnClickListener(v -> deleteListener.onAction(item));
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        static class VH extends RecyclerView.ViewHolder {
            TextView tvName, tvActiveBadge, tvSub;
            ImageView btnRename, btnDelete;

            VH(@NonNull View itemView) {
                super(itemView);
                tvName = itemView.findViewById(R.id.tvOptionPortfolioName);
                tvActiveBadge = itemView.findViewById(R.id.tvOptionActiveBadge);
                tvSub = itemView.findViewById(R.id.tvOptionPortfolioSub);
                btnRename = itemView.findViewById(R.id.btnOptionRename);
                btnDelete = itemView.findViewById(R.id.btnOptionDelete);
            }
        }
    }
}
