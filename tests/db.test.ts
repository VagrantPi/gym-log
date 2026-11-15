import 'fake-indexeddb/auto'
import { beforeEach, describe, expect, it } from 'vitest'
import {
  addSet,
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

async function makeExercise(menuId: number, order: number, name: string): Promise<Exercise> {
  const id = (await db.exercises.add({ menuId, order, name, targetSets: 3, targetReps: 10 })) as number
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
    expect(await listExercises(a.id!)).toMatchObject([{ name: '胸推', order: 0, defaultPhoto: 'exercises/a.jpg' }])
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
  it('依 order 排序且只取該菜單', async () => {
    const [upper, lower] = await db.menus.orderBy('order').toArray()
    await makeExercise(upper.id!, 1, 'B')
    await makeExercise(upper.id!, 0, 'A')
    await makeExercise(lower.id!, 0, '深蹲')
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
