import { useLiveQuery } from 'dexie-react-hooks'
import { useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import ExerciseEditor from '../components/ExerciseEditor'
import ExercisePicker from '../components/ExercisePicker'
import Page from '../components/Page'
import { MENU_COLORS } from '../constants'
import { addToMenu, createExercise, db, listExercises, moveInMenu, removeFromMenu, setMenuArchived, updateMenu } from '../db'

export default function MenuEdit() {
  const menuId = Number(useParams().menuId)
  const navigate = useNavigate()
  const menu = useLiveQuery(() => db.menus.get(menuId), [menuId])
  const exercises = useLiveQuery(() => listExercises(menuId), [menuId])
  const [picking, setPicking] = useState(false)

  const archive = async () => {
    if (!confirm(`封存「${menu?.name}」？\n過去的紀錄會保留，之後新的一天選不到它；可以在「設定」還原。`)) return
    await setMenuArchived(menuId, true)
    navigate('/menus', { replace: true })
  }

  const addNew = async () => addToMenu(menuId, await createExercise())

  if (!menu) return null

  return (
    <Page title="編輯菜單" back>
      <section className="mb-5 rounded-2xl bg-zinc-900 p-4">
        <label className="text-xs text-zinc-400">
          菜單名稱
          <input
            key={menu.id}
            aria-label="菜單名稱"
            defaultValue={menu.name}
            onFocus={(e) => e.target.select()}
            onBlur={(e) => {
              const name = e.target.value.trim()
              if (!name) e.target.value = menu.name
              else if (name !== menu.name) updateMenu(menuId, { name })
            }}
            className="mt-1 w-full rounded-lg bg-zinc-800 px-3 py-2 text-lg font-semibold text-white"
          />
        </label>
        <div className="mt-3 text-xs text-zinc-400">顏色</div>
        <div className="mt-1 flex flex-wrap gap-2">
          {MENU_COLORS.map((c) => (
            <button
              key={c}
              onClick={() => updateMenu(menuId, { color: c })}
              aria-label={`顏色 ${c}`}
              aria-pressed={menu.color === c}
              className={`h-9 w-9 rounded-full ${menu.color === c ? 'ring-2 ring-white ring-offset-2 ring-offset-zinc-900' : ''}`}
              style={{ background: c }}
            />
          ))}
        </div>
      </section>

      <h2 className="text-sm text-zinc-400">器材</h2>
      <p className="mb-2 text-xs text-zinc-500">器材在器材庫共用，改名稱、照片、組數會套用到所有用到它的菜單</p>
      <div className="space-y-3">
        {exercises?.map((ex, i) => (
          <ExerciseEditor key={ex.id} ex={ex} placeholder={`器材 ${i + 1} 名稱`}>
            <button disabled={i === 0} onClick={() => moveInMenu(menuId, ex.id!, -1)} className="disabled:opacity-30">
              ↑ 上移
            </button>
            <button
              disabled={i === exercises.length - 1}
              onClick={() => moveInMenu(menuId, ex.id!, 1)}
              className="disabled:opacity-30"
            >
              ↓ 下移
            </button>
            <button onClick={() => removeFromMenu(menuId, ex.id!)} className="text-red-400">
              從菜單移除
            </button>
          </ExerciseEditor>
        ))}
      </div>
      <div className="mt-4 grid grid-cols-2 gap-2">
        <button onClick={addNew} className="rounded-2xl border-2 border-dashed border-zinc-700 py-4 text-zinc-300">
          ＋ 新增器材
        </button>
        <button
          onClick={() => setPicking(true)}
          className="rounded-2xl border-2 border-dashed border-zinc-700 py-4 text-zinc-300"
        >
          ＋ 從器材庫加入
        </button>
      </div>
      {picking && (
        <ExercisePicker
          excludeIds={exercises?.map((e) => e.id!) ?? []}
          onClose={() => setPicking(false)}
          onPick={async (id) => {
            await addToMenu(menuId, id)
            setPicking(false)
          }}
        />
      )}

      {!menu.archived && (
        <button onClick={archive} className="mt-8 w-full rounded-2xl bg-zinc-900 py-4 text-zinc-400">
          封存這份菜單
        </button>
      )}
    </Page>
  )
}
