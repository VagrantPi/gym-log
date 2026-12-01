import 'fake-indexeddb/auto'
import { beforeEach, describe, expect, it } from 'vitest'
import {
  addSet,
  addToMenu,
  addToSession,
  createExercise,
  listLibrary,
  menusUsing,
  migrateExerciseLists,
  moveInMenu,
  moveInSession,
  removeFromMenu,
  removeFromSession,
  sessionExerciseIds,
  setExerciseArchived,
  changeSetEquipment,
  cleanupLegacyOpenSets,
  clearDay,
  createMenu,
  db,
  ensureSetLogs,
  getLastPerformance,
  listExercises,
  listMenus,
  listSetLogs,
  seedIfEmpty,
  setDayPlan,
  setMenuArchived,
  swapMenuOrder,
  updateMenu,
  updateSetLog,
} from '../src/db'
import { EquipmentType, SessionType, type Exercise } from '../src/types'

/** 在器材庫建一個器材並加到菜單最後（_order 只是保留舊呼叫方式，順序以加入先後為準） */
async function makeExercise(menuId: number, _order: number, name: string): Promise<Exercise> {
  const id = await createExercise({ name, targetSets: 3, targetReps: 10 })
  await addToMenu(menuId, id)
  return (await db.exercises.get(id))!
}

/** 模擬新流程：第 1 組自動建立，之後每組都是「打勾 → 加一組」 */
async function doSets(sessionId: number, ex: Exercise, weights: number[]) {
  await ensureSetLogs(sessionId, ex)
  for (const [i, w] of weights.entries()) {
    if (i > 0) await addSet(sessionId, ex.id!)
    const row = (await listSetLogs(sessionId, ex.id!)).at(-1)!
    await updateSetLog(row.id!, { weight: w, done: true })
  }
}

beforeEach(async () => {
  await db.delete()
  await db.open()
  await seedIfEmpty()
})

describe('seed', () => {
  it('依設定檔建立菜單與器材（含預設圖路徑）', async () => {
    await db.delete()
    await db.open()
    await seedIfEmpty([
      { name: 'A', color: '#000', exercises: [{ name: '胸推', targetSets: 3, targetReps: 12, defaultPhoto: 'exercises/a.jpg' }] },
      { name: 'B', color: '#fff', exercises: [] },
    ])
    const [a, b] = await db.menus.orderBy('order').toArray()
    expect([a.name, b.name]).toEqual(['A', 'B'])
    expect(await listExercises(a.id!)).toMatchObject([{ name: '胸推', defaultPhoto: 'exercises/a.jpg' }])
  })

  it('首次啟動建立上肢與下肢，重複呼叫不會多建', async () => {
    await seedIfEmpty()
    const menus = await db.menus.orderBy('order').toArray()
    expect(menus.map((m) => m.name)).toEqual(['上肢', '下肢'])
  })
})

describe('setDayPlan', () => {
  it('同一天只會有一筆，換菜單會清掉舊組數', async () => {
    const [upper, lower] = await db.menus.orderBy('order').toArray()
    const ex = await makeExercise(upper.id!, 0, '胸推')
    const sid = await setDayPlan('2026-11-05', SessionType.MENU, upper.id)
    await ensureSetLogs(sid, ex)
    expect(await db.setLogs.count()).toBe(1)

    expect(await setDayPlan('2026-11-05', SessionType.MENU, upper.id)).toBe(sid)
    expect(await db.setLogs.count()).toBe(1)

    expect(await setDayPlan('2026-11-05', SessionType.MENU, lower.id)).toBe(sid)
    expect(await db.sessions.count()).toBe(1)
    expect(await db.setLogs.count()).toBe(0)

    await setDayPlan('2026-11-05', SessionType.REST)
    const s = await db.sessions.get(sid)
    expect(s?.type).toBe(SessionType.REST)
    expect(s?.menuId).toBeUndefined()
  })

  it('clearDay 刪掉當天紀錄', async () => {
    await setDayPlan('2026-11-05', SessionType.REST)
    await clearDay('2026-11-05')
    expect(await db.sessions.count()).toBe(0)
  })
})

describe('getLastPerformance / ensureSetLogs', () => {
  it('取最近日期且已完成的那一場，排除當場，並預填下一場', async () => {
    const [upper] = await db.menus.orderBy('order').toArray()
    const ex = await makeExercise(upper.id!, 0, '胸推')

    expect(await getLastPerformance(ex.id!)).toBeNull()

    const s1 = await setDayPlan('2026-11-01', SessionType.MENU, upper.id)
    await doSets(s1, ex, [30, 35, 35])

    const s2 = await setDayPlan('2026-11-03', SessionType.MENU, upper.id)
    await ensureSetLogs(s2, ex)
    // 只建第 1 組，帶入 11/01 的第 1 組
    expect((await listSetLogs(s2, ex.id!)).map((r) => [r.weight, r.done])).toEqual([[30, false]])
    await db.setLogs.where('sessionId').equals(s2).delete()
    await doSets(s2, ex, [40, 42.5, 40])

    const last = await getLastPerformance(ex.id!)
    expect(last).toMatchObject({ date: '2026-11-03', weight: 42.5 })

    // 排除 11/03 那場時回到 11/01
    expect((await getLastPerformance(ex.id!, s2))?.date).toBe('2026-11-01')

    // 未打勾的不算
    const s3 = await setDayPlan('2026-11-05', SessionType.MENU, upper.id)
    await ensureSetLogs(s3, ex)
    expect((await getLastPerformance(ex.id!))?.date).toBe('2026-11-03')
  })

  it('ensureSetLogs 只建 1 組且重複呼叫不重建；addSet 帶入最後一組的重量與次數', async () => {
    const [upper] = await db.menus.orderBy('order').toArray()
    const ex = await makeExercise(upper.id!, 0, '划船')
    const sid = await setDayPlan('2026-11-05', SessionType.MENU, upper.id)
    await ensureSetLogs(sid, ex)
    await ensureSetLogs(sid, ex)
    const rows = await listSetLogs(sid, ex.id!)
    expect(rows).toHaveLength(1)
    expect(rows[0]).toMatchObject({ setIndex: 0, weight: 0, reps: 10, done: false })

    await updateSetLog(rows[0].id!, { weight: 50, reps: 8, done: true })
    await addSet(sid, ex.id!)
    const after = await listSetLogs(sid, ex.id!)
    expect(after).toHaveLength(2)
    expect(after[1]).toMatchObject({ setIndex: 1, weight: 50, reps: 8, done: false })
  })
})

describe('cleanupLegacyOpenSets', () => {
  it('舊版預建的未打勾列每個場次＋器材只留最前面一列，已打勾不動，重跑無影響', async () => {
    const [upper] = await db.menus.orderBy('order').toArray()
    const a = await makeExercise(upper.id!, 0, 'A')
    const b = await makeExercise(upper.id!, 1, 'B')
    const sid = await setDayPlan('2026-11-05', SessionType.MENU, upper.id)
    const row = (exerciseId: number, setIndex: number, weight: number, done: boolean) => ({
      sessionId: sid, exerciseId, setIndex, weight, reps: 10, done, updatedAt: 0,
    })
    // 舊版：A 勾了前 2 組、第 3 組打了數字沒勾；B 一組都沒勾
    await db.setLogs.bulkAdd([
      row(a.id!, 0, 40, true), row(a.id!, 1, 42, true), row(a.id!, 2, 45, false), row(a.id!, 3, 0, false),
      row(b.id!, 0, 20, false), row(b.id!, 1, 0, false), row(b.id!, 2, 0, false), row(b.id!, 3, 0, false),
    ])
    await cleanupLegacyOpenSets()
    await cleanupLegacyOpenSets()
    const pick = async (id: number) => (await listSetLogs(sid, id)).map((r) => [r.setIndex, r.weight, r.done])
    expect(await pick(a.id!)).toEqual([[0, 40, true], [1, 42, true], [2, 45, false]])
    expect(await pick(b.id!)).toEqual([[0, 20, false]])
  })
})

describe('listExercises', () => {
  it('依菜單的 exerciseIds 順序、只取該菜單；moveInMenu 調整順序', async () => {
    const [upper, lower] = await db.menus.orderBy('order').toArray()
    const b = await makeExercise(upper.id!, 0, 'B')
    await makeExercise(upper.id!, 1, 'A')
    await makeExercise(lower.id!, 0, '深蹲')
    expect((await listExercises(upper.id!)).map((e) => e.name)).toEqual(['B', 'A'])
    await moveInMenu(upper.id!, b.id!, 1)
    expect((await listExercises(upper.id!)).map((e) => e.name)).toEqual(['A', 'B'])
  })
})

describe('菜單管理', () => {
  const names = async (archived: boolean) => (await listMenus({ archived })).map((m) => m.name)

  it('createMenu 排在最後，顏色跳過未封存菜單用掉的', async () => {
    const id = await createMenu()
    const m = (await db.menus.get(id))!
    expect(m).toMatchObject({ name: '新菜單', order: 2, color: '#22c55e' })
    expect(m.archived).toBeUndefined()
    await updateMenu(id, { name: '核心', color: '#ef4444' })
    expect(await names(false)).toEqual(['上肢', '下肢', '核心'])
  })

  it('封存的菜單顏色可以被新菜單再用', async () => {
    const [upper] = await listMenus({ archived: false })
    await setMenuArchived(upper.id!, true)
    const m = (await db.menus.get(await createMenu()))!
    expect(m.color).toBe(upper.color)
  })

  it('封存只改旗標：列表分開、紀錄與上次重量不受影響、可還原', async () => {
    const [upper] = await listMenus({ archived: false })
    const ex = await makeExercise(upper.id!, 0, '胸推')
    const sid = await setDayPlan('2026-11-01', SessionType.MENU, upper.id)
    await doSets(sid, ex, [40, 45])

    await setMenuArchived(upper.id!, true)
    expect(await names(false)).toEqual(['下肢'])
    expect(await names(true)).toEqual(['上肢'])
    expect(await listExercises(upper.id!)).toHaveLength(1)
    expect((await db.sessions.get(sid))?.menuId).toBe(upper.id)
    expect((await getLastPerformance(ex.id!))?.weight).toBe(45)

    await setMenuArchived(upper.id!, false)
    expect(await names(false)).toEqual(['上肢', '下肢'])
    expect(await names(true)).toEqual([])
  })

  it('swapMenuOrder 交換順序', async () => {
    const [upper, lower] = await listMenus({ archived: false })
    await swapMenuOrder(lower, upper)
    expect(await names(false)).toEqual(['下肢', '上肢'])
  })

  it('沒有 archived 欄位的舊菜單視為未封存', async () => {
    await db.menus.add({ name: '舊', color: '#000', order: 9 })
    expect(await names(false)).toContain('舊')
  })
})

describe('器材種類', () => {
  const { MACHINE, DUMBBELL, BODYWEIGHT } = EquipmentType

  async function setup() {
    const [upper] = await listMenus({ archived: false })
    const ex = await makeExercise(upper.id!, 0, '胸推')
    return { upper, ex }
  }
  const openRow = async (sid: number, exId: number) => (await listSetLogs(sid, exId)).find((l) => !l.done)!

  it('第 1 組預設機械式；沒有 equipment 的舊紀錄視為機械式', async () => {
    const { upper, ex } = await setup()
    // 舊版紀錄：沒有 equipment 欄位
    const old = await setDayPlan('2026-11-01', SessionType.MENU, upper.id)
    await db.setLogs.add({ sessionId: old, exerciseId: ex.id!, setIndex: 0, weight: 40, reps: 10, done: true, updatedAt: 0 })

    const sid = await setDayPlan('2026-11-05', SessionType.MENU, upper.id)
    await ensureSetLogs(sid, ex)
    expect(await openRow(sid, ex.id!)).toMatchObject({ equipment: MACHINE, weight: 40 })
    expect(await getLastPerformance(ex.id!, sid, MACHINE)).toMatchObject({ weight: 40, equipment: MACHINE })
    expect(await getLastPerformance(ex.id!, sid, DUMBBELL)).toBeNull()
  })

  it('上次重量依種類分開；不給種類時取全部並回傳種類', async () => {
    const { upper, ex } = await setup()
    const s1 = await setDayPlan('2026-11-01', SessionType.MENU, upper.id)
    await doSets(s1, ex, [40])
    const s2 = await setDayPlan('2026-11-03', SessionType.MENU, upper.id)
    await ensureSetLogs(s2, ex)
    const row = await openRow(s2, ex.id!)
    await changeSetEquipment(row.id!, DUMBBELL)
    await updateSetLog(row.id!, { weight: 14, done: true })

    expect((await getLastPerformance(ex.id!, undefined, MACHINE))?.date).toBe('2026-11-01')
    expect((await getLastPerformance(ex.id!, undefined, DUMBBELL))?.weight).toBe(14)
    expect(await getLastPerformance(ex.id!)).toMatchObject({ date: '2026-11-03', weight: 14, equipment: DUMBBELL })
  })

  it('changeSetEquipment 依「本場 → 上一場 → 0」帶入；addSet 沿用種類', async () => {
    const { upper, ex } = await setup()
    const s1 = await setDayPlan('2026-11-01', SessionType.MENU, upper.id)
    await ensureSetLogs(s1, ex)
    const r1 = await openRow(s1, ex.id!)
    await changeSetEquipment(r1.id!, DUMBBELL)
    await updateSetLog(r1.id!, { weight: 12, reps: 8, done: true })

    const s2 = await setDayPlan('2026-11-03', SessionType.MENU, upper.id)
    await ensureSetLogs(s2, ex)
    const a = await openRow(s2, ex.id!)
    expect(a).toMatchObject({ equipment: MACHINE, weight: 0, reps: 10 })

    // 上一場的啞鈴
    await changeSetEquipment(a.id!, DUMBBELL)
    expect(await db.setLogs.get(a.id!)).toMatchObject({ equipment: DUMBBELL, weight: 12, reps: 8 })
    await updateSetLog(a.id!, { weight: 16, done: true })

    // addSet 沿用啞鈴 16
    await addSet(s2, ex.id!)
    const b = await openRow(s2, ex.id!)
    expect(b).toMatchObject({ equipment: DUMBBELL, weight: 16, reps: 8 })

    // 都沒做過徒手 → 0 kg、次數不變
    await changeSetEquipment(b.id!, BODYWEIGHT)
    expect(await db.setLogs.get(b.id!)).toMatchObject({ equipment: BODYWEIGHT, weight: 0, reps: 8 })

    // 切回啞鈴 → 本場啞鈴最後一組 16
    await changeSetEquipment(b.id!, DUMBBELL)
    expect(await db.setLogs.get(b.id!)).toMatchObject({ equipment: DUMBBELL, weight: 16 })
  })
})

describe('舊資料轉換 migrateExerciseLists', () => {
  it('菜單由 menuId/order 產生清單；過去訓練補上有紀錄的器材；重跑無影響', async () => {
    // 模擬舊版資料：菜單沒有 exerciseIds，器材靠 menuId/order
    await db.delete()
    await db.open()
    const upper = (await db.menus.add({ name: '上肢', color: '#f97316', order: 0 })) as number
    const lower = (await db.menus.add({ name: '下肢', color: '#3b82f6', order: 1 })) as number
    const b = (await db.exercises.add({ menuId: upper, order: 1, name: 'B', targetSets: 3, targetReps: 10 })) as number
    const a = (await db.exercises.add({ menuId: upper, order: 0, name: 'A', targetSets: 3, targetReps: 10 })) as number
    const gone = (await db.exercises.add({ menuId: lower, order: 0, name: '深蹲', targetSets: 3, targetReps: 10 })) as number
    const sid = (await db.sessions.add({ date: '2026-11-01', type: SessionType.MENU, menuId: upper, createdAt: 0 })) as number
    const rest = (await db.sessions.add({ date: '2026-11-02', type: SessionType.REST, createdAt: 0 })) as number
    // 這場做了一個不在上肢裡的器材（舊版不可能，但資料上可能有）
    await db.setLogs.add({ sessionId: sid, exerciseId: gone, setIndex: 0, weight: 50, reps: 5, done: true, updatedAt: 0 })

    // 轉換前讀取就有預設值
    expect(await sessionExerciseIds((await db.sessions.get(sid))!)).toEqual([a, b, gone])

    await migrateExerciseLists()
    await migrateExerciseLists()
    expect((await db.menus.get(upper))?.exerciseIds).toEqual([a, b])
    expect((await db.menus.get(lower))?.exerciseIds).toEqual([gone])
    expect((await db.sessions.get(sid))?.exerciseIds).toEqual([a, b, gone])
    expect((await db.sessions.get(rest))?.exerciseIds).toBeUndefined()

    // 之後改菜單不影響過去的訓練
    await removeFromMenu(upper, a)
    expect((await db.sessions.get(sid))?.exerciseIds).toEqual([a, b, gone])
  })
})

describe('今天的清單', () => {
  it('開始菜單訓練存一份清單（不含封存器材），之後改菜單不影響', async () => {
    const [upper] = await listMenus({ archived: false })
    const a = await makeExercise(upper.id!, 0, 'A')
    const b = await makeExercise(upper.id!, 1, 'B')
    const c = await makeExercise(upper.id!, 2, 'C')
    await setExerciseArchived(c.id!, true)
    const sid = await setDayPlan('2026-11-05', SessionType.MENU, upper.id)
    expect((await db.sessions.get(sid))?.exerciseIds).toEqual([a.id, b.id])
    await removeFromMenu(upper.id!, a.id!)
    expect((await db.sessions.get(sid))?.exerciseIds).toEqual([a.id, b.id])
  })

  it('加器材（記為 +N、可順便加進菜單）、排序、移出；有完成組的不能移出', async () => {
    const [upper, lower] = await listMenus({ archived: false })
    const a = await makeExercise(upper.id!, 0, 'A')
    const squat = await makeExercise(lower.id!, 0, '深蹲')
    const extra = await createExercise({ name: '臨時' })
    const sid = await setDayPlan('2026-11-05', SessionType.MENU, upper.id)

    await addToSession(sid, squat.id!)
    await addToSession(sid, squat.id!)
    await addToSession(sid, extra, { alsoAddToMenu: true })
    let s = (await db.sessions.get(sid))!
    expect(s.exerciseIds).toEqual([a.id, squat.id, extra])
    expect(s.addedExerciseIds).toEqual([squat.id, extra])
    expect((await listExercises(upper.id!)).map((e) => e.name)).toEqual(['A', '臨時'])
    expect((await listExercises(lower.id!)).map((e) => e.name)).toEqual(['深蹲'])

    await moveInSession(sid, extra, -1)
    expect((await db.sessions.get(sid))?.exerciseIds).toEqual([a.id, extra, squat.id])

    await doSets(sid, squat, [60])
    await expect(removeFromSession(sid, squat.id!)).rejects.toThrow()
    await ensureSetLogs(sid, a)
    await removeFromSession(sid, a.id!)
    s = (await db.sessions.get(sid))!
    expect(s.exerciseIds).toEqual([extra, squat.id])
    expect(await listSetLogs(sid, a.id!)).toEqual([])

    await removeFromSession(sid, extra)
    expect((await db.sessions.get(sid))?.addedExerciseIds).toEqual([squat.id])
  })

  it('自由訓練從空清單開始；換成菜單會換成菜單清單', async () => {
    const [upper] = await listMenus({ archived: false })
    const a = await makeExercise(upper.id!, 0, 'A')
    const sid = await setDayPlan('2026-11-05', SessionType.FREE)
    expect(await db.sessions.get(sid)).toMatchObject({ type: SessionType.FREE, exerciseIds: [] })
    expect((await db.sessions.get(sid))?.menuId).toBeUndefined()
    await addToSession(sid, a.id!, { alsoAddToMenu: true })
    expect((await db.sessions.get(sid))?.addedExerciseIds).toEqual([a.id])
    expect(await setDayPlan('2026-11-05', SessionType.FREE)).toBe(sid)
    await setDayPlan('2026-11-05', SessionType.MENU, upper.id)
    expect(await db.sessions.get(sid)).toMatchObject({ type: SessionType.MENU, exerciseIds: [a.id] })
    expect((await db.sessions.get(sid))?.addedExerciseIds).toBeUndefined()
  })
})

describe('器材庫', () => {
  it('同一器材放進兩份菜單，共用上次重量；menusUsing 列出用到的菜單', async () => {
    const [upper, lower] = await listMenus({ archived: false })
    const shared = await makeExercise(upper.id!, 0, '硬舉')
    await addToMenu(lower.id!, shared.id!)
    expect((await menusUsing(shared.id!)).map((m) => m.name)).toEqual(['上肢', '下肢'])

    const s1 = await setDayPlan('2026-11-01', SessionType.MENU, upper.id)
    await doSets(s1, shared, [80])
    const s2 = await setDayPlan('2026-11-03', SessionType.MENU, lower.id)
    expect((await db.sessions.get(s2))?.exerciseIds).toEqual([shared.id])
    await ensureSetLogs(s2, shared)
    expect((await listSetLogs(s2, shared.id!))[0].weight).toBe(80)
  })

  it('封存器材：不在器材庫與菜單清單，紀錄還在；moveInMenu 跳過看不到的；還原後回到菜單', async () => {
    const [upper] = await listMenus({ archived: false })
    const a = await makeExercise(upper.id!, 0, 'A')
    const hidden = await makeExercise(upper.id!, 1, '隱')
    const c = await makeExercise(upper.id!, 2, 'C')
    const s1 = await setDayPlan('2026-11-01', SessionType.MENU, upper.id)
    await doSets(s1, hidden, [10])

    await setExerciseArchived(hidden.id!, true)
    expect((await listLibrary({ archived: false })).map((e) => e.name)).toEqual(['A', 'C'])
    expect((await listLibrary({ archived: true })).map((e) => e.name)).toEqual(['隱'])
    expect((await listExercises(upper.id!)).map((e) => e.name)).toEqual(['A', 'C'])
    expect((await getLastPerformance(hidden.id!))?.weight).toBe(10)

    await moveInMenu(upper.id!, c.id!, -1)
    expect((await listExercises(upper.id!)).map((e) => e.name)).toEqual(['C', 'A'])

    await setExerciseArchived(hidden.id!, false)
    expect((await listExercises(upper.id!)).map((e) => e.name)).toEqual(['C', '隱', 'A'])
    expect(a.id).toBeDefined()
  })
})
