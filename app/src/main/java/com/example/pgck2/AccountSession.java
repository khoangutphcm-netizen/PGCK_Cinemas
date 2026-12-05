package com.example.pgck2;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;
import android.widget.Toast;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.MetadataChanges;
import java.lang.ref.WeakReference;

final class AccountSession implements Application.ActivityLifecycleCallbacks {
    private Activity foreground;
    private WeakReference<Activity> lastActivity = new WeakReference<>(null);
    private ListenerRegistration blockListener;
    private boolean stoppedAccount;

    static void watch(Application app) {
        AccountSession session = new AccountSession();
        app.registerActivityLifecycleCallbacks(session);
        FirebaseAuth.getInstance().addAuthStateListener(session::observe);
    }

    private void observe(FirebaseAuth auth) {
        if (blockListener != null) blockListener.remove();
        blockListener = null;
        FirebaseUser user = auth.getCurrentUser();
        if (user == null) return;
        blockListener = FirebaseFirestore.getInstance().collection("blockedAccounts").document(user.getUid())
                .addSnapshotListener(MetadataChanges.INCLUDE, (snapshot, error) -> {
                    if (error != null || snapshot == null || snapshot.getMetadata().isFromCache()
                            || !snapshot.exists() || !SessionNavigation.isCurrentUser(user)) return;
                    stoppedAccount = true;
                    auth.signOut();
                    if (foreground != null) returnToWelcome(foreground);
                    else if (lastActivity.get() instanceof PlayerActivity) {
                        Activity player = lastActivity.get();
                        if (player != null) player.finish();
                    }
                });
    }

    private void returnToWelcome(Activity activity) {
        stoppedAccount = false;
        Toast.makeText(activity, "Tài khoản đã bị khóa hoặc xóa. Phiên của bạn đã kết thúc.", Toast.LENGTH_LONG).show();
        if (!(activity instanceof WelcomeActivity)) SessionNavigation.welcome(activity);
        else activity.recreate();
    }

    @Override public void onActivityResumed(Activity activity) {
        foreground = activity;
        lastActivity = new WeakReference<>(activity);
        if (stoppedAccount) returnToWelcome(activity);
    }

    @Override public void onActivityPaused(Activity activity) {
        if (foreground == activity) foreground = null;
    }

    @Override public void onActivityCreated(Activity activity, Bundle state) {}
    @Override public void onActivityStarted(Activity activity) {}
    @Override public void onActivityStopped(Activity activity) {}
    @Override public void onActivitySaveInstanceState(Activity activity, Bundle state) {}
    @Override public void onActivityDestroyed(Activity activity) {}
}
