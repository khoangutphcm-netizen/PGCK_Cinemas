package com.example.pgck2;

import android.app.Application;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreSettings;
import com.google.firebase.firestore.MemoryCacheSettings;

public class MyApplication extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        Thread.setDefaultUncaughtExceptionHandler(new GlobalExceptionHandler(this));
        if (getResources().getBoolean(R.bool.stripe_local_demo)) {
            FirebaseApp original = FirebaseApp.getInstance();
            FirebaseOptions options = new FirebaseOptions.Builder(original.getOptions())
                    .setProjectId("demo-pcgk-cinema")
                    .setApplicationId("1:1234567890:android:7063676b63696e656d61")
                    .build();
            original.delete();
            FirebaseApp local = FirebaseApp.initializeApp(this, options);
            FirebaseAuth.getInstance(local).useEmulator("10.0.2.2", 9099);
            FirebaseFirestore firestore = FirebaseFirestore.getInstance(local);
            firestore.setFirestoreSettings(new FirebaseFirestoreSettings.Builder()
                    .setLocalCacheSettings(MemoryCacheSettings.newBuilder().build())
                    .build());
            firestore.useEmulator("10.0.2.2", 8080);
        }
        AccountSession.watch(this);
    }
}
