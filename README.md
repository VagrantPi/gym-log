# 健身紀錄（gym-log）

Android 原生健身紀錄 app（Android 13 以上）：菜單、日曆、一頁一個器材往下滑記錄每組重量與次數（有氧器材只記分鐘），組間休息倒數切到背景、螢幕關閉、靜音也會準時震動。資料只存在手機裡，可在「設定」匯出／匯入 JSON 備份。

程式、建置與發佈流程見 [android/README.md](android/README.md)。

## 下載與更新

- 第一次安裝：https://github.com/VagrantPi/gym-log/releases/latest/download/gym-log.apk
- 之後更新：app 內「設定 → 檢查更新」，下載後由系統確認安裝，資料會保留。第一次會要求允許「安裝不明應用程式」。

## 畫面

| 訓練（有照片） | 訓練（沒有照片） | 記錄每組 |
|---|---|---|
| ![](android/docs/screenshots/03-workout-photo.png) | ![](android/docs/screenshots/05-workout-no-photo.png) | ![](android/docs/screenshots/07-set-done-next-open.png) |

| 休息倒數 | 日曆 | 菜單 |
|---|---|---|
| ![](android/docs/screenshots/08-resting-compact.png) | ![](android/docs/screenshots/01-calendar.png) | ![](android/docs/screenshots/11-menus.png) |

## 舊網頁版的資料

網頁版（PWA）已停止維護，程式已從 repo 移除。還有資料在網頁版的話：

1. 在網頁版「設定 → 匯出備份」存成 JSON。
2. 在 app「設定 → 匯入備份」選那個檔案（會覆蓋 app 目前的資料）。

網頁版的備份格式（version 1）會一直匯入得了。GitHub Pages 上的舊網站要到 repo Settings → Pages 手動關閉才會下線。
