import { REST_ADJUST_STEP } from '../constants'
import { adjustRest, skipRest } from '../lib/restTimer'
import type { RestTimer } from '../types'

const DONE_COLOR = '#22c55e'

function formatClock(ms: number): string {
  const s = Math.ceil(ms / 1000)
  return `${Math.floor(s / 60)}:${String(s % 60).padStart(2, '0')}`
}

/** 固定在底部導覽列上方的組間休息倒數 */
/**
 * 組間休息倒數。給 bottom 時固定浮在分頁列上方；不給時照一般排版（訓練頁放在內容與底部列之間，才不會蓋住內容）
 */
export default function RestTimerBar({ timer, remainingMs, ended, bottom }: {
  timer: RestTimer
  remainingMs: number
  ended: boolean
  /** 與畫面底部的距離（px，不含安全區域） */
  bottom?: number
}) {
  const floating = bottom !== undefined
  const style = floating ? { bottom: `calc(env(safe-area-inset-bottom) + ${bottom}px)` } : {}
  const place = floating ? 'fixed inset-x-3 z-20 shadow-lg' : 'mx-3 mb-2'

  if (ended)
    return (
      <button
        data-testid="rest-timer"
        data-state="ended"
        onClick={skipRest}
        style={{ ...style, background: DONE_COLOR }}
        className={`${place} block animate-pulse rounded-2xl px-4 py-3 text-left text-black`}
      >
        <div className="text-lg font-bold">休息結束！</div>
        <div className="text-sm">開始下一組 · 點一下關閉</div>
      </button>
    )

  const progress = 1 - remainingMs / (timer.durationSec * 1000)
  return (
    <div
      data-testid="rest-timer"
      data-state="running"
      role="timer"
      style={style}
      className={`${place} overflow-hidden rounded-2xl bg-zinc-800`}
    >
      <div className="flex items-center gap-2 px-3 py-2">
        <div className="min-w-0 flex-1">
          <div className="truncate text-xs text-zinc-400">組間休息 · {timer.exerciseName}</div>
          <div className="text-2xl font-bold tabular-nums" data-testid="rest-remaining">
            {formatClock(remainingMs)}
          </div>
        </div>
        <button onClick={() => adjustRest(-REST_ADJUST_STEP)} className="rounded-lg bg-zinc-700 px-3 py-2 text-sm">
          −{REST_ADJUST_STEP} 秒
        </button>
        <button onClick={() => adjustRest(REST_ADJUST_STEP)} className="rounded-lg bg-zinc-700 px-3 py-2 text-sm">
          +{REST_ADJUST_STEP} 秒
        </button>
        <button onClick={skipRest} className="px-2 py-2 text-sm text-zinc-400">
          跳過
        </button>
      </div>
      <div className="h-1 bg-zinc-700">
        <div className="h-full bg-white/70" style={{ width: `${Math.min(100, progress * 100)}%` }} />
      </div>
    </div>
  )
}
