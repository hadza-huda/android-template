package com.aira.mp3;

import android.Manifest;
import android.content.ContentUris;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends AppCompatActivity {

    private static final String PWA_URL = "https://hadza-huda.github.io/AIRA-MP3-GEMINI/";

    private static MainActivity instance;

    private WebView webView;
    private ValueCallback<Uri[]> filePathCallback;

    private final ActivityResultLauncher<Intent> fileChooserLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (filePathCallback == null) return;
                Uri[] results = null;
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    Intent data = result.getData();
                    if (data.getClipData() != null) {
                        int count = data.getClipData().getItemCount();
                        results = new Uri[count];
                        for (int i = 0; i < count; i++) {
                            results[i] = data.getClipData().getItemAt(i).getUri();
                        }
                    } else if (data.getData() != null) {
                        results = new Uri[]{data.getData()};
                    }
                }
                filePathCallback.onReceiveValue(results);
                filePathCallback = null;
            });

    private final ActivityResultLauncher<String[]> permissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), grants -> {
                Boolean audioGranted = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                        ? grants.get(Manifest.permission.READ_MEDIA_AUDIO)
                        : grants.get(Manifest.permission.READ_EXTERNAL_STORAGE);
                if (Boolean.TRUE.equals(audioGranted)) {
                    new Thread(this::pushMediaStoreToWebView).start();
                }
            });

    public static void pushProgressFromService(long posMs, long durMs, boolean isPlaying) {
        MainActivity act = instance;
        if (act == null || act.webView == null) return;
        act.runOnUiThread(() -> {
            String js = "if(window.syncNativeProgress){window.syncNativeProgress("
                    + posMs + "," + durMs + "," + isPlaying + ");}";
            act.webView.evaluateJavascript(js, null);
        });
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        instance = this;
        setContentView(R.layout.activity_main);

        webView = findViewById(R.id.webview);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(true);

        webView.addJavascriptInterface(new AndroidAudioBridge(), "AndroidAudio");

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return false;
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback, FileChooserParams params) {
                if (filePathCallback != null) {
                    filePathCallback.onReceiveValue(null);
                }
                filePathCallback = callback;

                Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("audio/*");
                intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);

                try {
                    fileChooserLauncher.launch(Intent.createChooser(intent, "Pilih Lagu"));
                } catch (Exception e) {
                    filePathCallback = null;
                    return false;
                }
                return true;
            }
        });

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (webView != null && webView.canGoBack()) {
                    webView.goBack();
                } else {
                    setEnabled(false);
                    getOnBackPressedDispatcher().onBackPressed();
                }
            }
        });

        requestRuntimePermissionsIfNeeded();
        webView.loadUrl(PWA_URL);
    }

    @Override
    protected void onDestroy() {
        if (instance == this) {
            instance = null;
        }
        super.onDestroy();
    }

    private void requestRuntimePermissionsIfNeeded() {
        List<String> needed = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                needed.add(Manifest.permission.READ_MEDIA_AUDIO);
            }
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                needed.add(Manifest.permission.POST_NOTIFICATIONS);
            }
        } else {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                needed.add(Manifest.permission.READ_EXTERNAL_STORAGE);
            }
        }
        if (!needed.isEmpty()) {
            permissionLauncher.launch(needed.toArray(new String[0]));
        }
    }

    private void pushMediaStoreToWebView() {
        JSONArray arr = new JSONArray();
        Uri collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI;
        String[] projection = {
                MediaStore.Audio.Media._ID,
                MediaStore.Audio.Media.TITLE,
                MediaStore.Audio.Media.ARTIST
        };
        String selection = MediaStore.Audio.Media.IS_MUSIC + " != 0";

        try (Cursor cursor = getContentResolver().query(collection, projection, selection, null, MediaStore.Audio.Media.TITLE + " ASC")) {
            if (cursor != null) {
                int idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID);
                int titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE);
                int artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST);

                while (cursor.moveToNext()) {
                    long id = cursor.getLong(idCol);
                    Uri contentUri = ContentUris.withAppendedId(collection, id);
                    JSONObject item = new JSONObject();
                    item.put("title", cursor.getString(titleCol));
                    item.put("artist", cursor.getString(artistCol));
                    item.put("uri", contentUri.toString());
                    arr.put(item);
                }
            }
        } catch (Exception ignored) {
        }

        final String jsonArg = JSONObject.quote(arr.toString());
        runOnUiThread(() -> webView.evaluateJavascript("window.receiveNativeTracks(" + jsonArg + ");", null));
    }

    private void sendServiceAction(String action, String uri, String title, String artist, String repeatMode, long seekMs) {
        try {
            Intent intent = new Intent(this, MusicService.class);
            intent.setAction(action);
            if (uri != null) intent.putExtra("EXTRA_URI", uri);
            if (title != null) intent.putExtra("EXTRA_TITLE", title);
            if (artist != null) intent.putExtra("EXTRA_ARTIST", artist);
            if (repeatMode != null) intent.putExtra("EXTRA_REPEAT", repeatMode);
            if (seekMs >= 0) intent.putExtra("EXTRA_SEEK_MS", seekMs);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(intent);
            } else {
                startService(intent);
            }
        } catch (Exception ignored) {
        }
    }

    private class AndroidAudioBridge {
        @JavascriptInterface
        public void scanMediaStore() {
            boolean granted = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                    ? ContextCompat.checkSelfPermission(MainActivity.this, Manifest.permission.READ_MEDIA_AUDIO) == PackageManager.PERMISSION_GRANTED
                    : ContextCompat.checkSelfPermission(MainActivity.this, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
            if (!granted) {
                runOnUiThread(() -> requestRuntimePermissionsIfNeeded());
                return;
            }
            new Thread(MainActivity.this::pushMediaStoreToWebView).start();
        }

        @JavascriptInterface
        public void playUri(String uri, String title, String artist) {
            runOnUiThread(() -> sendServiceAction("PLAY_URI", uri, title, artist, null, -1L));
        }

        @JavascriptInterface
        public void pauseNative() {
            runOnUiThread(() -> sendServiceAction("PAUSE", null, null, null, null, -1L));
        }

        @JavascriptInterface
        public void resumeNative() {
            runOnUiThread(() -> sendServiceAction("RESUME", null, null, null, null, -1L));
        }

        @JavascriptInterface
        public void seekNative(long positionMs) {
            runOnUiThread(() -> sendServiceAction("SEEK_TO", null, null, null, null, Math.max(0L, positionMs)));
        }

        @JavascriptInterface
        public void syncTrack(String title, String artist) {
            runOnUiThread(() -> sendServiceAction("SYNC_TRACK", null, title, artist, null, -1L));
        }

        @JavascriptInterface
        public void setRepeatMode(String mode) {
            runOnUiThread(() -> sendServiceAction("SET_REPEAT", null, null, null, mode, -1L));
        }
    }
}
