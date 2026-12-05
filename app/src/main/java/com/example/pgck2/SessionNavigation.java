package com.example.pgck2;

import android.app.Activity;
import android.content.Intent;
import android.widget.Toast;
import com.google.android.gms.tasks.Task;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Source;

final class SessionNavigation {
    static Task<DocumentSnapshot> loadRole(FirebaseUser user) {
        return FirebaseFirestore.getInstance().collection("users").document(user.getUid()).get(Source.SERVER);
    }

    static boolean isAdmin(DocumentSnapshot profile) {
        return "admin".equals(profile.getString("role"));
    }

    static boolean isCurrentUser(FirebaseUser expected) {
        FirebaseUser current = FirebaseAuth.getInstance().getCurrentUser();
        return current != null && expected.getUid().equals(current.getUid());
    }

    static void openForAccount(Activity activity, Intent viewerDestination) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            activity.startActivity(viewerDestination);
            activity.finish();
            return;
        }
        loadRole(user).addOnCompleteListener(task -> {
            if (activity.isFinishing() || activity.isDestroyed() || !isCurrentUser(user)) return;
            if (task.isSuccessful() && isAdmin(task.getResult())) {
                admin(activity);
                return;
            }
            if (!task.isSuccessful()) {
                Toast.makeText(activity, "Chưa xác minh được quyền quản trị. Bạn có thể vào xem phim.",
                        Toast.LENGTH_LONG).show();
            }
            activity.startActivity(viewerDestination);
            activity.finish();
        });
    }

    static void admin(Activity activity) {
        replaceTask(activity, AdminPanelActivity.class);
    }

    static void viewer(Activity activity) {
        replaceTask(activity, MainActivity.class);
    }

    private static void replaceTask(Activity activity, Class<?> destination) {
        activity.startActivity(new Intent(activity, destination)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        activity.finish();
    }

    static void welcome(Activity activity){activity.startActivity(new Intent(activity,WelcomeActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));activity.finish();}
    static void confirmLogout(Activity activity){new MaterialAlertDialogBuilder(activity).setTitle("Đăng xuất tài khoản?").setMessage("Bạn vẫn có thể xem phim miễn phí với tư cách khách. Lịch sử và phim đã lưu vẫn thuộc tài khoản của bạn.").setNegativeButton("Ở lại",null).setPositiveButton("Đăng xuất",(dialog,which)->{FirebaseAuth.getInstance().signOut();welcome(activity);}).show();}
}
