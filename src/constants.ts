import { EquipmentType } from './types'

export const DB_NAME = 'gym-log'

export const REST_COLOR = '#6b7280'
export const FREE_COLOR = '#d4d4d8'
export const FREE_LABEL = '自由訓練'

export const MENU_COLORS = [
  '#f97316', // 橘
  '#3b82f6', // 藍
  '#22c55e', // 綠
  '#a855f7', // 紫
  '#ec4899', // 粉
  '#eab308', // 黃
  '#14b8a6', // 青
  '#ef4444', // 紅
] as const

export const NEW_MENU_NAME = '新菜單'

export const DEFAULT_EQUIPMENT = EquipmentType.MACHINE

export const EQUIPMENT_ORDER = [
  EquipmentType.MACHINE,
  EquipmentType.DUMBBELL,
  EquipmentType.BARBELL,
  EquipmentType.BODYWEIGHT,
] as const

export const EQUIPMENT_LABELS: Record<EquipmentType, string> = {
  [EquipmentType.MACHINE]: '機械式',
  [EquipmentType.DUMBBELL]: '啞鈴',
  [EquipmentType.BARBELL]: '槓鈴',
  [EquipmentType.BODYWEIGHT]: '徒手',
}

export const DEFAULT_TARGET_SETS = 4
export const DEFAULT_TARGET_REPS = 10

export const WEIGHT_STEP = 1
export const REPS_STEP = 1

export const PHOTO_MAX_EDGE = 1280
export const PHOTO_QUALITY = 0.8

export const WEEKDAY_LABELS = ['日', '一', '二', '三', '四', '五', '六'] as const

export const BACKUP_VERSION = 1

/** 舊版一次預建多組空白列，升級後清一次；記號存在 localStorage */
export const LEGACY_OPEN_SETS_CLEANED_KEY = 'gym-log:legacy-open-sets-cleaned'

export const DEFAULT_REST_SECONDS = 60
export const REST_ADJUST_STEP = 15
export const MIN_REST_SECONDS = 15
export const REST_TIMER_STORAGE_KEY = 'gym-log:rest-timer'
/** 休息結束的震動節奏（ms）：震、停、震、停、震 */
export const REST_DONE_VIBRATION = [400, 200, 400, 200, 400]
export const REST_TICK_MS = 250

/** 下載用的暫存網址保留多久才釋放；Android 的下載是系統非同步處理，太早釋放會默默失敗 */
export const DOWNLOAD_URL_TTL_MS = 60_000

/** Drive 上保留的備份份數，多的從最舊的刪 */
export const DRIVE_KEEP_BACKUPS = 10
/** 只記「曾經連結過」，決定授權時要不要跳同意畫面；不存授權本身 */
export const DRIVE_CONNECTED_KEY = 'gym-log:drive-connected'
export const DRIVE_STATUS_KEY = 'gym-log:drive-status'
/** 授權提前這麼久視為過期，避免上傳到一半失效 */
export const TOKEN_EXPIRY_MARGIN_MS = 60_000
export const TOAST_MS = 4000
