import { useLiveQuery } from 'dexie-react-hooks'
import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import DriveSection from '../components/DriveSection'
import Page from '../components/Page'
import { db, listMenus, seedIfEmpty, setMenuArchived } from '../db'
import { downloadFile, exportBackup, formatBytes, importBackup } from '../lib/backup'
import { todayKey } from '../lib/date'

export default function Settings() {
  const [persisted, setPersisted] = useState<boolean>()
  const [msg, setMsg] = useState('')
  // 匯出分兩步：先準備檔案，再由使用者按「下載／分享」（新的點擊，瀏覽器才不會擋）
  const [exportState, setExportState] = useState<'idle' | 'preparing' | 'ready'>('idle')
  const [exportFile, setExportFile] = useState<File>()
  const archived = useLiveQuery(() => listMenus({ archived: true }), [])

  useEffect(() => {
    navigator.storage?.persisted?.().then(setPersisted)
  }, [])

  const errorText = (e: unknown) => (e instanceof Error ? e.message : String(e))

  const prepareExport = async () => {
    setMsg('')
    setExportState('preparing')
    try {
      const blob = await exportBackup()
      setExportFile(new File([blob], `gym-log-${todayKey()}.json`, { type: 'application/json' }))
      setExportState('ready')
    } catch (e) {
      setExportState('idle')
      setMsg(`匯出失敗：${errorText(e)}`)
    }
  }

  const doDownload = () => {
    if (!exportFile) return
    try {
      downloadFile(exportFile)
      setMsg('已開始下載，可在手機的「下載」資料夾找到')
    } catch (e) {
      setMsg(`下載失敗：${errorText(e)}`)
    }
  }

  const canShare = !!exportFile && !!navigator.canShare?.({ files: [exportFile] })
  const doShare = async () => {
    if (!exportFile) return
    try {
      await navigator.share({ files: [exportFile] })
    } catch (e) {
      // 使用者自己關掉分享面板不算錯誤
      if (e instanceof DOMException && e.name === 'AbortError') return
      setMsg(`分享失敗：${errorText(e)}`)
    }
  }

  const doImport = async (file?: File) => {
    if (!file) return
    if (!confirm('匯入會覆蓋目前所有資料，確定？')) return
    try {
      const { menus, exercises, days } = await importBackup(await file.text())
      setMsg(`匯入完成：${menus} 份菜單、${exercises} 個器材、${days} 天紀錄`)
    } catch (e) {
      setMsg(`匯入失敗：${errorText(e)}`)
    }
  }

  const doReset = async () => {
    if (!confirm('刪除所有菜單、照片與紀錄？此動作無法復原')) return
    await db.delete()
    await db.open()
    await seedIfEmpty()
    setMsg('已清除')
  }

  return (
    <Page title="設定">
      <div className="space-y-3">
        <div className="rounded-2xl bg-zinc-900 p-4 text-sm text-zinc-400">
          資料只存在這支手機的瀏覽器裡。
          {persisted === false && ' 系統尚未允許永久保存，請定期匯出備份。'}
          {persisted && ' 已啟用永久保存。'}
        </div>
        <button
          onClick={prepareExport}
          disabled={exportState === 'preparing'}
          className="w-full rounded-2xl bg-zinc-900 p-4 text-left text-lg disabled:opacity-60"
        >
          {exportState === 'preparing' ? '準備中…' : '匯出備份'}
        </button>
        {exportState === 'ready' && exportFile && (
          <div data-testid="export-ready" className="rounded-2xl border border-zinc-700 p-4">
            <div className="text-sm text-zinc-400">備份檔已準備好</div>
            <div className="mb-3 break-all text-base">
              {exportFile.name} · {formatBytes(exportFile.size)}
            </div>
            <div className="flex gap-2">
              <button onClick={doDownload} className="flex-1 rounded-xl bg-orange-500 py-3 font-semibold text-black">
                下載檔案
              </button>
              {canShare && (
                <button onClick={doShare} className="flex-1 rounded-xl bg-zinc-800 py-3">
                  分享…
                </button>
              )}
            </div>
          </div>
        )}
        <label className="block w-full cursor-pointer rounded-2xl bg-zinc-900 p-4 text-lg">
          匯入備份
          <input
            type="file"
            accept="application/json,.json"
            className="hidden"
            onChange={(e) => {
              void doImport(e.target.files?.[0])
              // 同一個檔案再選一次也要觸發
              e.target.value = ''
            }}
          />
        </label>
        <button onClick={doReset} className="w-full rounded-2xl bg-zinc-900 p-4 text-left text-lg text-red-400">
          清除所有資料
        </button>
        {msg && <p className="text-center text-zinc-400">{msg}</p>}
      </div>

      <DriveSection />

      {!!archived?.length && (
        <section className="mt-8">
          <h2 className="mb-2 text-sm text-zinc-400">已封存的菜單</h2>
          <div className="space-y-2">
            {archived.map((m) => (
              <div key={m.id} data-testid="archived-menu" className="flex items-center gap-3 rounded-2xl bg-zinc-900 p-4">
                <span className="h-3 w-3 shrink-0 rounded-full" style={{ background: m.color }} />
                <Link to={`/menu/${m.id}`} className="flex-1 text-lg">
                  {m.name}
                </Link>
                <button
                  onClick={() => setMenuArchived(m.id!, false)}
                  className="rounded-lg bg-zinc-800 px-4 py-2 text-orange-400"
                >
                  還原
                </button>
              </div>
            ))}
          </div>
        </section>
      )}
    </Page>
  )
}
