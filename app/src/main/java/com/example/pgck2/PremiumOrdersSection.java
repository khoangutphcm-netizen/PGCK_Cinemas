package com.example.pgck2;

import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.Source;

import java.text.DateFormat;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BooleanSupplier;

final class PremiumOrdersSection extends LinearLayout {
    private final BooleanSupplier canView;
    private static final Locale VIETNAMESE = Locale.forLanguageTag("vi-VN");
    private static final int MAX_INVOICES = 100;
    private static final int PAPER = 0xfffff4f6;
    private static final int MUTED = 0xffcabdc4;

    private final FirebaseFirestore database = FirebaseFirestore.getInstance();
    private LinearLayout cards;
    private TextView state;
    private MaterialButton reload;
    private int request;

    PremiumOrdersSection(AppCompatActivity activity, BooleanSupplier canView) {
        super(activity);
        this.canView = canView;
        setOrientation(VERTICAL);
        setPadding(0, dp(8), 0, dp(20));

        LinearLayout toolbar = new LinearLayout(activity);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        addView(toolbar);
        TextView title = label("Đơn Premium", 23, PAPER);
        title.setTypeface(null, Typeface.BOLD);
        androidx.core.view.ViewCompat.setAccessibilityHeading(title, true);
        toolbar.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        reload = button("Làm mới");
        toolbar.addView(reload);
        reload.setOnClickListener(v -> loadInvoices());

        TextView subtitle = label("Giao dịch thử nghiệm qua Stripe Sandbox", 14, MUTED);
        subtitle.setPadding(0, dp(4), 0, dp(13));
        addView(subtitle);
        state = label("", 14, MUTED);
        state.setPadding(0, 0, 0, dp(12));
        state.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        addView(state);
        cards = column();
        addView(cards);
    }

    void start() {
        loadInvoices();
    }

    void stop() {
        request++;
    }

    private void loadInvoices() {
        FirebaseUser admin = FirebaseAuth.getInstance().getCurrentUser();
        if (admin == null || !canView.getAsBoolean()) return;
        int token = ++request;
        cards.removeAllViews();
        state.setText("Đang tải hóa đơn…");
        reload.setEnabled(false);
        database.collection("stripeInvoices").orderBy("paidAt", Query.Direction.DESCENDING)
                .limit(MAX_INVOICES).get(Source.SERVER).addOnCompleteListener(result -> {
                    if (!isCurrent(token, admin)) return;
                    if (!result.isSuccessful()) {
                        showLoadError("Chưa tải được hóa đơn. Kiểm tra kết nối rồi thử lại.");
                        return;
                    }

                    List<DocumentSnapshot> invoices = result.getResult().getDocuments();
                    reload.setEnabled(true);
                    state.setText(invoices.isEmpty() ? "Chưa có hóa đơn Stripe thử nghiệm."
                            : invoices.size() + " hóa đơn gần nhất");
                    Map<String, List<TextView>> buyers = new LinkedHashMap<>();
                    for (DocumentSnapshot invoice : invoices) addInvoiceCard(invoice, buyers);
                    loadBuyers(buyers, token, admin);
                });
    }

    private void addInvoiceCard(DocumentSnapshot invoice, Map<String, List<TextView>> buyers) {
        MaterialCardView card = new MaterialCardView(getContext());
        card.setCardBackgroundColor(0xff231a22);
        card.setRadius(dp(16));
        card.setCardElevation(0);
        card.setStrokeWidth(dp(1));
        card.setStrokeColor(0xff614454);
        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(-1, -2);
        cardParams.bottomMargin = dp(12);
        cards.addView(card, cardParams);

        LinearLayout content = column();
        content.setPadding(dp(16), dp(14), dp(16), dp(16));
        card.addView(content, new android.widget.FrameLayout.LayoutParams(-1, -2));

        String plan = invoice.getString("plan");
        TextView planLabel = label("month".equals(plan) ? "Gói tháng"
                : "year".equals(plan) ? "Gói năm" : "Gói Premium", 14, 0xffffb0be);
        content.addView(planLabel);

        TextView amount = label(formatAmount(invoice.getLong("amount"), invoice.getString("currency")), 23, PAPER);
        amount.setTypeface(null, Typeface.BOLD);
        content.addView(amount);

        Timestamp paidAt = invoice.getTimestamp("paidAt");
        String date = paidAt == null ? "Chưa có thời gian thanh toán"
                : DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, VIETNAMESE).format(paidAt.toDate());
        content.addView(label(date, 13, MUTED));

        View divider = new View(getContext());
        divider.setBackgroundColor(0xff523c48);
        LinearLayout.LayoutParams dividerParams = new LinearLayout.LayoutParams(-1, dp(1));
        dividerParams.topMargin = dp(12);
        dividerParams.bottomMargin = dp(12);
        content.addView(divider, dividerParams);

        String uid = invoice.getString("uid");
        boolean hasUid = uid != null && !uid.isEmpty();
        TextView buyer = label(hasUid ? "Người mua · Đang tải hồ sơ…" : "Người mua · Chưa có tài khoản liên kết",
                15, PAPER);
        buyer.setTypeface(null, Typeface.BOLD);
        buyer.setTextIsSelectable(true);
        content.addView(buyer);
        if (hasUid) {
            buyers.computeIfAbsent(uid, key -> new ArrayList<>()).add(buyer);
            addIdentifier(content, "UID", uid);
        }
        addIdentifier(content, "Mã hóa đơn", invoice.getId());
    }

    private void loadBuyers(Map<String, List<TextView>> buyers, int token, FirebaseUser admin) {
        buyers.forEach((uid, fields) -> {
            if (uid.contains("/")) {
                fields.forEach(field -> field.setText("Người mua · UID không hợp lệ"));
                return;
            }
            database.collection("users").document(uid).get(Source.SERVER).addOnCompleteListener(result -> {
                if (!isCurrent(token, admin)) return;
                String details;
                if (!result.isSuccessful()) {
                    details = "Chưa tải được hồ sơ";
                } else if (!result.getResult().exists()) {
                    details = "Không tìm thấy hồ sơ";
                } else {
                    String name = result.getResult().getString("displayName");
                    String email = result.getResult().getString("email");
                    String identity = name == null ? "" : name.trim();
                    String address = email == null ? "" : email.trim();
                    if (identity.isEmpty()) identity = address;
                    else if (!address.isEmpty() && !address.equalsIgnoreCase(identity)) identity += "\n" + address;
                    details = identity.isEmpty() ? "Hồ sơ chưa có tên hoặc email" : identity;
                }
                String buyer = "Người mua · " + details;
                fields.forEach(field -> field.setText(buyer));
            });
        });
    }

    private void addIdentifier(LinearLayout parent, String title, String value) {
        TextView identifier = label(title + " · " + value, 12, MUTED);
        identifier.setPadding(0, dp(4), 0, 0);
        identifier.setTextIsSelectable(true);
        parent.addView(identifier);
    }

    private String formatAmount(Long amount, String currency) {
        if (amount == null || currency == null) return "Chưa có số tiền";
        String value = NumberFormat.getIntegerInstance(VIETNAMESE).format(amount);
        if ("vnd".equalsIgnoreCase(currency)) return value + " ₫";
        return value + " " + currency.toUpperCase(Locale.ROOT) + " (đơn vị nhỏ nhất)";
    }

    private void showLoadError(String message) {
        state.setText(message);
        reload.setEnabled(true);
    }

    private boolean isCurrent(int token, FirebaseUser admin) {
        return token == request && canView.getAsBoolean() && SessionNavigation.isCurrentUser(admin);
    }

    private LinearLayout column() {
        LinearLayout view = new LinearLayout(getContext());
        view.setOrientation(LinearLayout.VERTICAL);
        return view;
    }

    private TextView label(String text, int size, int color) {
        TextView view = new TextView(getContext());
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setLineSpacing(dp(2), 1f);
        return view;
    }

    private MaterialButton button(String title) {
        MaterialButton button = new MaterialButton(getContext());
        button.setText(title);
        button.setAllCaps(false);
        button.setTextColor(PAPER);
        button.setMinHeight(dp(48));
        button.setCornerRadius(dp(12));
        button.setBackgroundTintList(ColorStateList.valueOf(0xff593044));
        return button;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
