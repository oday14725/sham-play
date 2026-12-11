#!/data/data/com.termux/files/usr/bin/bash
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
ANDROID_DIR="$ROOT/Android"
OUT_DIR="$ROOT/output"

if ! command -v java >/dev/null 2>&1; then
  echo "[ERROR] Java غير مثبت. ثبّت OpenJDK 17 أو أحدث داخل Termux."
  exit 1
fi
if ! command -v gradle >/dev/null 2>&1; then
  echo "[ERROR] Gradle غير مثبت. ثبّته بالأمر: pkg install gradle"
  exit 1
fi
if [[ -z "${ANDROID_HOME:-}" && -z "${ANDROID_SDK_ROOT:-}" ]]; then
  echo "[ERROR] لم يتم ضبط ANDROID_HOME أو ANDROID_SDK_ROOT لمسار Android SDK."
  echo "مثال: export ANDROID_HOME=\$HOME/android-sdk"
  exit 1
fi

SDK_DIR="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"
if [[ ! -f "$SDK_DIR/platforms/android-35/android.jar" || ! -d "$SDK_DIR/build-tools/35.0.0" ]]; then
  echo "[ERROR] يلزم تثبيت Android SDK Platform 35 و Build Tools 35.0.0."
  echo "نفّذ الأمر التالي داخل Termux:"
  echo 'sdkmanager "platforms;android-35" "build-tools;35.0.0"'
  echo "ثم أعد تشغيل هذا السكربت."
  exit 1
fi

mkdir -p "$OUT_DIR"
cd "$ANDROID_DIR"
gradle --no-daemon --stacktrace assembleDebug

APK="$ANDROID_DIR/app/build/outputs/apk/debug/app-debug.apk"
if [[ ! -f "$APK" ]]; then
  echo "[ERROR] لم يتم العثور على APK في المسار المتوقع: $APK"
  exit 1
fi
cp "$APK" "$OUT_DIR/Sham-Play-debug.apk"
echo "[OK] تم إنشاء التطبيق: $OUT_DIR/Sham-Play-debug.apk"
