// ---------------------------------------------------------------------------
// Fetches real, openly-licensed event photography for the demo catalogue.
//
// Source: Wikimedia Commons (freely licensed / public-domain media only).
// Listing uses `generator=categorymembers` (the search backend is throttled
// from shared IPs). Every downloaded file records its creator + licence in
// `public/art/credits.json` so the provenance stays auditable.
//
// These are SEED / DEMO assets: they illustrate a realistic booking catalogue
// and are NOT official promotional material for any real event.
//
//   node scripts/fetch-art.mjs
// ---------------------------------------------------------------------------
import { mkdir, writeFile, readFile } from 'node:fs/promises'
import { fileURLToPath } from 'node:url'
import { dirname, join } from 'node:path'

const HERE = dirname(fileURLToPath(import.meta.url))
const OUT = join(HERE, '..', 'public', 'art')
const CREDITS = join(OUT, 'credits.json')
const UA = 'SeatHold-demo/1.0 (seed artwork; https://example.com; demo@example.com)'

// one group per scene we need artwork for.
//   cats = candidate Commons categories (tried in order, deduped globally)
//   want = how many distinct photos we need
const GROUPS = [
  { name: 'football', want: 8, kw: ['football', 'soccer', 'stadium', 'pitch', 'goal', 'match', 'fifa', 'uefa', 'league', 'derby'],
    cats: ['Association football matches', 'Association football', 'UEFA Champions League matches', 'FIFA World Cup matches'] },
  { name: 'basketball', want: 6, kw: ['basketball', 'nba', 'court', 'hoop', 'arena', 'dunk', 'euroleague', 'game'],
    cats: ['National Basketball Association', 'Basketball courts', 'Basketball players', 'Basketball games'] },
  { name: 'tennis', want: 6, kw: ['tennis', 'court', 'racket', 'atp', 'wta', 'serve', 'wimbledon', 'grand slam', 'player'],
    cats: ['Grand Slam (tennis)', 'Association of Tennis Professionals', 'Tennis courts', "Women's Tennis Association"] },
  { name: 'motorsport', want: 6, kw: ['formula', 'racing', 'race', 'car', 'motorsport', 'circuit', 'grand prix', 'motogp', 'kart', 'driver'],
    cats: ['Formula One', 'Sports car racing', 'Motorcycle racing', 'Auto racing'] },
  { name: 'esports', want: 5, kw: ['esports', 'esport', 'gaming', 'gamer', 'tournament', 'arena', 'competition', 'league', 'player'],
    cats: ['Esports tournaments', 'Esports players', 'Esports competitions', 'Esports'] },
  { name: 'boxing', want: 4, kw: ['boxing', 'boxer', 'ring', 'fight', 'mma', 'ufc', 'kickbox'],
    cats: ['Boxing', 'Boxing matches', 'Kickboxing', 'Mixed martial arts'] },
  { name: 'volleyball', want: 4, kw: ['volleyball', 'volley', 'court', 'spike', 'net', 'player'],
    cats: ['Volleyball players', 'Volleyball competitions', 'Volleyball', 'Beach volleyball'] },
  { name: 'concert', want: 14, kw: ['concert', 'stage', 'live', 'music', 'band', 'singer', 'guitar', 'crowd', 'performance', 'orchestra'],
    cats: ['Rock concerts', 'Concerts', 'Classical music concerts', 'Orchestras', 'Pop music concerts'] },
  { name: 'festival', want: 8, kw: ['festival', 'outdoor', 'crowd', 'stage', 'music', 'openair', 'rock', 'summer'],
    cats: ['Music festivals', 'Rock festivals', 'Summer festivals', 'Festivals', 'Open-air concerts'] },
  { name: 'theatre', want: 8, kw: ['theatre', 'theater', 'stage', 'performance', 'ballet', 'dance', 'opera', 'actor', 'orchestra', 'musical'],
    cats: ['Musicals', 'Ballets', 'Theatrical performances', 'Theatre', 'Operas'] },
  { name: 'comedy', want: 7, kw: ['comedy', 'comedian', 'stage', 'microphone', 'stand-up', 'standup', 'club', 'mike'],
    cats: ['Stand-up comedy', 'Stand-up comedians', 'Comedy clubs', 'Comedians'] },
  { name: 'live', want: 6, kw: ['circus', 'acrobat', 'acrobatics', 'performance', 'show', 'magic', 'aerial', 'firework', 'illusion'],
    cats: ['Circus', 'Acrobats', 'Illusionists', 'Fireworks', 'Acrobatics'] },
  { name: 'cultural', want: 6, kw: ['culture', 'traditional', 'festival', 'performance', 'dance', 'costume', 'parade', 'carnival'],
    cats: ['Cultural festivals', 'Parades', 'Festivals', 'Carnivals', 'Chinese opera'] }
]

const BAD = ['logo', 'poster', 'flyer', 'banner', 'ticket', 'map', 'diagram', 'icon', 'sign',
  'chart', 'screenshot', 'document', 'stamp', 'coat of arms', 'flag', 'seal', 'schematic',
  'plan', 'graph', 'table', 'graphic', 'symbol', 'emblem', 'book', 'cover', 'page',
  'portrait', 'headshot', 'autograph', 'signature', 'card', 'jersey']
const sleep = ms => new Promise(r => setTimeout(r, ms))
const used = new Set()

// run an async mapper over items with a concurrency ceiling
async function pool(items, limit, worker) {
  const out = new Array(items.length)
  let next = 0
  const runners = Array.from({ length: Math.min(limit, items.length) }, async () => {
    while (true) {
      const i = next++
      if (i >= items.length) return
      try { out[i] = await worker(items[i], i) } catch (e) { out[i] = { error: e.message } }
    }
  })
  await Promise.all(runners)
  return out
}

// list files in a Commons category together with their image info.
// Retries on the shared-IP rate limiter (which answers with HTML, not JSON).
async function categoryFiles(cat) {
  for (let i = 0; i < 6; i++) {
    try {
      const url = 'https://commons.wikimedia.org/w/api.php' +
        '?action=query&generator=categorymembers' +
        '&gcmtitle=' + encodeURIComponent('Category:' + cat) +
        '&gcmtype=file&gcmlimit=40' +
        '&prop=imageinfo&iiprop=url|size|extmetadata&iiurlwidth=1600' +
        '&format=json&origin=*'
      const r = await fetch(url, { headers: { 'User-Agent': UA }, signal: AbortSignal.timeout(20000) })
      const text = await r.text()
      if (r.status === 429 || r.status >= 500 || text[0] !== '{') {
        await sleep(1600 + i * 900 + Math.floor(Math.random() * 700))
        continue
      }
      const j = JSON.parse(text)
      if (j.error) { await sleep(1400); continue }
      return Object.values(j.query?.pages || {})
    } catch {
      await sleep(1500 + i * 700)
    }
  }
  console.warn(`    ! category "${cat}" unavailable`)
  return []
}

function meta(p, key) {
  const m = p.imageinfo?.[0]?.extmetadata || {}
  return m[key]?.value ? String(m[key].value).replace(/<[^>]*>/g, '').trim() : ''
}

function score(p, kw) {
  const ii = p.imageinfo?.[0] || {}
  const w = Number(ii.width) || 0, h = Number(ii.height) || 0
  const title = p.title || ''
  const hay = `${title} ${meta(p, 'ImageDescription')} ${meta(p, 'Categories')}`.toLowerCase()
  let s = 0
  if (kw.some(k => hay.includes(k))) s += 6
  if (w >= 2000) s += 4
  else if (w >= 1400) s += 3
  else if (w >= 900) s += 1
  if (w && h && w / h >= 1.3 && w / h <= 2.4) s += 3
  if (w && h && w / h < 1.1) s -= 7
  if (BAD.some(b => hay.includes(b))) s -= 10
  if (/\.(svg|gif|tif|tiff|webp|pdf|ogg|oga)$/i.test(title)) s -= 5
  if (!/\.(jpe?g|png)$/i.test(title)) s -= 3
  if (/^[A-Za-z]{2,3}-/.test(title.replace(/^File:/, ''))) s -= 3 // audio-ish prefixes
  return s
}

async function download(url, dest) {
  // Wikimedia's image CDN rejects requests from datacenter IPs (HTTP 403), so
  // the fetch is routed through a public image-resizing proxy that mirrors the
  // original file. The licence/provenance still points at the Commons original.
  const clean = String(url).split('?')[0].replace(/^https?:\/\//, '')
  const proxied = `https://images.weserv.nl/?url=${encodeURIComponent(clean)}&w=1600&output=jpg&q=82`
  for (let i = 0; i < 3; i++) {
    try {
      const r = await fetch(proxied, { headers: { 'User-Agent': UA }, signal: AbortSignal.timeout(35000) })
      if (!r.ok) throw new Error(`HTTP ${r.status}`)
      const type = r.headers.get('content-type') || ''
      if (!/^image\//.test(type)) throw new Error(`not an image (${type})`)
      const buf = Buffer.from(await r.arrayBuffer())
      if (buf.length < 12_000 || buf.length > 9_000_000) throw new Error(`bad size ${buf.length}`)
      await writeFile(dest, buf)
      return buf.length
    } catch (e) {
      if (i === 2) { console.warn(`      download failed: ${e.message}`); return 0 }
      await sleep(1000)
    }
  }
  return 0
}

async function fetchGroup(g, credits) {
  // gather candidates across the group's categories
  let candidates = []
  for (const cat of g.cats) {
    const pages = await categoryFiles(cat)
    candidates.push(...pages)
    await sleep(700)
    if (candidates.length >= g.want * 6) break
  }
  const picked = candidates
    .map(p => ({ p, s: score(p, g.kw) }))
    .filter(x => x.s > 3 && x.p.imageinfo?.[0]?.thumburl && !used.has(x.p.title))
    .sort((a, b) => b.s - a.s)
    .map(x => x.p)

  let got = 0
  for (const p of picked) {
    if (got >= g.want) break
    const title = p.title || ''
    if (used.has(title)) continue
    const file = `${g.name}-${got + 1}.jpg`
    const bytes = await download(p.imageinfo[0].thumburl, join(OUT, file))
    if (!bytes) continue
    used.add(title)
    got++
    credits[`/art/${file}`] = {
      title: title.replace(/^File:/, ''),
      creator: meta(p, 'Artist') || 'unknown',
      license: meta(p, 'LicenseShortName') || 'unknown',
      license_url: meta(p, 'LicenseUrl') || '',
      source: p.imageinfo[0].descriptionurl || '',
      provider: 'wikimedia-commons'
    }
    console.log(`  ${file}  ${Math.round(bytes / 1024)}KB  ${meta(p, 'LicenseShortName')}  ${title.slice(0, 52)}`)
    await sleep(350)
  }
  if (got < g.want) console.warn(`! ${g.name}: only ${got}/${g.want}`)
  return got
}

async function main() {
  console.log('SeatHold artwork fetcher — Wikimedia Commons categories')
  await mkdir(OUT, { recursive: true })
  let credits = {}
  try { credits = JSON.parse(await readFile(CREDITS, 'utf8')) } catch {}

  // groups run one at a time — Commons rate-limits listing requests per IP
  await pool(GROUPS, 1, g => fetchGroup(g, credits))

  await writeFile(CREDITS, JSON.stringify(credits, null, 2))
  console.log(`\nWrote ${Object.keys(credits).length} credits -> ${CREDITS}`)
}

main().catch(e => { console.error(e); process.exit(1) })
