import { useLiveQuery } from 'dexie-react-hooks'
import { useEffect, useRef, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import Photo from '../components/Photo'
import SetRow from '../components/SetRow'
import RestTimerBar from '../components/RestTimerBar'
import TodayList from '../components/TodayList'
import { EQUIPMENT_LABELS, FREE_COLOR, FREE_LABEL } from '../constants'
import { addSet, db, ensureSetLogs, equipmentOf, getLastPerformance, listSetLogs, sessionExercises } from '../db'
import { formatDateLabel } from '../lib/date'
import { useRestTimerState } from '../hooks/useRestTimer'
import { driveAvailability, isDriveConnected, loadGis, runDriveBackup } from '../lib/googleDrive'
import { formatRestClock, restSecondsOf, startRest } from '../lib/restTimer'
import { DriveAvailability, EquipmentType, SessionType } from '../types'

export default function Workout() {
  const params = useParams()
  const sessionId = Number(params.sessionId)
  const navigate = useNavigate()
  const scroller = useRef<HTMLDivElement>(null)
  const [sheet, setSheet] = useState<'closed' | 'list' | 'pick'>('closed')
  const rest = useRestTimerState()

  const data = useLiveQuery(async () => {
    const session = await db.sessions.get(sessionId)
    if (!session || session.type === SessionType.REST) return { session, menu: undefined, exercises: [] }
    const menu = session.menuId !== undefined ? await db.menus.get(session.menuId) : undefined
    return { session, menu, exercises: await sessionExercises(session) }
  }, [sessionId])
  const doneCounts = useLiveQuery(async () => {
    const counts = new Map<number, number>()
    for (const l of await db.setLogs.where('sessionId').equals(sessionId).toArray())
      if (l.done) counts.set(l.exerciseId, (counts.get(l.exerciseId) ?? 0) + 1)
    return counts
  }, [sessionId])

  // 清單剛增減時網址的 index 可能暫時超出範圍，畫面上先夾在範圍內
  const total = data?.exercises.length ?? 0
  const index = Math.max(0, Math.min(Number(params.index), total - 1))
  const exercise = data?.exercises[index]
  const exerciseId = exercise?.id

  const logs = useLiveQuery(
    () => (exerciseId ? listSetLogs(sessionId, exerciseId) : []),
    [sessionId, exerciseId],
  )
  // 上次紀錄依「目前展開那組」的種類查，沒有展開的就用最後一組
  const currentRow = logs?.find((l) => !l.done) ?? logs?.at(-1)
  const equipment = currentRow ? equipmentOf(currentRow) : EquipmentType.MACHINE
  const last = useLiveQuery(
    () => (exerciseId ? getLastPerformance(exerciseId, sessionId, equipment) : null),
    [sessionId, exerciseId, equipment],
  )
  const lastLabel = equipment === EquipmentType.MACHINE ? '上次' : `上次（${EQUIPMENT_LABELS[equipment]}）`

  useEffect(() => {
    // ensureSetLogs 已有資料就不動，重跑無害
    if (exercise) void ensureSetLogs(sessionId, exercise)
  }, [sessionId, exercise])

  useEffect(() => {
    scroller.current?.scrollTo({ top: 0 })
  }, [index])

  // 連結過 Drive 就先載入登入元件，「完成訓練」時才能在同一個點擊裡要授權
  const autoBackup = driveAvailability() === DriveAvailability.READY && isDriveConnected()
  useEffect(() => {
    if (autoBackup) loadGis().catch(() => {})
  }, [autoBackup])

  if (!data) return null
  const { menu, exercises, session } = data
  const color = menu?.color ?? FREE_COLOR
  const title = menu?.name ?? FREE_LABEL
  const go = (i: number) => {
    setSheet('closed')
    navigate(`/session/${sessionId}/${i}`, { replace: true })
  }
  const todayList = sheet !== 'closed' && session && (
    <TodayList
      sessionId={sessionId}
      exercises={exercises}
      currentIndex={index}
      doneCounts={doneCounts ?? new Map()}
      menuName={menu?.name}
      color={color}
      startPicking={sheet === 'pick'}
      onJump={go}
      onReindex={(i) => navigate(`/session/${sessionId}/${i}`, { replace: true })}
      onClose={() => setSheet('closed')}
    />
  )

  if (!session || session.type === SessionType.REST)
    return (
      <div className="pt-safe flex h-full flex-col items-center justify-center gap-4 p-6 text-center text-zinc-400">
        這天沒有訓練
        <Link to="/" className="text-orange-400">
          回日曆
        </Link>
      </div>
    )
  if (!exercise)
    return (
      <div className="pt-safe flex h-full flex-col items-center justify-center gap-5 p-6 text-center text-zinc-400">
        <span className="rounded-full px-3 py-1 text-sm font-semibold text-black" style={{ background: color }}>
          {title} · {formatDateLabel(session.date)}
        </span>
        今天的清單還沒有器材
        <button
          onClick={() => setSheet('pick')}
          className="w-full max-w-xs rounded-2xl py-4 text-lg font-bold text-black"
          style={{ background: color }}
        >
          ＋ 加器材
        </button>
        <Link to="/" className="text-zinc-400">
          回日曆
        </Link>
        {todayList}
      </div>
    )

  const isLast = index === total - 1
  const doneCount = logs?.filter((l) => l.done).length ?? 0

  return (
    <div className="fixed inset-0 flex flex-col bg-black">
      <div ref={scroller} className="flex-1 overflow-y-auto">
        {/* 第一屏：器材照片滿版 */}
        <section className="relative h-full">
          <Photo blob={exercise.photo} fallback={exercise.defaultPhoto} alt={exercise.name} className="absolute inset-0 h-full w-full" />
          <div className="pt-safe absolute inset-x-0 top-0 flex items-center justify-between bg-gradient-to-b from-black/70 to-transparent px-4 pb-8">
            <Link to="/" className="py-3 text-lg text-white/90" aria-label="離開">
              ✕
            </Link>
            <span className="rounded-full px-3 py-1 text-sm font-semibold text-black" style={{ background: color }}>
              {title} · {formatDateLabel(session.date)}
            </span>
          </div>
          <div className="absolute inset-x-0 bottom-0 bg-gradient-to-t from-black via-black/80 to-transparent px-5 pb-4 pt-16">
            <div className="text-sm text-zinc-400">
              器材 {index + 1} / {total}
            </div>
            <h1 className="text-3xl font-bold" data-testid="exercise-name">
              {exercise.name || `器材 ${index + 1}`}
            </h1>
            <div className="mt-1 text-lg text-zinc-300">
              目標 {exercise.targetSets} 組 × {exercise.targetReps} 下 · 休息 {restSecondsOf(exercise)} 秒
            </div>
            <div className="text-lg font-semibold" style={{ color }} data-testid="last-performance">
              {last
                ? `${lastLabel}${equipment === EquipmentType.MACHINE ? ' ' : ''}${last.weight} kg × ${last.reps}（${formatDateLabel(last.date)}）`
                : equipment === EquipmentType.MACHINE
                  ? '第一次做這個器材'
                  : `第一次用${EQUIPMENT_LABELS[equipment]}做`}
            </div>
            {exercise.note && <div className="mt-1 text-sm text-zinc-400">📝 {exercise.note}</div>}
            <button
              onClick={() => scroller.current?.scrollTo({ top: scroller.current.clientHeight * 0.85, behavior: 'smooth' })}
              className="mt-3 w-full animate-pulse text-center text-sm text-zinc-400"
            >
              往下滑記錄 ⌄ {doneCount ? `（已完成 ${doneCount} 組）` : ''}
            </button>
          </div>
        </section>

        {/* 往下滑：組數紀錄 */}
        <section className="space-y-3 p-4">
          {last && (
            <div className="text-sm text-zinc-500">
              {lastLabel}：{last.sets.map((s) => `${s.weight}×${s.reps}`).join('、')}
            </div>
          )}
          {logs?.map((log, i) => (
            <SetRow
              key={log.id}
              log={log}
              number={i + 1}
              color={color}
              canRemove={logs.length > 1}
            />
          ))}
          <div className="flex gap-2">
            {/* 組間休息由使用者自己按；倒數中不顯示，結束後可以再按 */}
            {(!rest.timer || rest.ended) && (
              <button
                onClick={() => startRest(exercise, sessionId)}
                className="flex-1 rounded-2xl border-2 py-3 font-semibold"
                style={{ borderColor: color, color }}
              >
                ⏱ 休息 {formatRestClock(restSecondsOf(exercise) * 1000)}
              </button>
            )}
            {logs?.length !== 0 && logs?.every((l) => l.done) && (
              <button
                onClick={() => addSet(sessionId, exercise.id!)}
                className="flex-1 rounded-2xl border-2 border-dashed border-zinc-700 py-3 text-zinc-300"
              >
                ＋ 加一組
              </button>
            )}
          </div>
        </section>
      </div>

      {rest.timer && <RestTimerBar timer={rest.timer} remainingMs={rest.remainingMs} ended={rest.ended} />}
      <nav className="flex items-center gap-2 border-t border-zinc-800 bg-zinc-950 px-3 pt-2 pb-[max(0.5rem,env(safe-area-inset-bottom))]">
        <button
          onClick={() => go(index - 1)}
          disabled={index === 0}
          className="flex-1 rounded-xl bg-zinc-800 py-3 text-lg font-semibold disabled:opacity-30"
        >
          ‹ 上一個
        </button>
        <button
          onClick={() => setSheet('list')}
          aria-label="今天的清單"
          className="flex w-16 flex-col items-center rounded-xl py-1 text-sm tabular-nums text-zinc-300 active:bg-zinc-800"
        >
          <span className="text-lg leading-none">☰</span>
          {index + 1} / {total}
        </button>
        {isLast ? (
          <button
            onClick={() => {
              // 先同步要授權再換頁；上傳在背景跑，結果用 toast 提示
              if (autoBackup) void runDriveBackup()
              navigate('/')
            }}
            className="flex-1 rounded-xl py-3 text-lg font-bold text-black"
            style={{ background: color }}
          >
            完成訓練
          </button>
        ) : (
          <button onClick={() => go(index + 1)} className="flex-1 rounded-xl bg-zinc-800 py-3 text-lg font-semibold">
            下一個 ›
          </button>
        )}
      </nav>
      {todayList}
    </div>
  )
}
