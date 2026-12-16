// ---------------------------------------------------------------------------
// Payment vocabulary + helpers for the SANDBOX payment flow.
//
// Everything here is presentation metadata. The backend (service-payment) stays
// the single source of truth: amounts, statuses and the QR payload all come
// from /api/payments/*. This module never invents a payment outcome.
// ---------------------------------------------------------------------------

// The payment methods the backend advertises (payment.providers). `kind` groups
// them into the three UX shapes: card authorisation, QR scan, or the wallet.
export const PAY_METHODS = [
  { id: 'wallet',    label: 'Wallet balance',       kind: 'wallet' },
  { id: 'card',      label: 'Credit or debit card', kind: 'card',   hint: 'Visa · Mastercard' },
  { id: 'applepay',  label: 'Apple Pay',            kind: 'card',   hint: 'Face ID / Touch ID' },
  { id: 'googlepay', label: 'Google Pay',           kind: 'card',   hint: 'Saved Google cards' },
  { id: 'alipay',    label: 'Alipay',               kind: 'qr' },
  { id: 'wechat',    label: 'WeChat Pay',           kind: 'qr' }
]

const BY_ID = Object.fromEntries(PAY_METHODS.map(m => [m.id, m]))

export const methodMeta = id => BY_ID[id] || { id, label: id, kind: 'card' }
export const methodKind = id => methodMeta(id).kind
export const methodLabel = id => methodMeta(id).label

// Intent statuses returned by the backend.
export const INTENT_STATUS = {
  CREATED: 'Created',
  PROCESSING: 'Processing',
  SUCCEEDED: 'Succeeded',
  FAILED: 'Failed',
  CANCELLED: 'Cancelled',
  EXPIRED: 'Expired'
}
export const statusLabel = s => INTENT_STATUS[s] || s

const TERMINAL = ['SUCCEEDED', 'FAILED', 'CANCELLED', 'EXPIRED']
export const isTerminal = s => TERMINAL.includes(s)

// Human sentence for a non-success terminal status, shared by both views.
export const outcomeReason = s =>
  s === 'FAILED' ? 'The payment was declined.'
    : s === 'CANCELLED' ? 'You cancelled the payment.'
      : s === 'EXPIRED' ? 'The payment expired before it was completed.'
        : 'The payment did not complete.'

// A real QR image that encodes the backend's qrPayload (never a decorative code).
export const qrImageUrl = payload =>
  `https://api.qrserver.com/v1/create-qr-code/?size=240x240&data=${encodeURIComponent(payload || '')}`

// The one demo label reused everywhere so nobody mistakes a simulation for a
// live charge.
export const SANDBOX_LABEL = 'Demo payment · no real charge'
