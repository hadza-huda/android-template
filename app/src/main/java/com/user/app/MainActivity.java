package com.user.app;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.FileInputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class MainActivity extends AppCompatActivity {

    private WebView webView;
    private ValueCallback<Uri[]> filePathCallback;

    private static final int FILE_CHOOSER_REQUEST_CODE = 1001;
    private static final int AUDIO_PERMISSION_REQUEST = 2001;
    private static final int NOTIFICATION_PERMISSION_REQUEST = 3001;

    private static final String HOME_URL =
            "https://hadza-huda.github.io/HadzaHuda-Mp3/";

    private static final String STREAM_HOST =
            "appassets.androidplatform.net";

    private final Map<String, Uri> audioFiles =
            new ConcurrentHashMap<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        webView = findViewById(R.id.webview);

        webView.getSettings().setJavaScriptEnabled(true);
        webView.getSettings().setDomStorageEnabled(true);
        webView.getSettings().setMediaPlaybackRequiresUserGesture(false);
        webView.getSettings().setAllowContentAccess(true);

        webView.addJavascriptInterface(
                new AndroidAudioBridge(),
                "AndroidAudio"
        );

        webView.setWebChromeClient(new WebChromeClient() {

            @Override
            public boolean onShowFileChooser(
                    WebView view,
                    ValueCallback<Uri[]> callback,
                    FileChooserParams params) {

                if (filePathCallback != null) {
                    filePathCallback.onReceiveValue(null);
                }

                filePathCallback = callback;

                Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("audio/*");

                try {
                    startActivityForResult(
                            intent,
                            FILE_CHOOSER_REQUEST_CODE
                    );
                } catch (Exception e) {
                    filePathCallback = null;
                    return false;
                }

                return true;
            }
        });

        webView.setWebViewClient(new WebViewClient() {

            @Override
            public WebResourceResponse shouldInterceptRequest(
                    WebView view,
                    WebResourceRequest request) {

                Uri url = request.getUrl();

                if (STREAM_HOST.equals(url.getHost())
                        && url.getPath() != null
                        && url.getPath().startsWith("/audio/")) {

                    String token = url.getLastPathSegment();
                    return streamAudio(token, request);
                }

                return super.shouldInterceptRequest(view, request);
            }

            @Override
            public boolean shouldOverrideUrlLoading(
                    WebView view,
                    WebResourceRequest request) {

                return handleUrl(request.getUrl());
            }

            @Override
            public boolean shouldOverrideUrlLoading(
                    WebView view,
                    String url) {

                return handleUrl(Uri.parse(url));
            }
        });

        if (savedInstanceState == null) {
            webView.loadUrl(HOME_URL);
        } else {
            webView.restoreState(savedInstanceState);
        }

        requestNotificationPermission();
    }

    private boolean handleUrl(Uri uri) {

        String host = uri.getHost();

        if ("hadza-huda.github.io".equals(host)) {
            return false;
        }

        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, uri);
            startActivity(intent);
        } catch (Exception e) {
            e.printStackTrace();
        }

        return true;
    }

    // =====================================
    // IZIN NOTIFIKASI
    // =====================================

    private void requestNotificationPermission() {

        if (Build.VERSION.SDK_INT >= 33) {

            if (ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED) {

                ActivityCompat.requestPermissions(
                        this,
                        new String[]{
                                Manifest.permission.POST_NOTIFICATIONS
                        },
                        NOTIFICATION_PERMISSION_REQUEST
                );
            }
        }
    }

    // =====================================
    // JAVASCRIPT BRIDGE
    // =====================================

    private class AndroidAudioBridge {

        @JavascriptInterface
        public void scanAudio() {
            runOnUiThread(() -> checkAudioPermission());
        }

        @JavascriptInterface
        public void playAudio(
                String uri,
                String title,
                String artist) {

            if (uri == null || uri.isEmpty()) return;

            Intent intent = new Intent(
                    MainActivity.this,
                    MusicService.class
            );

            intent.setAction("PLAY");
            intent.putExtra("uri", uri);
            intent.putExtra("title", title);
            intent.putExtra("artist", artist);

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ContextCompat.startForegroundService(
                        MainActivity.this,
                        intent
                );
            } else {
                startService(intent);
            }
        }

        @JavascriptInterface
        public void playQueue(String queueJson, int index) {

            if (queueJson == null || queueJson.isEmpty()) return;

            Intent intent = new Intent(
                    MainActivity.this,
                    MusicService.class
            );

            intent.setAction("QUEUE");
            intent.putExtra("queue", queueJson);
            intent.putExtra("index", index);

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ContextCompat.startForegroundService(
                        MainActivity.this,
                        intent
                );
            } else {
                startService(intent);
            }
        }

        @JavascriptInterface
        public void pauseAudio() {
            sendMusicCommand("PAUSE");
        }

        @JavascriptInterface
        public void resumeAudio() {
            sendMusicCommand("RESUME");
        }

        @JavascriptInterface
        public void stopAudio() {
            sendMusicCommand("STOP");
        }

        @JavascriptInterface
        public void nextAudio() {
            sendMusicCommand("NEXT");
        }

        @JavascriptInterface
        public void previousAudio() {
            sendMusicCommand("PREVIOUS");
        }
    }

    private void sendMusicCommand(String action) {

        Intent intent = new Intent(
                this,
                MusicService.class
        );

        intent.setAction(action);
        startService(intent);
    }

    // =====================================
    // IZIN AKSES AUDIO
    // =====================================

    private void checkAudioPermission() {

        String permission;

        if (Build.VERSION.SDK_INT >= 33) {

            permission = Manifest.permission.READ_MEDIA_AUDIO;

        } else if (Build.VERSION.SDK_INT >= 23) {

            permission = Manifest.permission.READ_EXTERNAL_STORAGE;

        } else {

            scanAudioLibrary();
            return;
        }

        if (ContextCompat.checkSelfPermission(
                this,
                permission
        ) == PackageManager.PERMISSION_GRANTED) {

            scanAudioLibrary();

        } else {

            ActivityCompat.requestPermissions(
                    this,
                    new String[]{permission},
                    AUDIO_PERMISSION_REQUEST
            );
        }
    }

    // =====================================
    // PEMINDAIAN MUSIK
    // =====================================

    private void scanAudioLibrary() {

        new Thread(() -> {

            JSONArray result = new JSONArray();
            Set<String> seen = new HashSet<>();

            try {

                if (Build.VERSION.SDK_INT >= 29) {

                    Set<String> volumes =
                            MediaStore.getExternalVolumeNames(
                                    getApplicationContext()
                            );

                    for (String volume : volumes) {

                        Uri collection =
                                MediaStore.Audio.Media.getContentUri(volume);

                        readAudioVolume(collection, result, seen);
                    }

                } else {

                    Uri collection =
                            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI;

                    readAudioVolume(collection, result, seen);
                }

            } catch (Exception e) {
                e.printStackTrace();
            }

            String json = result.toString();

            runOnUiThread(() -> {

                if (webView != null) {

                    webView.evaluateJavascript(
                            "window.onAndroidAudioScan && " +
                            "window.onAndroidAudioScan(" +
                            JSONObject.quote(json) + ");",
                            null
                    );
                }
            });

        }).start();
    }

    private void readAudioVolume(
            Uri collection,
            JSONArray result,
            Set<String> seen) {

        Cursor cursor = null;

        try {

            String[] projection = {
                    MediaStore.Audio.Media._ID,
                    MediaStore.Audio.Media.TITLE,
                    MediaStore.Audio.Media.ARTIST,
                    MediaStore.Audio.Media.ALBUM,
                    MediaStore.Audio.Media.DURATION,
                    MediaStore.Audio.Media.DISPLAY_NAME
            };

            cursor = getContentResolver().query(
                    collection,
                    projection,
                    null,
                    null,
                    MediaStore.Audio.Media.TITLE + " ASC"
            );

            if (cursor == null) return;

            int idCol = cursor.getColumnIndexOrThrow(
                    MediaStore.Audio.Media._ID
            );

            int titleCol = cursor.getColumnIndexOrThrow(
                    MediaStore.Audio.Media.TITLE
            );

            int artistCol = cursor.getColumnIndexOrThrow(
                    MediaStore.Audio.Media.ARTIST
            );

            int albumCol = cursor.getColumnIndexOrThrow(
                    MediaStore.Audio.Media.ALBUM
            );

            int durationCol = cursor.getColumnIndexOrThrow(
                    MediaStore.Audio.Media.DURATION
            );

            int nameCol = cursor.getColumnIndexOrThrow(
                    MediaStore.Audio.Media.DISPLAY_NAME
            );

            while (cursor.moveToNext()) {

                long id = cursor.getLong(idCol);

                Uri audioUri = Uri.withAppendedPath(
                        collection,
                        String.valueOf(id)
                );

                String originalUri = audioUri.toString();

                if (!seen.add(originalUri)) continue;

                String token = UUID.randomUUID().toString();

                audioFiles.put(token, audioUri);

                JSONObject track = new JSONObject();

                track.put("id", id);
                track.put("uri", originalUri);

                track.put(
                        "streamUrl",
                        "https://" + STREAM_HOST + "/audio/" + token
                );

                track.put("title", cursor.getString(titleCol));
                track.put("artist", cursor.getString(artistCol));
                track.put("album", cursor.getString(albumCol));
                track.put("duration", cursor.getLong(durationCol));
                track.put("filename", cursor.getString(nameCol));

                result.put(track);
            }

        } catch (Exception e) {

            e.printStackTrace();

        } finally {

            if (cursor != null) {
                cursor.close();
            }
        }
    }

    // =====================================
    // STREAMING AUDIO UNTUK WEBVIEW
    // =====================================

    private WebResourceResponse streamAudio(
            String token,
            WebResourceRequest request) {

        Uri audioUri = audioFiles.get(token);

        if (audioUri == null) {
            return errorResponse(404, "Not Found");
        }

        ParcelFileDescriptor pfd = null;

        try {

            pfd = getContentResolver().openFileDescriptor(
                    audioUri,
                    "r"
            );

            if (pfd == null) {
                return errorResponse(404, "Not Found");
            }

            long length = pfd.getStatSize();

            if (length < 0) {
                pfd.close();
                return errorResponse(500, "Unknown Length");
            }

            String mime = getContentResolver().getType(audioUri);

            if (mime == null) {
                mime = "audio/mpeg";
            }

            long start = 0;
            long end = length - 1;

            int status = 200;
            String reason = "OK";

            String range = null;

            for (Map.Entry<String, String> entry :
                    request.getRequestHeaders().entrySet()) {

                if ("Range".equalsIgnoreCase(entry.getKey())) {
                    range = entry.getValue();
                    break;
                }
            }

            if (range != null && range.startsWith("bytes=")) {

                try {

                    String value = range.substring(6).trim();
                    String[] parts = value.split("-", 2);

                    start = Long.parseLong(parts[0]);

                    if (parts.length > 1 && !parts[1].isEmpty()) {
                        end = Long.parseLong(parts[1]);
                    }

                    if (start < 0 || start >= length || end < start) {

                        pfd.close();

                        return rangeError(length);
                    }

                    end = Math.min(end, length - 1);

                    status = 206;
                    reason = "Partial Content";

                } catch (Exception e) {

                    pfd.close();

                    return rangeError(length);
                }
            }

            long contentLength = end - start + 1;

            FileInputStream fileStream =
                    new FileInputStream(pfd.getFileDescriptor());

            long skipped = 0;

            while (skipped < start) {

                long n = fileStream.skip(start - skipped);

                if (n <= 0) {

                    fileStream.close();
                    pfd.close();

                    return errorResponse(500, "Cannot Seek");
                }

                skipped += n;
            }

            InputStream limited = new LimitedInputStream(
                    fileStream,
                    contentLength
            );

            Map<String, String> headers =
                    new java.util.HashMap<>();

            headers.put("Accept-Ranges", "bytes");
            headers.put("Access-Control-Allow-Origin", "*");
            headers.put("Cache-Control", "no-store");

            headers.put(
                    "Content-Length",
                    String.valueOf(contentLength)
            );

            if (status == 206) {

                headers.put(
                        "Content-Range",
                        "bytes " + start + "-" + end + "/" + length
                );
            }

            return new WebResourceResponse(
                    mime,
                    null,
                    status,
                    reason,
                    headers,
                    limited
            );

        } catch (Exception e) {

            e.printStackTrace();

            if (pfd != null) {
                try {
                    pfd.close();
                } catch (Exception ignored) {
                }
            }

            return errorResponse(500, "Audio Read Error");
        }
    }

    private WebResourceResponse rangeError(long length) {

        Map<String, String> headers =
                new java.util.HashMap<>();

        headers.put(
                "Content-Range",
                "bytes */" + length
        );

        return new WebResourceResponse(
                "text/plain",
                "UTF-8",
                416,
                "Range Not Satisfiable",
                headers,
                null
        );
    }

    private WebResourceResponse errorResponse(
            int status,
            String reason) {

        return new WebResourceResponse(
                "text/plain",
                "UTF-8",
                status,
                reason,
                new java.util.HashMap<>(),
                null
        );
    }

    private static class LimitedInputStream
            extends FilterInputStream {

        private long remaining;

        LimitedInputStream(InputStream input, long length) {
            super(input);
            remaining = length;
        }

        @Override
        public int read() throws IOException {

            if (remaining <= 0) return -1;

            int value = super.read();

            if (value != -1) {
                remaining--;
            }

            return value;
        }

        @Override
        public int read(
                byte[] buffer,
                int offset,
                int count) throws IOException {

            if (remaining <= 0) return -1;

            int allowed = (int) Math.min(count, remaining);

            int read = super.read(buffer, offset, allowed);

            if (read > 0) {
                remaining -= read;
            }

            return read;
        }
    }

    // =====================================
    // HASIL PERMINTAAN IZIN
    // =====================================

    @Override
    public void onRequestPermissionsResult(
            int requestCode,
            String[] permissions,
            int[] grantResults) {

        super.onRequestPermissionsResult(
                requestCode,
                permissions,
                grantResults
        );

        if (requestCode == AUDIO_PERMISSION_REQUEST) {

            if (grantResults.length > 0 &&
                    grantResults[0] == PackageManager.PERMISSION_GRANTED) {

                scanAudioLibrary();

            } else if (webView != null) {

                webView.evaluateJavascript(
                        "window.onAndroidAudioPermissionDenied && " +
                        "window.onAndroidAudioPermissionDenied();",
                        null
                );
            }
        }
    }

    // =====================================
    // PEMILIHAN FILE AUDIO
    // =====================================

    @Override
    protected void onActivityResult(
            int requestCode,
            int resultCode,
            Intent data) {

        super.onActivityResult(
                requestCode,
                resultCode,
                data
        );

        if (requestCode == FILE_CHOOSER_REQUEST_CODE) {

            if (filePathCallback == null) return;

            Uri[] results = null;

            if (resultCode == Activity.RESULT_OK &&
                    data != null &&
                    data.getData() != null) {

                results = new Uri[]{data.getData()};
            }

            filePathCallback.onReceiveValue(results);
            filePathCallback = null;
        }
    }

    // =====================================
    // TOMBOL KEMBALI
    // =====================================

    @Override
    public void onBackPressed() {

        if (webView != null && webView.canGoBack()) {

            webView.goBack();

        } else {

            super.onBackPressed();
        }
    }

    // =====================================
    // SIMPAN STATUS WEBVIEW
    // =====================================

    @Override
    protected void onSaveInstanceState(Bundle outState) {

        if (webView != null) {
            webView.saveState(outState);
        }

        super.onSaveInstanceState(outState);
    }

    // =====================================
    // TUTUP APLIKASI
    // =====================================

    @Override
    protected void onDestroy() {

        if (filePathCallback != null) {

            filePathCallback.onReceiveValue(null);
            filePathCallback = null;
        }

        if (webView != null) {

            webView.destroy();
            webView = null;
        }

        audioFiles.clear();

        super.onDestroy();
    }
}
