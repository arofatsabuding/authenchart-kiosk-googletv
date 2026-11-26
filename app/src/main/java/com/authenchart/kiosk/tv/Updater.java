package com.authenchart.kiosk.tv;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/** อัปเดตผ่าน GitHub Releases — release ต้องแนบไฟล์ชื่อ ASSET_NAME เป๊ะ */
public final class Updater {
    public static final String GITHUB_REPO = "arofatsabuding/authenchart-kiosk-googletv";
    public static final String ASSET_NAME = "AuthenChartKioskTV.apk";

    private Updater() {}

    /** แปลง "v1.2.3" เป็น int[]{1,2,3} */
    static int[] parseVersion(String v) {
        int[] out = new int[3];
        if (v == null) return out;
        String[] parts = v.trim().replaceFirst("^[vV]", "").split("\\.");
        for (int i = 0; i < 3 && i < parts.length; i++) {
            String digits = parts[i].replaceAll("[^0-9]", "");
            out[i] = digits.isEmpty() ? 0 : Integer.parseInt(digits);
        }
        return out;
    }

    static boolean isNewer(String latest, String current) {
        int[] a = parseVersion(latest), b = parseVersion(current);
        for (int i = 0; i < 3; i++) {
            if (a[i] != b[i]) return a[i] > b[i];
        }
        return false;
    }

    private static HttpURLConnection open(String url, int timeoutMs) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(timeoutMs);
        c.setReadTimeout(timeoutMs);
        c.setInstanceFollowRedirects(true);
        c.setRequestProperty("User-Agent", "AuthenChartKiosk-GoogleTV");
        c.setRequestProperty("Accept", "application/vnd.github+json");
        return c;
    }

    /** คืน JSON: has_update, latest, download_url, error (ต้องเรียกนอก UI thread) */
    public static JSONObject check() {
        JSONObject r = new JSONObject();
        try {
            r.put("has_update", false);
            r.put("latest", JSONObject.NULL);
            r.put("download_url", JSONObject.NULL);
            r.put("error", JSONObject.NULL);
            HttpURLConnection c = open("https://api.github.com/repos/" + GITHUB_REPO + "/releases/latest", 10000);
            int code = c.getResponseCode();
            if (code != 200) {
                r.put("error", "เช็คอัปเดตไม่สำเร็จ (HTTP " + code + ")");
                return r;
            }
            JSONObject data = new JSONObject(readAll(c.getInputStream()));
            String latest = data.optString("tag_name", "");
            if (latest.isEmpty()) {
                r.put("error", "ไม่พบข้อมูลเวอร์ชันจาก GitHub");
                return r;
            }
            r.put("latest", latest);
            String url = null;
            JSONArray assets = data.optJSONArray("assets");
            for (int i = 0; assets != null && i < assets.length(); i++) {
                JSONObject a = assets.getJSONObject(i);
                if (ASSET_NAME.equals(a.optString("name"))) {
                    url = a.optString("browser_download_url");
                    break;
                }
            }
            if (url == null) {
                r.put("error", "ไม่พบไฟล์ " + ASSET_NAME + " ใน release ล่าสุด");
                return r;
            }
            r.put("download_url", url);
            r.put("has_update", isNewer(latest, BuildConfig.VERSION_NAME));
        } catch (Exception e) {
            try { r.put("error", "เช็คอัปเดตไม่สำเร็จ: " + e.getMessage()); } catch (Exception ignored) {}
        }
        return r;
    }

    /**
     * ดาวน์โหลด APK แล้วเปิดหน้าติดตั้งของระบบ (ต้องเรียกนอก UI thread)
     * คืน null ถ้าสำเร็จ หรือข้อความ error
     */
    public static String downloadAndInstall(Activity activity, String downloadUrl) {
        // Android 8+: ต้องอนุญาต "ติดตั้งแอปที่ไม่รู้จัก" ให้แอปนี้ก่อน
        if (Build.VERSION.SDK_INT >= 26 && !activity.getPackageManager().canRequestPackageInstalls()) {
            activity.runOnUiThread(() -> {
                try {
                    Intent i = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:" + activity.getPackageName()));
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    activity.startActivity(i);
                } catch (Exception ignored) {
                    // ทีวีบางรุ่นไม่มีหน้านี้ — ไปที่ ตั้งค่า > แอป > สิทธิ์พิเศษ > ติดตั้งแอปที่ไม่รู้จัก เอง
                }
            });
            return "กรุณาเปิด \"ติดตั้งแอปที่ไม่รู้จัก\" ให้ AuthenChart Kiosk TV (ตั้งค่า > แอป > สิทธิ์เข้าถึงพิเศษ) แล้วกลับมากดอัปเดตอีกครั้ง";
        }
        try {
            File dir = new File(activity.getCacheDir(), ApkProvider.DIR);
            if (!dir.isDirectory() && !dir.mkdirs()) return "สร้างโฟลเดอร์ดาวน์โหลดไม่สำเร็จ";
            File apk = new File(dir, ASSET_NAME);
            File tmp = new File(dir, ASSET_NAME + ".part");
            HttpURLConnection c = open(downloadUrl, 60000);
            int code = c.getResponseCode();
            if (code != 200) return "ดาวน์โหลดไม่สำเร็จ (HTTP " + code + ")";
            try (InputStream in = c.getInputStream(); OutputStream out = new FileOutputStream(tmp)) {
                byte[] buf = new byte[64 * 1024];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            }
            if (apk.exists() && !apk.delete()) return "ลบไฟล์เก่าไม่สำเร็จ";
            if (!tmp.renameTo(apk)) return "บันทึกไฟล์ไม่สำเร็จ";

            Uri uri = Uri.parse("content://" + ApkProvider.AUTHORITY + "/" + ASSET_NAME);
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(uri, "application/vnd.android.package-archive");
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            activity.runOnUiThread(() -> activity.startActivity(i));
            return null;
        } catch (Exception e) {
            return "อัปเดตไม่สำเร็จ: " + e.getMessage();
        }
    }

    private static String readAll(InputStream in) throws Exception {
        try (InputStream s = in; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = s.read(buf)) > 0) out.write(buf, 0, n);
            return out.toString("UTF-8");
        }
    }
}
