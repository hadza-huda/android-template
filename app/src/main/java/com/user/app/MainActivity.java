package com.user.app;

import android.os.Bundle;
import android.content.Intent;
import android.content.ContentUris;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.database.Cursor;
import android.provider.MediaStore;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.ValueCallback;
import android.webkit.JavascriptInterface;

import androidx.appcompat.app.AppCompatActivity;

import org.json.JSONArray;
import org.json.JSONObject;

public class MainActivity extends AppCompatActivity {

    private WebView webView;
    private ValueCallback<Uri[]> filePathCallback;

    private static final int FILE_CHOOSER_REQUEST_CODE = 1001;
    private static final int AUDIO_PERMISSION_REQUEST = 2001;

    private static final String HOME_URL =
            "https://hadza-huda.github.io/darussalam-music/";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        webView = findViewById(R.id.webview);

        webView.getSettings().setJavaScriptEnabled(true);
        webView.getSettings().setDomStorageEnabled(true);
        webView.getSettings().setMediaPlaybackRequiresUserGesture(false);

        webView.addJavascriptInterface(
                new AndroidAudioBridge(),
                "AndroidAudio"
        );

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(
                    WebView webView,
                    ValueCallback<Uri[]> callback,
                    FileChooserParams fileChooserParams) {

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
    }

    private class AndroidAudioBridge {

        @JavascriptInterface
        public void scanAudio() {
            runOnUiThread(() -> {

                String permission;

                if (android.os.Build.VERSION.SDK_INT >= 33) {
                    permission = "android.permission.READ_MEDIA_AUDIO";
                } else if (android.os.Build.VERSION.SDK_INT >= 23) {
                    permission = "android.permission.READ_EXTERNAL_STORAGE";
                } else {
                    scanAudioLibrary();
                    return;
                }

                if (checkSelfPermission(permission)
                        == PackageManager.PERMISSION_GRANTED) {
                    scanAudioLibrary();
                } else {
                    requestPermissions(
                            new String[]{permission},
                            AUDIO_PERMISSION_REQUEST
                    );
                }
            });
        }
    }

    private void scanAudioLibrary() {
        new Thread(() -> {
            JSONArray result = new JSONArray();

            Cursor cursor = null;

            try {
                Uri collection =
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI;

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

                if (cursor != null) {
                    int idCol = cursor.getColumnIndexOrThrow(
                            MediaStore.Audio.Media._ID);
                    int titleCol = cursor.getColumnIndexOrThrow(
                            MediaStore.Audio.Media.TITLE);
                    int artistCol = cursor.getColumnIndexOrThrow(
                            MediaStore.Audio.Media.ARTIST);
                    int albumCol = cursor.getColumnIndexOrThrow(
                            MediaStore.Audio.Media.ALBUM);
                    int durationCol = cursor.getColumnIndexOrThrow(
                            MediaStore.Audio.Media.DURATION);
                    int nameCol = cursor.getColumnIndexOrThrow(
                            MediaStore.Audio.Media.DISPLAY_NAME);

                    while (cursor.moveToNext()) {
                        long id = cursor.getLong(idCol);

                        Uri contentUri = ContentUris.withAppendedId(
                                collection, id
                        );

                        JSONObject track = new JSONObject();

                        track.put("id", id);
                        track.put("uri", contentUri.toString());
                        track.put("title", cursor.getString(titleCol));
                        track.put("artist", cursor.getString(artistCol));
                        track.put("album", cursor.getString(albumCol));
                        track.put("duration", cursor.getLong(durationCol));
                        track.put("filename", cursor.getString(nameCol));

                        result.put(track);
                    }
                }

            } catch (Exception e) {
                e.printStackTrace();
            } finally {
                if (cursor != null) {
                    cursor.close();
                }
            }

            final String json = result.toString();

            runOnUiThread(() -> {
                webView.evaluateJavascript(
                        "window.onAndroidAudioScan && " +
                        "window.onAndroidAudioScan(" + JSONObject.quote(json) + ");",
                        null
                );
            });

        }).start();
    }

    @Override
    public void onRequestPermissionsResult(
            int requestCode,
            String[] permissions,
            int[] grantResults) {

        super.onRequestPermissionsResult(
                requestCode, permissions, grantResults
        );

        if (requestCode == AUDIO_PERMISSION_REQUEST) {
            if (grantResults.length > 0 &&
                    grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                scanAudioLibrary();
            } else {
                webView.evaluateJavascript(
                        "window.onAndroidAudioPermissionDenied && " +
                        "window.onAndroidAudioPermissionDenied();",
                        null
                );
            }
        }
    }

    @Override
    protected void onActivityResult(
            int requestCode,
            int resultCode,
            Intent data) {

        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode == FILE_CHOOSER_REQUEST_CODE) {
            if (filePathCallback == null) return;

            Uri[] results = null;

            if (resultCode == RESULT_OK && data != null) {
                Uri uri = data.getData();

                if (uri != null) {
                    results = new Uri[]{uri};
                }
            }

            filePathCallback.onReceiveValue(results);
            filePathCallback = null;
        }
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

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        if (webView != null) {
            webView.saveState(outState);
        }
        super.onSaveInstanceState(outState);
    }

    @Override
    protected void onDestroy() {
        if (filePathCallback != null) {
            filePathCallback.onReceiveValue(null);
            filePathCallback = null;
        }

        if (webView != null) {
            webView.destroy();
        }

        super.onDestroy();
    }
}
