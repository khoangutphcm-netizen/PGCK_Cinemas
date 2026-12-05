package com.example.pgck2;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.*;
import com.google.android.gms.tasks.Task;
import java.util.*;
final class ProfileSync {
    static Task<Void> save(FirebaseUser user) {
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        DocumentReference ref = db.collection("users").document(user.getUid());
        return db.runTransaction(tx -> {
            DocumentSnapshot old = tx.get(ref);
            Map<String,Object> values = new HashMap<>();
            values.put("displayName", user.getDisplayName() == null ? "" : user.getDisplayName());
            values.put("photoUrl", user.getPhotoUrl() == null ? "" : user.getPhotoUrl().toString());
            if (!old.exists()) {
                values.put("email", user.getEmail()); values.put("role", "user");
                values.put("createdAt", FieldValue.serverTimestamp()); tx.set(ref, values);
            } else if (!Objects.equals(old.getString("displayName"), values.get("displayName"))
                    || !Objects.equals(old.getString("photoUrl"), values.get("photoUrl"))) tx.update(ref, values);
            return null;
        });
    }
}
