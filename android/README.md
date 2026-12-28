# gym-log Android

Kotlin + Jetpack Compose（Material 3 Expressive），支援 Android 13 以上。可以匯入舊網頁版的備份檔。

## 介面

- 主題在 `ui/Theme.kt`：石墨黑底、單一熔鐵橘，畫面程式碼只用配色角色，不直接寫色碼。
- 字體內嵌在 `res/font/`（OFL 授權，授權檔在 `licenses/`）：大數字用 Big Shoulders Display，倒數和資料用 Google Sans Code，中文用系統字。
- 圖示是 `res/drawable/ic_*.xml` 的線條向量圖；`ic_dumbbell` 是通知列小圖示，維持實心。
- 設計規則參考 `.claude/skills/android-design`（本機，不進版控）。
- 新增器材、新增菜單是草稿頁，按「新增」才建立（取消不留任何資料）；編輯既有的仍是改了就存。訓練最後一個器材的「結束訓練」不用主色且要確認，第一屏的主要按鈕是「開始記錄」。
- 有氧可以用碼表（`rest/CardioTimer.kt`）：只記開始的時間點，通知列由系統跳秒，不需要前景服務；按「停止並記錄」就填好分鐘並完成那一段。
- 破紀錄（`GymData.recordSet`）：重量比以前同種類最重的還重，或有氧合計分鐘比以前多；第一次做不算。完成的那組會換成新紀錄樣式。
- 「結束訓練」先顯示成果頁（`GymData.summary`）：器材、組數、總重量、有氧分鐘、新紀錄，以及和上次同菜單的比較。改過數字卻沒按完成的組，離開前會提醒。
- 日曆格子用短標籤（`sessionShortLabel`），訓練天數可以點開看怎麼算、哪幾天排了沒完成。
- 器材分「重訓／有氧」（`Exercise.kind`）。有氧一段只記分鐘（`SetLog.minutes`），沒有組間休息、不自動加段；資料庫第 2 版用 Room 自動遷移，舊資料一律當重訓。

## 檢查更新

「設定 → 檢查更新」讀 GitHub Releases 的最新版（tag `android-v1.0.N`，N 和 versionCode - 1 比較），下載 `gym-log.apk` 到 cache，確認套件名稱和版本後交給系統安裝程式。系統一定會跳確認畫面；簽章不同的 APK 會被拒絕。只有這個功能會連網（`INTERNET`、`REQUEST_INSTALL_PACKAGES`）。

## 組間倒數怎麼做到背景準時

- 時間到：`AlarmManager.setAlarmClock`，系統不會延後，app 被滑掉也會響。震動用途標成鬧鐘，靜音模式也會震。
- 倒數通知：系統計時器自己跳秒，沒有前景服務。Android 16 以上會要求升級成 Live Update，不支援時就是一般通知。
- 系統設定的「強制停止」和重開機會清掉系統鬧鐘；下次打開 app 時，還沒到點的倒數會重新排鬧鐘，剛過點的立刻提醒。

## 發佈

```bash
scripts/release.sh check     # 弱點掃描、測試、build、簽章，在模擬器實測並截圖
scripts/release.sh publish   # 看過截圖後，發佈剛才那一份 APK
```

最新版固定下載網址：https://github.com/VagrantPi/gym-log/releases/latest/download/gym-log.apk

GitHub 不會重新 build，只把本機實測過的 APK 掛到 Releases，所以金鑰不用離開這台電腦。
弱點掃描可以單獨跑 `scripts/scan.sh`，需要 `brew install osv-scanner gitleaks uv`。它檢查包進 APK 的套件有沒有已知漏洞、git 歷史有沒有外洩的金鑰、程式碼與 manifest 有沒有不安全的寫法；任何一項沒過就不能發佈。確認是誤判的規則寫在 `.mobsf`，要註明理由。
模擬器由 `scripts/emulator.sh` 管理，一小時沒有開發動作會自動關閉。

## 建置

需要 JDK 21 和 Android SDK（platform 37.2）。`local.properties` 寫 `sdk.dir=...`。

```bash
./gradlew :app:testDebugUnitTest :app:lintRelease   # 測試與檢查
./gradlew :app:assembleRelease                      # app/build/outputs/apk/release/app-release.apk
adb install -r app/build/outputs/apk/release/app-release.apk
```

簽章金鑰不在 repo 裡，在 `~/.gradle/gradle.properties` 設定 `GYMLOG_KEYSTORE` 和 `GYMLOG_KEYSTORE_PASSWORD`。更新一定要用同一把金鑰；弄丟就只能移除重裝，資料要先匯出。本機要裝到已有發佈版的手機時，加 `-PGYMLOG_BUILD=<比手機上大的編號>`，否則會被當成降版。

測試加 `-Proborazzi.test.record=true` 會把各畫面截圖存到 `app/build/shots/`。`src/test/resources/pwa-backup.json` 是舊網頁版實際匯出的測試資料，確保舊備份一直匯入得了。
