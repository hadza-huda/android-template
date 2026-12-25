package com.user.app;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;

import androidx.annotation.Nullable;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MediaMetadata;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.session.MediaSession;
import androidx.media3.session.MediaSessionService;

public class MusicService extends MediaSessionService {

    private ExoPlayer player;
    private MediaSession mediaSession;

    @Override
    public void onCreate() {
        super.onCreate();

        player = new ExoPlayer.Builder(this).build();

        mediaSession = new MediaSession.Builder(this, player)
                .build();
    }

    @Nullable
    @Override
    public MediaSession onGetSession(
            MediaSession.ControllerInfo controllerInfo) {
        return mediaSession;
    }

    @Override
    public int onStartCommand(
            Intent intent,
            int flags,
            int startId) {

        if (intent != null) {
            String action = intent.getAction();

            if ("PLAY".equals(action)) {
                String uri = intent.getStringExtra("uri");
                String title = intent.getStringExtra("title");
                String artist = intent.getStringExtra("artist");

                if (uri != null && !uri.isEmpty()) {
                    playTrack(uri, title, artist);
                }
            }

            if ("PAUSE".equals(action)) {
                player.pause();
            }

            if ("RESUME".equals(action)) {
                player.play();
            }

            if ("STOP".equals(action)) {
                player.stop();
                player.clearMediaItems();
            }

            if ("NEXT".equals(action)) {
                if (player.hasNextMediaItem()) {
                    player.seekToNextMediaItem();
                    player.play();
                }
            }

            if ("PREVIOUS".equals(action)) {
                if (player.hasPreviousMediaItem()) {
                    player.seekToPreviousMediaItem();
                    player.play();
                }
            }
        }

        return super.onStartCommand(intent, flags, startId);
    }

    private void playTrack(
            String uri,
            String title,
            String artist) {

        MediaMetadata metadata = new MediaMetadata.Builder()
                .setTitle(title == null ? "AIRA MP3" : title)
                .setArtist(artist == null ? "Unknown Artist" : artist)
                .build();

        MediaItem item = new MediaItem.Builder()
                .setUri(Uri.parse(uri))
                .setMediaMetadata(metadata)
                .build();

        player.setMediaItem(item);
        player.prepare();
        player.play();
    }

    @Override
    public void onDestroy() {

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
}
