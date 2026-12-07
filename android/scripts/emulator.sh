#!/bin/bash
# 測試用模擬器。每次有開發動作就執行 start（已開著只會重新計時）；
# 一小時沒有再呼叫就自動關閉，期間不需要任何人看著。
#   scripts/emulator.sh start | stop | status
set -euo pipefail
SDK="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
ADB="$SDK/platform-tools/adb"
AVD=gymlog
SERIAL=emulator-5580
STATE="$HOME/.cache/gymlog-emulator"
IDLE_SECONDS="${GYMLOG_EMULATOR_IDLE:-3600}"
IMAGE="system-images;android-36.1;google_apis;arm64-v8a"
export JAVA_HOME="${JAVA_HOME:-/opt/homebrew/opt/openjdk@21}"

running() { "$ADB" devices | grep -q "^$SERIAL"; }

case "${1:-}" in
  start)
    mkdir -p "$STATE"
    touch "$STATE/last-used"
    if ! running; then
      if [ ! -d "$HOME/.android/avd/$AVD.avd" ]; then
        # Homebrew 版 avdmanager 預設看錯 SDK 位置，要明確指定
        export AVDMANAGER_OPTS="-Dcom.android.sdkmanager.toolsdir=$SDK/cmdline-tools/latest"
        echo no | /opt/homebrew/share/android-commandlinetools/cmdline-tools/latest/bin/avdmanager create avd -n "$AVD" -k "$IMAGE" -d pixel_7 > /dev/null
        sed -i '' '/^disk.dataPartition.size/d' "$HOME/.android/avd/$AVD.avd/config.ini"
        echo 'disk.dataPartition.size=3G' >> "$HOME/.android/avd/$AVD.avd/config.ini"
      fi
      nohup "$SDK/emulator/emulator" -avd "$AVD" -port 5580 -no-window -no-audio -no-snapshot -gpu host > "$STATE/emulator.log" 2>&1 &
    fi
    # 看門狗：獨立程序，閒置超過時間就關閉模擬器
    if ! { [ -f "$STATE/watchdog.pid" ] && kill -0 "$(cat "$STATE/watchdog.pid")" 2> /dev/null; }; then
      nohup "$0" watch > "$STATE/watchdog.log" 2>&1 &
      echo $! > "$STATE/watchdog.pid"
    fi
    for _ in $(seq 1 90); do
      [ "$("$ADB" -s "$SERIAL" shell getprop sys.boot_completed 2> /dev/null | tr -d '\r')" = 1 ] && break
      sleep 2
    done
    running || { echo "模擬器沒有啟動，見 $STATE/emulator.log"; exit 1; }
    echo "$SERIAL"
    ;;
  watch)
    while [ $(($(date +%s) - $(stat -f %m "$STATE/last-used"))) -lt "$IDLE_SECONDS" ]; do sleep "${GYMLOG_EMULATOR_POLL:-30}"; done
    echo "idle, stopping $(date)"
    "$ADB" -s "$SERIAL" emu kill || true
    rm -f "$STATE/watchdog.pid"
    ;;
  stop)
    if running; then "$ADB" -s "$SERIAL" emu kill; fi
    if [ -f "$STATE/watchdog.pid" ]; then kill "$(cat "$STATE/watchdog.pid")" 2> /dev/null || true; rm -f "$STATE/watchdog.pid"; fi
    ;;
  status) if running; then echo running; else echo stopped; fi ;;
  *) echo "usage: $0 start|stop|status"; exit 2 ;;
esac
