#!/bin/bash
# build APK ใน Docker (kivy/buildozer มี Android SDK + JDK 17 อยู่แล้ว)
# ใช้:  ดูคำสั่ง docker run ใน README.md
set -e
if [ ! -f /root/.android/debug.keystore ]; then
  echo "❌ ไม่พบ /root/.android/debug.keystore — ต้อง mount โฟลเดอร์ android-keystore (กุญแจเซ็น APK ถาวร)"
  exit 1
fi
export ANDROID_HOME=/root/.buildozer/android/platform/android-sdk
export ANDROID_SDK_ROOT=$ANDROID_HOME
export GRADLE_USER_HOME=/root/.buildozer/gradle-home   # cache gradle ไว้ใน volume
rm -rf /work/kiosk && mkdir -p /work/kiosk
cp -r /src/. /work/kiosk/
cd /work/kiosk
rm -rf app/build build .gradle
printf 'sdk.dir=%s\n' "$ANDROID_HOME" > local.properties
sed -i 's/\r$//' gradlew
chmod +x gradlew
./gradlew --no-daemon assembleRelease
mkdir -p /src/bin
cp app/build/outputs/apk/release/app-release.apk /src/bin/AuthenChartKioskTV.apk
echo "✅ /src/bin/AuthenChartKioskTV.apk"
