// ---------------------------------------------------------------------------
// Event presentation layer.
//
// The backend Event model carries: id, name, venue, city, category,
// description, imageUrl, startTime, status, price, rowsCount, colsCount.
// The UI is driven by the *real* `category` and `imageUrl` where present;
// everything else here is derived presentation metadata (venue styling,
// seating bands, gradient fallbacks). It never invents events, seats, prices
// or orders.
// ---------------------------------------------------------------------------

// Display categories. The `key` is the backend `category` value, so nav chips,
// server-side filters and card labels all agree. `venue` selects the venue
// geometry used by venueMap.js; `kw` is only a fallback for events with no
// category (legacy names, etc.).
export const CATEGORIES = [
  { key: 'football',   label: 'Football',    venue: 'football',   kw: ['football', 'soccer', 'derby', 'united', 'premier', 'fc', ' vs ', 'vs.', 'league', 'cup final', 'champions'] },
  { key: 'basketball', label: 'Basketball',  venue: 'basketball', kw: ['basketball', 'nba', 'hoops', 'lakers', 'celtics'] },
  { key: 'tennis',     label: 'Tennis',      venue: 'tennis',     kw: ['tennis', 'atp', 'wta', 'wimbledon', 'grand slam', 'roland', 'us open'] },
  { key: 'volleyball', label: 'Volleyball',  venue: 'volleyball', kw: ['volleyball', 'volley'] },
  { key: 'motorsport', label: 'Motorsport',  venue: 'motorsport', kw: ['motorsport', 'grand prix', 'formula', 'f1', 'motogp', 'racing', 'race', 'circuit'] },
  { key: 'esports',    label: 'Esports',     venue: 'esports',    kw: ['esports', 'e-sports', 'gaming', 'valorant', 'dota', 'league of legends', 'cs2', 'worlds'] },
  { key: 'boxing',     label: 'Boxing',      venue: 'arena',      kw: ['boxing', 'boxer', 'mma', 'ufc', 'fight night', 'title bout'] },
  { key: 'concert',    label: 'Concerts',    venue: 'concert',    kw: ['concert', 'live', 'music', 'band', 'tour', 'pop', 'rock', 'jazz', 'symphony', 'orchestra', 'dj', 'edm', 'hip', 'rap', 'vocal', 'gig', 'acoustic'] },
  { key: 'festival',   label: 'Festivals',   venue: 'festival',   kw: ['festival', 'carnival', 'fair', 'open air', 'outdoor', 'fest', 'weekend'] },
  { key: 'theatre',    label: 'Theatre',     venue: 'theatre',    kw: ['theatre', 'theater', 'play', 'musical', 'opera', 'ballet', 'dance', 'drama', 'shakespeare', 'stage', 'performance'] },
  { key: 'comedy',     label: 'Comedy',      venue: 'comedy',     kw: ['comedy', 'stand-up', 'standup', 'comic', 'improv', 'laugh', 'punchline'] },
  { key: 'live',       label: 'Live shows',  venue: 'theatre',    kw: ['circus', 'acrobat', 'acrobatics', 'magic', 'illusion', 'variety', 'spectacular', 'aerial', 'show'] },
  { key: 'cultural',   label: 'Cultural',    venue: 'theatre',    kw: ['cultural', 'heritage', 'gala', 'traditional', 'folk', 'peking'] }
]

export const OTHER = {
  key: 'other', label: 'Other events', venue: 'other', kw: []
}

const BY_KEY = Object.fromEntries(CATEGORIES.map(c => [c.key, c]))

// The backend `category` value (lower-cased), or '' when absent.
function backendKey(e) {
  return typeof e?.category === 'string' ? e.category.trim().toLowerCase() : ''
}

// Resolve an event to a display category. Prefers the real backend `category`;
// falls back to keyword heuristics, then "Other events".
export function categoryOf(e) {
  const key = backendKey(e)
  if (key) return BY_KEY[key] || OTHER
  const hay = `${e?.name || ''} ${e?.venue || ''}`.toLowerCase()
  return CATEGORIES.find(c => c.kw.some(k => hay.includes(k))) || OTHER
}

export const allCategories = () => [...CATEGORIES, OTHER]

/* ---------------------------------------------------------------------------
   Venue classification.
   Prefers the backend `category` when present; otherwise falls back to the
   keyword heuristics that read the event name + venue. This drives both the
   seat-map geometry (venueMap.js) and the section naming used on tickets and
   checkout, so the whole app agrees on where a seat is.
--------------------------------------------------------------------------- */
const SPORT_KW = [
  ['football', ['football', 'soccer', 'derby', 'united', 'premier', 'fc', ' vs ', 'vs.', 'league', 'cup final', 'champions']],
  ['basketball', ['basketball', 'nba', 'hoops', 'lakers', 'celtics']],
  ['tennis', ['tennis', 'atp', 'wta', 'wimbledon', 'grand slam', 'roland', 'us open']],
  ['volleyball', ['volleyball', 'volley']],
  ['motorsport', ['motorsport', 'grand prix', 'formula', 'f1', 'motogp', 'racing', 'race', 'circuit']],
  ['esports', ['esports', 'e-sports', 'gaming', 'valorant', 'dota', 'league of legends', 'cs2', 'worlds']]
]

// The pre-category heuristics, kept only for events that carry no category.
function keywordVenueKind(e) {
  const hay = ` ${String(e?.name || '').toLowerCase()} ${String(e?.venue || '').toLowerCase()} `
  for (const [kind, kws] of SPORT_KW) if (kws.some(k => hay.includes(k))) return kind
  if (['match', 'cup', 'league', 'final', 'derby', 'championship', 'arena', 'stadium', ' vs ', 'vs.'].some(k => hay.includes(k))) return 'arena'
  if (['festival', 'carnival', 'fair', 'fest', 'weekend', 'open air', 'outdoor'].some(k => hay.includes(k))) return 'festival'
  if (['comedy', 'stand-up', 'standup', 'comic', 'improv'].some(k => hay.includes(k))) return 'comedy'
  if (['theatre', 'theater', 'play', 'musical', 'opera', 'ballet', 'dance', 'drama', 'shakespeare', 'performance'].some(k => hay.includes(k))) return 'theatre'
  if (['concert', 'live', 'music', 'band', 'tour', 'pop', 'rock', 'jazz', 'symphony', 'orchestra', 'dj', 'edm', 'hip', 'rap', 'gig', 'acoustic'].some(k => hay.includes(k))) return 'concert'
  return 'other'
}

export function venueKindOf(e) {
  const key = backendKey(e)
  if (key && BY_KEY[key]?.venue) return BY_KEY[key].venue
  return keywordVenueKind(e)
}

// Per-venue presentation config: shape family, field artwork, section vocabulary.
export const VENUES = {
  football: { shape: 'bowl', sport: true, label: 'Football stadium', field: 'pitch',
    stands: ['North Stand', 'East Stand', 'South Stand', 'West Stand'], tiers: ['Lower tier', 'Upper tier'] },
  basketball: { shape: 'bowl', sport: true, label: 'Basketball arena', field: 'court-basket',
    stands: ['North Stand', 'East Stand', 'South Stand', 'West Stand'], tiers: ['Lower bowl', 'Club level', 'Upper bowl'] },
  tennis: { shape: 'bowl', sport: true, label: 'Tennis centre court', field: 'court-tennis',
    stands: ['North Stand', 'East Stand', 'South Stand', 'West Stand'], tiers: ['Lower tier', 'Upper tier'] },
  volleyball: { shape: 'bowl', sport: true, label: 'Volleyball arena', field: 'court-volleyball',
    stands: ['North Stand', 'East Stand', 'South Stand', 'West Stand'], tiers: ['Lower tier', 'Upper tier'] },
  motorsport: { shape: 'straight', sport: true, label: 'Race circuit', field: 'track',
    stands: ['Grandstand A', 'Grandstand B', 'Grandstand C'], tiers: ['Lower rows', 'Upper rows'] },
  esports: { shape: 'bowl', sport: true, label: 'Esports arena', field: 'stage-screen',
    stands: ['North Stand', 'East Stand', 'South Stand', 'West Stand'], tiers: ['Lower tier', 'Upper tier'] },
  arena: { shape: 'bowl', sport: true, label: 'Indoor arena', field: 'court-generic',
    stands: ['North Stand', 'East Stand', 'South Stand', 'West Stand'], tiers: ['Lower bowl', 'Upper bowl'] },
  concert: { shape: 'fan', label: 'Concert hall', field: 'stage', ga: true,
    tiers: ['Stalls', 'Circle', 'Balcony'] },
  festival: { shape: 'fan', label: 'Festival grounds', field: 'festival-stage', ga: true,
    tiers: ['Front standing', 'Main floor', 'VIP terrace'] },
  theatre: { shape: 'fan', label: 'Theatre', field: 'stage',
    tiers: ['Stalls', 'Dress circle', 'Upper circle'] },
  comedy: { shape: 'fan', label: 'Comedy club', field: 'stage-small',
    tiers: ['Stalls', 'Balcony'] },
  other: { shape: 'fan', label: 'Event hall', field: 'stage',
    tiers: ['Stalls', 'Circle', 'Balcony'] }
}

export function venueInfo(e) {
  const kind = venueKindOf(e)
  return { kind, ...VENUES[kind] }
}

/* ---------------------------------------------------------------------------
   Imagery.
   The backend supplies the real cover artwork (`imageUrl`, e.g.
   "/art/football-1.jpg"). We use it verbatim and never synthesise images; when
   it is blank the caller falls back to the deterministic gradient below.
--------------------------------------------------------------------------- */

// The event's real cover image URL, or '' when it is missing/blank.
export function imageUrlOf(e) {
  const u = typeof e?.imageUrl === 'string' ? e.imageUrl.trim() : ''
  return u || ''
}

// Deterministic artwork palettes (kept from the original design), one per id.
const PALETTES = [
  ['#0B4F3F', '#1F9E6E'], ['#8A2F14', '#E2562B'], ['#2B1B5A', '#6C4BE0'],
  ['#0C3A5B', '#1E86A8'], ['#5C1F3A', '#E0527A'], ['#4A3200', '#C98A0B']
]
export const paletteOf = e => PALETTES[Math.abs(Number(e?.id) || 0) % PALETTES.length]

// CSS gradient used as the instant backdrop and as the artwork fallback when
// an event has no usable image (or the image fails to load).
export function gradientOf(e) {
  const [a, b] = paletteOf(e)
  return {
    background:
      `radial-gradient(circle at 82% 6%, rgba(255,255,255,.28), transparent 46%),` +
      `radial-gradient(120% 80% at 70% 120%, rgba(255,107,74,.22), transparent 60%),` +
      `linear-gradient(145deg, ${a}, ${b})`
  }
}

// A short editorial blurb. Prefers the real backend `description`; otherwise
// falls back to category-derived presentation copy.
const BLURB = {
  football: `Top-flight action, live and loud. Get close to the pitch and watch every moment unfold from the stands.`,
  basketball: `Elite basketball with end-to-end pace and a home crowd that never sits down.`,
  tennis: `World-class tennis on centre court — every rally, every ace, up close.`,
  volleyball: `A hard-hitting match played at full intensity from the first serve to the last point.`,
  motorsport: `Lights out and away we go — grandstand views of the racing, the pit lane and the drama.`,
  esports: `The best teams on the main stage, playing for keeps in front of a packed arena.`,
  boxing: `A stacked fight card under the big lights, with every round decided in the ring.`,
  concert: `An evening of live music with a full stage production — expect a big room, big sound and a crowd that knows every word.`,
  festival: `A full day and night of performances across multiple stages. Come for one act, stay for the whole line-up.`,
  theatre: `A staged production with an uninterrupted view of the performance from every seat in the house.`,
  comedy: `A night of stand-up and quick wit, played to an intimate room with the stage never far away.`,
  live: `A fully staged spectacle of music, movement and showmanship, made for a big crowd.`,
  cultural: `A landmark performance celebrating music, dance and tradition on a grand stage.`,
  other: `Join us for a night worth remembering. Reserve your seat and we'll hold it while you check out.`
}
export function blurb(e) {
  const desc = typeof e?.description === 'string' ? e.description.trim() : ''
  if (desc) return desc
  return BLURB[categoryOf(e).key] || BLURB.other
}

/* ---------------------------------------------------------------------------
   Seating bands.
   Rows are split into the venue's tiers with the same ceil(row*tiers/rows)
   maths the seat map uses, so a seat's section reads identically on the map,
   at checkout and on the ticket.
--------------------------------------------------------------------------- */
export function tiersFor(event) {
  const v = VENUES[venueKindOf(event)] || VENUES.other
  return v.tiers
}

export function sectionLabels(venueKind, n) {
  const pool = (VENUES[venueKind] || VENUES.theatre).tiers
  return pool.slice(0, Math.max(1, Math.min(n, pool.length)))
}

export function sectionForRow(event, row, rowsCount) {
  const tiers = tiersFor(event)
  const t = tiers.length
  const n = rowsCount || event?.rowsCount || 1
  const idx = Math.min(t - 1, Math.max(0, Math.ceil((row * t) / n) - 1))
  return tiers[idx] || ''
}

// Map the app's catalogue buckets (nav dropdowns) onto display categories.
export const CAT_TO_CATS = {
  music: ['concert', 'festival'],
  sports: ['football', 'basketball', 'tennis', 'volleyball', 'motorsport', 'esports', 'boxing'],
  shows: ['theatre', 'comedy', 'live', 'cultural']
}
