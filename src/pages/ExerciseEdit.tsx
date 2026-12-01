import { useLiveQuery } from 'dexie-react-hooks'
import { useNavigate, useParams } from 'react-router-dom'
import ExerciseEditor from '../components/ExerciseEditor'
import Page from '../components/Page'
import { addToMenu, db, listMenus, menuExerciseIds, removeFromMenu, setExerciseArchived } from '../db'

export default function ExerciseEdit() {
  const id = Number(useParams().exerciseId)
  const navigate = useNavigate()
  const ex = useLiveQuery(() => db.exercises.get(id), [id])
  const menus = useLiveQuery(async () => {
    const list = await listMenus({ archived: false })
    return Promise.all(list.map(async (m) => ({ ...m, has: (await menuExerciseIds(m)).includes(id) })))
  }, [id])

  const archive = async () => {
    if (!confirm(`封存「${ex?.name || '這個器材'}」？\n過去的紀錄會保留，菜單裡暫時不顯示；可以在器材頁最下方還原。`)) return
    await setExerciseArchived(id, true)
    navigate(-1)
  }

  if (!ex) return null

  return (
    <Page title="編輯器材" back>
      <ExerciseEditor key={ex.id} ex={ex} placeholder="器材名稱" />

      <h2 className="mt-5 mb-2 text-sm text-zinc-400">放在哪些菜單</h2>
      <div className="space-y-2">
        {menus?.map((m) => (
          <label key={m.id} className="flex items-center gap-3 rounded-2xl bg-zinc-900 p-4 text-lg">
            <input
              type="checkbox"
              checked={m.has}
              onChange={(e) => (e.target.checked ? addToMenu(m.id!, id) : removeFromMenu(m.id!, id))}
              aria-label={`放在${m.name}`}
              className="h-5 w-5"
            />
            <span className="h-3 w-3 rounded-full" style={{ background: m.color }} />
            {m.name}
          </label>
        ))}
      </div>

      {ex.archived ? (
        <button
          onClick={() => setExerciseArchived(id, false)}
          className="mt-8 w-full rounded-2xl bg-zinc-900 py-4 text-orange-400"
        >
          還原這個器材
        </button>
      ) : (
        <button onClick={archive} className="mt-8 w-full rounded-2xl bg-zinc-900 py-4 text-zinc-400">
          封存這個器材
        </button>
      )}
    </Page>
  )
}
