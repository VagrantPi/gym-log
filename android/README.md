# gym-log Android

Kotlin + Jetpack Compose，支援 Android 13 以上。功能和網頁版相同（Google Drive 尚未加入），備份檔互通。

## 組間倒數怎麼做到背景準時

- 時間到：`AlarmManager.setAlarmClock`，系統不會延後，app 被滑掉也會響。
- 倒數通知：系統計時器自己跳秒，沒有前景服務。Android 16 以上會要求升級成 Live Update，不支援時就是一般通知。
- 系統設定的「強制停止」和重開機會取消進行中的倒數。

## 自動發佈

改到 `android/` 的 push 會由 GitHub Actions 測試、build、簽章並發 Release。最新版固定下載網址：
https://github.com/VagrantPi/gym-log/releases/latest/download/gym-log.apk

repo 的 Settings → Secrets and variables → Actions 要有兩個 secret：

| 名稱 | 內容（指令會複製到剪貼簿，不會顯示） |
|---|---|
| `ANDROID_KEYSTORE_BASE64` | `base64 -i ~/.android-keys/gymlog-release.p12 \| tr -d '\n' \| pbcopy` |
| `ANDROID_KEYSTORE_PASSWORD` | `sed -n 's/^GYMLOG_KEYSTORE_PASSWORD=//p' ~/.gradle/gradle.properties \| tr -d '\n' \| pbcopy` |

## 建置

需要 JDK 21 和 Android SDK（platform 37.2）。`local.properties` 寫 `sdk.dir=...`。

```bash
./gradlew :app:testDebugUnitTest :app:lintRelease   # 測試與檢查
./gradlew :app:assembleRelease                      # app/build/outputs/apk/release/app-release.apk
adb install -r app/build/outputs/apk/release/app-release.apk
```

簽章金鑰不在 repo 裡，在 `~/.gradle/gradle.properties` 設定 `GYMLOG_KEYSTORE` 和 `GYMLOG_KEYSTORE_PASSWORD`。更新一定要用同一把金鑰；弄丟就只能移除重裝，資料要先匯出。本機要裝到已有發佈版的手機時，加 `-PGYMLOG_BUILD=<比手機上大的編號>`，否則會被當成降版。

測試加 `-Proborazzi.test.record=true` 會把各畫面截圖存到 `app/build/shots/`。`src/test/resources/pwa-backup.json` 是網頁版實際匯出的測試資料。
