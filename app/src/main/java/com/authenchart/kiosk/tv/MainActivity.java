package com.authenchart.kiosk.tv;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.provider.Settings;
import android.util.Log;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * AuthenChart Kiosk TV — เปิด webapp เต็มจอบน Google TV / Android TV ใช้งานด้วยรีโมท
 *
 * เปิดเมนูผู้ดูแลด้วยรีโมท: กด OK ค้าง 3 วินาที / กดย้อนกลับ 5 ครั้งติดกัน / ปุ่ม Menu
 * โหมดเคอร์เซอร์ (TvCursor): ปุ่มลูกศรเลื่อนลูกศรบนจอ กด OK = แตะ — ปิดได้ในตั้งค่า
 * ระหว่างเปิดเมนูผู้ดูแล ปุ่มลูกศรจะเลื่อนไฮไลต์ปุ่มในเมนูแทน
 */
public class MainActivity extends Activity {
    private static final String TAG = "AuthenChartKioskTV";
    private static final long LONG_PRESS_MS = 3000;
    private static final int BACK_PRESSES = 5;
    private static final long BACK_WINDOW_MS = 3000;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private KioskConfig cfg;
    private WebView web;
    private TvCursor cursor;
    private boolean fullscreen;
    private volatile boolean menuOpen;   // overlay แจ้งผ่าน bridge (menu_state)
    private Dialog popupDialog;
    private volatile JSONObject lastUpdate;
    private String overlayJs;
    private String bridgeJs;

    // กด OK ค้าง
    private boolean centerDown;
    private boolean longPressFired;
    private final Runnable longPress = () -> { longPressFired = true; openMenu(); };
    // กดย้อนกลับติดกัน
    private int backCount;
    private long backFirstAt;

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        cfg = new KioskConfig(this);
        fullscreen = cfg.fullscreen();

        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        overlayJs = readAsset("overlay.js");
        bridgeJs = readAsset("bridge.js");

        web = new WebView(this);
        web.setBackgroundColor(Color.WHITE);
        setupWebView(web);
        web.addJavascriptInterface(new Bridge(), "KioskBridge");
        web.setWebViewClient(new KioskClient(true));
        web.setWebChromeClient(new KioskChrome());

        FrameLayout root = new FrameLayout(this);
        root.addView(web, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        cursor = new TvCursor(this, root, web);
        setContentView(root);
        updateCursorVisibility();

        applyFullscreen();
        web.requestFocus();
        if (savedInstanceState != null) {
            web.restoreState(savedInstanceState);
        } else {
            web.loadUrl(cfg.url());
        }

        new Thread(() -> {
            try { Thread.sleep(5000); } catch (InterruptedException ignored) {}
            lastUpdate = Updater.check();
            Log.i(TAG, "update check: " + lastUpdate);
        }).start();
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void setupWebView(WebView w) {
        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setSupportMultipleWindows(true);
        s.setJavaScriptCanOpenWindowsAutomatically(true);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        applyZoom(s);
        w.setFocusable(true);
        w.setFocusableInTouchMode(true);
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(w, true);
    }

    private void applyZoom(WebSettings s) {
        boolean zoom = !cfg.zoomDisabled();
        s.setSupportZoom(zoom);
        s.setBuiltInZoomControls(zoom);
        s.setDisplayZoomControls(false);
    }

    private void updateCursorVisibility() {
        cursor.setVisible(cfg.cursorMode() && !menuOpen);
    }

    // ---------------------------------------------------------------- เมนูผู้ดูแล (เปิดจากรีโมท)

    private void openMenu() {
        web.requestFocus();
        web.evaluateJavascript("window.__kioskOpenMenu && window.__kioskOpenMenu()", null);
    }

    private void closeMenu() {
        web.evaluateJavascript("window.__kioskCloseMenu && window.__kioskCloseMenu()", null);
    }

    // ---------------------------------------------------------------- รีโมท

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        int code = e.getKeyCode();
        int action = e.getAction();

        // ปุ่ม Menu (รีโมทบางรุ่น / คีย์บอร์ด)
        if (code == KeyEvent.KEYCODE_MENU) {
            if (action == KeyEvent.ACTION_UP) { if (menuOpen) closeMenu(); else openMenu(); }
            return true;
        }

        // ปุ่มย้อนกลับ: ปิดเมนู / ย้อนหน้าเว็บ / กด 5 ครั้งติดกัน = เปิดเมนู (ไม่ออกจากแอป)
        if (code == KeyEvent.KEYCODE_BACK) {
            if (action != KeyEvent.ACTION_UP) return true;
            if (menuOpen) { closeMenu(); backCount = 0; return true; }
            long now = System.currentTimeMillis();
            if (backCount == 0 || now - backFirstAt > BACK_WINDOW_MS) { backCount = 0; backFirstAt = now; }
            backCount++;
            if (backCount >= BACK_PRESSES) {
                backCount = 0;
                openMenu();
            } else if (backCount == 1 && web.canGoBack()) {
                web.goBack();   // ย้อนเฉพาะครั้งแรก — กดรัว ๆ เพื่อเปิดเมนูจะไม่ย้อนหลายหน้า
            }
            return true;
        }

        // ปุ่ม OK: กดสั้น = แตะ/เลือก, กดค้าง 3 วินาที = เปิดเมนูผู้ดูแล
        if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER
                || code == KeyEvent.KEYCODE_NUMPAD_ENTER) {
            // พิมพ์ในช่องข้อความด้วยคีย์บอร์ด -> Enter ส่งให้หน้าเว็บตามปกติ
            if (code != KeyEvent.KEYCODE_DPAD_CENTER && !cursor.isVisible()) return super.dispatchKeyEvent(e);
            if (action == KeyEvent.ACTION_DOWN) {
                if (e.getRepeatCount() == 0) {
                    centerDown = true;
                    longPressFired = false;
                    if (!menuOpen) ui.postDelayed(longPress, LONG_PRESS_MS);
                }
                return true;
            }
            if (action == KeyEvent.ACTION_UP) {
                ui.removeCallbacks(longPress);
                boolean wasDown = centerDown;
                centerDown = false;
                if (longPressFired || !wasDown) return true;
                if (cursor.isVisible()) {
                    cursor.tap();
                } else {
                    // ไม่มีเคอร์เซอร์: ส่งปุ่ม OK ให้ WebView (กดปุ่ม/ลิงก์ที่ไฮไลต์อยู่)
                    long t = e.getEventTime();
                    super.dispatchKeyEvent(new KeyEvent(t, t, KeyEvent.ACTION_DOWN, code, 0));
                    super.dispatchKeyEvent(new KeyEvent(t, t, KeyEvent.ACTION_UP, code, 0));
                }
                return true;
            }
            return true;
        }

        // ปุ่มลูกศร: เลื่อนเคอร์เซอร์ (ถ้าเปิดโหมดเคอร์เซอร์และไม่ได้เปิดเมนู)
        if (cursor.isVisible() && cursor.move(e)) return true;

        return super.dispatchKeyEvent(e);
    }

    // ---------------------------------------------------------------- เต็มจอ (immersive)

    @SuppressWarnings("deprecation")
    private void applyFullscreen() {
        View d = getWindow().getDecorView();
        if (fullscreen) {
            d.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        } else {
            d.setSystemUiVisibility(View.SYSTEM_UI_FLAG_VISIBLE);
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) applyFullscreen();
    }

    @Override
    protected void onPause() {
        super.onPause();
        ui.removeCallbacks(longPress);
        centerDown = false;
        CookieManager.getInstance().flush();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (web != null) web.saveState(out);
    }

    @Override
    protected void onDestroy() {
        ui.removeCallbacks(longPress);
        if (popupDialog != null) popupDialog.dismiss();
        if (web != null) web.destroy();
        super.onDestroy();
    }

    // ---------------------------------------------------------------- WebView clients

    private class KioskClient extends WebViewClient {
        private final boolean main;

        KioskClient(boolean main) { this.main = main; }

        @Override
        public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
            Uri uri = request.getUrl();
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase();
            if (scheme.equals("http") || scheme.equals("https") || scheme.equals("about")
                    || scheme.equals("data") || scheme.equals("blob") || scheme.equals("javascript")) {
                return false;
            }
            try {
                Intent i = scheme.equals("intent")
                        ? Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME)
                        : new Intent(Intent.ACTION_VIEW, uri);
                startActivity(i);
            } catch (Exception e) {
                Log.w(TAG, "cannot open " + uri + ": " + e);
            }
            return true;
        }

        @Override
        public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
            super.onPageStarted(view, url, favicon);
            if (main && menuOpen) { menuOpen = false; updateCursorVisibility(); }
        }

        @Override
        public void onPageFinished(WebView view, String url) {
            super.onPageFinished(view, url);
            if (!main) return;
            try {
                JSONObject opts = new JSONObject();
                opts.put("zoom_disabled", cfg.zoomDisabled());
                view.evaluateJavascript(bridgeJs + "\n" + overlayJs.replace("__KIOSK_OPTS__", opts.toString()), null);
            } catch (Exception e) {
                Log.w(TAG, "inject overlay failed: " + e);
            }
        }
    }

    private class KioskChrome extends WebChromeClient {
        @SuppressLint("SetJavaScriptEnabled")
        @Override
        public boolean onCreateWindow(WebView view, boolean isDialog, boolean isUserGesture, Message resultMsg) {
            if (popupDialog != null) popupDialog.dismiss();

            WebView popup = new WebView(MainActivity.this);
            setupWebView(popup);
            popup.setWebViewClient(new KioskClient(false));
            popup.setWebChromeClient(new KioskChrome() {
                @Override
                public void onCloseWindow(WebView window) {
                    if (popupDialog != null) popupDialog.dismiss();
                }
            });

            Dialog dlg = new Dialog(MainActivity.this, android.R.style.Theme_Material_Light_NoActionBar_Fullscreen);
            dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
            LinearLayout box = new LinearLayout(MainActivity.this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setBackgroundColor(Color.WHITE);

            Button close = new Button(MainActivity.this);
            close.setText("✕  ปิดหน้าต่างนี้  (ปุ่มย้อนกลับ)");
            close.setAllCaps(false);
            close.setTextSize(18);
            close.setFocusable(false);   // ให้ปุ่มลูกศรไปที่หน้าเว็บ — ปิดด้วยปุ่มย้อนกลับหรือแตะด้วยเคอร์เซอร์
            close.setOnClickListener(v -> dlg.dismiss());
            box.addView(close, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            FrameLayout webBox = new FrameLayout(MainActivity.this);
            webBox.addView(popup, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            TvCursor popupCursor = new TvCursor(MainActivity.this, webBox, popup);
            popupCursor.setVisible(cfg.cursorMode());
            box.addView(webBox, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
            dlg.setContentView(box);
            dlg.setOnKeyListener((d, keyCode, event) -> {
                if (keyCode == KeyEvent.KEYCODE_BACK) {
                    if (event.getAction() == KeyEvent.ACTION_UP) {
                        if (popup.canGoBack()) popup.goBack(); else dlg.dismiss();
                    }
                    return true;
                }
                if (!popupCursor.isVisible()) return false;
                if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER) {
                    if (event.getAction() == KeyEvent.ACTION_UP) popupCursor.tap();
                    return true;
                }
                return popupCursor.move(event);
            });
            dlg.setOnDismissListener(d -> {
                popup.destroy();
                if (popupDialog == dlg) popupDialog = null;
                web.requestFocus();
            });
            popupDialog = dlg;
            dlg.show();
            if (dlg.getWindow() != null) {
                dlg.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            }
            popup.requestFocus();

            WebView.WebViewTransport transport = (WebView.WebViewTransport) resultMsg.obj;
            transport.setWebView(popup);
            resultMsg.sendToTarget();
            return true;
        }
    }

    // ---------------------------------------------------------------- JS bridge

    private void onUi(Runnable r) {
        CountDownLatch done = new CountDownLatch(1);
        runOnUiThread(() -> {
            try { r.run(); } finally { done.countDown(); }
        });
        try { done.await(5, TimeUnit.SECONDS); } catch (InterruptedException ignored) {}
    }

    private class Bridge {
        @JavascriptInterface
        public String call(String name, String argsJson) {
            try {
                JSONArray args = new JSONArray(argsJson == null ? "[]" : argsJson);
                Object result = dispatch(name, args);
                String arr = new JSONArray().put(result == null ? JSONObject.NULL : result).toString();
                return arr.substring(1, arr.length() - 1);
            } catch (Exception e) {
                Log.w(TAG, "bridge " + name + " failed", e);
                return JSONObject.quote("error: " + e.getMessage());
            }
        }

        private Object dispatch(String name, JSONArray args) throws Exception {
            switch (name) {
                case "get_state": {
                    JSONObject o = new JSONObject();
                    o.put("app", "AuthenChart Kiosk TV");
                    o.put("version", "v" + BuildConfig.VERSION_NAME);
                    o.put("fullscreen", fullscreen);
                    o.put("pin_set", !cfg.exitPin().isEmpty());
                    o.put("update", lastUpdate == null ? JSONObject.NULL : lastUpdate);
                    return o;
                }
                case "menu_state": {
                    boolean open = args.optBoolean(0, false);
                    onUi(() -> {
                        menuOpen = open;
                        updateCursorVisibility();
                        web.requestFocus();
                    });
                    return true;
                }
                case "check_pin": {
                    String expected = cfg.exitPin();
                    return expected.isEmpty() || expected.equals(args.optString(0, ""));
                }
                case "get_config":
                    return cfg.toJson();
                case "save_config":
                    return saveConfig(args.optJSONObject(0));
                case "toggle_fullscreen":
                    onUi(() -> { fullscreen = !fullscreen; applyFullscreen(); });
                    return fullscreen;
                case "minimize":
                    onUi(() -> moveTaskToBack(true));
                    return true;
                case "get_home_url":
                    return cfg.url();
                case "check_update":
                    lastUpdate = Updater.check();
                    return lastUpdate;
                case "apply_update":
                    return applyUpdate();
                case "exit_app":
                    onUi(MainActivity.this::finishAndRemoveTask);
                    return true;
                default:
                    throw new IllegalArgumentException("unknown function " + name);
            }
        }
    }

    private JSONObject saveConfig(JSONObject data) throws Exception {
        JSONObject res = new JSONObject();
        if (data == null) data = new JSONObject();
        String url = data.optString("url", "").trim();
        if (!(url.toLowerCase().startsWith("http://") || url.toLowerCase().startsWith("https://"))) {
            res.put("ok", false);
            res.put("error", "URL ต้องขึ้นต้นด้วย http:// หรือ https://");
            return res;
        }
        boolean autostart = data.optBoolean("autostart", true);
        cfg.save(url, data.optString("exit_pin", "").trim(),
                data.optBoolean("fullscreen", true), data.optBoolean("zoom_disabled", true), autostart,
                data.optBoolean("cursor_mode", true));
        onUi(() -> { applyZoom(web.getSettings()); updateCursorVisibility(); });

        // Android 10+ ต้องได้สิทธิ์ "แสดงทับแอปอื่น" ถึงจะเปิดเองตอนเปิดทีวีได้
        if (autostart && Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this)) {
            runOnUiThread(() -> {
                try {
                    startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:" + getPackageName())));
                    Toast.makeText(this, "กรุณาเปิดสิทธิ์ \"แสดงทับแอปอื่น\" ให้ AuthenChart Kiosk TV เพื่อให้เปิดเองตอนเปิดทีวี",
                            Toast.LENGTH_LONG).show();
                } catch (Exception e) {
                    // Google TV หลายรุ่นไม่มีหน้านี้ -> ต้องเปิดสิทธิ์ด้วย adb (ดู README)
                    Toast.makeText(this, "ทีวีนี้ไม่มีหน้าตั้งค่าสิทธิ์ \"แสดงทับแอปอื่น\" — ต้องเปิดด้วย adb ตามคู่มือ "
                            + "เพื่อให้เปิดเองตอนเปิดทีวี", Toast.LENGTH_LONG).show();
                }
            });
        }
        res.put("ok", true);
        return res;
    }

    private JSONObject applyUpdate() throws Exception {
        JSONObject res = new JSONObject();
        JSONObject info = lastUpdate != null ? lastUpdate : Updater.check();
        lastUpdate = info;
        if (!info.optBoolean("has_update") || info.isNull("download_url")) {
            res.put("ok", false);
            res.put("error", info.isNull("error") ? "ใช้เวอร์ชันล่าสุดอยู่แล้ว" : info.optString("error"));
            return res;
        }
        String err = Updater.downloadAndInstall(this, info.getString("download_url"));
        res.put("ok", err == null);
        if (err != null) res.put("error", err);
        return res;
    }

    private String readAsset(String name) {
        try (InputStream in = getAssets().open(name); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return out.toString("UTF-8");
        } catch (Exception e) {
            Log.e(TAG, "read asset " + name + " failed", e);
            return "";
        }
    }
}
