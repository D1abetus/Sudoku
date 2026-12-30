package io.github.d1abetus.sudoku;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Insets;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.webkit.JavascriptInterface;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.window.OnBackInvokedDispatcher;

import java.io.ByteArrayInputStream;
import java.io.IOException;

/** Näyttää sovellukseen pakatun pelin (assets/index.html) koko näytössä. */
public class MainActivity extends Activity {
    /** Vakio-osoite, jonka alle peli tallentaa tietonsa. Älä muuta: tallennetut pelit katoaisivat. */
    private static final String HOST = "sudoku.localhost";
    private static final String START = "https://" + HOST + "/index.html";
    /** Pelin CSS (light-dark()) tarvitsee tämän Chromium-version. */
    private static final int MIN_WEBVIEW = 123;

    private FrameLayout root;
    private WebView web;
    /** Välittää päivityksen vaiheet pelille. */
    private final Updater.Listener updates = event -> runOnUiThread(() -> {
        if (web != null) web.evaluateJavascript("window.sudokuUpdate && sudokuUpdate(" + event + ")", null);
    });

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        root = new FrameLayout(this);
        setContentView(root);
        fitSystemBars();

        if (webViewVersion() < MIN_WEBVIEW) {
            TextView text = new TextView(this);
            text.setText(R.string.old_webview);
            text.setTextSize(18);
            int pad = Math.round(32 * getResources().getDisplayMetrics().density);
            text.setPadding(pad, pad, pad, pad);
            root.addView(text);
            return;
        }
        Updater.listener = updates;
        openGame();
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::goBack);
        }
    }

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    private void openGame() {
        web = new WebView(this);
        web.setBackgroundColor(Color.TRANSPARENT);
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.getSettings().setTextZoom(100);
        web.getSettings().setAllowFileAccess(false);
        web.getSettings().setAllowContentAccess(false);
        web.setWebViewClient(new LocalClient());
        web.addJavascriptInterface(new Bridge(), "SudokuApp");
        root.addView(web, new FrameLayout.LayoutParams(-1, -1));
        web.loadUrl(START);
    }

    /** WebViewin pääversio, tai 0 jos WebView puuttuu. */
    private static int webViewVersion() {
        try {
            return Integer.parseInt(WebView.getCurrentWebViewPackage().versionName.split("\\.")[0]);
        } catch (RuntimeException e) {
            return 0;
        }
    }

    /** Pitää pelin tilapalkin, navigointipalkin ja kameran aukon ulkopuolella. */
    private void fitSystemBars() {
        if (Build.VERSION.SDK_INT < 30) return; // vanhemmat rajaavat sisällön itse
        getWindow().setDecorFitsSystemWindows(false);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            Insets i = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            v.setPadding(i.left, i.top, i.right, i.bottom);
            return WindowInsets.CONSUMED;
        });
    }

    private void goBack() {
        web.evaluateJavascript("!!(window.sudokuBack && window.sudokuBack())", handled -> {
            if (!"true".equals(handled)) finish();
        });
    }

    @Override
    @SuppressLint("GestureBackNavigation") // Android 13+ käyttää onCreatessa rekisteröityä kutsua
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (web == null) super.onBackPressed();
        else goBack();
    }

    @Override
    protected void onPause() {
        if (web != null) web.onPause(); // peli tallentaa ja kello pysähtyy
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (web != null) web.onResume();
    }

    @Override
    protected void onDestroy() {
        if (Updater.listener == updates) Updater.listener = null;
        if (web != null) {
            root.removeView(web);
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }

    /** Pelin kutsuttavissa oleva osa: palkkien väri ja päivitykset. */
    private final class Bridge {
        @JavascriptInterface
        public void setBars(int r, int g, int b) {
            runOnUiThread(() -> paintBars(Color.rgb(r & 255, g & 255, b & 255)));
        }

        @JavascriptInterface
        public String version() {
            try {
                return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
            } catch (PackageManager.NameNotFoundException e) {
                throw new IllegalStateException(e);
            }
        }

        @JavascriptInterface
        public void checkUpdate() {
            Updater.check();
        }

        @JavascriptInterface
        public void installUpdate() {
            Updater.install(getApplicationContext());
        }
    }

    @SuppressWarnings("deprecation")
    private void paintBars(int color) {
        boolean light = Color.luminance(color) > 0.4f;
        Window window = getWindow();
        root.setBackgroundColor(color);
        window.setStatusBarColor(color);
        window.setNavigationBarColor(color);
        if (Build.VERSION.SDK_INT >= 30) {
            int bars = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                    | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            window.getInsetsController().setSystemBarsAppearance(light ? bars : 0, bars);
        } else {
            window.getDecorView().setSystemUiVisibility(light
                    ? View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR : 0);
        }
    }

    /** Tarjoilee pelin sovelluksen sisältä eikä päästä mitään verkkoon. */
    private final class LocalClient extends WebViewClient {
        @Override
        public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
            if (START.equals(request.getUrl().toString())) {
                try {
                    return new WebResourceResponse("text/html", "utf-8", getAssets().open("index.html"));
                } catch (IOException e) {
                    throw new IllegalStateException("index.html puuttuu", e);
                }
            }
            return new WebResourceResponse("text/plain", "utf-8", 404, "Not Found", null,
                    new ByteArrayInputStream(new byte[0]));
        }

        /** Android voi sulkea sivun prosessin muistin loppuessa. Peli on tallessa, joten avataan se uudelleen. */
        @Override
        public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
            root.removeView(view);
            view.destroy();
            web = null;
            if (detail.didCrash()) finish();
            else openGame();
            return true;
        }

        @Override
        public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
            return true;
        }
    }
}
