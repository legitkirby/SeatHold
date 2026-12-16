import { reactive } from 'vue'

let seq = 0
export const toasts = reactive([])

export function dismiss(id) {
  const i = toasts.findIndex(t => t.id === id)
  if (i > -1) toasts.splice(i, 1)
}

export function push(message, type = 'info', ttl = 4600) {
  const id = ++seq
  toasts.push({ id, message: String(message || ''), type })
  if (ttl > 0) setTimeout(() => dismiss(id), ttl)
  return id
}

export const toastOk = m => push(m, 'ok')
export const toastErr = m => push(m, 'err')
export const toastInfo = m => push(m, 'info')
