import { useLiveQuery } from 'dexie-react-hooks'
import { useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import Page from '../components/Page'
import Photo from '../components/Photo'
import { createExercise, getLastPerformance, listLibrary, menusUsing, setExerciseArchived } from '../db'
import { formatDateLabel } from '../lib/date'

export default function Library() {
  const navigate = useNavigate()
  const [query, setQuery] = useState('')
  const items = useLiveQuery(async () => {
    const list = await listLibrary({ archived: false })
    return Promise.all(
      list.map(async (e) => ({ ...e, menus: await menusUsing(e.id!), last: await getLastPerformance(e.id!) })),
    )
  }, [])
  const archived = useLiveQuery(() => listLibrary({ archived: true }), [])

  const q = query.trim()
  const shown = items?.filter((e) => !q || e.name.includes(q))
  const add = async () => navigate(`/exercise/${await createExercise({ name: q })}`)

  return (
    <Page title="器材">
      <input
        value={query}
        onChange={(e) => setQuery(e.target.value)}
        placeholder="搜尋器材"
        aria-label="搜尋器材"
        className="mb-3 w-full rounded-xl bg-zinc-900 px-4 py-3 text-base text-white"
      />
      <div className="space-y-2">
        {shown?.map((e) => (
          <Link
            key={e.id}
            to={`/exercise/${e.id}`}
            data-testid="library-item"
            className="flex gap-3 rounded-2xl bg-zinc-900 p-3"
          >
            <Photo blob={e.photo} fallback={e.defaultPhoto} alt={e.name} className="h-16 w-16 shrink-0 rounded-xl" />
            <div className="flex min-w-0 flex-1 flex-col justify-center gap-0.5">
              <div className="truncate text-lg font-semibold">{e.name || '（未命名）'}</div>
              <div className="flex flex-wrap items-center gap-1 text-xs">
                {e.menus.length === 0 && <span className="text-zinc-500">沒有在任何菜單</span>}
                {e.menus.map((m) => (
                  <span key={m.id} className="rounded-md px-1.5 py-0.5 text-black" style={{ background: m.color }}>
                    {m.name}
                  </span>
                ))}
              </div>
              <div className="text-sm text-zinc-400">
                {e.last ? `上次 ${e.last.weight} kg × ${e.last.reps}（${formatDateLabel(e.last.date)}）` : '還沒有紀錄'}
              </div>
            </div>
          </Link>
        ))}
      </div>
      <button
        onClick={add}
        className="mt-4 w-full rounded-2xl border-2 border-dashed border-zinc-700 py-4 text-zinc-300"
      >
        ＋ 新增器材{q ? `「${q}」` : ''}
      </button>

      {!!archived?.length && (
        <section className="mt-8">
          <h2 className="mb-2 text-sm text-zinc-400">已封存的器材</h2>
          <div className="space-y-2">
            {archived.map((e) => (
              <div key={e.id} data-testid="archived-exercise" className="flex items-center gap-3 rounded-2xl bg-zinc-900 p-4">
                <span className="flex-1 text-lg">{e.name || '（未命名）'}</span>
                <button
                  onClick={() => setExerciseArchived(e.id!, false)}
                  className="rounded-lg bg-zinc-800 px-4 py-2 text-orange-400"
                >
                  還原
                </button>
              </div>
            ))}
          </div>
        </section>
      )}
    </Page>
  )
}
