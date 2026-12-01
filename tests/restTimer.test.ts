import 'fake-indexeddb/auto'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { REST_TIMER_STORAGE_KEY } from '../src/constants'
import { createExercise, db, seedIfEmpty } from '../src/db'
import { adjustRest, markRestAlerted, readRest, skipRest, startRest, subscribeRest } from '../src/lib/restTimer'

// node 環境沒有 localStorage，用最小的替身
const store = new Map<string, string>()
globalThis.localStorage = {
  getItem: (k: string) => store.get(k) ?? null,
  setItem: (k: string, v: string) => void store.set(k, v),
  removeItem: (k: string) => void store.delete(k),
  clear: () => store.clear(),
  key: () => null,
  length: 0,
} as Storage

beforeEach(async () => {
  store.clear()
  // 只假造 Date；fake-indexeddb 內部要用真的計時器
  vi.useFakeTimers({ toFake: ['Date'] })
  vi.setSystemTime(new Date('2026-12-01T10:00:00'))
  await db.delete()
  await db.open()
  await seedIfEmpty()
})
afterEach(() => vi.useRealTimers())

const exercise = async (restSeconds?: number) => ({
  ...(await db.exercises.get(await createExercise({ name: '胸推' })))!,
  restSeconds,
})

describe('組間休息倒數', () => {
  it('沒設定時 60 秒；有設定用器材自己的秒數', async () => {
    startRest(await exercise(), 1)
    expect(readRest()).toMatchObject({ durationSec: 60, endAt: Date.now() + 60_000, alerted: false, sessionId: 1 })
    startRest(await exercise(90), 1)
    expect(readRest()).toMatchObject({ durationSec: 90, endAt: Date.now() + 90_000 })
  })

  it('adjustRest 移動結束時間並記回器材，最少 15 秒', async () => {
    const ex = await exercise()
    startRest(ex, 1)
    vi.setSystemTime(new Date('2026-12-01T10:00:10'))
    await adjustRest(15)
    expect(readRest()).toMatchObject({ durationSec: 75, endAt: new Date('2026-12-01T10:01:15').getTime() })
    expect((await db.exercises.get(ex.id!))?.restSeconds).toBe(75)

    await adjustRest(-15)
    await adjustRest(-15)
    await adjustRest(-15)
    await adjustRest(-15)
    await adjustRest(-15)
    expect(readRest()?.durationSec).toBe(15)
    expect((await db.exercises.get(ex.id!))?.restSeconds).toBe(15)
  })

  it('markRestAlerted、skipRest 與訂閱通知', async () => {
    const fn = vi.fn()
    const off = subscribeRest(fn)
    startRest(await exercise(), 1)
    markRestAlerted()
    expect(readRest()?.alerted).toBe(true)
    skipRest()
    expect(readRest()).toBeNull()
    expect(fn).toHaveBeenCalledTimes(3)
    off()
    startRest(await exercise(), 1)
    expect(fn).toHaveBeenCalledTimes(3)
  })

  it('localStorage 裡的資料壞掉時視為沒有倒數', () => {
    localStorage.setItem(REST_TIMER_STORAGE_KEY, '{not json')
    expect(readRest()).toBeNull()
    localStorage.setItem(REST_TIMER_STORAGE_KEY, JSON.stringify({ endAt: 'x' }))
    expect(readRest()).toBeNull()
  })
})
