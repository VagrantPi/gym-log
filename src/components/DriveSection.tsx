import { useEffect, useState } from 'react'
import { formatBytes, importBackup } from '../lib/backup'
import {
  disconnectDrive,
  downloadBackup,
  driveAvailability,
  isDriveConnected,
  listBackups,
  loadGis,
  readDriveStatus,
  requestToken,
  runDriveBackup,
  subscribeDriveStatus,
} from '../lib/googleDrive'
import { DriveAvailability, type DriveFile } from '../types'

const errorText = (e: unknown) => (e instanceof Error ? e.message : String(e))
const formatTime = (t: number | string) =>
  new Date(t).toLocaleString('zh-TW', { month: 'numeric', day: 'numeric', hour: '2-digit', minute: '2-digit', hour12: false })

/** 設定頁的 Google Drive 備份／還原。所有按鈕都「先同步要授權」，瀏覽器才不會擋授權視窗 */
export default function DriveSection() {
  const availability = driveAvailability()
  const [connected, setConnected] = useState(isDriveConnected)
  const [status, setStatus] = useState(readDriveStatus)
  const [busy, setBusy] = useState(false)
  const [backups, setBackups] = useState<DriveFile[] | null>(null)
  const [msg, setMsg] = useState('')

  useEffect(() => subscribeDriveStatus(() => setStatus(readDriveStatus())), [])
  useEffect(() => {
    if (availability === DriveAvailability.READY) loadGis().catch((e) => setMsg(errorText(e)))
  }, [availability])

  if (availability !== DriveAvailability.READY)
    return (
      <section className="mt-8">
        <h2 className="mb-2 text-sm text-zinc-400">Google Drive 備份</h2>
        <p data-testid="drive-unavailable" className="rounded-2xl bg-zinc-900 p-4 text-sm text-zinc-400">
          {availability === DriveAvailability.SHARED_ORIGIN
            ? '這個網址和其他網站共用瀏覽器資料，基於安全不開放 Google Drive。請到新網址使用。'
            : '尚未設定 Google 用戶端 ID。'}
        </p>
      </section>
    )

  const backupNow = () => {
    setMsg('')
    setBusy(true)
    void runDriveBackup().finally(() => {
      setBusy(false)
      setConnected(isDriveConnected())
    })
  }

  const openRestore = () => {
    setMsg('')
    setBusy(true)
    requestToken()
      .then(listBackups)
      .then((files) => {
        setBackups(files)
        setConnected(isDriveConnected())
        if (files.length === 0) setMsg('Drive 上還沒有備份')
      })
      .catch((e) => setMsg(errorText(e)))
      .finally(() => setBusy(false))
  }

  const restore = (f: DriveFile) => {
    if (!confirm(`用 ${formatTime(f.modifiedTime)} 的備份覆蓋目前所有資料？`)) return
    setBusy(true)
    requestToken()
      .then((t) => downloadBackup(t, f.id))
      .then(importBackup)
      .then(({ menus, exercises, days }) => {
        setBackups(null)
        setMsg(`還原完成：${menus} 份菜單、${exercises} 個器材、${days} 天紀錄`)
      })
      .catch((e) => setMsg(`還原失敗：${errorText(e)}`))
      .finally(() => setBusy(false))
  }

  const disconnect = () => {
    if (!confirm('中斷 Google 連線？Drive 上的備份會保留，之後可以再連結。')) return
    disconnectDrive()
    setConnected(false)
    setBackups(null)
    setMsg('已中斷 Google 連線')
  }

  return (
    <section className="mt-8" data-testid="drive-section">
      <h2 className="mb-2 text-sm text-zinc-400">Google Drive 備份</h2>
      <div className="space-y-2">
        <p className="text-xs text-zinc-500">
          只存取 Drive 裡這個 app 專用的隱藏資料夾，看不到你的其他檔案；保留最新 10 份。連結後，按「完成訓練」也會自動備份。
        </p>
        <button
          onClick={backupNow}
          disabled={busy}
          className="w-full rounded-2xl bg-zinc-900 p-4 text-left text-lg disabled:opacity-60"
        >
          {connected ? '立即備份到 Drive' : '連結並備份到 Drive'}
        </button>
        <button
          onClick={openRestore}
          disabled={busy}
          className="w-full rounded-2xl bg-zinc-900 p-4 text-left text-lg disabled:opacity-60"
        >
          從 Drive 還原…
        </button>
        {backups && backups.length > 0 && (
          <div className="space-y-1 rounded-2xl border border-zinc-700 p-2">
            {backups.map((f) => (
              <button
                key={f.id}
                data-testid="drive-backup"
                onClick={() => restore(f)}
                disabled={busy}
                className="flex w-full items-center justify-between rounded-xl bg-zinc-900 px-3 py-3 text-left"
              >
                <span>{formatTime(f.modifiedTime)}</span>
                <span className="text-sm text-zinc-400">{formatBytes(f.size)}</span>
              </button>
            ))}
          </div>
        )}
        {status && (
          <p data-testid="drive-status" className={`text-sm ${status.ok ? 'text-zinc-400' : 'text-red-400'}`}>
            上次備份：{formatTime(status.at)} {status.ok ? '成功' : `失敗（${status.message}）`}
          </p>
        )}
        {msg && <p data-testid="drive-msg" className="text-sm text-zinc-300">{msg}</p>}
        {connected && (
          <button onClick={disconnect} className="w-full rounded-2xl bg-zinc-900 p-4 text-left text-zinc-400">
            中斷 Google 連線
          </button>
        )}
      </div>
    </section>
  )
}
