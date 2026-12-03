/**
 * Google Cloud「OAuth 用戶端 ID（網頁應用程式）」。Client ID 本來就會出現在網頁裡，不是密碼；
 * 安全性靠 Google Cloud 只允許正式網址當「已授權的 JavaScript 來源」。空字串時 Drive 功能關閉。
 */
export const GOOGLE_CLIENT_ID: string = import.meta.env.VITE_GOOGLE_CLIENT_ID ?? ''

/** 只能存取 app 專用的隱藏資料夾，看不到使用者 Drive 的其他檔案（Google 列為非敏感權限） */
export const DRIVE_SCOPE = 'https://www.googleapis.com/auth/drive.appdata'

/** 必須和 public/_headers 的 CSP script-src 一致 */
export const GIS_SCRIPT_URL = 'https://accounts.google.com/gsi/client'

export const DRIVE_API = 'https://www.googleapis.com/drive/v3'
export const DRIVE_UPLOAD_API = 'https://www.googleapis.com/upload/drive/v3'
