// Small formatting helpers shared by every view.

export const money = x => `$${Number(x).toFixed(2)}`
export const money0 = x => `$${Number(x).toFixed(0)}`

export const dayNum = iso => new Date(iso).getDate()
export const monthShort = iso => new Date(iso).toLocaleString([], { month: 'short' })

// "Sat 8:00 PM"
export const timeOfDay = iso =>
  new Date(iso).toLocaleString([], { weekday: 'short', hour: 'numeric', minute: '2-digit' })

// "Mar 14, 2026, 8:00 PM"
export const fullWhen = iso =>
  new Date(iso).toLocaleString([], { dateStyle: 'medium', timeStyle: 'short' })

// "Saturday, March 14 at 8:00 PM"
export const longWhen = iso =>
  new Date(iso).toLocaleString([], { weekday: 'long', month: 'long', day: 'numeric', hour: 'numeric', minute: '2-digit' })

// Today / Tomorrow / "in N days" / the date
export function relativeDay(iso) {
  const a = new Date(); a.setHours(0, 0, 0, 0)
  const b = new Date(iso); b.setHours(0, 0, 0, 0)
  const days = Math.round((b - a) / 86400000)
  if (days === 0) return 'Today'
  if (days === 1) return 'Tomorrow'
  if (days > 1 && days < 7) return `In ${days} days`
  return new Date(iso).toLocaleString([], { month: 'short', day: 'numeric' })
}

export const isPast = iso => new Date(iso).getTime() < Date.now()
