# gym-log Android

Kotlin + Jetpack Compose，支援 Android 13 以上。功能和網頁版相同（Google Drive 尚未加入），備份檔互通。

## 組間倒數怎麼做到背景準時

- 時間到：`AlarmManager.setAlarmClock`，系統不會延後，app 被滑掉也會響。震動用途標成鬧鐘，靜音模式也會震。
- 倒數通知：系統計時器自己跳秒，沒有前景服務。Android 16 以上會要求升級成 Live Update，不支援時就是一般通知。
- 系統設定的「強制停止」和重開機會取消進行中的倒數。

## 發佈

```bash
scripts/release.sh check     # 測試、build、簽章，在模擬器實測並截圖
scripts/release.sh publish   # 看過截圖後，發佈剛才那一份 APK
```

最新版固定下載網址：https://github.com/VagrantPi/gym-log/releases/latest/download/gym-log.apk

GitHub 不會重新 build，只把本機實測過的 APK 掛到 Releases，所以金鑰不用離開這台電腦。
模擬器由 `scripts/emulator.sh` 管理，一小時沒有開發動作會自動關閉。

## 建置

需要 JDK 21 和 Android SDK（platform 37.2）。`local.properties` 寫 `sdk.dir=...`。

```bash
./gradlew :app:testDebugUnitTest :app:lintRelease   # 測試與檢查
./gradlew :app:assembleRelease                      # app/build/outputs/apk/release/app-release.apk
adb install -r app/build/outputs/apk/release/app-release.apk
```

簽章金鑰不在 repo 裡，在 `~/.gradle/gradle.properties` 設定 `GYMLOG_KEYSTORE` 和 `GYMLOG_KEYSTORE_PASSWORD`。更新一定要用同一把金鑰；弄丟就只能移除重裝，資料要先匯出。本機要裝到已有發佈版的手機時，加 `-PGYMLOG_BUILD=<比手機上大的編號>`，否則會被當成降版。

測試加 `-Proborazzi.test.record=true` 會把各畫面截圖存到 `app/build/shots/`。`src/test/resources/pwa-backup.json` 是網頁版實際匯出的測試資料。
