import { z } from 'zod'
import { DEFAULT_REST_SECONDS, MIN_REST_SECONDS, REST_TIMER_STORAGE_KEY } from '../constants'
import { db } from '../db'
import type { Exercise, RestTimer } from '../types'

const timerSchema = z.object({
  exerciseId: z.number(),
  exerciseName: z.string(),
  sessionId: z.number(),
  durationSec: z.number(),
  endAt: z.number(),
  alerted: z.boolean(),
})

const listeners = new Set<() => void>()

/** 讀取進行中的倒數；沒有或格式壞掉都回傳 null */
export function readRest(): RestTimer | null {
  const raw = localStorage.getItem(REST_TIMER_STORAGE_KEY)
  if (!raw) return null
  try {
    const parsed = timerSchema.safeParse(JSON.parse(raw))
    return parsed.success ? parsed.data : null
  } catch {
    return null
  }
}

function writeRest(timer: RestTimer | null): void {
  if (timer) localStorage.setItem(REST_TIMER_STORAGE_KEY, JSON.stringify(timer))
  else localStorage.removeItem(REST_TIMER_STORAGE_KEY)
  listeners.forEach((fn) => fn())
}

export function subscribeRest(fn: () => void): () => void {
  listeners.add(fn)
  return () => listeners.delete(fn)
}

/** 毫秒 → m:ss（無條件進位到秒） */
export function formatRestClock(ms: number): string {
  const s = Math.ceil(ms / 1000)
  return `${Math.floor(s / 60)}:${String(s % 60).padStart(2, '0')}`
}

export function restSecondsOf(exercise: Pick<Exercise, 'restSeconds'>): number {
  return exercise.restSeconds ?? DEFAULT_REST_SECONDS
}

/** 完成一組時開始倒數；已有倒數就直接取代 */
export function startRest(exercise: Exercise, sessionId: number): void {
  const durationSec = restSecondsOf(exercise)
  writeRest({
    exerciseId: exercise.id!,
    exerciseName: exercise.name,
    sessionId,
    durationSec,
    endAt: Date.now() + durationSec * 1000,
    alerted: false,
  })
}

/** 加減秒數：結束時間一起移動，並記成這個器材往後的休息秒數 */
export async function adjustRest(delta: number): Promise<void> {
  const t = readRest()
  if (!t) return
  const durationSec = Math.max(MIN_REST_SECONDS, t.durationSec + delta)
  writeRest({ ...t, durationSec, endAt: t.endAt + (durationSec - t.durationSec) * 1000, alerted: false })
  await db.exercises.update(t.exerciseId, { restSeconds: durationSec })
}

export function skipRest(): void {
  writeRest(null)
}

export function markRestAlerted(): void {
  const t = readRest()
  if (t && !t.alerted) writeRest({ ...t, alerted: true })
}
