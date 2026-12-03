import { HashRouter, NavLink, Route, Routes, useLocation } from 'react-router-dom'
import RestTimerBar from './components/RestTimerBar'
import Toast from './components/Toast'
import { NEW_SITE_URL } from './configs/site'
import { isSharedOrigin } from './lib/site'
import { RestTimerContext, useRestTimer } from './hooks/useRestTimer'
import Calendar from './pages/Calendar'
import ExerciseEdit from './pages/ExerciseEdit'
import Library from './pages/Library'
import MenuDetail from './pages/MenuDetail'
import MenuEdit from './pages/MenuEdit'
import MenuList from './pages/MenuList'
import Settings from './pages/Settings'
import Workout from './pages/Workout'

const TABS = [
  { to: '/', label: '日曆', icon: '📅' },
  { to: '/menus', label: '菜單', icon: '📋' },
  { to: '/library', label: '器材', icon: '🏋️' },
  { to: '/settings', label: '設定', icon: '⚙️' },
] as const

function TabBar() {
  const { pathname } = useLocation()
  if (pathname.startsWith('/session')) return null
  return (
    <nav className="pb-safe fixed inset-x-0 bottom-0 z-10 flex border-t border-zinc-800 bg-zinc-950/95 backdrop-blur">
      {TABS.map((t) => (
        <NavLink
          key={t.to}
          to={t.to}
          aria-label={t.label}
          end={t.to === '/'}
          className={({ isActive }) =>
            `flex flex-1 flex-col items-center gap-0.5 py-2 text-xs ${isActive ? 'text-orange-400' : 'text-zinc-400'}`
          }
        >
          <span className="text-xl leading-none">{t.icon}</span>
          {t.label}
        </NavLink>
      ))}
    </nav>
  )
}

function Shell() {
  const rest = useRestTimer()
  const { pathname } = useLocation()
  // 訓練頁自己把倒數排進版面；其他頁浮在分頁列上方
  const floatingTimer = rest.timer && !pathname.startsWith('/session')
  return (
    <RestTimerContext.Provider value={rest}>
      {NEW_SITE_URL && isSharedOrigin() && (
        <div data-testid="moved-banner" className="pt-safe bg-amber-400 px-4 py-3 text-sm text-black">
          已搬到新網址：
          <a href={NEW_SITE_URL} className="font-bold underline">
            {NEW_SITE_URL.replace(/^https?:\/\//, '')}
          </a>
          。請先到「設定」匯出備份，再到新網址匯入。
        </div>
      )}
      <Toast />
      <Routes>
        <Route path="/" element={<Calendar />} />
        <Route path="/menus" element={<MenuList />} />
        <Route path="/menu/:menuId" element={<MenuDetail />} />
        <Route path="/menu/:menuId/edit" element={<MenuEdit />} />
        <Route path="/session/:sessionId/:index" element={<Workout />} />
        <Route path="/library" element={<Library />} />
        <Route path="/exercise/:exerciseId" element={<ExerciseEdit />} />
        <Route path="/settings" element={<Settings />} />
      </Routes>
      <TabBar />
      {floatingTimer && <RestTimerBar timer={rest.timer!} remainingMs={rest.remainingMs} ended={rest.ended} bottom={66} />}
    </RestTimerContext.Provider>
  )
}

export default function App() {
  return (
    <HashRouter>
      <Shell />
    </HashRouter>
  )
}
