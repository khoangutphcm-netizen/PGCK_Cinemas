package com.example.pgck2;
import android.os.Bundle;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import com.google.firebase.auth.*;
import com.google.firebase.firestore.*;
import com.google.android.material.button.MaterialButton;
import okhttp3.*;
import org.json.JSONObject;
import java.io.IOException;

public class PremiumActivity extends AppCompatActivity {
 private static final int BACKGROUND = 0xff100e11;
 private static final int PANEL = 0xff1c181d;
 private static final int BORDER = 0xff42363f;
 private static final int TEXT = 0xfffff6f6;
 private static final int MUTED = 0xffd2c0c7;
 private static final int ACCENT = 0xfff36275;
 private static final int PURCHASE = 0xffc71536;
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
    private boolean yearlySelected;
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
        yearlySelected = state != null && state.getBoolean("premiumYearly");
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(BACKGROUND);
        LinearLayout root = column();
        root.setPadding(dp(20), dp(8), dp(20), dp(24));
        scroll.addView(root);
        setContentView(scroll);
        WindowInsetsControllerCompat bars = new WindowInsetsControllerCompat(getWindow(), scroll);
        bars.setAppearanceLightStatusBars(false);
        bars.setAppearanceLightNavigationBars(false);

        LinearLayout toolbar = new LinearLayout(this);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        root.addView(toolbar);
        ImageButton back = iconAction(androidx.appcompat.R.drawable.abc_ic_ab_back_material, "Quay lại");
        back.setOnClickListener(v -> finish());
        toolbar.addView(back, new LinearLayout.LayoutParams(dp(48), dp(48)));
        TextView brand = text("PCGK Cinema", 17, TEXT, true);
        toolbar.addView(brand, new LinearLayout.LayoutParams(0, -2, 1));
        addPremiumHero(root);

        returnNotice = text("Đã quay lại từ Stripe Checkout", 14, ACCENT, true);
        addBelow(root, returnNotice, 14);
        returnNotice.setVisibility(View.GONE);
        showReturnNotice(getIntent());

        LinearLayout membership = column();
        membership.setPadding(dp(16), dp(13), dp(16), dp(13));
        membership.setBackground(surface(PANEL, BORDER, 14));
        addBelow(root, membership, 16);
        statusTitle = text("Đang kiểm tra gói…", 17, TEXT, true);
        statusTitle.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        membership.addView(statusTitle);
        if (user.getEmail() != null) addBelow(membership, text(user.getEmail(), 13, MUTED, false), 3);
        status = text("", 14, MUTED, false);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        addBelow(membership, status, 7);
        status.setVisibility(View.GONE);
        body = column();
        addBelow(root, body, 18);
        MaterialButton refresh = actionButton("Cập nhật trạng thái gói", false);
        refresh.setOnClickListener(v -> { if (!busy) refresh(); });
        addBelow(root, refresh, 12);
        CinemaStyle.applyInsets(scroll);
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putBoolean("premiumYearly", yearlySelected);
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
        showPlans(true);
    }

    private void setStatus(String message) {
        status.setText(message);
        status.setVisibility(message.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void addPremiumHero(LinearLayout root) {
        FrameLayout hero = new FrameLayout(this);
        hero.setMinimumHeight(dp(196));
        hero.setBackground(surface(PANEL, 0, 16));
        hero.setClipToOutline(true);
        addBelow(root, hero, 6);

        ImageView artwork = new ImageView(this);
        artwork.setImageResource(R.drawable.welcome_poster_collage);
        artwork.setScaleType(ImageView.ScaleType.CENTER_CROP);
        artwork.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        artwork.setForeground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xff100e11, 0xe2100e11, 0x25100e11}));
        hero.addView(artwork, new FrameLayout.LayoutParams(-1, dp(196), Gravity.BOTTOM));

        LinearLayout introduction = column();
        introduction.setPadding(dp(19), dp(22), dp(19), dp(23));
        hero.addView(introduction, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        TextView title = text("Premium", 39, TEXT, true);
        title.setLetterSpacing(-0.025f);
        ViewCompat.setAccessibilityHeading(title, true);
        introduction.addView(title);
        TextView benefit = text("Mở khóa phim và tập dành riêng cho thành viên.", 15, TEXT, false);
        benefit.setMaxWidth(dp(215));
        LinearLayout.LayoutParams benefitPosition = new LinearLayout.LayoutParams(-2, -2);
        benefitPosition.topMargin = dp(5);
        introduction.addView(benefit, benefitPosition);
    }

    private void showPlans(boolean paymentLinks) {
        TextView heading = text("Chọn gói Premium", 21, TEXT, true);
        ViewCompat.setAccessibilityHeading(heading, true);
        body.addView(heading);

        RadioGroup choices = new RadioGroup(this);
        choices.setOrientation(LinearLayout.VERTICAL);
        addBelow(body, choices, 11);
        RadioButton month = planChoice("Gói 1 tháng", "Gia hạn mỗi tháng");
        RadioButton year = planChoice("Gói 1 năm", "Gia hạn mỗi năm");
        choices.addView(month, new RadioGroup.LayoutParams(-1, -2));
        RadioGroup.LayoutParams annual = new RadioGroup.LayoutParams(-1, -2);
        annual.topMargin = dp(7);
        choices.addView(year, annual);

        MaterialButton purchase = actionButton("", true);
        addBelow(body, purchase, 12);
        addBelow(body, text("Stripe Sandbox · Xem giá và xác nhận tại Checkout.", 13, MUTED, false), 5);
        choices.setOnCheckedChangeListener((group, checkedId) -> {
            yearlySelected = checkedId == year.getId();
            month.setBackground(planSurface(!yearlySelected));
            year.setBackground(planSurface(yearlySelected));
            purchase.setText(yearlySelected ? "Đăng ký gói năm" : "Đăng ký gói tháng");
        });
        choices.check(yearlySelected ? year.getId() : month.getId());
        purchase.setOnClickListener(v -> {
            if (busy || refreshing) return;
            if (paymentLinks) {
                openPaymentLink(yearlySelected ? R.string.stripe_sandbox_year_link : R.string.stripe_sandbox_month_link);
            } else {
                checkout(yearlySelected ? "year" : "month");
            }
        });
    }

    private RadioButton planChoice(String title, String cycle) {
        RadioButton option = new androidx.appcompat.widget.AppCompatRadioButton(this);
        option.setId(View.generateViewId());
        option.setTextSize(16);
        option.setTextColor(TEXT);
        option.setMinHeight(dp(61));
        option.setPadding(dp(14), dp(8), dp(13), dp(8));
        option.setCompoundDrawablePadding(dp(9));
        option.setButtonTintList(new ColorStateList(
                new int[][]{new int[]{android.R.attr.state_checked}, new int[]{}},
                new int[]{ACCENT, MUTED}));
        SpannableString label = new SpannableString(title + "\n" + cycle);
        label.setSpan(new android.text.style.StyleSpan(Typeface.BOLD), 0, title.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        label.setSpan(new ForegroundColorSpan(MUTED), title.length() + 1, label.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        label.setSpan(new RelativeSizeSpan(13f / 16f), title.length() + 1, label.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        option.setText(label);
        return option;
    }

    private RippleDrawable planSurface(boolean selected) {
        return new RippleDrawable(ColorStateList.valueOf(0x2cffffff),
                surface(selected ? 0xff321d27 : PANEL, selected ? ACCENT : BORDER, 12), null);
    }

    private void openPaymentLink(int linkResource) {
        if (!sameAccount()) { finish(); return; }
        Uri link = Uri.parse(getString(linkResource));
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, link));
            getPreferences(MODE_PRIVATE).edit().putString(uid + "_stripe_link_plan",
                    linkResource == R.string.stripe_sandbox_month_link ? "month" : "year").apply();
        } catch (android.content.ActivityNotFoundException e) {
            setStatus("Thiết bị chưa có trình duyệt để mở Stripe.");
        }
    }

    private void button(LinearLayout parent, String label, Runnable action) {
        MaterialButton b = actionButton(label, true);
        addBelow(parent, b, 12);
        b.setOnClickListener(v -> { if (!busy && (!refreshing || parent != body)) action.run(); });
    }

    private MaterialButton actionButton(String label, boolean primary) {
        MaterialButton button = new MaterialButton(this, null,
                primary ? com.google.android.material.R.attr.materialButtonStyle
                        : com.google.android.material.R.attr.materialButtonOutlinedStyle);
        button.setText(label);
        button.setAllCaps(false);
        button.setTextColor(TEXT);
        button.setTextSize(15);
        button.setTypeface(null, Typeface.BOLD);
        button.setMinHeight(dp(primary ? 52 : 48));
        button.setCornerRadius(dp(10));
        button.setBackgroundTintList(ColorStateList.valueOf(primary ? PURCHASE : BACKGROUND));
        button.setStrokeWidth(primary ? 0 : dp(1));
        button.setStrokeColor(ColorStateList.valueOf(BORDER));
        button.setRippleColor(ColorStateList.valueOf(0x35ffffff));
        return button;
    }

    private ImageButton iconAction(int icon, String label) {
        ImageButton button = new ImageButton(this);
        button.setImageResource(icon);
        button.setImageTintList(ColorStateList.valueOf(TEXT));
        button.setContentDescription(label);
        android.util.TypedValue background = new android.util.TypedValue();
        if (getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, background, true)) {
            button.setBackgroundResource(background.resourceId);
        }
        return button;
    }

    private GradientDrawable surface(int color, int stroke, int radius) {
        GradientDrawable surface = new GradientDrawable();
        surface.setColor(color);
        surface.setCornerRadius(dp(radius));
        if (stroke != 0) surface.setStroke(dp(1), stroke);
        return surface;
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        if (bold) view.setTypeface(null, Typeface.BOLD);
        return view;
    }

    private void addBelow(LinearLayout parent, View view, int margin) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(margin);
        parent.addView(view, params);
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
            setStatus("");
        }
        PremiumAccess.membership(uid).addOnSuccessListener(doc -> {
            refreshing = false;
            if (!sameAccount()) return;
            body.removeAllViews();
            if (PremiumAccess.active(doc)) {
                getPreferences(MODE_PRIVATE).edit().remove(uid + "_stripe_pending")
                        .remove(uid + "_stripe_link_plan").apply();
                showActivePlan(doc);
                return;
            }
            statusTitle.setText(doc.getTimestamp("paidThrough") != null ? "Gói Premium đã hết hạn" : "Chưa có Premium");
            if (usesPaymentLinks()) {
                String plan = getPreferences(MODE_PRIVATE).getString(uid + "_stripe_link_plan", null);
                setStatus(plan == null ? "Kết quả thanh toán thử được xem trên Stripe. Bản này chưa đồng bộ giao dịch thử vào tài khoản."
                        : ("year".equals(plan) ? "Đã mở Stripe cho gói năm." : "Đã mở Stripe cho gói tháng.")
                        + "\nNếu Stripe đã báo thành công, giao dịch thử đã được ghi ở Stripe. Bản này chưa đồng bộ kết quả vào tài khoản.");
                showPaymentLinks();
            } else {
                boolean pending = getPreferences(MODE_PRIVATE).getBoolean(uid + "_stripe_pending", false);
                setStatus(pending ? (retriesLeft > 0 ? "Đang chờ xác nhận từ Stripe. App sẽ tự kiểm tra lại."
                        : "Chưa nhận được xác nhận từ Stripe. Hãy bấm Cập nhật trạng thái gói sau ít giây.")
                        : "");
                if (pending && retriesLeft > 0) {
                    retriesLeft--;
                    refreshHandler.postDelayed(retryMembership, 4000);
                }
                showPlans(false);
            }
        }).addOnFailureListener(e -> {
            refreshing = false;
            if (!sameAccount()) return;
            body.removeAllViews();
            boolean denied = e instanceof FirebaseFirestoreException
                    && ((FirebaseFirestoreException) e).getCode() == FirebaseFirestoreException.Code.PERMISSION_DENIED;
            android.util.Log.w("PremiumActivity", "Could not load the account entitlement", e);
            statusTitle.setText("Chưa kiểm tra được gói");
            setStatus(denied ? "Firebase chưa cho phép đọc gói của tài khoản. Cần cập nhật Firestore Rules."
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
        setStatus(label + "\nCó hiệu lực đến " + expires
                + (verified ? "\nThanh toán thử nghiệm qua Stripe Sandbox" : ""));
        addPlaybackReturn();

        String id = doc.getString("subscriptionId");
        if (id == null || !verified || usesPaymentLinks()) return;
        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        addBelow(body, header, 8);
        TextView heading = text("Quản lý gói", 21, TEXT, true);
        ViewCompat.setAccessibilityHeading(heading, true);
        header.addView(heading, new LinearLayout.LayoutParams(0, -2, 1));
        ImageButton more = iconAction(R.drawable.ic_premium_more, "Tùy chọn hủy gói thử nghiệm");
        header.addView(more, new LinearLayout.LayoutParams(dp(48), dp(48)));
        more.setOnClickListener(v -> {
            if (busy) return;
            PopupMenu menu = new PopupMenu(this, more);
            menu.getMenu().add("Hủy ngay · Sandbox").setOnMenuItemClickListener(item -> {
                if (!busy) confirmCancellation(id, true, expires);
                return true;
            });
            menu.show();
        });

        LinearLayout renewal = column();
        renewal.setPadding(dp(15), dp(11), dp(15), dp(14));
        renewal.setBackground(surface(PANEL, BORDER, 14));
        addBelow(body, renewal, 2);
        if (scheduled) {
            renewal.addView(text("Đã tắt tự gia hạn", 16, TEXT, true));
            addBelow(renewal, text("Bạn vẫn xem được Premium đến " + expires + ".", 14, MUTED, false), 5);
        } else {
            MaterialButton stop = actionButton("Tắt tự gia hạn", false);
            renewal.addView(stop, new LinearLayout.LayoutParams(-1, -2));
            stop.setOnClickListener(v -> { if (!busy) confirmCancellation(id, false, expires); });
            addBelow(renewal, text("Chỉ dừng gia hạn ở kỳ tới. Gói hiện tại vẫn có hiệu lực đến "
                    + expires + ".", 14, MUTED, false), 6);
        }
    }

    private void confirmCancellation(String id, boolean immediately, CharSequence expires) {
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle(immediately ? "Bạn có chắc muốn hủy gói ngay?"
                        : "Bạn có chắc muốn tắt tự gia hạn?")
                .setMessage(immediately ? "Quyền xem Premium sẽ kết thúc ngay khi Stripe xác nhận hủy gói thử nghiệm."
                        : "Bạn vẫn xem được Premium đến " + expires + ". Gói sẽ hết hạn sau thời điểm đó.")
                .setNegativeButton("Quay lại", null)
                .setPositiveButton(immediately ? "Hủy ngay" : "Tắt tự gia hạn", (dialog, which) -> {
                    if (!busy) cancelPlan(id, immediately);
                }).show();
    }

    private void cancelPlan(String id, boolean immediately) {
        if (!sameAccount()) { finish(); return; }
        busy = true;
        setStatus("Đang cập nhật gói trên Stripe…");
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
        setStatus("Đang mở Stripe Checkout…");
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
            Request request = new Request.Builder()
                    .url(BackendEndpoint.url(this, function))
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
            setStatus("Thiết bị chưa có trình duyệt để mở Stripe Checkout.");
        }
    }

    private void checkoutFailed(String message) {
        busy = false;
        if (sameAccount()) setStatus(message);
    }
}
