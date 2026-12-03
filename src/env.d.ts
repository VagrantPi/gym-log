interface ImportMetaEnv {
  /** 測試時用環境變數覆蓋；正式值寫在 src/configs */
  readonly VITE_GOOGLE_CLIENT_ID?: string
  readonly VITE_NEW_SITE_URL?: string
}

interface ImportMeta {
  readonly env: ImportMetaEnv
}
