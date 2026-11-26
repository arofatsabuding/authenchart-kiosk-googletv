package com.authenchart.kiosk.tv;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * เปิด kiosk อัตโนมัติ:
 * - หลังเปิดเครื่อง (ถ้าเปิดตัวเลือก "เปิดอัตโนมัติเมื่อเปิดเครื่อง")
 * - หลังอัปเดตแอปเสร็จ (MY_PACKAGE_REPLACED) — เหมือนเวอร์ชัน Windows ที่เปิดใหม่เองหลังติดตั้งทับ
 * Android 10+ จะยอมให้เปิดหน้าจอจากเบื้องหลังได้เมื่อแอปได้รับสิทธิ์ "แสดงทับแอปอื่น" แล้วเท่านั้น
 */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent == null ? null : intent.getAction();
        if (action == null) return;
        boolean afterUpdate = Intent.ACTION_MY_PACKAGE_REPLACED.equals(action);
        if (!afterUpdate && !new KioskConfig(context).autostart()) return;

        Intent i = new Intent(context, MainActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
        try {
            context.startActivity(i);
        } catch (Exception ignored) {
            // ไม่มีสิทธิ์เปิดจากเบื้องหลัง — ผู้ใช้ต้องกดเปิดเอง
        }
    }
}
