// Which payment rail is live, fetched once from the backend (GET /api/payments/config).
//
// `mode` is STRIPE when real (test-mode) card processing is configured, SANDBOX otherwise. The
// publishable key is only used to initialise Stripe Elements. Shared so every surface agrees and we
// only ever ask the server once.
import { ref } from 'vue'
import api from '../api'

const FALLBACK = { mode: 'SANDBOX', publishableKey: '', currency: 'CNY' }

const config = ref(null) // null until the first fetch resolves
let inflight = null

export function usePaymentConfig() {
  if (!config.value && !inflight) {
    inflight = api.get('/api/payments/config')
      .then(c => { config.value = { ...FALLBACK, ...(c || {}) } })
      .catch(() => { config.value = FALLBACK })
      .finally(() => { inflight = null })
  }
  return config
}
