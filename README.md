# 健身紀錄（gym-log）

手機用的健身紀錄 PWA：上肢／下肢菜單、日曆標記每天的菜單或休息、滿版逐器材記錄每組重量與次數。資料只存在手機瀏覽器的 IndexedDB，可在「設定」匯出／匯入 JSON 備份。

## 開發

```bash
npm install
npm run dev          # 本機開發
npm run dev -- --host  # 手機在同一個 Wi-Fi 下用電腦 IP 開（只能看畫面，PWA 安裝需 HTTPS）
npm test             # 資料層單元測試
npm run build
npx vite preview --port 4173 & npm run e2e   # iPhone 模擬完整流程
npm run e2e:rest     # 組間倒數（假時鐘、替換震動與螢幕常亮）
npm run e2e:backup   # 匯出→下載→清除→匯入來回，以及匯出失敗提示
# Drive：用測試用 Client ID 另外 build，在 4174 埠跑（模擬 Google 登入與 Drive API，套正式 CSP）
VITE_GOOGLE_CLIENT_ID=test-client.apps.googleusercontent.com VITE_NEW_SITE_URL=https://gym-log.example \
  npx vite build --outDir /tmp/gymlog-dist-drive && npx vite preview --outDir /tmp/gymlog-dist-drive --port 4174 &
npm run e2e:drive
```

## 使用

1. 「器材」分頁是器材庫：新增器材、拍照、設定組數與次數，並勾選要放在哪些菜單。同一個器材可以在多份菜單，歷史紀錄共用。
2. 「菜單」是範本：調整器材順序、從器材庫加入、從菜單移除（只移除引用，紀錄保留）。
3. 「日曆」選今天要做的菜單（或自由訓練）→ 進入訓練頁，一頁一個器材，往下滑記錄每組。開始時會把菜單的清單存一份成「今天的清單」，之後改菜單不影響過去紀錄。
4. 訓練頁底部中間的「☰」打開今天的清單：跳到任一器材、排序、移出沒做的、加入任何器材（可順便加進菜單）。日曆上有加器材的日子會顯示「上肢 +N」。
5. 菜單與器材都只能封存不能刪除；封存的在「設定」（菜單）與「器材」頁最下方（器材）可以還原。
6. 組數下方的「⏱ 休息」按鈕開始組間休息倒數（預設 60 秒，不會自動開始）。按 ±15 秒會記成該器材之後的休息秒數，也可以在器材編輯頁直接改。時間到會震動（Android）；倒數中螢幕保持常亮。切到背景時不會準時提醒，回到 app 時會補震一次。
7. 部署到 HTTPS 網址後，用 iPhone Safari「加入主畫面」即可全螢幕、離線使用

## 預設器材與圖片

第一次打開 app 時，會依 `src/configs/seed.ts` 建立菜單與器材。預設圖放在 `public/exercises/`，`defaultPhoto` 填相對路徑：

```ts
{ name: '上肢', color: '#f97316', exercises: [
  { name: '胸推機', targetSets: 4, targetReps: 10, defaultPhoto: 'exercises/upper-1.jpg' },
] },
```

在手機上傳的照片只存在該手機，會覆蓋預設圖顯示；編輯頁可「還原預設圖」。
注意：seed 只在資料庫是空的時候套用，已經在用的手機要到「設定 → 清除所有資料」才會重新套用（先匯出備份）。

## 部署

正式網址搬到 Cloudflare Pages（獨立來源，才開放 Google Drive），步驟見 [docs/setup-cloudflare-google.md](docs/setup-cloudflare-google.md)。

push 到 `main` 會由 GitHub Actions 自動 build 並部署到 GitHub Pages（repo Settings → Pages → Source 選 GitHub Actions）。

## 更新與離線

- Service Worker 用 `autoUpdate`、但不 import `virtual:pwa-register`：新版會在背景接手，**不會強制重新整理頁面**，訓練到一半不會被打斷，下次打開 app 才是新版。
- 整個 app 是單一 JS bundle，舊頁面在新 SW 接手後不會去抓已被清掉的 chunk。
- 改資料結構時避免升 IndexedDB 版本；需要整理舊資料就像 `cleanupLegacyOpenSets` 一樣，在啟動時跑一次並用 localStorage 記號防止重跑。
- 數字輸入是打字當下就寫入 IndexedDB，app 被關掉或重新載入也不會丟。

## Android 原生版

切到背景也會準時提醒的 Kotlin 版在 [android/](android/README.md)，備份檔和網頁版互通。
