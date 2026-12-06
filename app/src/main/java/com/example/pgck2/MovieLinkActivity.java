package com.example.pgck2;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;

public class MovieLinkActivity extends Activity {
    static final String SHARED_MOVIE_ID = "shared_movie_id";

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        Uri link = getIntent().getData();
        if (Intent.ACTION_VIEW.equals(getIntent().getAction()) && link != null
                && "pcgkcinema".equals(link.getScheme()) && "movie".equals(link.getEncodedAuthority())
                && "/open".equals(link.getPath())) {
            String movieId = link.getQueryParameter("id");
            if (MovieShare.validMovieId(movieId)) {
                startActivity(new Intent(this, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        .putExtra(SHARED_MOVIE_ID, movieId));
                finish();
                return;
            }
        }
        Toast.makeText(this, "Link chia sẻ phim không hợp lệ.", Toast.LENGTH_SHORT).show();
        finish();
    }
}
