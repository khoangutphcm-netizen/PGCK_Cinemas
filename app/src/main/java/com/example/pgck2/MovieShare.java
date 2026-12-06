package com.example.pgck2;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.FirebaseApp;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import java.nio.charset.StandardCharsets;

final class MovieShare {
    private static final int QR_SIZE = 560;

    static boolean validMovieId(String id) {
        return id != null && !id.trim().isEmpty() && !".".equals(id) && !"..".equals(id)
                && id.indexOf('/') < 0 && id.getBytes(StandardCharsets.UTF_8).length <= 1500
                && id.codePoints().noneMatch(Character::isISOControl);
    }

    static void show(Context context, Video video) {
        String id = video.getId();
        if (!validMovieId(id)) {
            Toast.makeText(context, "Phim chưa có link chia sẻ.", Toast.LENGTH_SHORT).show();
            return;
        }
        String link = linkFor(context, id);
        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(Gravity.CENTER_HORIZONTAL);
        float density = context.getResources().getDisplayMetrics().density;
        int padding = Math.round(20 * density);
        content.setPadding(padding, 0, padding, 0);
        TextView prompt = new TextView(context);
        prompt.setText("Quét mã để mở phim trong PCGK Cinema");
        prompt.setGravity(Gravity.CENTER);
        content.addView(prompt);
        try {
            ImageView image = new ImageView(context);
            image.setContentDescription("Mã QR của " + video.getTitle());
            image.setImageBitmap(qr(link));
            image.setScaleType(ImageView.ScaleType.FIT_CENTER);
            content.addView(image, new LinearLayout.LayoutParams(-1, Math.round(232 * density)));
        } catch (WriterException | IllegalArgumentException error) {
            prompt.setText("Không tạo được mã QR. Bạn vẫn có thể chia sẻ link.");
        }

        new MaterialAlertDialogBuilder(context)
                .setTitle(video.getTitle())
                .setView(content)
                .setNeutralButton("Đóng", null)
                .setNegativeButton("Sao chép", (dialog, which) -> {
                    ClipboardManager clipboard = context.getSystemService(ClipboardManager.class);
                    clipboard.setPrimaryClip(ClipData.newPlainText("Link phim", link));
                    Toast.makeText(context, "Đã sao chép link phim", Toast.LENGTH_SHORT).show();
                })
                .setPositiveButton("Chia sẻ link", (dialog, which) -> {
                    Intent share = new Intent(Intent.ACTION_SEND).setType("text/plain")
                            .putExtra(Intent.EXTRA_TEXT, video.getTitle() + "\n" + link);
                    context.startActivity(Intent.createChooser(share, "Chia sẻ phim"));
                }).show();
    }

    private static String linkFor(Context context, String id) {
        if (context.getResources().getBoolean(R.bool.stripe_local_demo)) {
            return new Uri.Builder().scheme("pcgkcinema").authority("movie")
                    .path("/open").appendQueryParameter("id", id).build().toString();
        }
        String project = FirebaseApp.getInstance().getOptions().getProjectId();
        return new Uri.Builder().scheme("https").authority(project + ".web.app")
                .path("/movie.html").appendQueryParameter("id", id).build().toString();
    }

    private static Bitmap qr(String link) throws WriterException {
        BitMatrix matrix = new QRCodeWriter().encode(link, BarcodeFormat.QR_CODE, QR_SIZE, QR_SIZE);
        int[] pixels = new int[QR_SIZE * QR_SIZE];
        for (int y = 0; y < QR_SIZE; y++) {
            for (int x = 0; x < QR_SIZE; x++) {
                pixels[y * QR_SIZE + x] = matrix.get(x, y) ? Color.BLACK : Color.WHITE;
            }
        }
        return Bitmap.createBitmap(pixels, QR_SIZE, QR_SIZE, Bitmap.Config.ARGB_8888);
    }
}
