package com.example.pgck2;

import android.content.Context;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import com.bumptech.glide.Glide;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.UserProfileChangeRequest;

public class ProfileActivity extends AppCompatActivity {
    private FirebaseUser user;
    private Editor editor;
    private Uri selectedPhoto;
    private boolean removePhoto;
    private ImageView avatar;
    private TextInputEditText name;
    private MaterialButton choose;
    private MaterialButton remove;
    private MaterialButton save;
    private MaterialButton back;
    private TextView status;
    private final ActivityResultLauncher<PickVisualMediaRequest> photoPicker =
            registerForActivityResult(new ActivityResultContracts.PickVisualMedia(), photo -> {
                if (photo == null || !SessionNavigation.isCurrentUser(user)) return;
                selectedPhoto = photo;
                removePhoto = false;
                showAvatar();
            });

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        user = FirebaseAuth.getInstance().getCurrentUser();
        String owner = state == null ? null : state.getString("profileOwner");
        if (user == null || (owner != null && !owner.equals(user.getUid()))) {
            finish();
            return;
        }
        editor = new ViewModelProvider(this).get(Editor.class);
        if (state != null) {
            String photo = state.getString("selectedPhoto");
            selectedPhoto = photo == null ? null : Uri.parse(photo);
            removePhoto = state.getBoolean("removePhoto");
        }

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(0xff121212);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(24), dp(16), dp(24), dp(24));
        scroll.addView(body);
        back = button(body, "‹ Quay lại", this::finish);
        TextView heading = AuthScreen.label(body, "Hồ sơ cá nhân", 26, 0xfffaf5ee);
        heading.setPadding(0, dp(18), 0, dp(18));
        heading.setTypeface(null, android.graphics.Typeface.BOLD);
        avatar = new ImageView(this);
        avatar.setContentDescription("Xem trước ảnh đại diện");
        LinearLayout.LayoutParams preview = new LinearLayout.LayoutParams(dp(112), dp(112));
        preview.gravity = Gravity.CENTER_HORIZONTAL;
        preview.bottomMargin = dp(12);
        body.addView(avatar, preview);
        choose = button(body, "Chọn ảnh từ máy", () -> photoPicker.launch(
                new PickVisualMediaRequest.Builder()
                        .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE).build()));
        remove = button(body, "Bỏ ảnh đại diện", () -> {
            selectedPhoto = null;
            removePhoto = true;
            showAvatar();
        });
        name = CinemaDialogs.input(body, "Tên hiển thị",
                state == null ? user.getDisplayName() : state.getString("displayName"));
        name.setSingleLine(true);
        status = AuthScreen.label(body, "", 14, 0xffffb4aa);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        save = button(body, "Lưu thay đổi", this::save);
        save.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xffbe1020));
        save.setTextColor(0xffffffff);
        setContentView(scroll);
        CinemaStyle.applyInsets(scroll);
        showAvatar();

        OnBackPressedCallback saving = new OnBackPressedCallback(false) {
            @Override public void handleOnBackPressed() {
                Toast.makeText(ProfileActivity.this, "Đang lưu hồ sơ…", Toast.LENGTH_SHORT).show();
            }
        };
        getOnBackPressedDispatcher().addCallback(this, saving);
        editor.message.observe(this, message -> {
            saving.setEnabled(editor.saving);
            for (View view : new View[]{save, name, choose, remove, back}) view.setEnabled(!editor.saving);
            status.setText(message);
            if (editor.saved) {
                Toast.makeText(this, "Đã cập nhật hồ sơ", Toast.LENGTH_SHORT).show();
                finish();
            }
        });
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        if (name == null) return;
        state.putString("profileOwner", user.getUid());
        state.putString("displayName", name.getText().toString());
        state.putString("selectedPhoto", selectedPhoto == null ? null : selectedPhoto.toString());
        state.putBoolean("removePhoto", removePhoto);
    }

    private void showAvatar() {
        Uri photo = removePhoto ? null : selectedPhoto == null ? user.getPhotoUrl() : selectedPhoto;
        Glide.with(this).load(photo).circleCrop()
                .placeholder(R.drawable.ic_nav_account).fallback(R.drawable.ic_nav_account)
                .error(R.drawable.ic_nav_account).into(avatar);
        remove.setVisibility(photo == null ? View.GONE : View.VISIBLE);
    }

    private void save() {
        String displayName = name.getText().toString().trim();
        if (displayName.length() > 80) {
            name.setError("Tên tối đa 80 ký tự");
            return;
        }
        editor.save(getApplicationContext(), user, displayName, selectedPhoto, removePhoto);
    }

    private MaterialButton button(LinearLayout parent, String title, Runnable action) {
        MaterialButton button = new MaterialButton(this);
        button.setText(title);
        button.setAllCaps(false);
        parent.addView(button, new LinearLayout.LayoutParams(-1, -2));
        button.setOnClickListener(v -> action.run());
        return button;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    public static class Editor extends ViewModel {
        private final MutableLiveData<String> message = new MutableLiveData<>("");
        private boolean saving;
        private boolean saved;
        private Uri uploadedFrom;
        private Uri uploadedPhoto;

        private void save(Context app, FirebaseUser user, String name, Uri selected, boolean remove) {
            if (saving) return;
            if (!SessionNavigation.isCurrentUser(user)) {
                fail("Phiên đăng nhập đã thay đổi. Hãy mở lại hồ sơ.");
                return;
            }
            saving = true;
            if (selected == null || selected.equals(uploadedFrom)) {
                update(user, name, selected == null ? null : uploadedPhoto, remove);
                return;
            }
            message.setValue("Đang tải ảnh đại diện…");
            CloudinaryUploader.uploadAvatar(app, selected, new CloudinaryUploader.UploadCallback() {
                @Override public void onSuccess(String url) {
                    Uri photo = Uri.parse(url);
                    if (!"https".equals(photo.getScheme()) || !"res.cloudinary.com".equals(photo.getHost())) {
                        fail("Địa chỉ ảnh trả về không hợp lệ. Hãy thử lại.");
                        return;
                    }
                    uploadedFrom = selected;
                    uploadedPhoto = photo;
                    update(user, name, photo, false);
                }
                @Override public void onError(String error) {
                    fail("Chưa tải được ảnh. Kiểm tra kết nối hoặc chọn ảnh khác rồi thử lại.");
                }
            });
        }

        private void update(FirebaseUser user, String name, Uri photo, boolean remove) {
            if (!SessionNavigation.isCurrentUser(user)) {
                fail("Phiên đăng nhập đã thay đổi. Hãy mở lại hồ sơ.");
                return;
            }
            message.setValue("Đang lưu hồ sơ…");
            UserProfileChangeRequest.Builder changes = new UserProfileChangeRequest.Builder().setDisplayName(name);
            if (photo != null || remove) changes.setPhotoUri(photo);
            user.updateProfile(changes.build()).continueWithTask(task -> {
                if (!task.isSuccessful()) throw task.getException();
                if (!SessionNavigation.isCurrentUser(user)) throw new IllegalStateException("Session changed");
                return ProfileSync.save(user);
            }).addOnCompleteListener(task -> {
                if (!task.isSuccessful()) {
                    fail("Chưa đồng bộ được hồ sơ. Kiểm tra kết nối rồi bấm Lưu để thử lại.");
                    return;
                }
                saving = false;
                saved = true;
                message.setValue("");
            });
        }

        private void fail(String error) {
            saving = false;
            message.setValue(error);
        }
    }
}
