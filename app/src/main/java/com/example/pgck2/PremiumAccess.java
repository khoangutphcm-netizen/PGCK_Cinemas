package com.example.pgck2;
import android.app.Activity;
import android.content.Intent;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.*;
import com.google.android.gms.tasks.*;

final class PremiumAccess {
 static Task<DocumentSnapshot> membership(String uid) {
  return FirebaseFirestore.getInstance().collection("stripeEntitlements").document(uid).get(Source.SERVER);
 }

 static boolean active(DocumentSnapshot doc) {
  com.google.firebase.Timestamp end = doc == null ? null : doc.getTimestamp("paidThrough");
  return end != null && end.toDate().getTime() > System.currentTimeMillis();
 }
 static void check(Activity activity,Video video,Episode episode,Runnable allowed){
  if(video==null){allowed.run();return;}
  FirebaseFirestore db=FirebaseFirestore.getInstance();
  Runnable retry = () -> check(activity, video, episode, allowed);
  db.collection("videos").document(video.getId()).get(Source.SERVER)
      .addOnSuccessListener(doc -> {
        if (closed(activity)) return;
        if (!doc.exists()) {
          new MaterialAlertDialogBuilder(activity).setTitle("Phim không còn khả dụng")
              .setMessage("Phim đã được gỡ khỏi danh mục.").setPositiveButton("Quay lại", (d,w) -> activity.finish())
              .setOnCancelListener(d -> activity.finish()).show();
          return;
        }
        video.setPremium(Boolean.TRUE.equals(doc.getBoolean("premium")));
        if (!video.isPremium()) { allowed.run(); return; }
        com.google.firebase.auth.FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) { offerPlan(activity, video, episode, "Đăng nhập để chọn gói và tiếp tục xem."); return; }
        db.collection("users").document(user.getUid()).get(Source.SERVER).addOnSuccessListener(profile -> {
          if (closed(activity)) return;
          com.google.firebase.auth.FirebaseUser current = FirebaseAuth.getInstance().getCurrentUser();
          if (current == null || !user.getUid().equals(current.getUid())) {
            loadError(activity, "Tài khoản đã thay đổi. Hãy thử lại.", retry);
            return;
          }
          if ("admin".equals(profile.getString("role"))) { allowed.run(); return; }
          membership(user.getUid()).addOnSuccessListener(order -> {
            if (closed(activity)) return;
            com.google.firebase.auth.FirebaseUser account = FirebaseAuth.getInstance().getCurrentUser();
            if (account == null || !user.getUid().equals(account.getUid())) {
              loadError(activity, "Tài khoản đã thay đổi. Hãy thử lại.", retry);
            } else if (active(order)) allowed.run();
            else offerPlan(activity, video, episode, "Tập phim này cần gói Premium còn hạn.");
          }).addOnFailureListener(e -> loadError(activity, "Chưa xác minh được gói Premium.", retry));
        }).addOnFailureListener(e -> loadError(activity, "Chưa xác minh được tài khoản.", retry));
      }).addOnFailureListener(e -> loadError(activity, "Chưa tải được thông tin phim.", retry));
 }
 private static boolean closed(Activity activity) {
  return activity.isFinishing() || activity.isDestroyed();
 }
 private static void loadError(Activity activity, String message, Runnable retry) {
  if (closed(activity)) return;
  new MaterialAlertDialogBuilder(activity).setTitle("Chưa thể phát phim")
      .setMessage(message + " Kiểm tra kết nối rồi thử lại.")
      .setPositiveButton("Thử lại", (d,w) -> retry.run())
      .setNegativeButton("Quay lại", (d,w) -> activity.finish())
      .setOnCancelListener(d -> activity.finish()).show();
 }
 private static void offerPlan(Activity activity, Video video, Episode episode, String message) {
  if (closed(activity)) return;
  new MaterialAlertDialogBuilder(activity).setTitle("PCGK Cinema Premium").setMessage(message)
      .setPositiveButton("Xem gói Premium", (d,w) -> {
        Intent intent = new Intent(activity, PremiumActivity.class);
        intent.putExtra(PremiumActivity.MOVIE_ID, video.getId());
        intent.putExtra(PremiumActivity.EPISODE_NUMBER, episode.getEpisodeNumber());
        activity.startActivity(intent);
        activity.finish();
      }).setNegativeButton("Quay lại", (d,w) -> activity.finish())
      .setOnCancelListener(d -> activity.finish()).show();
 }
}
