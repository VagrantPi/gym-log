import type { ReactNode } from 'react'
import { useNavigate } from 'react-router-dom'
import { useRestTimerState } from '../hooks/useRestTimer'

export default function Page({ title, back, action, children }: {
  title: string
  back?: boolean
  action?: ReactNode
  children: ReactNode
}) {
  const navigate = useNavigate()
  // 有組間倒數浮在底部時多留空間，內容才捲得出來
  const { timer } = useRestTimerState()
  return (
    <div className={`pt-safe min-h-full ${timer ? 'pb-48' : 'pb-24'}`}>
      <header className="flex items-center gap-2 px-4 py-3">
        {back && (
          <button onClick={() => navigate(-1)} className="-ml-2 px-2 text-2xl text-zinc-400" aria-label="返回">
            ‹
          </button>
        )}
        <h1 className="flex-1 text-2xl font-bold">{title}</h1>
        {action}
      </header>
      <main className="px-4">{children}</main>
    </div>
  )
}
