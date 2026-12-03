import { z } from 'zod'
import { BACKUP_VERSION, DOWNLOAD_URL_TTL_MS } from '../constants'
import { db, migrateExerciseLists } from '../db'
import { EquipmentType, SessionType } from '../types'
import { blobToDataUrl, dataUrlToBlob } from './image'

const backupSchema = z.object({
  version: z.literal(BACKUP_VERSION),
  exportedAt: z.number(),
  menus: z.array(
    z.object({
      id: z.number(),
      name: z.string(),
      order: z.number(),
      color: z.string(),
      archived: z.boolean().optional(),
      exerciseIds: z.array(z.number()).optional(),
    }),
  ),
  exercises: z.array(
    z.object({
      id: z.number(),
      menuId: z.number().optional(),
      order: z.number().optional(),
      name: z.string(),
      archived: z.boolean().optional(),
      photo: z.string().optional(),
      defaultPhoto: z.string().optional(),
      targetSets: z.number(),
      targetReps: z.number(),
      note: z.string().optional(),
      restSeconds: z.number().optional(),
    }),
  ),
  sessions: z.array(
    z.object({
      id: z.number(),
      date: z.string(),
      type: z.enum([SessionType.MENU, SessionType.REST, SessionType.FREE]),
      menuId: z.number().optional(),
      createdAt: z.number(),
      exerciseIds: z.array(z.number()).optional(),
      addedExerciseIds: z.array(z.number()).optional(),
    }),
  ),
  setLogs: z.array(
    z.object({
      id: z.number(),
      sessionId: z.number(),
      exerciseId: z.number(),
      setIndex: z.number(),
      weight: z.number(),
      reps: z.number(),
      done: z.boolean(),
      updatedAt: z.number(),
      equipment: z
        .enum([EquipmentType.MACHINE, EquipmentType.DUMBBELL, EquipmentType.BARBELL, EquipmentType.BODYWEIGHT])
        .optional(),
    }),
  ),
})

export async function exportBackup(): Promise<Blob> {
  const exercises = await db.exercises.toArray()
  const data = {
    version: BACKUP_VERSION,
    exportedAt: Date.now(),
    menus: await db.menus.toArray(),
    exercises: await Promise.all(
      exercises.map(async (e) => ({ ...e, photo: e.photo ? await blobToDataUrl(e.photo) : undefined })),
    ),
    sessions: await db.sessions.toArray(),
    setLogs: await db.setLogs.toArray(),
  }
  return new Blob([JSON.stringify(data)], { type: 'application/json' })
}

export interface ImportSummary {
  menus: number
  exercises: number
  days: number
}

/** 匯入會整個覆蓋現有資料；回傳匯入的數量方便確認 */
export async function importBackup(text: string): Promise<ImportSummary> {
  const data = backupSchema.parse(JSON.parse(text))
  const exercises = await Promise.all(
    data.exercises.map(async (e) => ({ ...e, photo: e.photo ? await dataUrlToBlob(e.photo) : undefined })),
  )
  await db.transaction('rw', [db.menus, db.exercises, db.sessions, db.setLogs], async () => {
    await Promise.all([db.menus.clear(), db.exercises.clear(), db.sessions.clear(), db.setLogs.clear()])
    await db.menus.bulkAdd(data.menus)
    await db.exercises.bulkAdd(exercises)
    await db.sessions.bulkAdd(data.sessions)
    await db.setLogs.bulkAdd(data.setLogs)
  })
  // 舊版備份沒有器材清單欄位，匯入後補上
  await migrateExerciseLists()
  return { menus: data.menus.length, exercises: data.exercises.length, days: data.sessions.length }
}

/** 觸發瀏覽器下載；連結要掛在頁面上，網址晚一點才釋放 */
export function downloadFile(file: File): void {
  const a = document.createElement('a')
  a.href = URL.createObjectURL(file)
  a.download = file.name
  a.style.display = 'none'
  document.body.appendChild(a)
  a.click()
  setTimeout(() => {
    URL.revokeObjectURL(a.href)
    a.remove()
  }, DOWNLOAD_URL_TTL_MS)
}

export function formatBytes(n: number): string {
  if (n < 1024) return `${n} B`
  if (n < 1024 * 1024) return `${(n / 1024).toFixed(1)} KB`
  return `${(n / 1024 / 1024).toFixed(1)} MB`
}
