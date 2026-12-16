// ---------------------------------------------------------------------------
// Venue layout engine.
//
// The backend only ever tells us: rows × cols of seats, each with an id, row,
// col, price and status. Everything here turns that flat grid into the *real
// geometry* of a venue — a bowled stadium, a fan-shaped theatre, festival
// grounds or a race circuit — while keeping a strict 1:1 mapping with the
// backend seats (same ids, same availability, nothing invented, nothing lost).
//
// The output is a "scene": a list of decorative primitives (pitch, stands,
// aisles, stage …) plus every seat with a position, rotation and depth scale.
// SeatMapView just draws it; it holds no geometry of its own.
// ---------------------------------------------------------------------------
import { venueInfo } from './eventMeta'

const D2R = Math.PI / 180
const R2D = 180 / Math.PI
const MARGIN = 64

/* ----------------------------------------------------------------------------
   Small helpers
---------------------------------------------------------------------------- */
function splitBlocks(n, nb) {
  const per = Math.max(1, Math.ceil(n / nb))
  const out = []
  for (let i = 1; i <= n; i += per) out.push({ from: i, to: Math.min(i + per - 1, n) })
  return out
}

function tierBounds(rows, t) {
  const b = [0]
  for (let i = 1; i <= t; i++) b.push(Math.ceil((rows * i) / t))
  return b
}

function tierIndexer(bounds, t) {
  return r => {
    for (let i = 0; i < t; i++) if (r > bounds[i] && r <= bounds[i + 1]) return i
    return t - 1
  }
}

const blockCount = cols => (cols >= 16 ? 3 : cols >= 8 ? 2 : 1)

// primitive constructors -----------------------------------------------------
const rect = (x, y, w, h, rx, cls) => ({ t: 'rect', x, y, w, h, rx: rx || 0, cls })
const ell = (cx, cy, rx, ry, cls) => ({ t: 'ellipse', cx, cy, rx, ry, cls })
const circ = (cx, cy, r, cls) => ({ t: 'circle', cx, cy, r, cls })
const line = (x1, y1, x2, y2, cls) => ({ t: 'line', x1, y1, x2, y2, cls })
const path = (d, cls, bb) => ({ t: 'path', d, cls, bb })
const text = (x, y, value, cls, o = {}) => ({ t: 'text', x, y, text: value, cls, size: o.size, rot: o.rot, anchor: o.anchor, baseline: o.baseline })

function primBBox(d, add) {
  if (d.t === 'rect') { add(d.x, d.y); add(d.x + d.w, d.y + d.h) }
  else if (d.t === 'ellipse') { add(d.cx - d.rx, d.cy - d.ry); add(d.cx + d.rx, d.cy + d.ry) }
  else if (d.t === 'circle') { add(d.cx - d.r, d.cy - d.r); add(d.cx + d.r, d.cy + d.r) }
  else if (d.t === 'line') { add(d.x1, d.y1); add(d.x2, d.y2) }
  else if (d.t === 'text') { add(d.x - 30, d.y - 12); add(d.x + 30, d.y + 12) }
  else if (d.t === 'path' && d.bb) { add(d.bb[0], d.bb[1]); add(d.bb[0] + d.bb[2], d.bb[1] + d.bb[3]) }
}

function shiftPrim(d, dx, dy) {
  const c = { ...d }
  if (c.t === 'rect') { c.x += dx; c.y += dy }
  else if (c.t === 'ellipse' || c.t === 'circle') { c.cx += dx; c.cy += dy }
  else if (c.t === 'line') { c.x1 += dx; c.y1 += dy; c.x2 += dx; c.y2 += dy }
  else if (c.t === 'text') { c.x += dx; c.y += dy }
  // paths carry absolute coordinates in their `d`; move them with a transform
  else if (c.t === 'path') { c.tx = dx; c.ty = dy }
  return c
}

/* ----------------------------------------------------------------------------
   Field / stage artwork (drawn inside the bowl or behind the seats)
---------------------------------------------------------------------------- */
function fieldArt(kind, hw, hh, out) {
  if (kind === 'pitch') {
    out.push(rect(-hw, -hh, hw * 2, hh * 2, 8, 'pitchGrass'))
    const stripes = 10
    for (let i = 0; i < stripes; i++) {
      if (i % 2) continue
      out.push(rect(-hw + (i * hw * 2) / stripes, -hh, (hw * 2) / stripes, hh * 2, 0, 'pitchStripe'))
    }
    const ix = hw * 0.93, iy = hh * 0.9
    out.push(rect(-ix, -iy, ix * 2, iy * 2, 4, 'fieldLine'))
    out.push(line(0, -iy, 0, iy, 'fieldLine'))
    out.push(circ(0, 0, Math.min(hh * 0.34, 30), 'fieldLine'))
    out.push(circ(0, 0, 2.6, 'fieldSpot'))
    // penalty areas + goals, top and bottom
    for (const dirY of [-1, 1]) {
      out.push(rect(-ix * 0.42, dirY < 0 ? -iy : iy - hh * 0.42, ix * 0.84, hh * 0.42, 0, 'fieldLine'))
      out.push(rect(-ix * 0.2, dirY < 0 ? -iy : iy - hh * 0.18, ix * 0.4, hh * 0.18, 0, 'fieldLine'))
      out.push(rect(-ix * 0.14, dirY < 0 ? -iy - 4 : iy - 2, ix * 0.28, 6, 2, 'goalMouth'))
    }
    return
  }
  if (kind === 'court-basket') {
    out.push(rect(-hw, -hh, hw * 2, hh * 2, 10, 'courtWood'))
    out.push(rect(-hw + 6, -hh + 6, hw * 2 - 12, hh * 2 - 12, 6, 'fieldLine'))
    out.push(line(0, -hh + 6, 0, hh - 6, 'fieldLine'))
    out.push(circ(0, 0, Math.min(hh * 0.42, 34), 'fieldLine'))
    for (const dirY of [-1, 1]) {
      const y0 = dirY < 0 ? -hh + 6 : hh - 6
      out.push(rect(-hw * 0.26, dirY < 0 ? y0 : y0 - hh * 0.52, hw * 0.52, hh * 0.52, 0, 'fieldLine'))
      out.push(circ(0, dirY < 0 ? y0 + hh * 0.34 : y0 - hh * 0.34, 12, 'fieldLine'))
      out.push(rect(-10, dirY < 0 ? y0 + 4 : y0 - 12, 20, 8, 2, 'hoopRim'))
    }
    return
  }
  if (kind === 'court-tennis') {
    out.push(rect(-hw, -hh, hw * 2, hh * 2, 8, 'courtGreen'))
    out.push(rect(-hw * 0.62, -hh * 0.92, hw * 1.24, hh * 1.84, 4, 'courtBlue'))
    out.push(rect(-hw * 0.62, -hh * 0.92, hw * 1.24, hh * 1.84, 4, 'fieldLine'))
    out.push(line(0, -hh * 0.92, 0, hh * 0.92, 'fieldLine'))
    out.push(rect(-2, -hh, 4, hh * 2, 'netBand'))
    for (const dirY of [-1, 1]) {
      out.push(line(-hw * 0.44, dirY * hh * 0.34, hw * 0.44, dirY * hh * 0.34, 'fieldLine'))
      out.push(line(-hw * 0.44, dirY * hh * 0.72, hw * 0.44, dirY * hh * 0.72, 'fieldLine'))
    }
    return
  }
  if (kind === 'court-volleyball') {
    out.push(rect(-hw, -hh, hw * 2, hh * 2, 8, 'courtBlue'))
    out.push(rect(-hw * 0.72, -hh * 0.82, hw * 1.44, hh * 1.64, 4, 'fieldLine'))
    out.push(rect(-2, -hh * 0.9, 4, hh * 1.8, 'netBand'))
    out.push(line(-hw * 0.72, -hh * 0.26, hw * 0.72, -hh * 0.26, 'fieldLine'))
    out.push(line(-hw * 0.72, hh * 0.26, hw * 0.72, hh * 0.26, 'fieldLine'))
    return
  }
  if (kind === 'stage-screen') {
    out.push(rect(-hw * 0.5, -hh * 0.2, hw, hh * 1.1, 8, 'stageBox'))
    out.push(rect(-hw * 0.94, -hh * 0.92, hw * 1.88, hh * 0.66, 8, 'screenPanel'))
    out.push(line(-hw * 0.9, -hh * 0.62, hw * 0.9, -hh * 0.62, 'fieldLine'))
    return
  }
  // court-generic / arena floor
  out.push(ell(0, 0, hw, hh, 'arenaFloor'))
  out.push(ell(0, 0, hw * 0.62, hh * 0.62, 'fieldLine'))
  out.push(ell(0, 0, hw * 0.34, hh * 0.34, 'fieldLine'))
}

/* ----------------------------------------------------------------------------
   Shape family A — the bowl (stadium / arena / court sports)
   Seats wrap a full ellipse around the field in tiered rings. Every (row,col)
   keeps its identity; rows become rings, columns become angles.
---------------------------------------------------------------------------- */
function buildBowl(kind, meta, seats, rows, cols) {
  const decor = []
  const out = []
  const T = Math.max(1, meta.tiers.length)
  const ay = 0.66            // vertical squash → the "from above, at an angle" look
  const dir = 32             // radial pitch between rows (seat depth ≈ 27 + gap)
  const TGA = 28             // extra gap between tiers, so tiers read as blocks
  const spacing = 30         // tangential pitch between neighbouring seats on a ring

  const bounds = tierBounds(rows, T)
  const tierOf = tierIndexer(bounds, T)
  const r0 = Math.max(104, (cols * spacing * 1.05) / (Math.PI * (1 + ay)))
  const ring = r => r0 + (r - 1) * dir + tierOf(r) * TGA
  const Rout = ring(rows)

  const nb = blockCount(cols)
  const blocks = splitBlocks(cols, nb)
  const gapA = cols >= 24 ? 0.2 : 0.16   // angular width of the aisle between blocks
  const total = Math.PI * 2 - gapA * nb
  const angMap = new Map()
  const gaps = []
  let a0 = -Math.PI / 2
  for (const b of blocks) {
    const len = b.to - b.from + 1
    const w = total * (len / cols)
    for (let c = b.from; c <= b.to; c++) angMap.set(c, a0 + w * ((c - b.from + 0.5) / len))
    a0 += w
    gaps.push({ a: a0 + gapA / 2 })
    a0 += gapA
  }

  const stagger = total / cols / 2
  for (const s of seats) {
    const th = (angMap.get(s.col) ?? 0) + (s.row % 2 ? stagger : 0)
    const R = ring(s.row)
    const x = Math.cos(th) * R
    const y = Math.sin(th) * R * ay
    const rot = th * R2D + 90
    const sector = ((Math.round((th + Math.PI / 2) / (Math.PI / 2)) % 4) + 4) % 4
    const ti = tierOf(s.row)
    const stand = meta.stands[sector]
    out.push({ ...s, x, y, rot, scale: 1 - (0.05 * ti) / Math.max(1, T - 1), tier: ti, stand,
      section: meta.tiers[ti], zoneKey: `b${sector}t${ti}`, zoneLabel: `${meta.tiers[ti]} · ${stand}` })
  }

  // bowl structure
  decor.push(ell(0, 0, Rout + 22, (Rout + 22) * ay, 'bowlMass'))
  decor.push(ell(0, 0, r0 - 26, (r0 - 26) * ay, 'bowlFloor'))
  for (let i = 1; i < T; i++) {
    const rb = ring(bounds[i] + 1) - dir * 0.55
    decor.push(ell(0, 0, rb, rb * ay, 'tierRing'))
  }
  // radial walkways at every aisle
  for (const g of gaps) {
    const r1 = r0 - dir * 0.3, r2 = Rout + dir * 0.3
    decor.push(line(Math.cos(g.a) * r1, Math.sin(g.a) * r1 * ay, Math.cos(g.a) * r2, Math.sin(g.a) * r2 * ay, 'aisle'))
  }

  // field
  const rf = r0 - 34
  const hw = rf * 0.707 * 0.94
  let hh = rf * ay * 0.707 * 0.94
  if (kind === 'basketball') hh *= 0.78
  if (kind === 'esports') hh *= 0.86
  fieldArt(meta.field, hw, hh, decor)

  // stand labels + entrances
  const oy = Rout * ay
  decor.push(text(0, -oy - 26, meta.stands[0], 'standLabel', { anchor: 'middle' }))
  decor.push(text(0, oy + 34, meta.stands[2], 'standLabel', { anchor: 'middle' }))
  decor.push(text(Rout + 30, 0, meta.stands[1], 'standLabel', { anchor: 'start', rot: 90 }))
  decor.push(text(-Rout - 30, 0, meta.stands[3], 'standLabel', { anchor: 'end', rot: -90 }))
  decor.push(rect(-34, oy - 4, 68, 16, 5, 'entrance'))
  decor.push(text(0, oy + 9, 'ENTRY', 'entranceLabel', { anchor: 'middle', size: 10 }))
  for (const sx of [-1, 1]) {
    decor.push(rect(sx * (Rout + 6) - 8, -34, 16, 68, 5, 'entrance'))
  }

  return { decor, seats: out }
}

/* ----------------------------------------------------------------------------
   Shape family B — the fan (theatre / concert / festival)
   A stage sits at the top; rows are concentric arcs sweeping down and out,
   every seat facing the stage. Rear tiers lift and fade for balcony depth.
---------------------------------------------------------------------------- */
function buildFan(kind, meta, seats, rows, cols) {
  const decor = []
  const out = []
  const T = Math.max(1, meta.tiers.length)
  const rowPitch = 32        // depth between rows (seat depth ≈ 27 + gap)
  const TGA = 28             // extra gap between tiers
  const isFestival = kind === 'festival'
  const gaDepth = meta.ga ? (isFestival ? 170 : 104) : 0
  const stageH = isFestival ? 108 : kind === 'concert' ? 72 : kind === 'comedy' ? 52 : 64
  const stageW = Math.max(240, cols * 24 * 0.84)
  const gaW = stageW * 0.98

  const bounds = tierBounds(rows, T)
  const tierOf = tierIndexer(bounds, T)
  const gapDeg = 4           // angular width of the aisle between column-blocks
  const nb = blockCount(cols)
  // The innermost arc is where seats are packed tightest. Size the hall so the
  // tangential gap between neighbours never drops below a comfortable minimum,
  // i.e. seats never touch — even for wide, densely-seated configurations.
  const SEAT_TANGENT = 30
  const arcHalf = 44         // spreadOf(0): the narrowest tier spread, in degrees
  const spanDeg = 2 * arcHalf - gapDeg * nb
  const r0 = Math.max(gaDepth + (kind === 'comedy' ? 72 : 100), (cols * SEAT_TANGENT) / (spanDeg * D2R))
  const ring = r => r0 + (r - 1) * rowPitch + tierOf(r) * TGA
  const Rout = ring(rows)
  const lift = ti => ti * 34
  const spreadOf = ti => Math.min(66, 44 + ti * 9)
  const friction = ti => 1 - (0.05 * ti) / Math.max(1, T - 1)

  const blocks = splitBlocks(cols, nb)

  for (const s of seats) {
    const ti = tierOf(s.row)
    const spread = spreadOf(ti)
    const totalDeg = 2 * spread - gapDeg * nb
    let a = -spread
    let ang = 0
    for (const b of blocks) {
      const len = b.to - b.from + 1
      const w = totalDeg * (len / cols)
      if (s.col >= b.from && s.col <= b.to) {
        ang = a + w * ((s.col - b.from + 0.5) / len)
        break
      }
      a += w + gapDeg
    }
    const R = ring(s.row)
    const x = Math.sin(ang * D2R) * R
    const y = Math.cos(ang * D2R) * R - lift(ti)
    out.push({ ...s, x, y, rot: 180 - ang, scale: friction(ti), tier: ti, stand: meta.tiers[ti],
      section: meta.tiers[ti], zoneKey: `t${ti}`, zoneLabel: meta.tiers[ti] })
  }

  // hall backdrop + stage
  const hallTop = -stageH - 38
  const hallBot = Rout + 78
  decor.push(rect(-stageW * 1.25, hallTop, stageW * 2.5, hallBot - hallTop, 40, 'hallFloor'))
  decor.push(rect(-stageW / 2, -stageH, stageW, stageH, 10, isFestival ? 'stageBig' : 'stageBox'))
  decor.push(rect(-stageW / 2, -stageH - 12, stageW, 12, 4, 'truss'))
  if (kind === 'concert' || isFestival) {
    decor.push(path(`M ${-stageW * 0.5} 0 L ${-stageW * 0.9} ${-stageH - 60} L ${stageW * 0.9} ${-stageH - 60} L ${stageW * 0.5} 0 Z`,
      'beam', [-stageW * 0.9, -stageH - 60, stageW * 1.8, stageH + 60]))
    for (const sx of [-1, 1]) {
      decor.push(rect(sx * (stageW / 2 - 26) - 16, -stageH + 12, 32, stageH * 0.62, 5, 'screenPanel'))
    }
  }
  decor.push(text(0, -stageH * 0.42, isFestival ? 'MAIN STAGE' : 'STAGE', 'stageLabel', { anchor: 'middle', size: isFestival ? 15 : 13 }))

  // general admission zone
  if (meta.ga) {
    decor.push(rect(-gaW / 2, 0, gaW, gaDepth, 8, 'gaZone'))
    decor.push(line(-gaW / 2, gaDepth * 0.5, gaW / 2, gaDepth * 0.5, 'fieldLine'))
    decor.push(text(0, gaDepth * 0.6, 'GENERAL ADMISSION', 'gaLabel', { anchor: 'middle', size: 12 }))
  }

  // tier separators (arcs) + side section bands
  for (let i = 1; i < T; i++) {
    const rb = ring(bounds[i] + 1) - rowPitch * 0.5
    const sp = spreadOf(i)
    const x1 = Math.sin(-sp * D2R) * rb, y1 = Math.cos(-sp * D2R) * rb - lift(i)
    const x2 = Math.sin(sp * D2R) * rb, y2 = Math.cos(sp * D2R) * rb - lift(i)
    decor.push(path(`M ${x1} ${y1} A ${rb} ${rb} 0 0 0 ${x2} ${y2}`, 'tierArc'))
  }
  for (let i = 0; i < T; i++) {
    const from = bounds[i] + 1, to = bounds[i + 1]
    if (from > to) continue
    const rb = (ring(from) + ring(to)) / 2
    const sp = spreadOf(i) + 5
    const x = Math.sin(sp * D2R) * rb, y = Math.cos(sp * D2R) * rb - lift(i)
    decor.push(text(x, y, meta.tiers[i], 'sectionBand', { anchor: 'start', rot: -sp }))
    const x2 = Math.sin(-sp * D2R) * rb, y2 = Math.cos(-sp * D2R) * rb - lift(i)
    decor.push(text(x2, y2, meta.tiers[i], 'sectionBand', { anchor: 'end', rot: sp }))
  }

  return { decor, seats: out }
}

/* ----------------------------------------------------------------------------
   Shape family C — the circuit (motorsport)
   A long sweeping track with grandstands stepping away from it.
---------------------------------------------------------------------------- */
function buildStraight(kind, meta, seats, rows, cols) {
  const decor = []
  const out = []
  const rowPitch = 30
  const C = { x: 0, y: 940 }        // circle centre, far below the scene
  const Rt = 760                     // track radius
  const A = 60                       // half sweep in degrees
  const nb = blockCount(cols)
  const blocks = splitBlocks(cols, nb)
  const gapDeg = 3
  const totalDeg = 2 * A - gapDeg * nb
  const bounds = tierBounds(rows, Math.max(1, meta.tiers.length))
  const tierOf = tierIndexer(bounds, Math.max(1, meta.tiers.length))

  // track path
  const pts = []
  for (let i = 0; i <= 40; i++) {
    const ang = (-A + (2 * A * i) / 40) * D2R
    pts.push(`${(C.x + Math.sin(ang) * Rt).toFixed(1)} ${(C.y - Math.cos(ang) * Rt).toFixed(1)}`)
  }
  const trackTop = C.y - Rt - rows * rowPitch - 40
  decor.push(path(`M ${pts.join(' L ')}`, 'trackOuter', [-Rt, trackTop, Rt * 2, Rt + 120]))
  decor.push(path(`M ${pts.join(' L ')}`, 'trackLine', [-Rt, trackTop, Rt * 2, Rt + 120]))
  const mk = (ang, off) => ({ x: C.x + Math.sin(ang * D2R) * (Rt + off), y: C.y - Math.cos(ang * D2R) * (Rt + off) })
  const sf = mk(0, 0)
  decor.push(line(sf.x - 26, sf.y - 10, sf.x + 26, sf.y - 10, 'finishLine'))

  // grandstand blocks
  for (let bi = 0; bi < blocks.length; bi++) {
    const b = blocks[bi]
    const midDeg = -A + (A * 2 * ((b.from + b.to) / 2 - 0.5)) / cols
    const p = mk(midDeg, 18)
    decor.push(text(p.x, p.y - 30, meta.stands[bi], 'standLabel', { anchor: 'middle', rot: midDeg }))
    decor.push(rect(p.x - 46, p.y + 6, 92, 14, 4, 'entrance'))
  }

  for (const s of seats) {
    const ti = tierOf(s.row)
    let a = -A
    let ang = 0
    for (const b of blocks) {
      const len = b.to - b.from + 1
      const w = totalDeg * (len / cols)
      if (s.col >= b.from && s.col <= b.to) { ang = a + w * ((s.col - b.from + 0.5) / len); break }
      a += w + gapDeg
    }
    const Rr = Rt + 30 + (s.row - 1) * rowPitch + ti * 18
    const x = C.x + Math.sin(ang * D2R) * Rr
    const y = C.y - Math.cos(ang * D2R) * Rr
    const bi = blocks.findIndex(b => s.col >= b.from && s.col <= b.to)
    out.push({ ...s, x, y, rot: ang, scale: 1 - (0.05 * ti) / Math.max(1, meta.tiers.length - 1),
      tier: ti, stand: meta.stands[bi] || meta.stands[0], section: meta.stands[bi] || meta.stands[0],
      zoneKey: `g${bi}`, zoneLabel: meta.stands[bi] || meta.stands[0] })
  }

  return { decor, seats: out }
}

/* ----------------------------------------------------------------------------
   Finalise: compute the bounding box, normalise to the origin, gather zones.
---------------------------------------------------------------------------- */
function finalise(kind, meta, scene) {
  let minX = Infinity, minY = Infinity, maxX = -Infinity, maxY = -Infinity
  const add = (x, y) => {
    if (x < minX) minX = x; if (y < minY) minY = y
    if (x > maxX) maxX = x; if (y > maxY) maxY = y
  }
  for (const s of scene.seats) { add(s.x - 15, s.y - 17); add(s.x + 15, s.y + 17) }
  for (const d of scene.decor) primBBox(d, add)

  const dx = MARGIN - minX
  const dy = MARGIN - minY
  const w = Math.round(maxX - minX + MARGIN * 2)
  const h = Math.round(maxY - minY + MARGIN * 2)

  const decor = scene.decor.map(d => shiftPrim(d, dx, dy))
  const seats = scene.seats.map(s => ({ ...s, x: s.x + dx, y: s.y + dy }))

  // zones → zoom targets
  const map = new Map()
  for (const s of seats) {
    const z = map.get(s.zoneKey) || { key: s.zoneKey, label: s.zoneLabel, tier: s.tier, minX: Infinity, minY: Infinity, maxX: -Infinity, maxY: -Infinity }
    z.minX = Math.min(z.minX, s.x - 16); z.maxX = Math.max(z.maxX, s.x + 16)
    z.minY = Math.min(z.minY, s.y - 18); z.maxY = Math.max(z.maxY, s.y + 18)
    map.set(s.zoneKey, z)
  }
  const zones = [...map.values()]
    .map(z => ({ key: z.key, label: z.label, tier: z.tier, x: z.minX, y: z.minY, w: z.maxX - z.minX, h: z.maxY - z.minY }))
    .sort((a, b) => (a.tier ?? 0) - (b.tier ?? 0) || a.label.localeCompare(b.label))

  return { kind, meta, w, h, decor, seats, zones }
}

/* ----------------------------------------------------------------------------
   Public entry point.
---------------------------------------------------------------------------- */
export function buildVenue(event, seats) {
  const list = Array.isArray(seats) ? seats.filter(s => s && s.row > 0 && s.col > 0) : []
  const meta = venueInfo(event)
  const rows = list.reduce((m, s) => Math.max(m, s.row), 0) || 1
  const cols = list.reduce((m, s) => Math.max(m, s.col), 0) || 1

  let scene
  if (!list.length) scene = { decor: [rect(0, 0, 240, 140, 12, 'hallFloor')], seats: [] }
  else if (meta.shape === 'straight') scene = buildStraight(meta.kind, meta, list, rows, cols)
  else if (meta.shape === 'fan') scene = buildFan(meta.kind, meta, list, rows, cols)
  else scene = buildBowl(meta.kind, meta, list, rows, cols)

  return finalise(meta.kind, meta, scene)
}
