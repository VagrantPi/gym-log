import { z } from 'zod'
import { DRIVE_API, DRIVE_SCOPE, DRIVE_UPLOAD_API, GIS_SCRIPT_URL, GOOGLE_CLIENT_ID } from '../configs/google'
import { DRIVE_CONNECTED_KEY, DRIVE_KEEP_BACKUPS, DRIVE_STATUS_KEY, TOKEN_EXPIRY_MARGIN_MS } from '../constants'
import { DriveAvailability, ToastKind, type DriveBackupStatus, type DriveFile } from '../types'
import { exportBackup } from './backup'
import { isSharedOrigin } from './site'
import { showToast } from './toast'

// ── 可用性與狀態 ────────────────────────────────────────

export function driveAvailability(): DriveAvailability {
  if (!GOOGLE_CLIENT_ID) return DriveAvailability.NO_CLIENT
  if (isSharedOrigin()) return DriveAvailability.SHARED_ORIGIN
  return DriveAvailability.READY
}

export function isDriveConnected(): boolean {
  return localStorage.getItem(DRIVE_CONNECTED_KEY) === '1'
}

const statusSchema = z.object({ at: z.number(), ok: z.boolean(), message: z.string() })
const statusListeners = new Set<() => void>()

export function readDriveStatus(): DriveBackupStatus | null {
  const raw = localStorage.getItem(DRIVE_STATUS_KEY)
  if (!raw) return null
  try {
    const parsed = statusSchema.safeParse(JSON.parse(raw))
    return parsed.success ? parsed.data : null
  } catch {
    return null
  }
}

function saveDriveStatus(status: DriveBackupStatus | null): void {
  if (status) localStorage.setItem(DRIVE_STATUS_KEY, JSON.stringify(status))
  else localStorage.removeItem(DRIVE_STATUS_KEY)
  statusListeners.forEach((fn) => fn())
}

export function subscribeDriveStatus(fn: () => void): () => void {
  statusListeners.add(fn)
  return () => statusListeners.delete(fn)
}

// ── Google 登入元件與授權（授權只放在記憶體） ────────────

let token: { value: string; expiresAt: number } | null = null
let gisLoading: Promise<void> | null = null

/** 預先載入登入元件；按鈕按下時才能同步要授權，不會被瀏覽器擋彈窗 */
export function loadGis(): Promise<void> {
  if (window.google?.accounts?.oauth2) return Promise.resolve()
  gisLoading ??= new Promise<void>((resolve, reject) => {
    const s = document.createElement('script')
    s.src = GIS_SCRIPT_URL
    s.async = true
    s.onload = () => resolve()
    s.onerror = () => {
      gisLoading = null
      reject(new Error('無法載入 Google 登入元件，請確認網路'))
    }
    document.head.appendChild(s)
  })
  return gisLoading
}

/**
 * 取得 Drive 授權。必須在點擊事件裡「同步」呼叫（前面不能有 await），瀏覽器才允許開授權視窗。
 */
export function requestToken(): Promise<string> {
  if (token && token.expiresAt > Date.now()) return Promise.resolve(token.value)
  const oauth2 = window.google?.accounts?.oauth2
  if (!oauth2) {
    void loadGis()
    return Promise.reject(new Error('Google 登入元件還在載入，請再按一次'))
  }
  return new Promise((resolve, reject) => {
    const client = oauth2.initTokenClient({
      client_id: GOOGLE_CLIENT_ID,
      scope: DRIVE_SCOPE,
      callback: (r) => {
        if (r.error || !r.access_token) {
          reject(new Error(r.error_description || r.error || 'Google 授權失敗'))
          return
        }
        token = { value: r.access_token, expiresAt: Date.now() + (r.expires_in ?? 0) * 1000 - TOKEN_EXPIRY_MARGIN_MS }
        localStorage.setItem(DRIVE_CONNECTED_KEY, '1')
        resolve(r.access_token)
      },
      error_callback: (e) => reject(new Error(e.type === 'popup_closed' ? '已取消 Google 授權' : (e.message ?? e.type))),
    })
    // 連結過就不再跳同意畫面
    client.requestAccessToken({ prompt: isDriveConnected() ? '' : 'consent' })
  })
}

/** 撤銷授權並清掉所有 Drive 狀態 */
export function disconnectDrive(): void {
  if (token) window.google?.accounts?.oauth2.revoke(token.value)
  token = null
  localStorage.removeItem(DRIVE_CONNECTED_KEY)
  saveDriveStatus(null)
}

// ── Drive API ───────────────────────────────────────────

async function driveFetch(accessToken: string, url: string, init: RequestInit = {}): Promise<Response> {
  const res = await fetch(url, { ...init, headers: { ...init.headers, Authorization: `Bearer ${accessToken}` } })
  if (res.status === 401) {
    token = null
    throw new Error('Google 授權已過期，請再按一次')
  }
  if (!res.ok) throw new Error(`Google Drive 回應錯誤（${res.status}）`)
  return res
}

const listSchema = z.object({
  files: z.array(z.object({ id: z.string(), name: z.string(), modifiedTime: z.string(), size: z.coerce.number().default(0) })),
})

/** app 專用資料夾裡的備份，新到舊 */
export async function listBackups(accessToken: string): Promise<DriveFile[]> {
  const q = new URLSearchParams({
    spaces: 'appDataFolder',
    orderBy: 'modifiedTime desc',
    fields: 'files(id,name,modifiedTime,size)',
    pageSize: '100',
  })
  const res = await driveFetch(accessToken, `${DRIVE_API}/files?${q}`)
  return listSchema.parse(await res.json()).files
}

/** 可續傳上傳：先建立上傳工作拿到網址，再把內容 PUT 上去（檔案大於 5 MB 也穩） */
export async function uploadBackup(accessToken: string, blob: Blob, name: string): Promise<void> {
  const init = await driveFetch(accessToken, `${DRIVE_UPLOAD_API}/files?uploadType=resumable`, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json; charset=UTF-8',
      'X-Upload-Content-Type': 'application/json',
    },
    body: JSON.stringify({ name, parents: ['appDataFolder'], mimeType: 'application/json' }),
  })
  const location = init.headers.get('Location')
  if (!location) throw new Error('Google Drive 沒有回傳上傳網址')
  await driveFetch(accessToken, location, { method: 'PUT', headers: { 'Content-Type': 'application/json' }, body: blob })
}

export async function downloadBackup(accessToken: string, fileId: string): Promise<string> {
  const res = await driveFetch(accessToken, `${DRIVE_API}/files/${encodeURIComponent(fileId)}?alt=media`)
  return res.text()
}

export async function deleteBackup(accessToken: string, fileId: string): Promise<void> {
  await driveFetch(accessToken, `${DRIVE_API}/files/${encodeURIComponent(fileId)}`, { method: 'DELETE' })
}

/** 超過保留份數的舊備份 */
export function backupsToPrune(files: DriveFile[], keep: number = DRIVE_KEEP_BACKUPS): DriveFile[] {
  return [...files].sort((a, b) => b.modifiedTime.localeCompare(a.modifiedTime)).slice(keep)
}

export function backupFileName(d: Date): string {
  const p = (n: number) => String(n).padStart(2, '0')
  return `gym-log-${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}-${p(d.getHours())}${p(d.getMinutes())}.json`
}

/**
 * 備份到 Drive。要在點擊事件裡呼叫：第一步同步要授權，其餘在背景跑，結果寫進狀態並用 toast 提示。
 */
export function runDriveBackup(): Promise<void> {
  const tokenPromise = requestToken()
  return (async () => {
    try {
      const accessToken = await tokenPromise
      await uploadBackup(accessToken, await exportBackup(), backupFileName(new Date()))
      for (const f of backupsToPrune(await listBackups(accessToken))) await deleteBackup(accessToken, f.id)
      saveDriveStatus({ at: Date.now(), ok: true, message: '成功' })
      showToast(ToastKind.SUCCESS, '已備份到 Google Drive')
    } catch (e) {
      const message = e instanceof Error ? e.message : String(e)
      saveDriveStatus({ at: Date.now(), ok: false, message })
      showToast(ToastKind.ERROR, `Drive 備份失敗：${message}`)
    }
  })()
}
