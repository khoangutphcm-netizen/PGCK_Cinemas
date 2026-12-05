package com.example.pgck2;

import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.view.ContextThemeWrapper;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.MetadataChanges;
import com.google.firebase.firestore.Query;

import java.text.DateFormat;
import java.util.HashMap;
import java.util.Map;

final class MovieComments {
    static final String OPEN_MOVIE = "movie_comments_id";
    private static final int PAGE_SIZE = 20;

    private final View root;
    private final String movieId;
    private final CollectionReference comments;
    private final TextInputLayout inputBox;
    private final TextInputEditText input;
    private final MaterialButton send, more;
    private final TextView state;
    private final LinearLayout rows;
    private ListenerRegistration listener;
    private int visibleCount = PAGE_SIZE;
    private boolean sending;

    MovieComments(View root, String movieId) {
        this.root = root;
        this.movieId = movieId;
        comments = FirebaseFirestore.getInstance().collection("videos").document(movieId).collection("comments");
        inputBox = root.findViewById(R.id.commentInputBox);
        input = root.findViewById(R.id.commentInput);
        send = root.findViewById(R.id.commentSend);
        more = root.findViewById(R.id.commentMore);
        state = root.findViewById(R.id.commentState);
        rows = root.findViewById(R.id.commentRows);
        send.setOnClickListener(v -> send());
    }

    void start() {
        boolean signedIn = FirebaseAuth.getInstance().getCurrentUser() != null;
        inputBox.setVisibility(signedIn ? View.VISIBLE : View.GONE);
        send.setText(signedIn ? "Gửi bình luận" : "Đăng nhập để bình luận");
        listen();
    }

    void stop() {
        if (listener != null) listener.remove();
        listener = null;
    }

    private void listen() {
        stop();
        more.setEnabled(false);
        listener = comments.orderBy("createdAt", Query.Direction.DESCENDING).limit(visibleCount + 1L)
                .addSnapshotListener(MetadataChanges.INCLUDE, (snapshot, error) -> {
                    more.setEnabled(true);
                    if (error != null || snapshot == null) {
                        showState("Chưa tải được bình luận.");
                        more.setVisibility(View.VISIBLE);
                        more.setText("Thử lại");
                        more.setOnClickListener(v -> listen());
                        return;
                    }
                    rows.removeAllViews();
                    if (snapshot.isEmpty()) showState(snapshot.getMetadata().isFromCache()
                            ? "Đang tải bình luận…" : "Chưa có bình luận. Hãy chia sẻ cảm nhận đầu tiên.");
                    else state.setVisibility(View.GONE);
                    int count = Math.min(snapshot.size(), visibleCount);
                    for (DocumentSnapshot doc : snapshot.getDocuments().subList(0, count)) addRow(doc);
                    more.setVisibility(snapshot.size() > visibleCount ? View.VISIBLE : View.GONE);
                    more.setText("Xem thêm bình luận");
                    more.setOnClickListener(v -> { visibleCount += PAGE_SIZE; listen(); });
                });
    }

    private void showState(String message) {
        state.setText(message);
        state.setVisibility(View.VISIBLE);
    }

    private void send() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            Context context = root.getContext();
            context.startActivity(new Intent(context, LoginActivity.class).putExtra(OPEN_MOVIE, movieId));
            return;
        }
        if (sending || input.getText() == null) return;
        String text = input.getText().toString().trim();
        if (text.isEmpty()) {
            inputBox.setError("Nhập nội dung bình luận");
            input.requestFocus();
            return;
        }
        String name = user.getDisplayName();
        Map<String, Object> data = new HashMap<>();
        data.put("uid", user.getUid());
        data.put("authorName", name == null || name.length() > 80 ? "" : name.trim());
        data.put("text", text);
        data.put("createdAt", FieldValue.serverTimestamp());

        inputBox.setError(null);
        sending = true;
        send.setEnabled(false);
        input.setEnabled(false);
        send.setText("Đang gửi…");
        comments.document().set(data).addOnCompleteListener(task -> {
            sending = false;
            input.setEnabled(true);
            send.setEnabled(true);
            send.setText("Gửi bình luận");
            if (task.isSuccessful()) input.setText("");
            else inputBox.setError("Chưa gửi được. Vui lòng thử lại.");
        });
    }

    private void addRow(DocumentSnapshot doc) {
        String text = doc.getString("text");
        if (text == null) return;
        View divider = new View(root.getContext());
        divider.setBackgroundColor(0xff3a303b);
        rows.addView(divider, new LinearLayout.LayoutParams(-1, dp(1)));
        LinearLayout row = new LinearLayout(root.getContext());
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(0, dp(12), 0, dp(12));
        rows.addView(row, new LinearLayout.LayoutParams(-1, -2));

        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        boolean owner = user != null && user.getUid().equals(doc.getString("uid"));
        String name = doc.getString("authorName");
        TextView author = label(row, owner ? "Bạn" : name == null || name.isEmpty() ? "Thành viên" : name,
                14, 0xfff8f4f5);
        author.setTypeface(null, Typeface.BOLD);
        var timestamp = doc.getTimestamp("createdAt");
        if (doc.getMetadata().hasPendingWrites()) label(row, "Đang gửi…", 12, 0xffc8bdc3);
        else if (timestamp != null) label(row, DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                .format(timestamp.toDate()), 12, 0xffc8bdc3);
        label(row, text, 15, 0xfff0e8ed).setPadding(0, dp(6), 0, 0);
        if (owner && !doc.getMetadata().hasPendingWrites()) {
            MaterialButton remove = new MaterialButton(new ContextThemeWrapper(root.getContext(),
                    com.google.android.material.R.style.Widget_MaterialComponents_Button_TextButton));
            remove.setText("Xóa");
            remove.setAllCaps(false);
            remove.setTextColor(0xfff397a2);
            remove.setMinHeight(dp(48));
            row.addView(remove, new LinearLayout.LayoutParams(-2, -2));
            remove.setOnClickListener(v -> confirmDelete(doc, remove));
        }
    }

    private void confirmDelete(DocumentSnapshot doc, MaterialButton remove) {
        new MaterialAlertDialogBuilder(root.getContext()).setTitle("Xóa bình luận?")
                .setNegativeButton("Giữ lại", null)
                .setPositiveButton("Xóa", (dialog, which) -> {
                    remove.setEnabled(false);
                    doc.getReference().delete().addOnFailureListener(error -> {
                        remove.setEnabled(true);
                        if (root.isAttachedToWindow()) Toast.makeText(root.getContext(),
                                "Chưa xóa được bình luận. Vui lòng thử lại.", Toast.LENGTH_SHORT).show();
                    });
                }).show();
    }

    private TextView label(LinearLayout parent, String text, int size, int color) {
        TextView view = new TextView(root.getContext());
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(color);
        parent.addView(view);
        return view;
    }

    private int dp(int value) {
        return Math.round(root.getResources().getDisplayMetrics().density * value);
    }
}
