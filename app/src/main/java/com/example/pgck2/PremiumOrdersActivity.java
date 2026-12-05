package com.example.pgck2;

import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.Source;
import java.util.Locale;

public class PremiumOrdersActivity extends AppCompatActivity {
    private TextView result;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(32, 40, 32, 24);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(body);
        setContentView(scroll);
        AuthScreen.label(body, "Hóa đơn Stripe Sandbox", 23, -1);
        AuthScreen.label(body, "Chỉ có giao dịch thử nghiệm", 14, 0xffd0c7d7);
        Button back = new Button(this);
        back.setText("‹ Quay lại");
        body.addView(back);
        back.setOnClickListener(v -> finish());
        result = AuthScreen.label(body, "", 15, -1);
        CinemaStyle.apply(this);
    }

    @Override protected void onResume() {
        super.onResume();
        result.setText("Đang tải…");
        if (FirebaseAuth.getInstance().getCurrentUser() == null) { finish(); return; }
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        String uid = FirebaseAuth.getInstance().getCurrentUser().getUid();
        db.collection("users").document(uid).get(Source.SERVER).addOnSuccessListener(profile -> {
            if (isFinishing() || isDestroyed()) return;
            if (!"admin".equals(profile.getString("role"))) { finish(); return; }
            db.collection("stripeInvoices").orderBy("paidAt", Query.Direction.DESCENDING)
                    .limit(100).get(Source.SERVER).addOnSuccessListener(invoices -> {
                if (isFinishing() || isDestroyed()) return;
                StringBuilder rows = new StringBuilder("Hóa đơn gần nhất: ").append(invoices.size()).append("\n\n");
                for (var invoice : invoices) {
                    String currency = invoice.getString("currency");
                    Long amount = invoice.getLong("amount");
                    String value = amount == null || currency == null ? "—" :
                            "vnd".equals(currency) ? String.format(Locale.ROOT, "%,d VND", amount)
                            : amount + " (đơn vị nhỏ nhất của " + currency.toUpperCase(Locale.ROOT) + ")";
                    rows.append(invoice.getId()).append("\n")
                            .append("month".equals(invoice.getString("plan")) ? "Gói tháng" : "Gói năm")
                            .append(" · ").append(value).append("\n")
                            .append("UID: ").append(invoice.getString("uid")).append("\n\n");
                }
                result.setText(rows);
            }).addOnFailureListener(e -> result.setText("Chưa tải được hóa đơn. Kiểm tra kết nối và Firestore Rules."));
        }).addOnFailureListener(e -> result.setText("Chưa xác minh được quyền admin."));
    }
}
