import { createContext, useContext, useEffect, useState } from 'react'
import { REST_DONE_VIBRATION, REST_TICK_MS } from '../constants'
import { markRestAlerted, readRest, subscribeRest } from '../lib/restTimer'

/** 全 app 掛一次：倒數、時間到震動、倒數中螢幕常亮 */
export function useRestTimer() {
  const [timer, setTimer] = useState(readRest)
  const [now, setNow] = useState(Date.now)
  const [visible, setVisible] = useState(() => document.visibilityState === 'visible')

  useEffect(
    () =>
      subscribeRest(() => {
        setTimer(readRest())
        setNow(Date.now())
      }),
    [],
  )

  // 回到前景要觸發補震，所以前景／背景也是 state
  useEffect(() => {
    const onChange = () => {
      setVisible(document.visibilityState === 'visible')
      setNow(Date.now())
    }
    document.addEventListener('visibilitychange', onChange)
    return () => document.removeEventListener('visibilitychange', onChange)
  }, [])

  // 剩餘時間一律由結束時間點推算，切到背景回來也是對的
  useEffect(() => {
    if (!timer) return
    const id = setInterval(() => setNow(Date.now()), REST_TICK_MS)
    return () => clearInterval(id)
  }, [timer])

  const remainingMs = timer ? Math.max(0, timer.endAt - now) : 0
  const ended = !!timer && remainingMs === 0

  // 時間到震動一次；在背景時瀏覽器不讓震，等回到前景再補
  useEffect(() => {
    if (!timer || timer.alerted || !ended || !visible) return
    navigator.vibrate?.(REST_DONE_VIBRATION)
    markRestAlerted()
  }, [timer, ended, visible])

  // 倒數中讓螢幕不自動關；切到背景時系統會收回，回到前景再要一次
  const running = !!timer && !ended
  useEffect(() => {
    if (!running || !('wakeLock' in navigator)) return
    const state: { lock?: WakeLockSentinel; cancelled: boolean } = { cancelled: false }
    const acquire = async () => {
      if (document.visibilityState !== 'visible' || (state.lock && !state.lock.released)) return
      try {
        const lock = await navigator.wakeLock.request('screen')
        if (state.cancelled) void lock.release()
        else state.lock = lock
      } catch {
        // 省電模式等情況會被拒絕，倒數照常
      }
    }
    void acquire()
    document.addEventListener('visibilitychange', acquire)
    return () => {
      state.cancelled = true
      document.removeEventListener('visibilitychange', acquire)
      void state.lock?.release()
    }
  }, [running])

  return { timer, remainingMs, ended }
}

type RestTimerState = ReturnType<typeof useRestTimer>

/** useRestTimer 只在 App 掛一次（避免重複震動），其他地方透過這個 context 讀取 */
export const RestTimerContext = createContext<RestTimerState>({ timer: null, remainingMs: 0, ended: false })

export function useRestTimerState(): RestTimerState {
  return useContext(RestTimerContext)
}
