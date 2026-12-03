import { useEffect, useState } from 'react'
import { readToast, subscribeToast } from '../lib/toast'
import { ToastKind } from '../types'

export default function Toast() {
  const [toast, setToast] = useState(readToast)
  useEffect(() => subscribeToast(() => setToast(readToast())), [])
  if (!toast) return null
  return (
    <div
      role="status"
      data-testid="toast"
      className={`pt-safe fixed inset-x-3 top-2 z-40 rounded-2xl px-4 py-3 text-sm font-semibold shadow-lg ${
        toast.kind === ToastKind.SUCCESS ? 'bg-green-500 text-black' : 'bg-red-500 text-white'
      }`}
    >
      {toast.text}
    </div>
  )
}
