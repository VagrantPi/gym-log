export const SessionType = {
  MENU: 'MENU',
  REST: 'REST',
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
}

export interface Exercise {
  id?: number
  menuId: number
  order: number
  name: string
  /** 使用者上傳的照片，優先顯示 */
  photo?: Blob
  /** 打包在網站裡的預設圖，public/ 底下的相對路徑 */
  defaultPhoto?: string
  targetSets: number
  targetReps: number
  note?: string
}

export interface Session {
  id?: number
  /** 本地日期 YYYY-MM-DD，一天一筆 */
  date: string
  type: SessionType
  menuId?: number
  createdAt: number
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
