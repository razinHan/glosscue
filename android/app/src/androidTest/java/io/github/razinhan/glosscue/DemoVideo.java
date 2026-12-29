package io.github.razinhan.glosscue;

import android.app.Activity;
import android.content.Intent;
import android.content.res.AssetFileDescriptor;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.SurfaceTexture;
import android.media.MediaMetadata;
import android.media.MediaPlayer;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Plays the cartoon like a video app does. It is Java, because the tests' own app has no Kotlin inside. */
public class DemoVideo extends Activity implements TextureView.SurfaceTextureListener {
    private MediaPlayer player;
    private MediaSession session;
    private LinearLayout page;
    private TextureView video;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(Color.BLACK);
        video = new TextureView(this);
        video.setSurfaceTextureListener(this);
        page.addView(video);
        LinearLayout about = new LinearLayout(this);
        about.setOrientation(LinearLayout.VERTICAL);
        about.setBackgroundColor(Color.WHITE);
        about.setPadding(dp(18), dp(84), dp(18), 0); // the subs of an upright phone float over the first part
        about.addView(words("대충 캠핑 1화", 20, Color.rgb(20, 24, 36)));
        about.addView(words("A pretend video app", 14, Color.rgb(100, 104, 120)));
        Button share = new Button(this);
        share.setText("Share");
        share.setOnClickListener(v -> startActivity(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "https://youtu.be/campingep01")
            .setClassName("io.github.razinhan.glosscue", "io.github.razinhan.glosscue.ConfirmActivity")));
        about.addView(share, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        for (int i = 0; i < 5; i++) {
            View row = new View(this);
            row.setBackgroundColor(Color.rgb(236, 237, 241));
            LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(66));
            size.topMargin = dp(14);
            about.addView(row, size);
        }
        page.addView(about, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(page);
        fit(getResources().getConfiguration());
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }

    private TextView words(String text, int size, int color) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, size);
        view.setTextColor(color);
        view.setPadding(0, dp(3), 0, dp(3));
        return view;
    }

    /** Upright: at the top. Sideways: the whole screen. */
    private void fit(Configuration now) {
        boolean wide = now.orientation == Configuration.ORIENTATION_LANDSCAPE;
        int width = getResources().getDisplayMetrics().widthPixels;
        getWindow().setDecorFitsSystemWindows(false);
        if (getWindow().getInsetsController() != null) getWindow().getInsetsController().hide(WindowInsets.Type.systemBars());
        LinearLayout.LayoutParams size = wide ? new LinearLayout.LayoutParams(getWindowManager().getMaximumWindowMetrics().getBounds().height() * 16 / 9, LinearLayout.LayoutParams.MATCH_PARENT)
            : new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, width * 9 / 16);
        size.gravity = Gravity.CENTER_HORIZONTAL;
        video.setLayoutParams(size);
        page.getChildAt(1).setVisibility(wide ? View.GONE : View.VISIBLE);
    }

    @Override public void onConfigurationChanged(Configuration now) {
        super.onConfigurationChanged(now);
        fit(now);
    }

    @Override public void onSurfaceTextureAvailable(SurfaceTexture texture, int width, int height) {
        try (AssetFileDescriptor file = getAssets().openFd("demo.mp4")) {
            player = new MediaPlayer();
            player.setDataSource(file);
            player.setSurface(new Surface(texture));
            player.prepare();
        } catch (java.io.IOException problem) {
            throw new RuntimeException(problem);
        }
        session = new MediaSession(this, "demo");
        session.setMetadata(new MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, "대충 캠핑 1화")
            .putLong(MediaMetadata.METADATA_KEY_DURATION, 300_000).build());
        session.setActive(true);
        from(getIntent());
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        from(intent);
    }

    private void from(Intent intent) {
        int place = intent.getIntExtra("from", 0);
        float speed = intent.getIntExtra("percent", 100) / 100f; // a pretend phone is slow, so it records in slow motion
        player.setOnSeekCompleteListener(p -> {
            p.setPlaybackParams(p.getPlaybackParams().setSpeed(speed)); // this also starts it
            session.setPlaybackState(new PlaybackState.Builder().setState(PlaybackState.STATE_PLAYING, place, speed).build());
        });
        player.seekTo(place, MediaPlayer.SEEK_CLOSEST);
    }

    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture texture, int width, int height) {}
    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture texture) { return true; }
    @Override public void onSurfaceTextureUpdated(SurfaceTexture texture) {}

    @Override protected void onDestroy() {
        super.onDestroy();
        if (player != null) player.release();
        if (session != null) session.release();
    }
}
