package com.example.pgck2;

import android.content.Context;
import com.google.firebase.FirebaseApp;

final class BackendEndpoint {
    private BackendEndpoint() {}

    static String url(Context context, String function) {
        String projectId = FirebaseApp.getInstance().getOptions().getProjectId();
        if (context.getResources().getBoolean(R.bool.stripe_local_demo)) {
            return "http://10.0.2.2:5001/" + projectId + "/us-central1/" + function;
        }
        String hosted = context.getString(R.string.stripe_backend_url);
        String base = hosted.isEmpty() ? "https://us-central1-" + projectId + ".cloudfunctions.net" : hosted;
        return base + "/" + function;
    }
}
