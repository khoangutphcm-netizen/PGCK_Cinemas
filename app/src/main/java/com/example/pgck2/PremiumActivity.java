package com.example.pgck2;
import android.os.Bundle;
import android.content.Intent;
import android.net.Uri;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import com.google.firebase.auth.*;
import com.google.firebase.firestore.*;
import com.google.android.material.button.MaterialButton;
import okhttp3.*;
import org.json.JSONObject;
import java.io.IOException;

public class PremiumActivity extends AppCompatActivity {
 static final String MOVIE_ID = "premium_movie_id";
 static final String EPISODE_NUMBER = "premium_episode_number";
 private static final String RETURN_TO_PREMIUM = "return_to_premium_after_auth";

 static Intent authIntent(android.content.Context context, Class<?> screen, Intent source) {
     Intent target = new Intent(context, screen);
     if (source != null && (context instanceof PremiumActivity
             || source.getBooleanExtra(RETURN_TO_PREMIUM, false))) {
         target.putExtra(RETURN_TO_PREMIUM, true);
         copyDestination(source, target);
     }
     return target;
 }

 static boolean hasAuthReturn(Intent source) {
     return source != null && source.getBooleanExtra(RETURN_TO_PREMIUM, false);
 }

 static Intent afterAuth(android.content.Context context, Intent source) {
     Intent target = new Intent(context, PremiumActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
     copyDestination(source, target);
     return target;
 }

 private static void copyDestination(Intent source, Intent target) {
     target.putExtra(MOVIE_ID, source.getStringExtra(MOVIE_ID));
     target.putExtra(EPISODE_NUMBER, source.getIntExtra(EPISODE_NUMBER, 0));
     target.setData(source.getData());
 }

 private void addPlaybackReturn() {
     String id = getIntent().getStringExtra(MOVIE_ID);
     int number = getIntent().getIntExtra(EPISODE_NUMBER, 0);
     if (id == null || id.isEmpty() || id.contains("/") || number < 1) return;
     button(body, "Xem tập " + number, () -> {
         busy = true;
         db.collection("videos").document(id).get(Source.SERVER).addOnCompleteListener(task -> {
             busy = false;
             if (isFinishing() || isDestroyed()) return;
             if (!task.isSuccessful()) {
                 Toast.makeText(this, "Chưa tải được phim. Hãy thử lại.", Toast.LENGTH_LONG).show();
                 return;
             }
             DocumentSnapshot doc = task.getResult();
             Video video = doc.exists() ? doc.toObject(Video.class) : null;
             if (video != null) {
                 video.setId(id);
                 for (Episode episode : video.getEpisodes()) {
                     if (episode != null && episode.getEpisodeNumber() == number
                             && episode.getVideoUrl() != null && !episode.getVideoUrl().trim().isEmpty()) {
                         startActivity(PlaybackIntents.episode(this, video, episode));
                         finish();
                         return;
                     }
                 }
             }
             Toast.makeText(this, "Tập này không còn khả dụng. Bạn vẫn có thể xem phim Premium khác.", Toast.LENGTH_LONG).show();
         });
     });
 }
    private final FirebaseFirestore db = FirebaseFirestore.getInstance();
    private final OkHttpClient http = new OkHttpClient.Builder()
            .readTimeout(90, java.util.concurrent.TimeUnit.SECONDS)
            .callTimeout(95, java.util.concurrent.TimeUnit.SECONDS)
            .followRedirects(false)
            .build();
    private LinearLayout body;
    private TextView statusTitle;
    private TextView status;
    private TextView returnNotice;
    private String uid;
    private boolean busy;
    private boolean refreshing;
    private int retriesLeft;
    private final android.os.Handler refreshHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable retryMembership = () -> {
        if (!busy && sameAccount()) refresh(false);
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            startActivity(authIntent(this, LoginActivity.class, getIntent()));
            finish();
            return;
        }
        uid = user.getUid();
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(24), dp(20), dp(16));
        root.setBackgroundColor(0xff121212);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(root);
        setContentView(scroll);
        AuthScreen.label(root, "PCGK Cinema Premium", 26, 0xffffbd66);
        AuthScreen.label(root, user.getEmail() == null ? "Tài khoản của bạn" : user.getEmail(), 14, 0xffd0c7d7);
        returnNotice = AuthScreen.label(root, "Đã quay lại từ trang Stripe", 14, 0xffffd698);
        returnNotice.setPadding(0, dp(10), 0, 0);
        returnNotice.setVisibility(android.view.View.GONE);
        showReturnNotice(getIntent());

        LinearLayout membership = new LinearLayout(this);
        membership.setOrientation(LinearLayout.VERTICAL);
        membership.setPadding(dp(16), dp(16), dp(16), dp(16));
        android.graphics.drawable.GradientDrawable surface = new android.graphics.drawable.GradientDrawable();
        surface.setColor(0xff261a1d);
        surface.setCornerRadius(dp(14));
        membership.setBackground(surface);
        LinearLayout.LayoutParams panel = new LinearLayout.LayoutParams(-1, -2);
        panel.topMargin = dp(18);
        panel.bottomMargin = dp(8);
        root.addView(membership, panel);
        statusTitle = AuthScreen.label(membership, "Đang kiểm tra gói…", 19, 0xffffd698);
        statusTitle.setTypeface(null, android.graphics.Typeface.BOLD);
        status = AuthScreen.label(membership, "", 14, 0xfff0e4e6);
        status.setAccessibilityLiveRegion(android.view.View.ACCESSIBILITY_LIVE_REGION_POLITE);
        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        root.addView(body);
        button(root, "Cập nhật trạng thái gói", this::refresh);
        button(root, "‹ Quay lại", this::finish);
        CinemaStyle.applyInsets(scroll);
    }

    @Override protected void onResume() {
        super.onResume();
        retriesLeft = 4;
        if (uid != null && !busy) refresh();
    }

    @Override protected void onPause() {
        retriesLeft = 0;
        refreshHandler.removeCallbacks(retryMembership);
        super.onPause();
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (showReturnNotice(intent) && uid != null && !busy) refresh();
    }

    private boolean showReturnNotice(Intent intent) {
        Uri uri = intent.getData();
        boolean returned = uri != null && "pcgkcinema".equals(uri.getScheme())
                && "premium".equals(uri.getHost()) && "/order/return".equals(uri.getPath());
        if (returned && returnNotice != null) returnNotice.setVisibility(android.view.View.VISIBLE);
        return returned;
    }

    private boolean usesPaymentLinks() {
        return !getResources().getBoolean(R.bool.stripe_local_demo)
                && getString(R.string.stripe_backend_url).isEmpty()
                && !getString(R.string.stripe_sandbox_month_link).isEmpty();
    }

    private void showPaymentLinks() {
        AuthScreen.label(body, "Thanh toán thử nghiệm qua Stripe", 14, 0xffd0c7d7);
        button(body, "Gói tháng · Mở Stripe", () -> openPaymentLink(R.string.stripe_sandbox_month_link));
        button(body, "Gói năm · Mở Stripe", () -> openPaymentLink(R.string.stripe_sandbox_year_link));
    }

    private void openPaymentLink(int linkResource) {
        if (!sameAccount()) { finish(); return; }
        Uri link = Uri.parse(getString(linkResource));
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, link));
            getPreferences(MODE_PRIVATE).edit().putString(uid + "_stripe_link_plan",
                    linkResource == R.string.stripe_sandbox_month_link ? "month" : "year").apply();
        } catch (android.content.ActivityNotFoundException e) {
            status.setText("Thiết bị chưa có trình duyệt để mở Stripe.");
        }
    }

    private void button(LinearLayout parent, String label, Runnable action) {
        MaterialButton b = new MaterialButton(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setMinHeight(dp(48));
        b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xff752f45));
        parent.addView(b, new LinearLayout.LayoutParams(-1, -2));
        b.setOnClickListener(v -> { if (!busy && (!refreshing || parent != body)) action.run(); });
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void refresh() {
        refresh(true);
    }

    private void refresh(boolean showLoading) {
        if (!sameAccount()) { finish(); return; }
        if (refreshing) return;
        refreshHandler.removeCallbacks(retryMembership);
        refreshing = true;
        if (showLoading) {
            body.removeAllViews();
            statusTitle.setText("Đang kiểm tra gói…");
            status.setText("");
        }
        PremiumAccess.membership(uid).addOnSuccessListener(doc -> {
            refreshing = false;
            if (!sameAccount()) return;
            body.removeAllViews();
            if (PremiumAccess.active(doc)) {
                getPreferences(MODE_PRIVATE).edit().remove(uid + "_stripe_pending")
                        .remove(uid + "_stripe_link_plan").apply();
                showActivePlan(doc);
                addPlaybackReturn();
                return;
            }
            statusTitle.setText(doc.getTimestamp("paidThrough") != null ? "Gói Premium đã hết hạn" : "Chưa có Premium");
            if (usesPaymentLinks()) {
                String plan = getPreferences(MODE_PRIVATE).getString(uid + "_stripe_link_plan", null);
                status.setText(plan == null ? "Kết quả thanh toán thử được xem trên Stripe. Bản này chưa đồng bộ giao dịch thử vào tài khoản."
                        : ("year".equals(plan) ? "Đã mở Stripe cho gói năm." : "Đã mở Stripe cho gói tháng.")
                        + "\nNếu Stripe đã báo thành công, giao dịch thử đã được ghi ở Stripe. Bản này chưa đồng bộ kết quả vào tài khoản.");
                showPaymentLinks();
            } else {
                boolean pending = getPreferences(MODE_PRIVATE).getBoolean(uid + "_stripe_pending", false);
                status.setText(pending ? (retriesLeft > 0 ? "Đang chờ xác nhận từ Stripe. App sẽ tự kiểm tra lại."
                        : "Chưa nhận được xác nhận từ Stripe. Hãy bấm Cập nhật trạng thái gói sau ít giây.")
                        : "Chọn gói tháng hoặc năm để thanh toán thử qua Stripe.");
                if (pending && retriesLeft > 0) {
                    retriesLeft--;
                    refreshHandler.postDelayed(retryMembership, 4000);
                }
                button(body, "Premium · 1 tháng", () -> checkout("month"));
                button(body, "Premium · 1 năm", () -> checkout("year"));
            }
        }).addOnFailureListener(e -> {
            refreshing = false;
            if (!sameAccount()) return;
            body.removeAllViews();
            boolean denied = e instanceof FirebaseFirestoreException
                    && ((FirebaseFirestoreException) e).getCode() == FirebaseFirestoreException.Code.PERMISSION_DENIED;
            android.util.Log.w("PremiumActivity", "Could not load the account entitlement", e);
            statusTitle.setText("Chưa kiểm tra được gói");
            status.setText(denied ? "Firebase chưa cho phép đọc gói của tài khoản. Cần cập nhật Firestore Rules."
                    : "Chưa kết nối được với Firebase. Kiểm tra mạng rồi bấm Cập nhật trạng thái gói.");
            if (usesPaymentLinks()) showPaymentLinks();
        });
    }

    private void showActivePlan(DocumentSnapshot doc) {
        boolean scheduled = Boolean.TRUE.equals(doc.getBoolean("cancelAtPeriodEnd"));
        CharSequence expires = android.text.format.DateFormat.format("dd/MM/yyyy HH:mm",
                doc.getTimestamp("paidThrough").toDate());
        String plan = doc.getString("plan");
        String label = "year".equals(plan) ? "Premium · 1 năm" : "Premium · 1 tháng";
        boolean verified = "stripe_sandbox".equals(doc.getString("environment"));
        statusTitle.setText("Premium đang hoạt động");
        status.setText(label + "\n" + (scheduled ? "Đã ngừng gia hạn. Xem đến " : "Có hiệu lực đến ") + expires
                + (verified ? "\nStripe đã xác nhận thanh toán thử nghiệm." : ""));

        String id = doc.getString("subscriptionId");
        if (id == null || !verified || usesPaymentLinks()) return;
        LinearLayout actions = new LinearLayout(this);
        actions.setGravity(android.view.Gravity.CENTER_VERTICAL);
        body.addView(actions);
        if (!scheduled) {
            MaterialButton stop = new MaterialButton(this,
                    null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
            stop.setAllCaps(false);
            stop.setText("Tắt tự gia hạn");
            actions.addView(stop, new LinearLayout.LayoutParams(0, -2, 1));
            stop.setOnClickListener(v -> {
                if (!busy) confirmCancellation(id, false);
            });
        } else {
            actions.addView(new android.view.View(this), new LinearLayout.LayoutParams(0, 1, 1));
        }
        TextView more = new TextView(this);
        more.setText("⋮");
        more.setTextSize(24);
        more.setTextColor(0xffd0c7d7);
        more.setGravity(android.view.Gravity.CENTER);
        more.setContentDescription("Tùy chọn Stripe Sandbox");
        int size = Math.round(48 * getResources().getDisplayMetrics().density);
        actions.addView(more, new LinearLayout.LayoutParams(size, size));
        more.setOnClickListener(v -> {
            if (busy) return;
            PopupMenu menu = new PopupMenu(this, more);
            menu.getMenu().add("Hủy ngay · Sandbox").setOnMenuItemClickListener(item -> {
                if (!busy) confirmCancellation(id, true);
                return true;
            });
            menu.show();
        });
    }

    private void confirmCancellation(String id, boolean immediately) {
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle(immediately ? "Hủy gói ngay?" : "Tắt tự gia hạn?")
                .setMessage(immediately ? "Quyền xem Premium kết thúc ngay. Thao tác này chỉ áp dụng cho gói thử nghiệm."
                        : "Bạn vẫn xem được Premium đến hết kỳ đã thanh toán. Stripe sẽ ngừng gia hạn.")
                .setNegativeButton("Quay lại", null)
                .setPositiveButton(immediately ? "Hủy ngay" : "Tắt tự gia hạn", (dialog, which) -> {
                    if (!busy) cancelPlan(id, immediately);
                }).show();
    }

    private void cancelPlan(String id, boolean immediately) {
        if (!sameAccount()) { finish(); return; }
        busy = true;
        status.setText("Đang cập nhật gói trên Stripe…");
        JSONObject payload = new JSONObject();
        try {
            payload.put("subscriptionId", id);
            payload.put("mode", immediately ? "now" : "period_end");
        } catch (org.json.JSONException e) {
            checkoutFailed("Chưa tạo được yêu cầu hủy.");
            return;
        }
        postStripe("stripeSandboxCancel", payload.toString(), response -> {
            busy = false;
            if (!sameAccount()) return;
            getPreferences(MODE_PRIVATE).edit().remove(uid + "_stripe_pending").apply();
            Toast.makeText(this, response.optBoolean("canceled") ? "Đã hủy gói thử nghiệm."
                    : "Đã tắt tự gia hạn.", Toast.LENGTH_SHORT).show();
            refresh();
        });
    }

    private boolean sameAccount() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        return !isFinishing() && !isDestroyed() && user != null && user.getUid().equals(uid);
    }

    private void checkout(String plan) {
        if (!sameAccount()) { finish(); return; }
        busy = true;
        status.setText("Đang mở Stripe Checkout…");
        postStripe("stripeSandboxCheckout", "{\"plan\":\"" + plan + "\"}", response -> {
            Uri uri = Uri.parse(response.optString("url"));
            if (!"https".equals(uri.getScheme()) || !"checkout.stripe.com".equals(uri.getHost())) {
                checkoutFailed("Chưa nhận được phiên Stripe hợp lệ.");
                return;
            }
            launchCheckout(uri);
        });
    }

    private void postStripe(String function, String payload, java.util.function.Consumer<JSONObject> success) {
        FirebaseAuth.getInstance().getCurrentUser().getIdToken(false).addOnCompleteListener(task -> {
            if (!sameAccount()) { busy = false; return; }
            if (!task.isSuccessful() || task.getResult().getToken() == null) {
                checkoutFailed("Chưa xác minh được tài khoản. Hãy đăng nhập lại.");
                return;
            }
            String projectId = com.google.firebase.FirebaseApp.getInstance().getOptions().getProjectId();
            String hostedUrl = getString(R.string.stripe_backend_url);
            String baseUrl = getResources().getBoolean(R.bool.stripe_local_demo)
                    ? "http://10.0.2.2:5001/" + projectId + "/us-central1/"
                    : hostedUrl.isEmpty() ? "https://us-central1-" + projectId + ".cloudfunctions.net/"
                            : hostedUrl + "/";
            Request request = new Request.Builder()
                    .url(baseUrl + function)
                    .header("Authorization", "Bearer " + task.getResult().getToken())
                    .post(RequestBody.create(payload, MediaType.get("application/json")))
                    .build();
            http.newCall(request).enqueue(new Callback() {
                @Override public void onFailure(Call call, IOException exception) {
                    runOnUiThread(() -> checkoutFailed("Chưa kết nối được với máy chủ Stripe Sandbox."));
                }

                @Override public void onResponse(Call call, Response response) {
                    try (Response result = response) {
                        JSONObject json = new JSONObject(result.body().string());
                        if (!result.isSuccessful()) {
                            String message = json.optString("message", "Stripe Sandbox chưa sẵn sàng.");
                            runOnUiThread(() -> checkoutFailed(message));
                            return;
                        }
                        runOnUiThread(() -> success.accept(json));
                    } catch (Exception e) {
                        runOnUiThread(() -> checkoutFailed("Chưa nhận được phản hồi hợp lệ từ Stripe Sandbox."));
                    }
                }
            });
        });
    }

    private void launchCheckout(Uri uri) {
        busy = false;
        if (!sameAccount()) return;
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, uri));
            getPreferences(MODE_PRIVATE).edit().putBoolean(uid + "_stripe_pending", true).apply();
        } catch (android.content.ActivityNotFoundException e) {
            status.setText("Thiết bị chưa có trình duyệt để mở Stripe Checkout.");
        }
    }

    private void checkoutFailed(String message) {
        busy = false;
        if (sameAccount()) status.setText(message);
    }
}
