#!/usr/bin/env bash
# Benchmark reproducible de MedicalClock por ADB (sin root).
# Uso: scripts/benchmark.sh [paquete]   (por defecto com.quicksigma.medicalclock)
set -u
PKG="${1:-com.quicksigma.medicalclock}"
ADB="${ADB:-adb}"
APK="${APK:-app/build/outputs/apk/release/app-release.apk}"

say() { printf '\n== %s ==\n' "$1"; }
wake() {
  $ADB shell input keyevent KEYCODE_WAKEUP >/dev/null 2>&1 || true
  $ADB shell wm dismiss-keyguard >/dev/null 2>&1 || true
}

say "Dispositivo"
$ADB shell getprop ro.product.model | tr -d '\r'
$ADB shell getprop ro.build.version.release | tr -d '\r'
$ADB shell getprop ro.build.version.sdk | tr -d '\r'
$ADB shell "getprop ro.hardware; getprop ro.product.board" | tr -d '\r'

if [ -f "$APK" ]; then
  say "Tamaño del APK"
  ls -l "$APK" | awk '{printf "%s bytes (%.2f MB)\n", $5, $5/1048576}'
fi

say "Arranque en frío (TotalTime ms, 3 corridas)"
wake
for i in 1 2 3; do
  $ADB shell am force-stop "$PKG"
  sleep 1.2
  $ADB shell am start -W -n "$PKG/.ui.MainActivity" 2>/dev/null | grep -E "TotalTime|WaitTime" | tr '\n' ' '
  echo
  sleep 2
done

say "Memoria tras abrir (PSS kB)"
$ADB shell dumpsys meminfo "$PKG" | grep -E "TOTAL PSS|Native Heap|Dalvik Heap|Java Heap" | head -4

say "Tamaño de datos locales (KB)"
$ADB shell "run-as $PKG du -sk databases shared_prefs 2>/dev/null" || \
  $ADB shell "run-as $PKG ls -la databases shared_prefs 2>/dev/null | head -12"

say "Estadísticas de render (gfxinfo resumido)"
$ADB shell dumpsys gfxinfo "$PKG" 2>/dev/null | grep -E "Total frames rendered|Janky frames|50th percentile|90th percentile|95th percentile|99th percentile" | head -6
