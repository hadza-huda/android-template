package com.aira.mp3;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.session.MediaSession;

public class MusicService extends Service {

    public static final String CHANNEL_ID = "aira_mp3_playback";
    public static final int NOTIFICATION_ID = 1001;

    private ExoPlayer player;
    private MediaSession mediaSession;
    private final Handler progressHandler = new Handler(Looper.getMainLooper());
    private String currentTitle = "AIRA MP3 ;)";
    private String currentArtist = "Siap memutar audio";
    private String repeatMode = "off";

    private final Runnable progressRunnable = new Runnable() {
        @Override
        public void run() {
            if (player != null) {
                long posMs = Math.max(0L, player.getCurrentPosition());
                long dur = player.getDuration();
                long durMs = (dur == C.TIME_UNSET || dur < 0) ? 0L : dur;
                boolean isPlaying = player.isPlaying();
                MainActivity.pushProgressFromService(posMs, durMs, isPlaying);
            }
            progressHandler.postDelayed(this, 500L);
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannel();
        player = new ExoPlayer.Builder(this).build();
        mediaSession = new MediaSession.Builder(this, player).build();
        progressHandler.post(progressRunnable);
    }

    @Override
    public int onStartCommand(@Nullable Intent intent, int flags, int startId) {
        if (intent != null && intent.getAction() != null) {
            String action = intent.getAction();
            String title = intent.getStringExtra("EXTRA_TITLE");
            String artist = intent.getStringExtra("EXTRA_ARTIST");
            String repeat = intent.getStringExtra("EXTRA_REPEAT");
            String uriStr = intent.getStringExtra("EXTRA_URI");
            long seekMs = intent.getLongExtra("EXTRA_SEEK_MS", -1L);

            if (title != null && !title.isEmpty()) currentTitle = title;
            if (artist != null && !artist.isEmpty()) currentArtist = artist;
            if (repeat != null && !repeat.isEmpty()) {
                repeatMode = repeat;
                applyRepeatMode(repeatMode);
            }

            switch (action) {
                case "PLAY_URI":
                    if (uriStr != null && !uriStr.isEmpty()) {
                        player.setMediaItem(MediaItem.fromUri(Uri.parse(uriStr)));
                        player.prepare();
                        player.play();
                    }
                    break;
                case "PAUSE":
                    player.pause();
                    break;
                case "RESUME":
                    player.play();
                    break;
                case "SEEK_TO":
                    if (seekMs >= 0L) {
                        player.seekTo(seekMs);
                    }
                    break;
                case "STOP":
                    player.stop();
                    stopForeground(true);
                    stopSelf();
                    return START_NOT_STICKY;
                case "SYNC_TRACK":
                case "SET_REPEAT":
                default:
                    break;
            }
        }

        startForeground(NOTIFICATION_ID, buildNotification());
        return START_STICKY;
    }

    private void applyRepeatMode(String mode) {
        if (player == null) return;
        switch (mode) {
            case "one":
                player.setRepeatMode(Player.REPEAT_MODE_ONE);
                break;
            case "all":
                player.setRepeatMode(Player.REPEAT_MODE_ALL);
                break;
            case "off":
            default:
                player.setRepeatMode(Player.REPEAT_MODE_OFF);
                break;
        }
    }

    private int resolveNotificationIcon() {
        int resId = getResources().getIdentifier("aira", "drawable", getPackageName());
        return resId != 0 ? resId : android.R.drawable.ic_media_play;
    }

    private Notification buildNotification() {
        Intent openIntent = new Intent(this, MainActivity.class);
        PendingIntent contentIntent = PendingIntent.getActivity(
                this,
                0,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(resolveNotificationIcon())
                .setContentTitle(currentTitle)
                .setContentText(currentArtist + " • Repeat: " + repeatMode)
                .setContentIntent(contentIntent)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .build();
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "Pemutaran AIRA MP3",
                    NotificationManager.IMPORTANCE_LOW
            );
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(channel);
            }
        }
    }

    @Override
    public void onDestroy() {
        progressHandler.removeCallbacks(progressRunnable);
        if (mediaSession != null) {
            mediaSession.release();
            mediaSession = null;
        }
        if (player != null) {
            player.release();
            player = null;
        }
        super.onDestroy();
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
