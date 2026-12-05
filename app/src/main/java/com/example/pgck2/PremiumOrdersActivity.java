package com.example.pgck2;

import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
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

public class PremiumOrdersActivity extends AppCompatActivity {
    private static final Locale VIETNAMESE = Locale.forLanguageTag("vi-VN");
    private static final int MAX_INVOICES = 100;
    private static final int INK = 0xff141216;
    private static final int PAPER = 0xfffff4f6;
    private static final int MUTED = 0xffcabdc4;

    private final FirebaseFirestore database = FirebaseFirestore.getInstance();
    private LinearLayout cards;
    private TextView state;
    private MaterialButton reload;
    private int request;

    @Override protected void onCreate(Bundle savedState) {
        super.onCreate(savedState);

        LinearLayout screen = column();
        screen.setBackgroundColor(INK);
        setContentView(screen);
        CinemaStyle.applyInsets(screen);

        LinearLayout toolbar = new LinearLayout(this);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.setPadding(dp(16), dp(12), dp(16), dp(8));
        screen.addView(toolbar, new LinearLayout.LayoutParams(-1, -2));

        MaterialButton back = button("Quay lại");
        toolbar.addView(back, new LinearLayout.LayoutParams(-2, -2));
        back.setOnClickListener(v -> finish());

        reload = button("Làm mới");
        LinearLayout.LayoutParams reloadParams = new LinearLayout.LayoutParams(-2, -2);
        reloadParams.leftMargin = dp(8);
        toolbar.addView(reload, reloadParams);
        reload.setOnClickListener(v -> loadInvoices());

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        screen.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout body = column();
        body.setPadding(dp(16), dp(10), dp(16), dp(24));
        scroll.addView(body, new ScrollView.LayoutParams(-1, -2));

        TextView title = label("Hóa đơn Premium", 26, PAPER);
        title.setTypeface(null, Typeface.BOLD);
        body.addView(title);
        TextView subtitle = label("Giao dịch thử nghiệm · Stripe Sandbox", 14, MUTED);
        subtitle.setPadding(0, dp(4), 0, dp(14));
        body.addView(subtitle);

        state = label("", 14, MUTED);
        state.setPadding(0, dp(2), 0, dp(12));
        state.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        body.addView(state);
        cards = column();
        body.addView(cards, new LinearLayout.LayoutParams(-1, -2));
    }

    @Override protected void onResume() {
        super.onResume();
        loadInvoices();
    }

    @Override protected void onPause() {
        request++;
        super.onPause();
    }

    private void loadInvoices() {
        FirebaseUser admin = FirebaseAuth.getInstance().getCurrentUser();
        if (admin == null) { finish(); return; }

        int token = ++request;
        cards.removeAllViews();
        state.setText("Đang tải hóa đơn…");
        reload.setEnabled(false);

        SessionNavigation.loadRole(admin).addOnCompleteListener(task -> {
            if (!isCurrent(token, admin)) return;
            if (!task.isSuccessful()) {
                showLoadError("Chưa xác minh được quyền quản trị. Hãy thử làm mới.");
                return;
            }
            if (!SessionNavigation.isAdmin(task.getResult())) { finish(); return; }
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
        });
    }

    private void addInvoiceCard(DocumentSnapshot invoice, Map<String, List<TextView>> buyers) {
        MaterialCardView card = new MaterialCardView(this);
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

        View divider = new View(this);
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
        return token == request && !isFinishing() && !isDestroyed() && SessionNavigation.isCurrentUser(admin);
    }

    private LinearLayout column() {
        LinearLayout view = new LinearLayout(this);
        view.setOrientation(LinearLayout.VERTICAL);
        return view;
    }

    private TextView label(String text, int size, int color) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setLineSpacing(dp(2), 1f);
        return view;
    }

    private MaterialButton button(String title) {
        MaterialButton button = new MaterialButton(this);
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
