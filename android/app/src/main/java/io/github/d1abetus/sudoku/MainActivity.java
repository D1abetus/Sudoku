package io.github.d1abetus.sudoku;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Insets;
import android.net.Uri;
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

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** Näyttää sovellukseen pakatun pelin (assets/index.html) koko näytössä. */
public class MainActivity extends Activity {
    /** Vakio-osoite, jonka alle peli tallentaa tietonsa. Älä muuta: tallennetut pelit katoaisivat. */
    private static final String HOST = "sudoku.localhost";
    private static final String START = "https://" + HOST + "/index.html";
    /** Pelin CSS (light-dark()) tarvitsee tämän Chromium-version. */
    private static final int MIN_WEBVIEW = 123;
    /** Kertoo uusimman version. Päivitä tiedosto, kun lisäät uuden APK:n. */
    private static final String LATEST = "https://raw.githubusercontent.com/D1abetus/Sudoku/main/apk/latest.json";
    private static final String DOWNLOAD = "https://github.com/D1abetus/Sudoku/raw/main/apk/Sudoku-%s.apk";

    private FrameLayout root;
    private WebView web;
    /** Löydetty uudempi versio, esimerkiksi 1.2.0. */
    private volatile String newVersion;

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
        if (web != null) {
            root.removeView(web);
            web.destroy();
        }
        super.onDestroy();
    }

    /** Pelin kutsuttavissa oleva osa: palkkien väri seuraa valittua teemaa. */
    private final class Bridge {
        @JavascriptInterface
        public void setBars(int r, int g, int b) {
            runOnUiThread(() -> paintBars(Color.rgb(r & 255, g & 255, b & 255)));
        }

        @JavascriptInterface
        public String version() {
            return ownPackage().versionName;
        }

        @JavascriptInterface
        public void checkUpdate() {
            new Thread(MainActivity.this::findUpdate).start();
        }

        /** Avaa uuden APK:n latauksen selaimessa. Android tarkistaa allekirjoituksen asennettaessa. */
        @JavascriptInterface
        public void openUpdate() {
            String version = newVersion;
            if (version == null) return;
            runOnUiThread(() -> {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(String.format(DOWNLOAD, version))));
                } catch (ActivityNotFoundException e) {
                    web.evaluateJavascript("window.sudokuUpdate('error','')", null);
                }
            });
        }
    }

    private PackageInfo ownPackage() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0);
        } catch (PackageManager.NameNotFoundException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Hakee uusimman version tiedot. Kutsutaan vain, kun pelaaja painaa nappia. */
    @SuppressWarnings("deprecation") // versionCode riittää, longVersionCode vaatii Android 9:n
    private void findUpdate() {
        String state;
        String version = "";
        try {
            JSONObject latest = new JSONObject(download(LATEST));
            version = latest.getString("versionName");
            if (!version.matches("\\d{1,4}(\\.\\d{1,4}){1,3}")) throw new JSONException("versionName");
            boolean newer = latest.getInt("versionCode") > ownPackage().versionCode;
            newVersion = newer ? version : null;
            state = newer ? "new" : "latest";
        } catch (IOException | JSONException e) {
            state = "error";
            version = "";
        }
        String call = "window.sudokuUpdate('" + state + "','" + version + "')";
        runOnUiThread(() -> {
            if (web != null) web.evaluateJavascript(call, null);
        });
    }

    private static String download(String address) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(address).openConnection();
        c.setConnectTimeout(10_000);
        c.setReadTimeout(10_000);
        c.setUseCaches(false);
        try {
            if (c.getResponseCode() != 200) throw new IOException("HTTP " + c.getResponseCode());
            try (InputStream in = c.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buffer = new byte[2048];
                for (int n; (n = in.read(buffer)) > 0; ) {
                    out.write(buffer, 0, n);
                    if (out.size() > 10_000) throw new IOException("Liian suuri vastaus");
                }
                return new String(out.toByteArray(), StandardCharsets.UTF_8);
            }
        } finally {
            c.disconnect();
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
