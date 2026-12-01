import { useState, type ReactNode } from 'react'
import { DEFAULT_REST_SECONDS, MIN_REST_SECONDS } from '../constants'
import { updateExercise } from '../db'
import { compressPhoto } from '../lib/image'
import type { Exercise } from '../types'
import Photo from './Photo'

function NumberField({ label, value, min = 1, onCommit }: { label: string; value: number; min?: number; onCommit: (n: number) => void }) {
  return (
    <label className="flex min-w-0 flex-1 flex-col text-xs text-zinc-400">
      {label}
      <input
        type="number"
        inputMode="numeric"
        min={min}
        defaultValue={value}
        aria-label={label}
        onBlur={(e) => {
          const n = Math.max(min, Math.round(Number(e.target.value) || min))
          e.target.value = String(n)
          if (n !== value) onCommit(n)
        }}
        className="mt-1 w-full min-w-0 rounded-lg bg-zinc-800 px-3 py-2 text-base text-white"
      />
    </label>
  )
}

/** 編輯器材庫裡的一個器材；children 放各頁自己的操作按鈕（排序、移除、封存…） */
export default function ExerciseEditor({ ex, placeholder, children }: { ex: Exercise; placeholder: string; children?: ReactNode }) {
  const [busy, setBusy] = useState(false)
  const save = (patch: Parameters<typeof updateExercise>[1]) => updateExercise(ex.id!, patch)

  const onPhoto = async (file?: File) => {
    if (!file) return
    setBusy(true)
    try {
      await save({ photo: await compressPhoto(file) })
    } finally {
      setBusy(false)
    }
  }

  return (
    <div className="rounded-2xl bg-zinc-900 p-3" data-testid="exercise-editor">
      <div className="flex gap-3">
        <label className="relative h-24 w-24 shrink-0 cursor-pointer overflow-hidden rounded-xl">
          <Photo blob={ex.photo} fallback={ex.defaultPhoto} alt={ex.name} className="h-full w-full" />
          <span className="absolute inset-x-0 bottom-0 bg-black/60 py-0.5 text-center text-xs">
            {busy ? '處理中…' : ex.photo || ex.defaultPhoto ? '換照片' : '加照片'}
          </span>
          <input type="file" accept="image/*" className="hidden" onChange={(e) => onPhoto(e.target.files?.[0])} />
        </label>
        <div className="flex min-w-0 flex-1 flex-col gap-2">
          <input
            placeholder={placeholder}
            defaultValue={ex.name}
            onBlur={(e) => e.target.value.trim() !== ex.name && save({ name: e.target.value.trim() })}
            className="rounded-lg bg-zinc-800 px-3 py-2 text-base font-semibold text-white"
          />
          <div className="flex gap-2">
            <NumberField label="組數" value={ex.targetSets} onCommit={(n) => save({ targetSets: n })} />
            <NumberField label="次數" value={ex.targetReps} onCommit={(n) => save({ targetReps: n })} />
            <NumberField
              key={ex.restSeconds ?? DEFAULT_REST_SECONDS}
              label="休息秒"
              min={MIN_REST_SECONDS}
              value={ex.restSeconds ?? DEFAULT_REST_SECONDS}
              onCommit={(n) => save({ restSeconds: n })}
            />
          </div>
        </div>
      </div>
      <input
        placeholder="備註（座椅高度、握法…）"
        defaultValue={ex.note}
        onBlur={(e) => e.target.value !== (ex.note ?? '') && save({ note: e.target.value })}
        className="mt-2 w-full rounded-lg bg-zinc-800 px-3 py-2 text-sm text-white"
      />
      <div className="mt-2 flex justify-end gap-4 text-sm text-zinc-400">
        {ex.photo && ex.defaultPhoto && (
          <button onClick={() => save({ photo: undefined })} className="mr-auto">
            還原預設圖
          </button>
        )}
        {children}
      </div>
    </div>
  )
}
