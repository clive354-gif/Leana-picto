package fr.leana.parle;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.content.pm.PackageManager;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import androidx.core.content.FileProvider;
import androidx.webkit.WebViewAssetLoader;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** Léana parle : l'appli web embarquée, en plein écran, écran toujours allumé, voix Android. */
public class MainActivity extends Activity implements TextToSpeech.OnInitListener {

    private static final int PICK = 41;
    private WebView web;
    private TextToSpeech tts;
    private boolean ttsReady = false;
    private ValueCallback<Uri[]> pending;
    private PermissionRequest micRequest;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        tts = new TextToSpeech(this, this);

        final WebViewAssetLoader loader = new WebViewAssetLoader.Builder()
                .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(this))
                .build();

        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setTextZoom(100);
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        web.addJavascriptInterface(new Bridge(), "Native");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                return loader.shouldInterceptRequest(r.getUrl());
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onPermissionRequest(final PermissionRequest r) {
                runOnUiThread(() -> {
                    if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                        r.grant(r.getResources());
                    } else {
                        micRequest = r;
                        requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO}, 7);
                    }
                });
            }
            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (pending != null) pending.onReceiveValue(null);
                pending = cb;
                Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                String[] types = p.getAcceptTypes();
                i.setType(types != null && types.length > 0 && types[0].length() > 0 ? types[0] : "*/*");
                try { startActivityForResult(Intent.createChooser(i, "Choisir"), PICK); }
                catch (Exception e) { pending = null; return false; }
                return true;
            }
        });
        setContentView(web);
        web.loadUrl("https://appassets.androidplatform.net/assets/index.html");
        immersive();
    }

    private void immersive() {
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            WindowInsetsController c = getWindow().getInsetsController();
            if (c != null) {
                c.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        } else {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
        }
    }

    @Override
    public void onWindowFocusChanged(boolean f) {
        super.onWindowFocusChanged(f);
        if (f) immersive();
    }

    @Override
    public void onInit(int status) {
        if (status == TextToSpeech.SUCCESS) {
            tts.setLanguage(Locale.FRANCE);
            Voice v = autoVoice();
            if (v != null) tts.setVoice(v);
            ttsReady = true;
        }
    }

    /** Voix française douce par défaut : voix féminine Google installée sur la tablette si possible. */
    private Voice autoVoice() {
        try {
            Voice best = null;
            for (Voice v : tts.getVoices()) {
                if (!"fra".equals(v.getLocale().getISO3Language())) continue;
                if (v.isNetworkConnectionRequired()) continue;
                String n = v.getName().toLowerCase(Locale.ROOT);
                if (n.contains("x-frc") || n.contains("x-fra")) return v;
                if (best == null) best = v;
            }
            return best;
        } catch (Exception e) { return null; }
    }

    @Override
    public void onBackPressed() {
        // Ne quitte jamais l'appli par accident : ferme seulement un panneau ouvert.
        web.evaluateJavascript("window.onBack&&window.onBack()", null);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == PICK && pending != null) {
            Uri u = (res == RESULT_OK && data != null) ? data.getData() : null;
            pending.onReceiveValue(u != null ? new Uri[]{u} : null);
            pending = null;
        }
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        if (code == 7 && micRequest != null) {
            if (res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED) micRequest.grant(micRequest.getResources());
            else micRequest.deny();
            micRequest = null;
        }
    }

    @Override
    protected void onDestroy() {
        if (tts != null) tts.shutdown();
        super.onDestroy();
    }

    private class Bridge {
        @JavascriptInterface
        public void speak(String text, double rate, double pitch, double vol, String voice) {
            if (!ttsReady) return;
            try {
                if (voice != null && voice.length() > 0) {
                    for (Voice v : tts.getVoices()) if (v.getName().equals(voice)) { tts.setVoice(v); break; }
                } else {
                    Voice v = autoVoice();
                    if (v != null) tts.setVoice(v);
                }
            } catch (Exception ignored) {}
            tts.setSpeechRate((float) rate);
            tts.setPitch((float) pitch);
            Bundle p = new Bundle();
            p.putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, (float) vol);
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, p, "leana");
        }

        @JavascriptInterface
        public String voices() {
            JSONArray a = new JSONArray();
            if (!ttsReady) return a.toString();
            try {
                for (Voice v : tts.getVoices()) {
                    if (!"fra".equals(v.getLocale().getISO3Language())) continue;
                    JSONObject o = new JSONObject();
                    String label = v.getName() + (v.isNetworkConnectionRequired() ? " (internet)" : "");
                    o.put("name", v.getName());
                    o.put("label", label);
                    o.put("lang", v.getLocale().toLanguageTag());
                    a.put(o);
                }
            } catch (Exception ignored) {}
            return a.toString();
        }

        @JavascriptInterface
        public void saveBackup(String json) {
            runOnUiThread(() -> {
                try {
                    File f = new File(getCacheDir(), "leana-sauvegarde.json");
                    try (FileOutputStream o = new FileOutputStream(f)) { o.write(json.getBytes(StandardCharsets.UTF_8)); }
                    Uri u = FileProvider.getUriForFile(MainActivity.this, "fr.leana.parle.files", f);
                    Intent i = new Intent(Intent.ACTION_SEND);
                    i.setType("application/json");
                    i.putExtra(Intent.EXTRA_STREAM, u);
                    i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    startActivity(Intent.createChooser(i, "Enregistrer la sauvegarde"));
                } catch (Exception e) {
                    Toast.makeText(MainActivity.this, "Sauvegarde impossible", Toast.LENGTH_LONG).show();
                }
            });
        }
    }
}
