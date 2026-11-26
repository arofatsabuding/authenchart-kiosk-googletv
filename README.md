# AuthenChart Kiosk TV — Google TV / Android TV

แอป Kiosk เปิด webapp เต็มจอบน **Google TV / Android TV** (Android 7.0 ขึ้นไป) ใช้งานด้วยรีโมท ไม่ต้องมีจอสัมผัส
ฟังก์ชันเหมือน [เวอร์ชัน Windows](https://github.com/arofatsabuding/authenchart-kiosk-windows) และ [Android](https://github.com/arofatsabuding/authenchart-kiosk-android)
แพ็กเกจ `com.authenchart.kiosk.tv` แยกจากแอปมือถือ ติดตั้งคู่กันได้

## ใช้งานด้วยรีโมท

| ต้องการ | กดปุ่ม |
|---|---|
| เลื่อนเคอร์เซอร์ (ลูกศรบนจอ) | ปุ่มลูกศร (กดค้าง = เลื่อนเร็วขึ้น) |
| คลิก / แตะ | **OK** |
| เลื่อนหน้าเว็บ | เลื่อนเคอร์เซอร์ไปชนขอบจอ |
| ย้อนหน้าเว็บ | ย้อนกลับ (ไม่ออกจากแอป) |
| **เปิดเมนูผู้ดูแล** | กด **OK ค้าง 3 วินาที** หรือกด**ย้อนกลับ 5 ครั้งติดกัน** (ภายใน 3 วินาที) หรือปุ่ม **Menu** ถ้ารีโมทมี |
| เลือกปุ่มในเมนู | ลูกศรขึ้น/ลง (ปุ่มที่เลือกมีกรอบสีส้ม) แล้วกด OK |
| ปิดเมนู / ปิด popup | ย้อนกลับ |

ปิดโหมดเคอร์เซอร์ได้ในตั้งค่า ถ้าเว็บออกแบบมาให้ใช้รีโมทอยู่แล้ว เมื่อปิด ปุ่มลูกศรจะเลื่อนไฮไลต์ไปตามลิงก์และปุ่มบนหน้าเว็บแทน

**เมนูผู้ดูแล:** ⚙️ ตั้งค่า (URL, PIN, เต็มจอ, ปิดซูม, เปิดอัตโนมัติ, โหมดเคอร์เซอร์) · ยกเลิกเต็มจอ · ย่อโปรแกรม · กลับหน้าแรก · อัปเดต · ปิดโปรแกรม

ความสามารถอื่น:
- popup ของเว็บเปิดเป็นหน้าต่างในแอป และใช้เคอร์เซอร์ได้
- จอไม่ดับเอง
- เปิดได้ทีละหน้าจอ
- เรียก AuthenAPI ที่ `http://127.0.0.1:9333` ได้

## ติดตั้งบนทีวี

1. ทีวี: **ตั้งค่า → ระบบ → เกี่ยวกับ** กด "บิลด์ระบบปฏิบัติการ Android TV" 7 ครั้งเพื่อเปิดโหมดนักพัฒนา
2. ติดตั้ง APK เลือกได้ 2 วิธี
   - **ผ่านแอป Downloader** (ใน Play Store): ใส่ลิงก์
     `https://github.com/arofatsabuding/authenchart-kiosk-googletv/releases/latest/download/AuthenChartKioskTV.apk`
     แล้วอนุญาต "ติดตั้งแอปที่ไม่รู้จัก" ให้ Downloader
   - **ผ่าน adb จากคอม** (ทีวีกับคอมอยู่วงแลนเดียวกัน เปิด "การแก้ไขข้อบกพร่องผ่าน USB/เครือข่าย" ในตัวเลือกสำหรับนักพัฒนา):
     ```
     adb connect <IP ทีวี>
     adb install -r AuthenChartKioskTV.apk
     ```
3. เปิดแอปจากแถวแอปบนหน้า Home แล้วตั้ง **PIN ผู้ดูแล** ในเมนู

### เปิดเองตอนเปิดทีวี

Android 10 ขึ้นไปต้องให้สิทธิ์ **"แสดงทับแอปอื่น"** แอปถึงจะเปิดเองได้ ตอนกดบันทึกตั้งค่า แอปจะพาไปหน้านั้นให้

Google TV หลายรุ่นไม่มีหน้านี้ ให้เปิดสิทธิ์ด้วย adb ครั้งเดียว:

```
adb shell appops set com.authenchart.kiosk.tv SYSTEM_ALERT_WINDOW allow
```

### อัปเดต

กดอัปเดตในเมนูผู้ดูแลได้เลย ครั้งแรกต้องเปิด **ตั้งค่า → แอป → สิทธิ์เข้าถึงพิเศษ → ติดตั้งแอปที่ไม่รู้จัก → AuthenChart Kiosk TV** ก่อน

## Build APK (Docker)

```powershell
docker run --rm -v "C:/Users/User/Desktop/py-print/py-kiosk-googletv:/src" `
  -v "C:/Users/User/Desktop/py-print/android-keystore:/root/.android" `
  -v authenapi-work:/work -v authenapi-home:/root/.buildozer `
  --entrypoint bash kivy/buildozer:latest /src/.build_docker.sh
```

ได้ไฟล์ `bin/AuthenChartKioskTV.apk` ซึ่งเซ็นด้วยกุญแจถาวรใน `android-keystore/` ห้ามเอากุญแจขึ้น git

### ปล่อยเวอร์ชันใหม่

1. แก้ `versionCode` (+1) และ `versionName` ใน `app/build.gradle`
2. build แล้วสร้าง release tag `v<versionName>` แนบไฟล์ชื่อ `AuthenChartKioskTV.apk` เป๊ะ

## โครงสร้าง

- `MainActivity.java`: WebView เต็มจอ, ปุ่มรีโมท (เปิดเมนู, OK, ย้อนกลับ), popup และ `KioskBridge`
- `TvCursor.java`: โหมดเคอร์เซอร์ (วาดลูกศร, ส่ง touch ให้ WebView, เลื่อนหน้าเมื่อชนขอบ)
- `KioskConfig.java` / `Updater.java` / `BootReceiver.java` / `ApkProvider.java`: เหมือนเวอร์ชัน Android
- `assets/overlay.js`: เมนูผู้ดูแลฉบับทีวี ดัดแปลงจาก py-kiosk-windows ให้ปุ่มใหญ่ มีกรอบโฟกัส เลื่อนด้วยลูกศรได้ และแจ้งสถานะเมนูให้ Java
- `assets/bridge.js`: `window.pywebview.api` → `KioskBridge.call`
