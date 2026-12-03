# 搬到 Cloudflare Pages ＋ 開啟 Google Drive 備份

為什麼要搬：`vagrantpi.github.io` 底下所有 GitHub Pages 網站共用同一個瀏覽器來源，彼此讀得到對方存在瀏覽器裡的資料。gym-log 搬到獨立網址後才開放 Google Drive。

## 1. Cloudflare Pages（約 5 分鐘）
1. 登入 Cloudflare 後台 → **Workers & Pages** → **建立** → 選 **Pages** → **連線到 Git**。
2. 授權 GitHub，選 repo `VagrantPi/gym-log`，正式分支 `main`。
3. 建置設定：
   - 框架預設：無（或 Vite）
   - 建置命令：`npm run build`
   - 建置輸出目錄：`dist`
   - 環境變數：`NODE_VERSION` = `22`
4. 專案名稱用 `gym-log`，網址會是 `https://gym-log.pages.dev`（名稱被用掉時會不同，以後台顯示為準）。
5. 部署完成後打開網址確認可以用。`public/_headers` 會自動套用 CSP 等安全標頭。

之後每次 push 到 `main`，Cloudflare 會自動重新部署；GitHub 不需要存任何 Cloudflare 金鑰。

## 2. Google Cloud OAuth 用戶端（約 10 分鐘）
用**你自己的 Google 帳號**操作：
1. 到 https://console.cloud.google.com/ → 建立新專案，例如 `gym-log`。
2. **API 和服務 → 程式庫** → 搜尋 **Google Drive API** → **啟用**。
3. **Google Auth Platform**（舊名「OAuth 同意畫面」）：
   - 品牌：應用程式名稱 `gym-log`，支援信箱填自己。
   - 目標對象：**外部**，發布狀態維持 **測試中**，**測試使用者**只加你自己的 Gmail。
   - 資料存取：新增範圍，只加 `https://www.googleapis.com/auth/drive.appdata`（非敏感範圍，不需要送審）。
4. **用戶端 → 建立用戶端**：
   - 應用程式類型：**網頁應用程式**
   - **已授權的 JavaScript 來源**：只填 Cloudflare 的網址，例如 `https://gym-log.pages.dev`（不要結尾斜線，**不要加 github.io**）
   - 已授權的重新導向 URI：不用填
5. 複製 **用戶端 ID**（`xxxx.apps.googleusercontent.com`）。這不是密碼，本來就會出現在網頁裡；安全性靠第 4 步的來源限制。

## 3. 把兩個值給 Claude
- Cloudflare 網址 → `src/configs/site.ts` 的 `NEW_SITE_URL`
- 用戶端 ID → `src/configs/google.ts` 的 `GOOGLE_CLIENT_ID`

填入並 push 後：舊網址會出現搬家提示；新網址的「設定」會出現 Google Drive 區塊。

## 4. 手機上搬資料
1. 打開舊網址 → 設定 → **匯出備份** → **下載檔案**。
2. 用 Chrome 打開新網址 → 選單 → **安裝應用程式**（加到主畫面）。
3. 新的 app → 設定 → **匯入備份**，選剛下載的檔案。
4. 設定 → **連結並備份到 Drive**，用自己的 Google 帳號同意。
5. 確認無誤後，可以把舊的 app 從主畫面移除；之後 GitHub Pages 也可以關掉。

## 資安設計摘要
- 權限只有 `drive.appdata`：只能存取 Drive 裡這個 app 專用的隱藏資料夾。
- 授權只放在記憶體，關掉 app 就消失；不寫入 localStorage／IndexedDB。
- 在 `*.github.io` 上 Drive 功能一律停用。
- 「中斷 Google 連線」會撤銷授權並清掉狀態。
- CSP 只允許自己的程式與 Google 登入元件，只能連到 Google API。
