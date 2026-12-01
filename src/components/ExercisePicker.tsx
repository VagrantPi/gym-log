import { useLiveQuery } from 'dexie-react-hooks'
import { useState, type ReactNode } from 'react'
import { createExercise, db, listLibrary, menuExerciseIds } from '../db'
import type { Exercise } from '../types'
import Photo from './Photo'

/** 全螢幕從器材庫挑一個器材；也可以直接用搜尋字新建 */
export default function ExercisePicker({ excludeIds, onPick, onClose, footer }: {
  excludeIds: number[]
  onPick: (exerciseId: number) => void
  onClose: () => void
  /** 例如「也加進菜單」的勾選框 */
  footer?: ReactNode
}) {
  const [query, setQuery] = useState('')
  const data = useLiveQuery(async () => {
    const library = await listLibrary({ archived: false })
    const menus = await db.menus.orderBy('order').toArray()
    const groups = await Promise.all(
      menus.filter((m) => !m.archived).map(async (m) => ({ menu: m, ids: new Set(await menuExerciseIds(m)) })),
    )
    return { library, groups }
  }, [])

  const q = query.trim()
  const visible = (e: Exercise) => !excludeIds.includes(e.id!) && (!q || e.name.includes(q))
  const library = data?.library ?? []
  const sections = [
    ...(data?.groups ?? []).map(({ menu, ids }) => ({
      key: `m${menu.id}`,
      title: menu.name,
      color: menu.color,
      items: library.filter((e) => ids.has(e.id!) && visible(e)),
    })),
    {
      key: 'none',
      title: '沒有在任何菜單',
      color: '#71717a',
      items: library.filter((e) => !(data?.groups ?? []).some(({ ids }) => ids.has(e.id!)) && visible(e)),
    },
  ].filter((s) => s.items.length > 0)
  const exact = library.some((e) => e.name === q)

  const createAndPick = async () => onPick(await createExercise({ name: q }))

  return (
    <div className="pt-safe fixed inset-0 z-30 flex flex-col bg-zinc-950" role="dialog" aria-label="選擇器材">
      <div className="flex items-center gap-2 p-3">
        <input
          autoFocus
          value={query}
          onChange={(e) => setQuery(e.target.value)}
          placeholder="搜尋，或輸入新器材名稱"
          aria-label="搜尋器材"
          className="flex-1 rounded-xl bg-zinc-800 px-4 py-3 text-base text-white"
        />
        <button onClick={onClose} className="px-2 py-3 text-zinc-400">
          取消
        </button>
      </div>
      <div className="flex-1 overflow-y-auto px-3 pb-4">
        {q && !exact && (
          <button
            onClick={createAndPick}
            className="mb-3 w-full rounded-xl border-2 border-dashed border-zinc-700 py-3 text-zinc-200"
          >
            ＋ 新增「{q}」
          </button>
        )}
        {sections.map((s) => (
          <section key={s.key} className="mb-4">
            <h3 className="mb-1 flex items-center gap-2 text-sm text-zinc-400">
              <span className="h-2.5 w-2.5 rounded-full" style={{ background: s.color }} />
              {s.title}
            </h3>
            <div className="space-y-1">
              {s.items.map((e) => (
                <button
                  key={e.id}
                  onClick={() => onPick(e.id!)}
                  className="flex w-full items-center gap-3 rounded-xl bg-zinc-900 p-2 text-left"
                >
                  <Photo blob={e.photo} fallback={e.defaultPhoto} alt={e.name} className="h-12 w-12 shrink-0 rounded-lg" />
                  <span className="flex-1 truncate text-base">{e.name || '（未命名）'}</span>
                </button>
              ))}
            </div>
          </section>
        ))}
        {data && sections.length === 0 && !q && <p className="py-8 text-center text-zinc-500">器材庫是空的，輸入名稱新增一個</p>}
      </div>
      {footer && <div className="pb-safe border-t border-zinc-800 p-3">{footer}</div>}
    </div>
  )
}
