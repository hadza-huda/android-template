package com.user.app;

import android.content.Intent;
import android.net.Uri;

import androidx.annotation.Nullable;
import androidx.media3.common.AudioAttributes;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MediaMetadata;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.session.MediaSession;
import androidx.media3.session.MediaSessionService;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public class MusicService extends MediaSessionService {

    private ExoPlayer player;
    private MediaSession mediaSession;

    @Override
    public void onCreate() {
        super.onCreate();

        player = new ExoPlayer.Builder(this).build();

        // Pengaturan audio dan fokus suara Android
        player.setAudioAttributes(
                AudioAttributes.DEFAULT,
                true
        );

        // Menghentikan atau menjeda audio ketika headphone dilepas
        player.setHandleAudioBecomingNoisy(true);

        // Membuat Media Session untuk notifikasi dan lock screen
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

        if (intent != null && player != null) {

            String action = intent.getAction();

            if ("PLAY".equals(action)) {

                String uri = intent.getStringExtra("uri");
                String title = intent.getStringExtra("title");
                String artist = intent.getStringExtra("artist");

                if (uri != null && !uri.isEmpty()) {
                    playTrack(uri, title, artist);
                }
            }

            else if ("QUEUE".equals(action)) {

                String queueJson =
                        intent.getStringExtra("queue");

                int startIndex =
                        intent.getIntExtra("index", 0);

                if (queueJson != null) {
                    playQueue(queueJson, startIndex);
                }
            }

            else if ("PAUSE".equals(action)) {
                player.pause();
            }

            else if ("RESUME".equals(action)) {
                player.play();
            }

            else if ("STOP".equals(action)) {
                player.stop();
                player.clearMediaItems();
            }

            else if ("NEXT".equals(action)) {

                if (player.hasNextMediaItem()) {
                    player.seekToNextMediaItem();
                    player.play();
                }
            }

            else if ("PREVIOUS".equals(action)) {

                if (player.hasPreviousMediaItem()) {
                    player.seekToPreviousMediaItem();
                    player.play();

                } else if (player.getCurrentPosition() > 3000) {
                    player.seekTo(0);
                }
            }

            // REPEAT OFF
            else if ("REPEAT_OFF".equals(action)) {
                player.setRepeatMode(
                        Player.REPEAT_MODE_OFF
                );
            }

            // REPEAT ONE
            else if ("REPEAT_ONE".equals(action)) {
                player.setRepeatMode(
                        Player.REPEAT_MODE_ONE
                );
            }

            // REPEAT ALL
            else if ("REPEAT_ALL".equals(action)) {
                player.setRepeatMode(
                        Player.REPEAT_MODE_ALL
                );
            }
        }

        return super.onStartCommand(intent, flags, startId);
    }

    // MEMUTAR SATU LAGU

    private void playTrack(
            String uri,
            String title,
            String artist) {

        MediaMetadata metadata =
                new MediaMetadata.Builder()
                        .setTitle(
                                title == null || title.isEmpty()
                                        ? "AIRA MP3" : title
                        )
                        .setArtist(
                                artist == null || artist.isEmpty()
                                        ? "Unknown Artist" : artist
                        )
                        .build();

        MediaItem item =
                new MediaItem.Builder()
                        .setUri(Uri.parse(uri))
                        .setMediaMetadata(metadata)
                        .build();

        player.setMediaItem(item);
        player.prepare();
        player.play();
    }

    // MEMUTAR DAFTAR LAGU

    private void playQueue(
            String queueJson,
            int startIndex) {

        try {

            JSONArray array = new JSONArray(queueJson);

            List<MediaItem> items = new ArrayList<>();

            for (int i = 0; i < array.length(); i++) {

                JSONObject track = array.getJSONObject(i);

                String uri = track.optString("uri", "");

                if (uri.isEmpty()) continue;

                String title =
                        track.optString("title", "AIRA MP3");

                String artist =
                        track.optString("artist", "Unknown Artist");

                MediaMetadata metadata =
                        new MediaMetadata.Builder()
                                .setTitle(title)
                                .setArtist(artist)
                                .build();

                MediaItem item =
                        new MediaItem.Builder()
                                .setUri(Uri.parse(uri))
                                .setMediaMetadata(metadata)
                                .build();

                items.add(item);
            }

            if (items.isEmpty()) return;

            int index = Math.max(
                    0,
                    Math.min(startIndex, items.size() - 1)
            );

            player.setMediaItems(items, index, 0);
            player.prepare();
            player.play();

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    // MENUTUP SERVICE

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
