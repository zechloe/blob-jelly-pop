package app.blobjellypop;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.media.AudioManager;
import android.os.Build;
import android.os.Bundle;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.DisplayCutout;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

/** Shows the game full screen and gives it storage, vibration and the back button. The game itself is in assets/index.html. */
public class MainActivity extends Activity {
    private WebView web;
    private float top;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);
        start();
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void start() {
        web = new WebView(this);
        web.setBackgroundColor(Color.parseColor("#26102F"));
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        web.setHapticFeedbackEnabled(false);
        web.setLongClickable(false);
        web.setOnLongClickListener(v -> true);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setTextZoom(100);
        s.setAllowContentAccess(false);
        web.addJavascriptInterface(new Bridge(), "BJP");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                sendTop();
            }

            @Override // if the phone runs short of memory, open the game again instead of crashing
            public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
                ((ViewGroup) view.getParent()).removeView(view);
                view.destroy();
                start();
                return true;
            }
        });
        // keep the top bar clear of the camera
        web.setOnApplyWindowInsetsListener((v, insets) -> {
            DisplayCutout c = Build.VERSION.SDK_INT >= 28 ? insets.getDisplayCutout() : null;
            top = c == null ? 0 : c.getSafeInsetTop() / getResources().getDisplayMetrics().density;
            sendTop();
            return insets;
        });
        setContentView(web);
        web.loadUrl("file:///android_asset/index.html");
        fullScreen();
    }

    private void sendTop() {
        web.evaluateJavascript("document.documentElement.style.setProperty('--top','" + top + "px');dispatchEvent(new Event('resize'))", null);
    }

    private void fullScreen() {
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController c = getWindow().getDecorView().getWindowInsetsController();
            if (c == null) return;
            c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            c.hide(WindowInsets.Type.systemBars());
        } else {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
    }

    @Override
    public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if (focus) fullScreen();
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        web.evaluateJavascript("window.onBack?onBack():'exit'", r -> {
            // step out to the home screen but stay ready, so coming back is instant
            if (r == null || r.contains("exit")) moveTaskToBack(true);
        });
    }

    @Override
    protected void onPause() {
        web.evaluateJavascript("window.onLeave&&onLeave()", null);
        web.onPause();
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        web.onResume();
        fullScreen();
    }

    @Override
    protected void onDestroy() {
        web.destroy();
        super.onDestroy();
    }

    /** What the game can ask the phone to do. */
    private class Bridge {
        private final SharedPreferences saved = getSharedPreferences("progress", Context.MODE_PRIVATE);

        @JavascriptInterface
        public String get(String key) {
            return saved.getString(key, null);
        }

        @JavascriptInterface
        public void set(String key, String value) {
            saved.edit().putString(key, value).apply();
        }

        /** "25,70,40": buzz, rest, buzz, in milliseconds. */
        @JavascriptInterface
        @SuppressWarnings("deprecation")
        public void buzz(String pattern) {
            Vibrator v = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
            if (v == null || !v.hasVibrator()) return;
            String[] p = pattern.split(",");
            long[] t = new long[p.length + 1];
            int[] a = new int[p.length + 1];
            for (int i = 0; i < p.length; i++) {
                t[i + 1] = Long.parseLong(p[i].trim());
                a[i + 1] = i % 2 == 0 ? 110 : 0;
            }
            v.vibrate(v.hasAmplitudeControl() ? VibrationEffect.createWaveform(t, a, -1) : VibrationEffect.createWaveform(t, -1));
        }
    }
}
