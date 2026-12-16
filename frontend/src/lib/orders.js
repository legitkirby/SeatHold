// Order status vocabulary + display copy, shared by checkout, orders and dashboard.
export const ORDER_STATUS = {
  HELD: 'Waiting for payment',
  PAID: 'Paid',
  CANCELLED: 'Cancelled',
  EXPIRED: 'Expired',
  FAILED: 'Payment refunded'
}

export const ORDER_NOTE = {
  CANCELLED: 'You cancelled this hold. The seats are available again.',
  EXPIRED: 'The hold ran out before payment, so the seats were released.',
  FAILED: 'We could not confirm the seats, so your payment was refunded.'
}

export const ORDER_FILTERS = [
  ['', 'All orders'],
  ['HELD', 'Awaiting payment'],
  ['PAID', 'Paid'],
  ['CANCELLED', 'Cancelled'],
  ['EXPIRED', 'Expired']
]

export const statusClass = s => String(s || '').toLowerCase()
