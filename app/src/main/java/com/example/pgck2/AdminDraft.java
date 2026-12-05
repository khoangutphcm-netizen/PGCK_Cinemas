package com.example.pgck2;
import android.content.Context;
import android.util.Base64;
import java.io.*;
import com.google.firebase.auth.FirebaseAuth;
final class AdminDraft implements Serializable {
    Video movie;
    boolean editing;
    Episode episode;
    Integer originalNumber;
    private static String key() { return FirebaseAuth.getInstance().getCurrentUser().getUid(); }
    static void save(Context context, AdminDraft draft) {
        if (FirebaseAuth.getInstance().getCurrentUser() == null) return;
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (ObjectOutputStream out = new ObjectOutputStream(bytes)) { out.writeObject(draft); }
            context.getSharedPreferences("admin_drafts", 0).edit().putString(key(), Base64.encodeToString(bytes.toByteArray(), Base64.NO_WRAP)).apply();
        } catch (IOException ignored) { android.util.Log.w("AdminDraft", "Cannot save draft"); }
    }
    static AdminDraft read(Context context) {
        if (FirebaseAuth.getInstance().getCurrentUser() == null) return null;
        String value = context.getSharedPreferences("admin_drafts", 0).getString(key(), null);
        if (value == null) return null;
        try (ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(Base64.decode(value, Base64.NO_WRAP)))) {
            return (AdminDraft) in.readObject();
        } catch (Exception e) { clear(context); return null; }
    }
    static void clear(Context context) {
        if (FirebaseAuth.getInstance().getCurrentUser() != null) context.getSharedPreferences("admin_drafts", 0).edit().remove(key()).apply();
    }
}
