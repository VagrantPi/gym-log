import { useState } from 'react'
import { addToSession, moveInSession, removeFromSession } from '../db'
import type { Exercise } from '../types'
import ExercisePicker from './ExercisePicker'

/** 訓練頁的「今天的清單」面板：跳到某個器材、排序、移出、加器材 */
export default function TodayList({ sessionId, exercises, currentIndex, doneCounts, menuName, color, startPicking, onJump, onReindex, onClose }: {
  sessionId: number
  exercises: Exercise[]
  currentIndex: number
  doneCounts: Map<number, number>
  /** 從菜單開始的才有，用來顯示「也加進菜單」 */
  menuName?: string
  color: string
  startPicking?: boolean
  onJump: (index: number) => void
  /** 排序／移出後，正在做的器材換了位置，更新網址但不關面板 */
  onReindex: (index: number) => void
  onClose: () => void
}) {
  const [picking, setPicking] = useState(!!startPicking)
  const [alsoAddToMenu, setAlsoAddToMenu] = useState(false)

  const currentId = exercises[currentIndex]?.id
  // 排序、移出後讓畫面停在原本正在做的器材；如果移出的就是它，留在原位置
  const keepCurrent = (ids: number[]) => {
    const i = currentId === undefined ? -1 : ids.indexOf(currentId)
    if (i >= 0 && i !== currentIndex) onReindex(i)
  }

  const pick = async (exerciseId: number) => {
    await addToSession(sessionId, exerciseId, { alsoAddToMenu })
    setPicking(false)
    onJump(exercises.length)
  }

  if (picking)
    return (
      <ExercisePicker
        excludeIds={exercises.map((e) => e.id!)}
        onPick={pick}
        onClose={() => (exercises.length ? setPicking(false) : onClose())}
        footer={
          menuName && (
            <label className="flex items-center gap-3 text-base text-zinc-300">
              <input
                type="checkbox"
                checked={alsoAddToMenu}
                onChange={(e) => setAlsoAddToMenu(e.target.checked)}
                className="h-5 w-5"
              />
              也加進「{menuName}」菜單，下次也做
            </label>
          )
        }
      />
    )

  return (
    <div className="fixed inset-0 z-20 flex flex-col justify-end bg-black/60" onClick={onClose}>
      <div
        role="dialog"
        aria-label="今天的清單"
        className="pb-safe max-h-[80dvh] overflow-y-auto rounded-t-3xl bg-zinc-950 p-4"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="mb-3 flex items-center justify-between">
          <h2 className="text-lg font-semibold">今天的清單</h2>
          <button onClick={onClose} className="px-2 text-zinc-400">
            關閉
          </button>
        </div>
        <div className="space-y-2">
          {exercises.map((e, i) => {
            const done = doneCounts.get(e.id!) ?? 0
            return (
              <div
                key={e.id}
                data-testid="today-item"
                className={`flex items-center gap-2 rounded-xl bg-zinc-900 p-2 ${i === currentIndex ? 'ring-2' : ''}`}
                style={i === currentIndex ? { ['--tw-ring-color' as string]: color } : undefined}
              >
                <button onClick={() => onJump(i)} className="flex min-w-0 flex-1 items-center gap-2 p-1 text-left">
                  <span className="w-5 text-center text-sm text-zinc-500">{i + 1}</span>
                  <span className="flex-1 truncate text-base">{e.name || `器材 ${i + 1}`}</span>
                  <span className="text-sm" style={{ color: done ? color : '#71717a' }}>
                    {done ? `${done} 組` : '未做'}
                  </span>
                </button>
                <button
                  disabled={i === 0}
                  onClick={async () => keepCurrent(await moveInSession(sessionId, e.id!, -1))}
                  aria-label={`${e.name}上移`}
                  className="px-2 text-zinc-400 disabled:opacity-20"
                >
                  ↑
                </button>
                <button
                  disabled={i === exercises.length - 1}
                  onClick={async () => keepCurrent(await moveInSession(sessionId, e.id!, 1))}
                  aria-label={`${e.name}下移`}
                  className="px-2 text-zinc-400 disabled:opacity-20"
                >
                  ↓
                </button>
                {done === 0 && (
                  <button onClick={async () => keepCurrent(await removeFromSession(sessionId, e.id!))} className="px-2 text-sm text-red-400">
                    移出
                  </button>
                )}
              </div>
            )
          })}
        </div>
        <button
          onClick={() => setPicking(true)}
          className="mt-3 w-full rounded-2xl border-2 border-dashed border-zinc-700 py-3 text-zinc-300"
        >
          ＋ 加器材
        </button>
      </div>
    </div>
  )
}
