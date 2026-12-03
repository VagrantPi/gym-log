export const SessionType = {
  MENU: 'MENU',
  REST: 'REST',
  /** 沒有菜單，從空清單開始自己加器材 */
  FREE: 'FREE',
} as const
export type SessionType = (typeof SessionType)[keyof typeof SessionType]

export const EquipmentType = {
  MACHINE: 'MACHINE',
  DUMBBELL: 'DUMBBELL',
  BARBELL: 'BARBELL',
  BODYWEIGHT: 'BODYWEIGHT',
} as const
export type EquipmentType = (typeof EquipmentType)[keyof typeof EquipmentType]

export interface Menu {
  id?: number
  name: string
  order: number
  color: string
  /** 封存後新的一天選不到，但過去紀錄照常顯示；沒有這個欄位視為未封存 */
  archived?: boolean
  /** 引用器材庫的器材，陣列順序即器材順序；舊資料沒有這個欄位，開機時由 menuId/order 轉換 */
  exerciseIds?: number[]
}

export interface Exercise {
  id?: number
  /** 舊版欄位：器材屬於哪份菜單，只用來轉換舊資料 */
  menuId?: number
  /** 舊版欄位：在舊菜單裡的順序，只用來轉換舊資料 */
  order?: number
  name: string
  /** 封存後不出現在器材庫與選單，但過去紀錄照常顯示 */
  archived?: boolean
  /** 使用者上傳的照片，優先顯示 */
  photo?: Blob
  /** 打包在網站裡的預設圖，public/ 底下的相對路徑 */
  defaultPhoto?: string
  targetSets: number
  targetReps: number
  note?: string
  /** 組間休息秒數；沒有這個欄位用預設值 */
  restSeconds?: number
}

export interface Session {
  id?: number
  /** 本地日期 YYYY-MM-DD，一天一筆 */
  date: string
  type: SessionType
  menuId?: number
  createdAt: number
  /** 今天的器材清單（開始時從菜單存一份），陣列順序即今天的順序 */
  exerciseIds?: number[]
  /** 從菜單以外加進今天清單的器材，日曆顯示「上肢 +N」用 */
  addedExerciseIds?: number[]
}

export interface SetLog {
  id?: number
  sessionId: number
  exerciseId: number
  setIndex: number
  weight: number
  reps: number
  done: boolean
  updatedAt: number
  /** 這組用的器材種類；沒有這個欄位視為機械式 */
  equipment?: EquipmentType
}

export interface LastPerformance {
  date: string
  weight: number
  reps: number
  /** 最重那組用的器材種類 */
  equipment: EquipmentType
  sets: { weight: number; reps: number }[]
}

export interface SeedMenu {
  name: string
  color: string
  exercises: Pick<Exercise, 'name' | 'targetSets' | 'targetReps' | 'note' | 'defaultPhoto'>[]
}

/** 進行中的組間休息倒數，存在 localStorage */
export interface RestTimer {
  exerciseId: number
  exerciseName: string
  sessionId: number
  durationSec: number
  /** 結束的時間點（ms），剩餘時間一律由它推算 */
  endAt: number
  /** 時間到已經震動提醒過 */
  alerted: boolean
}

export const DriveAvailability = {
  /** 還沒設定 Google Client ID */
  NO_CLIENT: 'NO_CLIENT',
  /** 在 github.io 共用來源上，基於安全不開放 */
  SHARED_ORIGIN: 'SHARED_ORIGIN',
  READY: 'READY',
} as const
export type DriveAvailability = (typeof DriveAvailability)[keyof typeof DriveAvailability]

export interface DriveFile {
  id: string
  name: string
  modifiedTime: string
  size: number
}

/** 最後一次 Drive 備份的結果（存在 localStorage，不含任何授權） */
export interface DriveBackupStatus {
  at: number
  ok: boolean
  message: string
}

export const ToastKind = {
  SUCCESS: 'SUCCESS',
  ERROR: 'ERROR',
} as const
export type ToastKind = (typeof ToastKind)[keyof typeof ToastKind]
