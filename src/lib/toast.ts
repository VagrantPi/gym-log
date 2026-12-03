import { TOAST_MS } from '../constants'
import type { ToastKind } from '../types'

export interface Toast {
  id: number
  kind: ToastKind
  text: string
}

let current: Toast | null = null
let seq = 0
const listeners = new Set<() => void>()
const emit = () => listeners.forEach((fn) => fn())

export function showToast(kind: ToastKind, text: string): void {
  const id = ++seq
  current = { id, kind, text }
  emit()
  setTimeout(() => {
    if (current?.id === id) {
      current = null
      emit()
    }
  }, TOAST_MS)
}

export function readToast(): Toast | null {
  return current
}

export function subscribeToast(fn: () => void): () => void {
  listeners.add(fn)
  return () => listeners.delete(fn)
}
