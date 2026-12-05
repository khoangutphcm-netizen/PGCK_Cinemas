package com.example.pgck2;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.OptIn;
import androidx.media3.common.MediaItem;
import androidx.media3.common.Player;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.List;

/**
 * BottomSheetDialogFragment hiển thị Chi Tiết Phim chuẩn Netflix Style:
 * - Cho phép vuốt kéo lên/xuống để xem toàn bộ thông tin phim (Draggable Sheet).
 * - Tự động phát Trailer Preview (chỉ tự chạy lặp lại, không cho người dùng bấm can thiệp).
 * - Nút "▶ Phát" mở tập đầu tiên theo số tập.
 * - Danh sách nút bấm Chọn Tập Phim (Tập 1, Tập 2, Tập 3...).
 */
public class MovieDetailBottomSheetDialog extends BottomSheetDialogFragment {

    private Video video;
    private MovieComments comments;
    private ExoPlayer previewPlayer;
    private PlayerView playerViewPreview;
    private WebView wvYouTubePreview;

    static MovieDetailBottomSheetDialog newInstance(Video video, boolean showComments) {
        MovieDetailBottomSheetDialog dialog = new MovieDetailBottomSheetDialog();
        Bundle arguments = new Bundle();
        arguments.putSerializable("video", video);
        arguments.putBoolean("showComments", showComments);
        dialog.setArguments(arguments);
        return dialog;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.dialog_movie_detail, container, false);
    }

    @Override
    public void onStart() {
        super.onStart();
        if (comments != null) comments.start();
        if (wvYouTubePreview != null) wvYouTubePreview.onResume();
        BottomSheetDialog dialog = (BottomSheetDialog) getDialog();
        if (dialog != null) {
            View bottomSheet = dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (bottomSheet != null) {
                BottomSheetBehavior<View> behavior = BottomSheetBehavior.from(bottomSheet);
                // Cho phép kéo vuốt mở rộng toàn màn hình hoặc thu nhỏ nửa màn hình
                boolean showComments = requireArguments().getBoolean("showComments");
                behavior.setState(showComments ? BottomSheetBehavior.STATE_EXPANDED : BottomSheetBehavior.STATE_HALF_EXPANDED);
                behavior.setSkipCollapsed(false);
                if (showComments) {
                    var scroll = (androidx.core.widget.NestedScrollView) requireView();
                    View section = scroll.findViewById(R.id.movieComments);
                    scroll.post(() -> {
                        android.graphics.Rect bounds = new android.graphics.Rect();
                        section.getDrawingRect(bounds);
                        scroll.offsetDescendantRectToMyCoords(section, bounds);
                        scroll.scrollTo(0, bounds.top);
                    });
                }
            }
        }
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        video = (Video) requireArguments().getSerializable("video");
        comments = new MovieComments(view.findViewById(R.id.movieComments), video.getId());

        ImageButton btnCloseDetail = view.findViewById(R.id.btnCloseDetail);
        playerViewPreview = view.findViewById(R.id.playerViewPreview);
        wvYouTubePreview = view.findViewById(R.id.wvYouTubePreview);
        FrameLayout framePlayerPreview = view.findViewById(R.id.framePlayerPreview);

        MovieTitleView tvDetailTitle = view.findViewById(R.id.tvDetailTitle);
        TextView tvReleaseYear = view.findViewById(R.id.tvReleaseYear);
        TextView tvSeasonsOrEpisodes = view.findViewById(R.id.tvSeasonsOrEpisodes);
        TextView tvDetailDescription = view.findViewById(R.id.tvDetailDescription);

        MaterialButton btnPlayMovie = view.findViewById(R.id.btnPlayMovie);
        LinearLayout layoutEpisodesSection = view.findViewById(R.id.layoutEpisodesSection);
        LinearLayout layoutEpisodesContainer = view.findViewById(R.id.layoutEpisodesContainer);

        View btnMyList = view.findViewById(R.id.btnMyList);
        View btnRate = view.findViewById(R.id.btnRate);
        View btnShare = view.findViewById(R.id.btnShare);
        view.findViewById(R.id.tvMatchScore).setVisibility(View.GONE);
        view.findViewById(R.id.tvAgeRating).setVisibility(View.GONE);

        // 1. Cập nhật thông tin tiêu đề và năm phát hành
        if (video != null) {
            tvDetailTitle.setText(video.getTitle()+(video.isPremium()?" · PREMIUM":""));
            tvDetailTitle.setTitleColors(video.getTitleColor(), video.getTitleGradientEnd());
            tvReleaseYear.setText(video.getReleaseMonth().isEmpty() ? video.getReleaseYear()
                    : video.getReleaseMonth() + "/" + video.getReleaseYear());
            tvReleaseYear.setVisibility(video.getReleaseYear().isEmpty() ? View.GONE : View.VISIBLE);
            tvDetailDescription.setText(video.getDescription() != null && !video.getDescription().trim().isEmpty() ? video.getDescription() : "Chưa có nội dung mô tả cho phim này.");

            List<Episode> episodes = video.getEpisodes();
            if (episodes != null && !episodes.isEmpty()) {
                tvSeasonsOrEpisodes.setText(episodes.size() + " Tập");
            } else {
                tvSeasonsOrEpisodes.setText("Chưa có tập phim");
            }

            // 2. Tạo danh sách Nút Chọn Tập Phim (Tập 1, Tập 2, Tập 3...)
            setupEpisodesList(view.getContext(), layoutEpisodesSection, layoutEpisodesContainer, episodes);

            // 3. Tự động phát Trailer Preview
            setupTrailerPreview(view.getContext());
        }

        Episode first = EpisodePlayback.firstEpisode(video.getEpisodes());
        btnPlayMovie.setText(first == null ? "Chưa có tập phim" : "Xem tập " + first.getEpisodeNumber());
        btnPlayMovie.setEnabled(first != null);
        btnPlayMovie.setOnClickListener(v -> {
            if (first != null) playEpisodeOrMovie(view.getContext(), first);
        });
        if(com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser()!=null) ViewerLibrary.collection("history").get().addOnSuccessListener(snapshot -> {
            if(!isAdded()) return;
            com.google.firebase.firestore.DocumentSnapshot latest=null;
            for(com.google.firebase.firestore.DocumentSnapshot doc:snapshot){
                Video saved=doc.get("video",Video.class);
                if(saved==null||!video.getId().equals(saved.getId())||Boolean.TRUE.equals(doc.getBoolean("completed")))continue;
                if(latest==null || (doc.getTimestamp("updatedAt")!=null && (latest.getTimestamp("updatedAt")==null || doc.getTimestamp("updatedAt").compareTo(latest.getTimestamp("updatedAt"))>0)))latest=doc;
            }
            if(latest!=null){Long number=latest.getLong("episodeNumber");for(Episode ep:video.getEpisodes())if(number!=null&&ep.getEpisodeNumber()==number){btnPlayMovie.setEnabled(true);btnPlayMovie.setText("Tiếp tục tập "+number);btnPlayMovie.setOnClickListener(v->playEpisodeOrMovie(view.getContext(),ep));break;}}
        });
        MaterialButton btnTrailer = view.findViewById(R.id.btnWatchTrailer);
        btnTrailer.setVisibility(video.getTrailerUrl() == null || video.getTrailerUrl().trim().isEmpty()
                ? View.GONE : View.VISIBLE);
        btnTrailer.setOnClickListener(v -> playEpisodeOrMovie(view.getContext(), null));
        // Nút Đóng modal
        btnCloseDetail.setOnClickListener(v -> dismiss());

        if (btnMyList != null && com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser()==null) {
            btnMyList.setOnClickListener(v->startActivity(new Intent(requireContext(),LoginActivity.class)));
        }
        if (btnMyList != null && com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser()!=null) {
            TextView savedLabel=view.findViewById(R.id.tvWatchlistLabel);
            ViewerLibrary.collection("watchlist").document(ViewerLibrary.key(video)).get().addOnSuccessListener(doc->{if(isAdded())savedLabel.setText(doc.exists()?"Đã lưu ✓":"Xem sau");});
            btnMyList.setOnClickListener(v -> {
                btnMyList.setEnabled(false);
                com.google.firebase.firestore.DocumentReference ref=ViewerLibrary.collection("watchlist").document(ViewerLibrary.key(video));
                ref.get().addOnSuccessListener(doc -> {
                    com.google.android.gms.tasks.Task<Void> task=doc.exists()?ref.delete():ref.set(ViewerLibrary.entry(video));
                    task.addOnCompleteListener(t->{btnMyList.setEnabled(true);if(t.isSuccessful())savedLabel.setText(doc.exists()?"Xem sau":"Đã lưu ✓");if(isAdded())Toast.makeText(getContext(),t.isSuccessful()?(doc.exists()?"Đã bỏ lưu phim":"Đã lưu phim"):"Không lưu được. Thử lại.",Toast.LENGTH_SHORT).show();});
                }).addOnFailureListener(e->{btnMyList.setEnabled(true);if(isAdded())Toast.makeText(getContext(),"Không đọc được danh sách đã lưu",Toast.LENGTH_SHORT).show();});
            });
        }
        if (btnRate != null) {
            btnRate.setOnClickListener(v -> {
                if(com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser()==null){startActivity(new Intent(requireContext(),LoginActivity.class));return;}
                CinemaDialogs.menu((androidx.appcompat.app.AppCompatActivity)requireActivity(),"Cảm nhận của bạn · bấm lại để bỏ",new String[]{"Thích","Không thích"},which->{
                    btnRate.setEnabled(false);MovieEngagement.react(video,which==0?"like":"dislike").addOnCompleteListener(t->{btnRate.setEnabled(true);if(isAdded()){Toast.makeText(requireContext(),t.isSuccessful()?"Đã cập nhật đánh giá":"Chưa lưu được đánh giá. Kiểm tra Rules.",Toast.LENGTH_SHORT).show();if(t.isSuccessful())refreshEngagement(view);}});
                });
            });
        }
        if (btnShare != null) {
            btnShare.setOnClickListener(v -> {Intent share=new Intent(Intent.ACTION_SEND);share.setType("text/plain");share.putExtra(Intent.EXTRA_TEXT,video.getTitle()+" · PCGK Cinema\n"+video.getTrailerUrl());startActivity(Intent.createChooser(share,"Chia sẻ phim"));});
        }
        refreshEngagement(view);
    }
    private void refreshEngagement(View view){
        com.google.firebase.auth.FirebaseUser account=com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser();
        if(account!=null)com.google.firebase.firestore.FirebaseFirestore.getInstance().collection("reactions").document(account.getUid()+"_"+video.getId()).get().addOnSuccessListener(doc->{if(!isAdded())return;LinearLayout rate=view.findViewById(R.id.btnRate);((TextView)rate.getChildAt(1)).setText(doc.exists()?("like".equals(doc.getString("value"))?"Đã thích":"Không thích"):"Đánh giá");});
        TextView target = view.findViewById(R.id.detailEngagement);
        com.google.firebase.firestore.FirebaseFirestore db=com.google.firebase.firestore.FirebaseFirestore.getInstance();
        com.google.android.gms.tasks.Task<com.google.firebase.firestore.AggregateQuerySnapshot> likes=db.collection("reactions").whereEqualTo("videoId",video.getId()).whereEqualTo("value","like").count().get(com.google.firebase.firestore.AggregateSource.SERVER),dislikes=db.collection("reactions").whereEqualTo("videoId",video.getId()).whereEqualTo("value","dislike").count().get(com.google.firebase.firestore.AggregateSource.SERVER),views=db.collection("viewEvents").whereEqualTo("videoId",video.getId()).count().get(com.google.firebase.firestore.AggregateSource.SERVER);
        target.setText("Đang tải lượt xem và đánh giá…");com.google.android.gms.tasks.Tasks.whenAllSuccess(likes,dislikes,views).addOnSuccessListener(all->{if(isAdded())target.setText(views.getResult().getCount()+" lượt xem · "+likes.getResult().getCount()+" thích · "+dislikes.getResult().getCount()+" không thích");}).addOnFailureListener(e->{if(isAdded())target.setText("Chưa tải được thống kê tương tác");});
    }

    /**
     * Dựng hàng nút bấm Tập Phim ("Tập 1", "Tập 2", "Tập 3"...).
     */
    private void setupEpisodesList(Context context, LinearLayout layoutSection, LinearLayout container, List<Episode> episodes) {
        if (container == null) return;
        container.removeAllViews();

        if (episodes == null || episodes.isEmpty()) {
            if (layoutSection != null) layoutSection.setVisibility(View.GONE);
            return;
        }

        if (layoutSection != null) layoutSection.setVisibility(View.VISIBLE);

        List<Episode> sorted = EpisodePlayback.ordered(episodes);
        for (Episode ep : sorted) {
            MaterialButton btnEp = new MaterialButton(context, null, com.google.android.material.R.attr.materialButtonStyle);
            btnEp.setText("Tập " + ep.getEpisodeNumber() + " · " + ep.getTitle());
            btnEp.setBackgroundTintList(android.content.res.ColorStateList.valueOf(android.graphics.Color.parseColor("#2A2A38")));
            btnEp.setTextColor(android.graphics.Color.WHITE);
            btnEp.setTextSize(13);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            lp.setMargins(0, 0, 16, 0);
            btnEp.setLayoutParams(lp);

            btnEp.setOnClickListener(v -> {
                dismiss();
                playEpisodeOrMovie(context, ep);
            });

            container.addView(btnEp);
        }
    }

    /**
     * Mở PlayerActivity phát tập phim hoặc video gốc được chọn.
     * Nạp đúng luồng Dub & Sub CC riêng biệt của tập đó!
     */
    private void playEpisodeOrMovie(Context context, Episode selectedEpisode) {
        // DỪNG NGAY LẬP TỨC PREVIEW PLAYER TRƯỚC KHI MỞ MÀN HÌNH PHÁT CHÍNH
        if (previewPlayer != null) {
            previewPlayer.stop();
            previewPlayer.release();
            previewPlayer = null;
        }
        if (wvYouTubePreview != null) {
            wvYouTubePreview.loadUrl("about:blank");
        }
        if (video == null) return;

        context.startActivity(selectedEpisode == null
                ? PlaybackIntents.trailer(context, video)
                : PlaybackIntents.episode(context, video, selectedEpisode));
        dismiss();
    }
    /**
     * Tự động phát Trailer Preview ở ô xem trước.
     */
    @OptIn(markerClass = UnstableApi.class)
    private void setupTrailerPreview(Context context) {
        if (video == null || video.getTrailerUrl() == null || video.getTrailerUrl().isEmpty()) return;

        if (YouTubeUrls.videoId(video.getTrailerUrl()) != null) {
            playerViewPreview.setVisibility(View.GONE);
            wvYouTubePreview.setVisibility(View.VISIBLE);

            YouTubeEmbed.load(wvYouTubePreview, YouTubeUrls.videoId(video.getTrailerUrl()), true, new YouTubeEmbed.Listener() {
                @Override public void onLoading(boolean loading) {}
                @Override public void onError(String message) {
                    if (isAdded()) Toast.makeText(context, message, Toast.LENGTH_LONG).show();
                }
            });
        } else {
            wvYouTubePreview.setVisibility(View.GONE);
            playerViewPreview.setVisibility(View.VISIBLE);

            previewPlayer = new ExoPlayer.Builder(context).build();
            playerViewPreview.setPlayer(previewPlayer);

            MediaItem mediaItem = MediaItem.fromUri(Uri.parse(video.getTrailerUrl()));
            previewPlayer.setMediaItem(mediaItem);
            previewPlayer.setRepeatMode(Player.REPEAT_MODE_ONE);
            previewPlayer.setVolume(0f);
            previewPlayer.prepare();
            previewPlayer.setPlayWhenReady(true);
        }
    }

    @Override
    public void onStop() {
        if (comments != null) comments.stop();
        if (previewPlayer != null) previewPlayer.pause();
        if (wvYouTubePreview != null) {
            wvYouTubePreview.evaluateJavascript("if(window.player&&player.pauseVideo)player.pauseVideo();", null);
            wvYouTubePreview.onPause();
        }
        super.onStop();
    }

    @Override
    public void onDestroyView() {
        comments = null;
        super.onDestroyView();
        if (previewPlayer != null) {
            previewPlayer.release();
            previewPlayer = null;
        }
        if (wvYouTubePreview != null) {
            YouTubeEmbed.release(wvYouTubePreview);
            wvYouTubePreview = null;
        }
    }
}
