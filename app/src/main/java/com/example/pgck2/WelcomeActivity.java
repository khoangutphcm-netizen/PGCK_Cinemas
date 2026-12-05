package com.example.pgck2;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.button.MaterialButton;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

public class WelcomeActivity extends AppCompatActivity {
    private static final int INK = 0xff120f13;
    private static final int PAPER = 0xfffff4f4;
    private static final int MUTED = 0xffe6ccd0;
    private static final int RED = 0xffc21b37;

    private LinearLayout accountActions;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        FrameLayout screen = new FrameLayout(this);
        screen.setBackgroundColor(INK);

        ImageView collage = new ImageView(this);
        collage.setImageResource(R.drawable.welcome_poster_collage);
        collage.setScaleType(ImageView.ScaleType.CENTER_CROP);
        collage.setImportantForAccessibility(ImageView.IMPORTANT_FOR_ACCESSIBILITY_NO);
        screen.addView(collage, new FrameLayout.LayoutParams(-1, -1));

        FrameLayout shade = new FrameLayout(this);
        shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xf0120f13, 0xb8120f13, 0x38120f13}));
        screen.addView(shade, new FrameLayout.LayoutParams(-1, -1));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        screen.addView(scroll, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout content = column();
        content.setPadding(dp(24), dp(28), dp(24), dp(24));
        scroll.addView(content);

        TextView brand = text("PCGK Cinema", 29, PAPER);
        brand.setTypeface(null, Typeface.BOLD);
        SpannableString wordmark = new SpannableString("PCGK Cinema");
        wordmark.setSpan(new ForegroundColorSpan(0xffff5466), 2, 4, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        brand.setText(wordmark);
        content.addView(brand);

        LinearLayout intro = column();
        LinearLayout.LayoutParams introParams = new LinearLayout.LayoutParams(-1, -2);
        introParams.topMargin = dp(48);
        content.addView(intro, introParams);

        TextView headline = text("Một bộ phim hay.\nMột thế giới mới.", 36, PAPER);
        headline.setTypeface(null, Typeface.BOLD);
        headline.setLetterSpacing(-0.02f);
        intro.addView(headline);

        TextView description = text("Tìm phim yêu thích và lưu lại để xem sau.", 16, MUTED);
        description.setMaxWidth(dp(254));
        description.setPadding(0, dp(12), 0, dp(18));
        intro.addView(description);

        LinearLayout shortcuts = new LinearLayout(this);
        intro.addView(shortcuts);
        MaterialButton explore = outlinedButton("Khám phá");
        LinearLayout.LayoutParams exploreParams = new LinearLayout.LayoutParams(0, -2, 1f);
        exploreParams.rightMargin = dp(10);
        shortcuts.addView(explore, exploreParams);
        explore.setOnClickListener(v -> openHome(true));

        MaterialButton library = outlinedButton("Tủ phim");
        shortcuts.addView(library, new LinearLayout.LayoutParams(0, -2, 1f));
        library.setOnClickListener(v -> {
            Class<?> destination = FirebaseAuth.getInstance().getCurrentUser() == null
                    ? LoginActivity.class : LibraryActivity.class;
            startActivity(new Intent(this, destination));
        });

        accountActions = column();
        LinearLayout.LayoutParams accountParams = new LinearLayout.LayoutParams(-1, -2);
        accountParams.topMargin = dp(30);
        content.addView(accountActions, accountParams);

        // Fill the remaining height on tall screens while letting compact screens scroll.
        content.addView(new android.view.View(this), new LinearLayout.LayoutParams(1, 0, 1f));
        TextView credits = text(getString(R.string.student_one) + "\n" + getString(R.string.student_two), 12, MUTED);
        credits.setPadding(0, dp(20), 0, 0);
        content.addView(credits);

        setContentView(screen);
        new androidx.core.view.WindowInsetsControllerCompat(getWindow(), screen).setAppearanceLightStatusBars(false);
        new androidx.core.view.WindowInsetsControllerCompat(getWindow(), screen).setAppearanceLightNavigationBars(false);
        CinemaStyle.applyInsets(scroll);
    }

    @Override protected void onResume() {
        super.onResume();
        accountActions.removeAllViews();

        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            addAccountButton(filledButton("Tạo tài khoản", RED, PAPER),
                    () -> startActivity(new Intent(this, SignUpActivity.class)), 0);
            addAccountButton(outlinedButton("Đăng nhập"),
                    () -> startActivity(new Intent(this, LoginActivity.class)), 8);
            return;
        }

        TextView welcome = text("Chào mừng trở lại", 22, PAPER);
        welcome.setTypeface(null, Typeface.BOLD);
        accountActions.addView(welcome);
        String name = user.getDisplayName();
        if (name != null && !name.trim().isEmpty()) accountActions.addView(text(name.trim(), 14, MUTED));

        addAccountButton(filledButton("Tiếp tục", PAPER, INK), () -> SessionNavigation.openForAccount(this,
                new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK)), 12);
        MaterialButton switchAccount = outlinedButton("Đăng xuất / Đổi tài khoản");
        addAccountButton(switchAccount, () -> SessionNavigation.confirmLogout(this), 8);
    }

    private void openHome(boolean catalog) {
        startActivity(new Intent(this, MainActivity.class)
                .putExtra("open_catalog", catalog)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        finish();
    }

    private void addAccountButton(MaterialButton button, Runnable action, int margin) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(margin);
        accountActions.addView(button, params);
        button.setOnClickListener(v -> action.run());
    }

    private MaterialButton filledButton(String title, int background, int foreground) {
        MaterialButton button = new MaterialButton(this);
        button.setText(title);
        button.setAllCaps(false);
        button.setTextSize(15);
        button.setTextColor(foreground);
        button.setMinHeight(dp(52));
        button.setCornerRadius(dp(15));
        button.setBackgroundTintList(ColorStateList.valueOf(background));
        return button;
    }

    private MaterialButton outlinedButton(String title) {
        MaterialButton button = filledButton(title, 0xcf22171d, PAPER);
        button.setStrokeColor(ColorStateList.valueOf(0xffa77a83));
        button.setStrokeWidth(dp(1));
        return button;
    }

    private LinearLayout column() {
        LinearLayout view = new LinearLayout(this);
        view.setOrientation(LinearLayout.VERTICAL);
        view.setGravity(Gravity.START);
        return view;
    }

    private TextView text(String value, int size, int color) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        return view;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
