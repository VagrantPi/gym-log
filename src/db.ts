import Dexie, { type EntityTable } from 'dexie'
import { SEED } from './configs/seed'
import { DB_NAME, DEFAULT_EQUIPMENT, DEFAULT_TARGET_REPS, DEFAULT_TARGET_SETS, MENU_COLORS, NEW_MENU_NAME } from './constants'
import { SessionType, type EquipmentType, type Exercise, type LastPerformance, type Menu, type SeedMenu, type Session, type SetLog } from './types'

export const db = new Dexie(DB_NAME) as Dexie & {
  menus: EntityTable<Menu, 'id'>
  exercises: EntityTable<Exercise, 'id'>
  sessions: EntityTable<Session, 'id'>
  setLogs: EntityTable<SetLog, 'id'>
}

db.version(1).stores({
  menus: '++id, order',
  exercises: '++id, menuId, [menuId+order]',
  sessions: '++id, &date',
  setLogs: '++id, sessionId, exerciseId, [sessionId+exerciseId]',
})

export async function seedIfEmpty(seed: SeedMenu[] = SEED): Promise<void> {
  await db.transaction('rw', db.menus, db.exercises, async () => {
    if ((await db.menus.count()) > 0) return
    for (const [order, { exercises, ...menu }] of seed.entries()) {
      const exerciseIds = (await db.exercises.bulkAdd(exercises, { allKeys: true })) as number[]
      await db.menus.add({ ...menu, order, exerciseIds })
    }
  })
}

/** 把 id 和前一個（-1）或後一個（+1）看得到的項目交換位置 */
function moveId(ids: number[], id: number, delta: -1 | 1, visible: (id: number) => boolean = () => true): number[] {
  const i = ids.indexOf(id)
  let j = i + delta
  while (j >= 0 && j < ids.length && !visible(ids[j])) j += delta
  if (i < 0 || j < 0 || j >= ids.length) return ids
  const next = [...ids]
  ;[next[i], next[j]] = [next[j], next[i]]
  return next
}

async function exercisesByIds(ids: number[]): Promise<Exercise[]> {
  return (await db.exercises.bulkGet(ids)).filter((e): e is Exercise => !!e)
}

// ── 器材庫 ──────────────────────────────────────────────

export async function listLibrary({ archived }: { archived: boolean }): Promise<Exercise[]> {
  return (await db.exercises.toArray())
    .filter((e) => !!e.archived === archived)
    .sort((a, b) => a.name.localeCompare(b.name, 'zh-Hant'))
}

export async function createExercise(fields: Partial<Pick<Exercise, 'name' | 'targetSets' | 'targetReps'>> = {}): Promise<number> {
  return db.exercises.add({
    name: '',
    targetSets: DEFAULT_TARGET_SETS,
    targetReps: DEFAULT_TARGET_REPS,
    ...fields,
  }) as Promise<number>
}

export async function updateExercise(
  id: number,
  patch: Partial<Pick<Exercise, 'name' | 'photo' | 'targetSets' | 'targetReps' | 'note' | 'restSeconds'>>,
): Promise<void> {
  await db.exercises.update(id, patch)
}

/** 封存只改旗標：菜單裡暫時不顯示、選不到，紀錄保留，還原後回到原本的菜單 */
export async function setExerciseArchived(id: number, archived: boolean): Promise<void> {
  await db.exercises.update(id, { archived })
}

export async function menusUsing(exerciseId: number): Promise<Menu[]> {
  const menus = await db.menus.orderBy('order').toArray()
  const using: Menu[] = []
  for (const m of menus) if ((await menuExerciseIds(m)).includes(exerciseId)) using.push(m)
  return using
}

// ── 菜單 ────────────────────────────────────────────────

export async function listMenus({ archived }: { archived: boolean }): Promise<Menu[]> {
  return (await db.menus.orderBy('order').toArray()).filter((m) => !!m.archived === archived)
}

/** 新菜單排在最後，顏色取色盤中還沒被未封存菜單用掉的第一個 */
export async function createMenu(): Promise<number> {
  return db.transaction('rw', db.menus, async () => {
    const all = await db.menus.orderBy('order').toArray()
    const used = new Set(all.filter((m) => !m.archived).map((m) => m.color))
    const color = MENU_COLORS.find((c) => !used.has(c)) ?? MENU_COLORS[0]
    const order = (all.at(-1)?.order ?? -1) + 1
    return db.menus.add({ name: NEW_MENU_NAME, color, order, exerciseIds: [] }) as Promise<number>
  })
}

export async function updateMenu(id: number, patch: Partial<Pick<Menu, 'name' | 'color'>>): Promise<void> {
  await db.menus.update(id, patch)
}

/** 只改旗標，菜單、器材、紀錄都保留 */
export async function setMenuArchived(id: number, archived: boolean): Promise<void> {
  await db.menus.update(id, { archived })
}

export async function swapMenuOrder(a: Menu, b: Menu): Promise<void> {
  await db.transaction('rw', db.menus, async () => {
    await db.menus.update(a.id!, { order: b.order })
    await db.menus.update(b.id!, { order: a.order })
  })
}

/** 舊版：器材靠 menuId/order 掛在菜單底下 */
async function legacyMenuExerciseIds(menuId: number): Promise<number[]> {
  const rows = await db.exercises.where('[menuId+order]').between([menuId, Dexie.minKey], [menuId, Dexie.maxKey]).toArray()
  return rows.map((e) => e.id!)
}

/** 菜單引用的器材 id（含已封存的器材） */
export async function menuExerciseIds(menu: Menu): Promise<number[]> {
  return menu.exerciseIds ?? legacyMenuExerciseIds(menu.id!)
}

/** 菜單的器材（不含已封存的器材） */
export async function listExercises(menuId: number): Promise<Exercise[]> {
  const menu = await db.menus.get(menuId)
  if (!menu) return []
  return (await exercisesByIds(await menuExerciseIds(menu))).filter((e) => !e.archived)
}

async function updateMenuIds(menuId: number, fn: (ids: number[]) => number[]): Promise<void> {
  await db.transaction('rw', db.menus, db.exercises, async () => {
    const menu = await db.menus.get(menuId)
    if (!menu) return
    await db.menus.update(menuId, { exerciseIds: fn(await menuExerciseIds(menu)) })
  })
}

export function addToMenu(menuId: number, exerciseId: number): Promise<void> {
  return updateMenuIds(menuId, (ids) => (ids.includes(exerciseId) ? ids : [...ids, exerciseId]))
}

/** 只移除引用，器材與紀錄都保留 */
export function removeFromMenu(menuId: number, exerciseId: number): Promise<void> {
  return updateMenuIds(menuId, (ids) => ids.filter((i) => i !== exerciseId))
}

export async function moveInMenu(menuId: number, exerciseId: number, delta: -1 | 1): Promise<void> {
  // 已封存的器材在菜單畫面看不到，要跟畫面上相鄰的那個交換
  const archived = new Set((await listLibrary({ archived: true })).map((e) => e.id!))
  await updateMenuIds(menuId, (ids) => moveId(ids, exerciseId, delta, (id) => !archived.has(id)))
}

// ── 某一天的訓練 ────────────────────────────────────────

/** 舊版訓練沒有自己的清單：用菜單目前的清單，再補上這場有紀錄、但不在清單裡的器材 */
async function legacySessionExerciseIds(s: Session): Promise<number[]> {
  if (s.type !== SessionType.MENU || s.menuId === undefined) return []
  const menu = await db.menus.get(s.menuId)
  const base = menu ? await menuExerciseIds(menu) : []
  const logged = (await db.setLogs.where('sessionId').equals(s.id!).toArray()).map((l) => l.exerciseId)
  return [...base, ...new Set(logged.filter((id) => !base.includes(id)))]
}

export async function sessionExerciseIds(s: Session): Promise<number[]> {
  return s.exerciseIds ?? legacySessionExerciseIds(s)
}

/** 今天的器材（含已封存的器材，過去紀錄要看得到） */
export async function sessionExercises(s: Session): Promise<Exercise[]> {
  return exercisesByIds(await sessionExerciseIds(s))
}

/**
 * 設定某天的安排。選菜單時把菜單（未封存的器材）存一份成這天的清單；自由訓練從空清單開始。
 * 同一天已有紀錄且換成別的安排時，舊的組數紀錄一併清掉。
 */
export async function setDayPlan(date: string, type: SessionType, menuId?: number): Promise<number> {
  return db.transaction('rw', [db.sessions, db.setLogs, db.menus, db.exercises], async () => {
    const existing = await db.sessions.where('date').equals(date).first()
    const nextMenuId = type === SessionType.MENU ? menuId : undefined
    if (existing?.id !== undefined && existing.type === type && existing.menuId === nextMenuId) return existing.id
    const exerciseIds =
      type === SessionType.MENU ? (await listExercises(nextMenuId!)).map((e) => e.id!) : type === SessionType.FREE ? [] : undefined
    const plan = { type, menuId: nextMenuId, exerciseIds, addedExerciseIds: undefined }
    if (existing?.id !== undefined) {
      await db.setLogs.where('sessionId').equals(existing.id).delete()
      await db.sessions.update(existing.id, plan)
      return existing.id
    }
    return db.sessions.add({ date, createdAt: Date.now(), ...plan }) as Promise<number>
  })
}

export async function clearDay(date: string): Promise<void> {
  await db.transaction('rw', db.sessions, db.setLogs, async () => {
    const s = await db.sessions.where('date').equals(date).first()
    if (s?.id === undefined) return
    await db.setLogs.where('sessionId').equals(s.id).delete()
    await db.sessions.delete(s.id)
  })
}

export async function addToSession(
  sessionId: number,
  exerciseId: number,
  { alsoAddToMenu = false }: { alsoAddToMenu?: boolean } = {},
): Promise<void> {
  await db.transaction('rw', [db.sessions, db.setLogs, db.menus, db.exercises], async () => {
    const s = await db.sessions.get(sessionId)
    if (!s) return
    const ids = await sessionExerciseIds(s)
    if (ids.includes(exerciseId)) return
    const menu = s.menuId !== undefined ? await db.menus.get(s.menuId) : undefined
    const inMenu = menu ? (await menuExerciseIds(menu)).includes(exerciseId) : false
    const added = s.addedExerciseIds ?? []
    await db.sessions.update(sessionId, {
      exerciseIds: [...ids, exerciseId],
      addedExerciseIds: inMenu ? added : [...added, exerciseId],
    })
    if (alsoAddToMenu && menu && !inMenu) await db.menus.update(menu.id!, { exerciseIds: [...(await menuExerciseIds(menu)), exerciseId] })
  })
}

/** 只有今天還沒有打勾的組才能移出；未打勾的空列一併刪除。回傳新的清單 */
export async function removeFromSession(sessionId: number, exerciseId: number): Promise<number[]> {
  return db.transaction('rw', [db.sessions, db.setLogs, db.menus, db.exercises], async () => {
    const s = await db.sessions.get(sessionId)
    if (!s) return []
    const logs = await db.setLogs.where('[sessionId+exerciseId]').equals([sessionId, exerciseId]).toArray()
    if (logs.some((l) => l.done)) throw new Error('這個器材今天已有完成的組，不能移出')
    await db.setLogs.bulkDelete(logs.map((l) => l.id!))
    const exerciseIds = (await sessionExerciseIds(s)).filter((i) => i !== exerciseId)
    await db.sessions.update(sessionId, {
      exerciseIds,
      addedExerciseIds: (s.addedExerciseIds ?? []).filter((i) => i !== exerciseId),
    })
    return exerciseIds
  })
}

/** 回傳新的清單 */
export async function moveInSession(sessionId: number, exerciseId: number, delta: -1 | 1): Promise<number[]> {
  return db.transaction('rw', [db.sessions, db.setLogs, db.menus, db.exercises], async () => {
    const s = await db.sessions.get(sessionId)
    if (!s) return []
    const exerciseIds = moveId(await sessionExerciseIds(s), exerciseId, delta)
    await db.sessions.update(sessionId, { exerciseIds })
    return exerciseIds
  })
}

/**
 * 舊資料轉換：菜單與訓練補上自己的器材清單。只處理欄位還沒有值的資料，重跑無害。
 * 開機與匯入備份後執行。
 */
export async function migrateExerciseLists(): Promise<void> {
  await db.transaction('rw', [db.menus, db.exercises, db.sessions, db.setLogs], async () => {
    for (const m of await db.menus.toArray())
      if (!m.exerciseIds) await db.menus.update(m.id!, { exerciseIds: await legacyMenuExerciseIds(m.id!) })
    for (const s of await db.sessions.toArray())
      if (!s.exerciseIds && s.type === SessionType.MENU)
        await db.sessions.update(s.id!, { exerciseIds: await legacySessionExerciseIds(s) })
  })
}

/** 舊紀錄沒有 equipment 欄位，一律視為機械式 */
export function equipmentOf(log: Pick<SetLog, 'equipment'>): EquipmentType {
  return log.equipment ?? DEFAULT_EQUIPMENT
}

/** 該器材最近一次（排除指定場次）有打勾完成的紀錄；給 equipment 時只看該種類 */
export async function getLastPerformance(
  exerciseId: number,
  excludeSessionId?: number,
  equipment?: EquipmentType,
): Promise<LastPerformance | null> {
  const logs = (await db.setLogs.where('exerciseId').equals(exerciseId).toArray()).filter(
    (l) => l.done && l.sessionId !== excludeSessionId && (!equipment || equipmentOf(l) === equipment),
  )
  if (logs.length === 0) return null
  const sessionIds = [...new Set(logs.map((l) => l.sessionId))]
  const sessions = (await db.sessions.bulkGet(sessionIds)).filter((s): s is Session => !!s)
  if (sessions.length === 0) return null
  const latest = sessions.reduce((a, b) => (b.date > a.date ? b : a))
  const sets = logs
    .filter((l) => l.sessionId === latest.id)
    .sort((a, b) => a.setIndex - b.setIndex)
  const top = sets.reduce((a, b) => (b.weight > a.weight ? b : a))
  return {
    date: latest.date,
    weight: top.weight,
    reps: top.reps,
    equipment: equipmentOf(top),
    sets: sets.map((l) => ({ weight: l.weight, reps: l.reps })),
  }
}

export function listSetLogs(sessionId: number, exerciseId: number): Promise<SetLog[]> {
  return db.setLogs
    .where('[sessionId+exerciseId]')
    .equals([sessionId, exerciseId])
    .toArray()
    .then((rows) => rows.sort((a, b) => a.setIndex - b.setIndex))
}

/** 第一次進到某器材時建立第 1 組（機械式），數值帶入上一場機械式的第 1 組 */
export async function ensureSetLogs(sessionId: number, exercise: Exercise): Promise<void> {
  const exerciseId = exercise.id!
  const last = await getLastPerformance(exerciseId, sessionId, DEFAULT_EQUIPMENT)
  await db.transaction('rw', db.setLogs, async () => {
    const count = await db.setLogs.where('[sessionId+exerciseId]').equals([sessionId, exerciseId]).count()
    if (count > 0) return
    const prev = last?.sets[0]
    await db.setLogs.add({
      sessionId,
      exerciseId,
      setIndex: 0,
      weight: prev?.weight ?? 0,
      reps: prev?.reps ?? exercise.targetReps,
      done: false,
      updatedAt: Date.now(),
      equipment: DEFAULT_EQUIPMENT,
    })
  })
}

/**
 * 舊版進入器材時會一次預建目標組數的未打勾列。
 * 每個「場次＋器材」只保留 setIndex 最小的未打勾列，已打勾的不動。
 */
export async function cleanupLegacyOpenSets(): Promise<void> {
  await db.transaction('rw', db.setLogs, async () => {
    const open = (await db.setLogs.toArray()).filter((l) => !l.done)
    const keep = new Map<string, SetLog>()
    for (const l of open) {
      const key = `${l.sessionId}:${l.exerciseId}`
      const cur = keep.get(key)
      if (!cur || l.setIndex < cur.setIndex) keep.set(key, l)
    }
    const keepIds = new Set([...keep.values()].map((l) => l.id))
    await db.setLogs.bulkDelete(open.filter((l) => !keepIds.has(l.id)).map((l) => l.id!))
  })
}

export async function updateSetLog(id: number, patch: Partial<Pick<SetLog, 'weight' | 'reps' | 'done'>>): Promise<void> {
  await db.setLogs.update(id, { ...patch, updatedAt: Date.now() })
}

export async function addSet(sessionId: number, exerciseId: number): Promise<void> {
  const rows = await listSetLogs(sessionId, exerciseId)
  const prev = rows.at(-1)
  await db.setLogs.add({
    sessionId,
    exerciseId,
    setIndex: (prev?.setIndex ?? -1) + 1,
    weight: prev?.weight ?? 0,
    reps: prev?.reps ?? 0,
    done: false,
    updatedAt: Date.now(),
    equipment: prev ? equipmentOf(prev) : DEFAULT_EQUIPMENT,
  })
}

/**
 * 換這組的器材種類，並重新帶入該種類的數值：
 * 本場同種類最後一組 → 上一場同種類的第 1 組 → 0 kg、次數不變
 */
export async function changeSetEquipment(id: number, equipment: EquipmentType): Promise<void> {
  const log = await db.setLogs.get(id)
  if (!log || equipmentOf(log) === equipment) return
  const sameHere = (await listSetLogs(log.sessionId, log.exerciseId))
    .filter((l) => l.id !== id && equipmentOf(l) === equipment)
    .at(-1)
  const prev = sameHere ?? (await getLastPerformance(log.exerciseId, log.sessionId, equipment))?.sets[0]
  await db.setLogs.update(id, {
    equipment,
    weight: prev?.weight ?? 0,
    reps: prev?.reps ?? log.reps,
    updatedAt: Date.now(),
  })
}

export async function removeSet(id: number): Promise<void> {
  await db.setLogs.delete(id)
}
