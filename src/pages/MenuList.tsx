import { useLiveQuery } from 'dexie-react-hooks'
import { Link, useNavigate } from 'react-router-dom'
import Page from '../components/Page'
import { createMenu, db, listMenus, swapMenuOrder } from '../db'

export default function MenuList() {
  const navigate = useNavigate()
  const menus = useLiveQuery(async () => {
    const list = await listMenus({ archived: false })
    return Promise.all(list.map(async (m) => ({ ...m, count: await db.exercises.where('menuId').equals(m.id!).count() })))
  }, [])

  const add = async () => navigate(`/menu/${await createMenu()}/edit`)

  return (
    <Page title="菜單">
      <div className="space-y-3">
        {menus?.map((m, i) => (
          <div
            key={m.id}
            data-testid="menu-card"
            className="flex items-stretch rounded-2xl bg-zinc-900"
            style={{ borderLeft: `6px solid ${m.color}` }}
          >
            <Link to={`/menu/${m.id}`} className="flex flex-1 items-center gap-4 p-5">
              <span className="flex-1 text-xl font-semibold">{m.name}</span>
              <span className="text-zinc-400">{m.count ? `${m.count} 個器材` : '尚未設定'}</span>
            </Link>
            <div className="flex flex-col justify-center border-l border-zinc-800 text-zinc-400">
              <button
                disabled={i === 0}
                onClick={() => swapMenuOrder(m, menus[i - 1])}
                aria-label={`${m.name}上移`}
                className="flex-1 px-4 disabled:opacity-20"
              >
                ↑
              </button>
              <button
                disabled={i === menus.length - 1}
                onClick={() => swapMenuOrder(m, menus[i + 1])}
                aria-label={`${m.name}下移`}
                className="flex-1 px-4 disabled:opacity-20"
              >
                ↓
              </button>
            </div>
          </div>
        ))}
      </div>
      <button
        onClick={add}
        className="mt-4 w-full rounded-2xl border-2 border-dashed border-zinc-700 py-4 text-zinc-300"
      >
        ＋ 新增菜單
      </button>
    </Page>
  )
}
