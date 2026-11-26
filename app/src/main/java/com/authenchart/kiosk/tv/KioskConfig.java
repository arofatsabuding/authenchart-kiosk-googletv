package com.authenchart.kiosk.tv;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONException;
import org.json.JSONObject;

/** ค่าตั้งค่าของ kiosk (เก็บใน SharedPreferences) — ชื่อ key เดียวกับเวอร์ชัน Windows */
public final class KioskConfig {
    public static final String DEFAULT_URL = "https://www.authenchart.com";

    private static final String PREFS = "kiosk";
    private final SharedPreferences prefs;

    public KioskConfig(Context ctx) {
        prefs = ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public String url() {
        String u = prefs.getString("url", DEFAULT_URL);
        return (u == null || u.trim().isEmpty()) ? DEFAULT_URL : u.trim();
    }

    public String exitPin() { return prefs.getString("exit_pin", ""); }
    public boolean fullscreen() { return prefs.getBoolean("fullscreen", true); }
    public boolean zoomDisabled() { return prefs.getBoolean("zoom_disabled", true); }
    public boolean autostart() { return prefs.getBoolean("autostart", true); }
    /** ใช้ปุ่มลูกศรบนรีโมทเลื่อนเคอร์เซอร์ (ค่าเริ่มต้นเปิด) */
    public boolean cursorMode() { return prefs.getBoolean("cursor_mode", true); }

    public void save(String url, String exitPin, boolean fullscreen, boolean zoomDisabled, boolean autostart,
                     boolean cursorMode) {
        prefs.edit()
                .putString("url", url)
                .putString("exit_pin", exitPin)
                .putBoolean("fullscreen", fullscreen)
                .putBoolean("zoom_disabled", zoomDisabled)
                .putBoolean("autostart", autostart)
                .putBoolean("cursor_mode", cursorMode)
                .apply();
    }

    public JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("url", url());
        o.put("exit_pin", exitPin());
        o.put("fullscreen", fullscreen());
        o.put("zoom_disabled", zoomDisabled());
        o.put("autostart", autostart());
        o.put("cursor_mode", cursorMode());
        return o;
    }
}
