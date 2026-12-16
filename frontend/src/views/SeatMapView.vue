<script setup>
import { ref, computed, onMounted, onUnmounted, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import api from '../api'
import MediaArt from '../components/MediaArt.vue'
import { categoryOf } from '../lib/eventMeta'
import { buildVenue } from '../lib/venueMap'
import { money, money0, fullWhen } from '../lib/format'

const route = useRoute()
const router = useRouter()
const id = route.params.id

const event = ref(null)
const seats = ref([])
const loadError = ref('')
const error = ref('')
const busy = ref(false)
const selected = ref([])
const hover = ref(null)

/* ---------- active hold + reservation countdown ----------
   Holding posts to the real /api/orders/hold endpoint (unchanged). Instead of
   jumping straight to checkout, we keep the buyer on the map and count the
   reservation down in the side panel, then continue on demand. The seats are
   locked for editing while a hold is live. */
const activeHold = ref(null)   // the order returned by the hold endpoint
const waitlistMessage = ref('')
const waitSeat = ref(null)
const now = ref(Date.now())
let ticker
onUnmounted(() => clearInterval(ticker))

const holdDeadline = computed(() =>
  activeHold.value ? new Date(String(activeHold.value.deadline).replace(/(\.\d{3})\d+/, '$1')).getTime() : 0)
const holdLeft = computed(() =>
  activeHold.value ? Math.max(0, Math.floor((holdDeadline.value - now.value) / 1000)) : 0)
const holdUrgent = computed(() => holdLeft.value <= 20)
const holdClock = computed(() =>
  `${String(Math.floor(holdLeft.value / 60)).padStart(2, '0')}:${String(holdLeft.value % 60).padStart(2, '0')}`)

/* ---------- the venue scene ----------
   The backend only gives a flat rows × cols grid. venueMap turns that into the
   real geometry of a stadium / arena / theatre / circuit, keeping a strict
   1:1 match with the backend seats (same ids, same availability). */
const scene = computed(() => buildVenue(event.value, seats.value))
const W = computed(() => scene.value.w || 480)
const H = computed(() => scene.value.h || 360)
const seatList = computed(() => scene.value.seats)
const decor = computed(() => scene.value.decor)
const zones = computed(() => scene.value.zones)
const venue = computed(() => scene.value.meta)

const cols = computed(() => seats.value.reduce((m, s) => Math.max(m, s.col), 1))
const rows = computed(() => seats.value.reduce((m, s) => Math.max(m, s.row), 1))

/* ---------- selection ---------- */
const MAX = 4 // matches seathold.order.max-seats-per-order
const isSel = s => selected.value.includes(s.id)
const toggle = s => {
  if (activeHold.value) return          // seats are locked while a reservation is live
  if (s.status !== 'AVAILABLE') return  // never allow picking a sold / reserved seat
  if (isSel(s)) { selected.value = selected.value.filter(x => x !== s.id); error.value = ''; return }
  if (selected.value.length >= MAX) { error.value = `You can hold up to ${MAX} seats in one order.`; return }
  selected.value = [...selected.value, s.id]
  error.value = ''
}
const chosen = computed(() => selected.value.map(sid => seats.value.find(s => s.id === sid)).filter(Boolean))
const total = computed(() => chosen.value.reduce((a, s) => a + Number(s.price), 0))
const availableCount = computed(() => seats.value.filter(s => s.status === 'AVAILABLE').length)
async function joinWaitlist(s) {
  try { await api.post('/api/waitlist',{eventId:Number(id),seatId:s.id}); waitlistMessage.value=`You’re in line for row ${s.row}, seat ${s.col}.`; waitSeat.value=null; }
  catch(e) { waitlistMessage.value=e.message }
}
const state = s => (s.status === 'AVAILABLE' ? 'available' : s.status === 'HELD' ? 'held' : 'sold')

/* seats grouped by section, then row — for the tidy side-panel summary */
const grouped = computed(() => {
  const bySection = new Map()
  for (const s of chosen.value) {
    const sec = s.section || 'Seats'
    if (!bySection.has(sec)) bySection.set(sec, new Map())
    const byRow = bySection.get(sec)
    if (!byRow.has(s.row)) byRow.set(s.row, [])
    byRow.get(s.row).push(s)
  }
  return [...bySection.entries()].map(([section, byRow]) => ({
    section,
    rows: [...byRow.entries()]
      .sort((a, b) => a[0] - b[0])
      .map(([row, list]) => ({ row, seats: list.slice().sort((a, b) => a.col - b.col) }))
  }))
})

async function load() {
  try {
    const [ev, list] = await Promise.all([
      api.get(`/api/events/${id}`),
      api.get(`/api/events/${id}/seats`)
    ])
    event.value = ev
    seats.value = list
    // drop any picks that are no longer free
    selected.value = selected.value.filter(sid => list.some(s => s.id === sid && s.status === 'AVAILABLE'))
    loadError.value = ''
  } catch (e) { loadError.value = e.message }
}
onMounted(() => {
  load()
  ticker = setInterval(() => { now.value = Date.now() }, 1000)
})

// the hold ran out on its own — clear it and refresh availability
watch(holdLeft, n => { if (activeHold.value && n === 0) expireHold() })
async function expireHold() {
  activeHold.value = null
  error.value = 'Your reservation expired — the seats have been released.'
  await load()
}

/* auto-pick n seats together, as close to the stage / centre as possible */
function best(n) {
  if (activeHold.value) return
  error.value = ''
  for (let r = 1; r <= rows.value; r++) {
    const rowSeats = seats.value.filter(s => s.row === r).sort((a, b) => a.col - b.col)
    const runs = []
    let start = -1
    for (let i = 0; i < rowSeats.length; i++) {
      const free = rowSeats[i].status === 'AVAILABLE'
      if (free && start === -1) start = i
      if ((!free || i === rowSeats.length - 1) && start !== -1) {
        const end = free ? i : i - 1
        if (end - start + 1 >= n) runs.push([start, end])
        start = -1
      }
    }
    if (runs.length) {
      runs.sort((a, b) =>
        Math.abs((a[0] + a[1]) / 2 - (cols.value - 1) / 2) - Math.abs((b[0] + b[1]) / 2 - (cols.value - 1) / 2))
      const [s, e] = runs[0]
      const from = Math.max(s, Math.min(e - n + 1, Math.floor((s + e - n + 1) / 2)))
      selected.value = rowSeats.slice(from, from + n).map(x => x.id)
      return
    }
  }
  error.value = `No ${n} seats together are free right now.`
}

async function hold() {
  busy.value = true
  error.value = ''
  try {
    // the hold/reserve call is unchanged
    const order = await api.post('/api/orders/hold', { eventId: Number(id), seatIds: [...selected.value] })
    activeHold.value = order
    now.value = Date.now()
  } catch (e) {
    error.value = e.message
    await load()
  } finally { busy.value = false }
}
function toCheckout() { if (activeHold.value) router.push(`/checkout/${activeHold.value.id}`) }

/* ---------- hover tooltip ---------- */
const wrap = ref(null)
function showTip(s, e) {
  const wr = wrap.value?.getBoundingClientRect()
  if (!wr) return
  let x, y
  if (e.clientX) { x = e.clientX - wr.left; y = e.clientY - wr.top }
  else {
    const r = e.currentTarget?.getBoundingClientRect?.()
    if (!r) return
    x = r.left + r.width / 2 - wr.left
    y = r.top - wr.top
  }
  hover.value = { stand: s.stand, section: s.section, row: s.row, col: s.col, price: money(s.price), x, y }
}
const hideTip = () => { hover.value = null }

/* ---------- zoom & pan ---------- */
const scale = ref(1)
const tx = ref(0)
const ty = ref(0)
const still = ref(false)
const viewStyle = computed(() => ({ transform: `translate(${tx.value}px, ${ty.value}px) scale(${scale.value})` }))
function zoomIn() { scale.value = Math.min(4, scale.value * 1.3) }
function zoomOut() {
  scale.value = Math.max(1, scale.value / 1.3)
  if (scale.value <= 1.001) { scale.value = 1; tx.value = 0; ty.value = 0; activeZone.value = null }
}
function resetZoom() { scale.value = 1; tx.value = 0; ty.value = 0; activeZone.value = null }

/* section spotlight — jump the camera into a stand / tier */
const activeZone = ref(null)
const viewLabel = computed(() => {
  const z = zones.value.find(z => z.key === activeZone.value)
  return z ? z.label : venue.value.label
})
function goZone(z) {
  activeZone.value = z.key
  const pad = 1.28
  const s = Math.min(3.6, Math.max(1.35, Math.min(W.value / (z.w * pad), H.value / (z.h * pad))))
  scale.value = s
  tx.value = W.value / 2 - (z.x + z.w / 2) * s
  ty.value = H.value / 2 - (z.y + z.h / 2) * s
}

let drag = null
let moved = false
function down(e) {
  moved = false
  if (scale.value <= 1) return
  drag = { x: e.clientX, y: e.clientY, tx: tx.value, ty: ty.value }
  still.value = true
  e.currentTarget.setPointerCapture?.(e.pointerId)
}
function move(e) {
  if (!drag) return
  const dx = e.clientX - drag.x
  const dy = e.clientY - drag.y
  if (Math.abs(dx) + Math.abs(dy) > 4) moved = true
  tx.value = drag.tx + dx
  ty.value = drag.ty + dy
}
function up(e) { drag = null; still.value = false; e.currentTarget.releasePointerCapture?.(e.pointerId) }
const pick = s => { if (moved) return; if (s.status !== 'AVAILABLE') { waitSeat.value=s; return } waitSeat.value=null; toggle(s) }

/* ---------- progressive detail ----------
   The overview stays calm: only the venue / stage / section labels from the
   scene. Seat numbers and row labels fade in only as the buyer zooms in, and
   never while the view still holds too many seats to read comfortably — then
   colour + tooltip carry the meaning instead. */
const NUM_BUDGET = 90    // show per-seat numbers only when ≤ this many are on screen
const ROW_BUDGET = 520   // show row labels only when ≤ this many are on screen

// how many seats currently sit inside the visible viewport (recomputed per frame)
const seatsInView = computed(() => {
  const s = scale.value || 1
  const x0 = -tx.value / s, x1 = (W.value - tx.value) / s
  const y0 = -ty.value / s, y1 = (H.value - ty.value) / s
  let n = 0
  for (const seat of seatList.value) {
    if (seat.x >= x0 && seat.x <= x1 && seat.y >= y0 && seat.y <= y1) n++
  }
  return n
})

// 0 = overview (venue labels only) · 1 = row labels · 2 = row labels + seat numbers
const detail = computed(() => {
  if (scale.value < 1.4) return 0
  if (seatsInView.value > ROW_BUDGET) return 0   // too many seats on screen — colour + tooltip only
  if (scale.value >= 1.8 && seatsInView.value <= NUM_BUDGET) return 2
  return 1
})
const rowLabelsOn = computed(() => detail.value >= 1)
const seatNumbersOn = computed(() => detail.value >= 2)

/* one row label per (zone, row), anchored at the row's left-most seat */
const rowLabels = computed(() => {
  const best = new Map()
  for (const s of seatList.value) {
    if (activeZone.value && s.zoneKey !== activeZone.value) continue
    const k = s.zoneKey + '|' + s.row
    const prev = best.get(k)
    if (!prev || s.x < prev.x) best.set(k, { x: s.x, y: s.y, row: s.row })
  }
  return [...best.values()]
})

const isDim = s => activeZone.value && s.zoneKey !== activeZone.value

// a light sweep that animates across the map once the scene is ready
const ready = ref(false)
watch(() => seatList.value.length, n => { if (n) setTimeout(() => { ready.value = true }, 30) }, { immediate: true })
</script>

<template>
  <router-link class="back" :to="`/event/${id}`">← Event details</router-link>

  <p v-if="loadError" class="error" role="alert">{{ loadError }}</p>
  <p v-else-if="!event" class="muted">Loading the venue…</p>

  <template v-else>
    <header class="head">
      <div class="poster">
        <MediaArt :event="event" size="landscape_4_3" />
      </div>
      <div class="headmain">
        <p class="kicker">{{ categoryOf(event).label }} · {{ event.venue }}</p>
        <h1>{{ event.name }}</h1>
        <p class="muted">{{ fullWhen(event.startTime) }} · {{ venue.label }} · from {{ money0(event.price) }}</p>
      </div>
      <div class="avail" :class="{ tight: availableCount < 20 }">
        <strong>{{ availableCount }}</strong>
        <span>available</span>
      </div>
    </header>

    <div class="layout">
      <div class="stagewrap" ref="wrap">
        <div class="mapbar">
          <span class="viewlbl">
            <span class="pin" aria-hidden="true"></span>{{ viewLabel }}
          </span>
          <div class="map-controls">
            <nav v-if="zones.length > 1" class="map-zones" aria-label="Venue sections">
              <button class="chip zone" :class="{ on: !activeZone }" type="button" @click="resetZoom">All</button>
              <button v-for="z in zones" :key="z.key" class="chip zone" :class="{ on: activeZone === z.key }" type="button" @click="goZone(z)">{{ z.label }}</button>
            </nav>
            <button v-else-if="activeZone" class="backvenue" type="button" @click="resetZoom">↺ Full venue</button>
            <div class="zoom" role="group" aria-label="Map zoom controls">
              <button class="zbtn" type="button" :disabled="scale >= 4" aria-label="Zoom in" @click="zoomIn">+</button>
              <button class="zbtn" type="button" :disabled="scale <= 1" aria-label="Zoom out" @click="zoomOut">−</button>
              <button class="zbtn" type="button" :disabled="scale <= 1" aria-label="Reset zoom" @click="resetZoom">⤾</button>
            </div>
          </div>
        </div>

        <svg class="hall" :class="{ zoomed: scale > 1, ready }" :viewBox="`0 0 ${W} ${H}`" role="img"
             :aria-label="`${venue.label} seat map for ${event.name}`">
          <defs>
            <!-- seat silhouette: backrest + base, lit from above, drop shadow.
                 The body uses `currentColor` so the seat colour can transition
                 smoothly between the available / selected / held / sold states. -->
            <g id="seatShape">
              <ellipse cx="0" cy="10.6" rx="11" ry="3.7" fill="rgba(0,0,0,.42)" />
              <path class="pad" d="M -8.6 -0.6 L 8.6 -0.6 Q 11.2 -0.6 11.2 2 L 11.2 6.2 Q 11.2 9 8.4 9 L -8.4 9 Q -11.2 9 -11.2 6.2 L -11.2 2 Q -11.2 -0.6 -8.6 -0.6 Z" fill="currentColor" stroke="var(--sk)" stroke-width="1" />
              <path class="back" d="M -8.5 -12.6 L 8.5 -12.6 Q 10.2 -12.6 10.2 -10.8 L 10.2 -2.4 Q 10.2 -1.2 9 -1.2 L -9 -1.2 Q -10.2 -1.2 -10.2 -2.4 L -10.2 -10.8 Q -10.2 -12.6 -8.5 -12.6 Z" fill="currentColor" stroke="var(--sk)" stroke-width="1" />
              <path class="gloss" d="M -8.5 -12.6 L 8.5 -12.6 Q 10.2 -12.6 10.2 -10.8 L 10.2 -2.4 Q 10.2 -1.2 9 -1.2 L -9 -1.2 Q -10.2 -1.2 -10.2 -2.4 L -10.2 -10.8 Q -10.2 -12.6 -8.5 -12.6 Z" fill="url(#seatGloss)" opacity=".55" />
              <path class="rim" d="M -8 7.3 H 8" stroke="var(--hi)" stroke-width="1.3" opacity=".5" fill="none" />
            </g>

            <!-- pitch / court -->
            <linearGradient id="pitchGrad" x1="0" y1="0" x2="0" y2="1">
              <stop offset="0%" stop-color="#2f8f63" />
              <stop offset="100%" stop-color="#0f4a34" />
            </linearGradient>
            <linearGradient id="courtWoodGrad" x1="0" y1="0" x2="0" y2="1">
              <stop offset="0%" stop-color="#d8a35a" />
              <stop offset="100%" stop-color="#a86f2c" />
            </linearGradient>
            <linearGradient id="courtBlueGrad" x1="0" y1="0" x2="0" y2="1">
              <stop offset="0%" stop-color="#1c6ea3" />
              <stop offset="100%" stop-color="#0d3f66" />
            </linearGradient>
            <linearGradient id="stageGrad" x1="0" y1="0" x2="0" y2="1">
              <stop offset="0%" stop-color="#ff8b69" />
              <stop offset="100%" stop-color="#7c161f" />
            </linearGradient>
            <linearGradient id="bowlMassGrad" x1="0" y1="0" x2="0" y2="1">
              <stop offset="0%" stop-color="#2c1114" />
              <stop offset="100%" stop-color="#150708" />
            </linearGradient>
            <linearGradient id="hallGrad" x1="0" y1="0" x2="0" y2="1">
              <stop offset="0%" stop-color="#251015" />
              <stop offset="100%" stop-color="#120609" />
            </linearGradient>
            <linearGradient id="seatGloss" x1="0" y1="0" x2="0" y2="1">
              <stop offset="0%" stop-color="#ffffff" stop-opacity=".55" />
              <stop offset="55%" stop-color="#ffffff" stop-opacity="0" />
            </linearGradient>
            <radialGradient id="fieldGlow" cx="50%" cy="50%" r="60%">
              <stop offset="0%" stop-color="#ff6b4a" stop-opacity=".22" />
              <stop offset="100%" stop-color="#ff6b4a" stop-opacity="0" />
            </radialGradient>
          </defs>

          <ellipse class="fieldglow" :cx="W / 2" :cy="H * 0.46" :rx="W * 0.5" :ry="H * 0.42" fill="url(#fieldGlow)" />

          <g class="view" :class="{ still }" :style="viewStyle"
             @pointerdown="down" @pointermove="move" @pointerup="up" @pointerleave="up">
            <!-- venue structure, field, aisles, labels -->
            <template v-for="(d, i) in decor" :key="'d' + i">
              <rect v-if="d.t === 'rect'" :class="d.cls" :x="d.x" :y="d.y" :width="d.w" :height="d.h" :rx="d.rx" />
              <ellipse v-else-if="d.t === 'ellipse'" :class="d.cls" :cx="d.cx" :cy="d.cy" :rx="d.rx" :ry="d.ry" />
              <circle v-else-if="d.t === 'circle'" :class="d.cls" :cx="d.cx" :cy="d.cy" :r="d.r" />
              <line v-else-if="d.t === 'line'" :class="d.cls" :x1="d.x1" :y1="d.y1" :x2="d.x2" :y2="d.y2" />
              <path v-else-if="d.t === 'path'" :class="d.cls" :d="d.d"
                    :transform="d.tx ? `translate(${d.tx} ${d.ty})` : undefined" />
              <text v-else-if="d.t === 'text'" :class="d.cls" :x="d.x" :y="d.y"
                    :font-size="d.size || 12" :text-anchor="d.anchor || 'middle'"
                    :transform="d.rot ? `rotate(${d.rot} ${d.x} ${d.y})` : undefined">{{ d.text }}</text>
            </template>

            <!-- row labels — appear only at the detail zoom levels -->
            <g v-if="rowLabelsOn" class="rowlabels" aria-hidden="true">
              <text v-for="rl in rowLabels" :key="`${rl.x},${rl.y}`" class="rowlab"
                    :x="rl.x - 17" :y="rl.y" dominant-baseline="central">R{{ rl.row }}</text>
            </g>

            <!-- individual seats -->
            <g v-for="s in seatList" :key="s.id" class="seat" :class="[state(s), { selected: isSel(s), dim: isDim(s), 'wait-target': waitSeat?.id===s.id }]"
               :transform="`translate(${s.x} ${s.y})`"
               tabindex="0" role="button" :aria-pressed="isSel(s)"
               :aria-label="`${s.stand}, ${s.section}, R${s.row}, seat ${s.col} — ${s.status.toLowerCase()}`"
               @click="pick(s)" @keydown.enter.prevent="pick(s)" @keydown.space.prevent="pick(s)"
               @mouseenter="showTip(s, $event)" @mouseleave="hideTip"
               @focus="showTip(s, $event)" @blur="hideTip()">
              <circle v-if="isSel(s)" class="halo" r="16" />
              <g class="body" :style="{ '--rot': s.rot + 'deg', '--sc': s.scale }">
                <use href="#seatShape" />
              </g>
              <path v-if="s.status === 'SOLD'" class="sx" d="M-4.5 -1 4.5 8 M4.5 -1 -4.5 8" />
              <text v-else-if="isSel(s)" class="pickn">{{ selected.indexOf(s.id) + 1 }}</text>
              <text v-else-if="seatNumbersOn" class="num">{{ s.col }}</text>
            </g>
          </g>
        </svg>

        <transition name="tipfade">
          <div v-if="hover" class="tip" :style="{ left: hover.x + 'px', top: hover.y + 'px' }">
            <strong>{{ hover.stand }} · {{ hover.section }}</strong>
            <span>Row {{ hover.row }}, seat {{ hover.col }} · ${{ hover.price }}</span>
          </div>
        </transition>
      </div>

      <aside class="panel">
        <div class="card">
          <h2>Your seats</h2>
          <p v-if="waitlistMessage" class="small" role="status">{{waitlistMessage}} <router-link to="/waitlist">View waitlists</router-link></p>

          <!-- active reservation: countdown replaces the picker -->
          <div v-if="activeHold" class="hold" :class="{ urgent: holdUrgent }">
            <p class="holdlbl">Seats reserved · time left</p>
            <p class="holdclock" role="timer">{{ holdClock }}</p>
            <ul class="holdseats">
              <li v-for="s in chosen" :key="s.id">
                <span class="holdseat">{{ s.section }} · R{{ s.row }} · seat {{ s.col }}</span>
                <span class="cost">${{ money(s.price) }}</span>
              </li>
            </ul>
            <div class="sumline">
              <span>Total</span>
              <strong class="totalnum">{{ money(total) }}</strong>
            </div>
            <button class="wide" type="button" @click="toCheckout">Continue to checkout →</button>
            <p class="small muted foot">Your seats are locked until the timer runs out.</p>
          </div>

          <template v-else>
            <div class="stepper">
              <div class="countwrap">
                <span class="count">{{ selected.length }}</span>
                <span class="muted small">of {{ MAX }} selected</span>
              </div>
              <div class="chips">
                <button class="chip" type="button" @click="best(2)">2 in a row</button>
                <button class="chip" type="button" @click="best(4)">4 in a row</button>
              </div>
            </div>

            <div v-if="grouped.length" class="groups">
              <div v-for="g in grouped" :key="g.section" class="group">
                <p class="grouptitle">{{ g.section }}</p>
                <div v-for="r in g.rows" :key="r.row" class="row">
                  <span class="rowtag">Row {{ r.row }}</span>
                  <ul class="seatnums">
                    <li v-for="s in r.seats" :key="s.id">
                      <button class="seatpill" type="button" :aria-label="`Remove ${g.section} row ${r.row} seat ${s.col}`" @click="toggle(s)">
                        <span class="pillnum">{{ s.col }}</span>
                        <span class="pillprice">${{ money(s.price) }}</span>
                        <span class="pillx" aria-hidden="true">×</span>
                      </button>
                    </li>
                  </ul>
                </div>
              </div>
            </div>
            <p v-else class="muted small">No seats picked yet — tap the map, or grab a matching group automatically.</p>

            <p v-if="error" class="error" role="alert">{{ error }}</p>

            <div class="sumline">
              <span>Total</span>
              <strong class="totalnum" :key="total">{{ money(total) }}</strong>
            </div>
            <button class="wide" :disabled="!selected.length || busy" @click="hold">
              {{ busy ? 'Holding…' : selected.length ? `Hold ${selected.length} seats` : 'Hold seats' }}
            </button>
            <p class="small muted foot">We keep your seats for three minutes once you continue. Max {{ MAX }} per order.</p>
          </template>
          <p class="sr-only" aria-live="polite">{{ activeHold ? 'Seats reserved' : `${selected.length} seats selected` }}</p>
        </div>

        <section class="card waitlist-panel" aria-labelledby="waitlist-title">
          <div class="waitlist-heading"><div><p class="waitlist-eyebrow">LOOKING FOR ANOTHER SEAT?</p><h2 id="waitlist-title">Waitlist</h2></div><router-link class="waitlist-manage" to="/waitlist">My queues ↗</router-link></div>
          <p class="waitlist-copy">Tap a held or sold seat on the map to join its queue.</p>
          <div class="seat-availability"><span><i class="status-dot free"/> {{availableCount}} available</span><span><i class="status-dot busy"/> {{seats.length-availableCount}} unavailable</span></div>
          <div v-if="waitSeat" class="wait-selection"><div><span class="wait-status" :class="waitSeat.status.toLowerCase()">{{waitSeat.status==='HELD'?'Held':'Sold'}}</span><strong> Row {{waitSeat.row}} · Seat {{waitSeat.col}}</strong><span class="wait-price">{{money(waitSeat.price)}}</span></div><button type="button" class="join-button" @click="joinWaitlist(waitSeat)">Join this queue</button></div>
          <p v-else class="waitlist-none">Select an unavailable seat to see its queue option.</p>
        </section>

        <div class="card">
          <h2>Legend</h2>
          <ul class="legend">
            <li><span class="sw a"></span> Available</li>
            <li><span class="sw s"></span> Selected</li>
            <li><span class="sw h"></span> Held by others</li>
            <li><span class="sw x"></span> Sold</li>
          </ul>
          <p class="small muted foot">Hover a seat for details · drag to pan when zoomed · pick a section to fly in. Seat numbers appear as you zoom in.</p>
        </div>
      </aside>
    </div>
  </template>
</template>

<style scoped>
/* ---------- header ---------- */
.head { display: flex; align-items: center; gap: 18px; margin-bottom: 20px; }
.poster { flex: none; width: 118px; border-radius: var(--r-md); overflow: hidden; border: 1px solid var(--line); box-shadow: var(--sh-1); }
.poster :deep(.media) { aspect-ratio: 16 / 10; }
.headmain { min-width: 0; }
.kicker { margin: 0 0 6px; color: var(--gold-soft); font-weight: 700; letter-spacing: .1em; text-transform: uppercase; font-size: .76rem; }
.head h1 { margin: 0 0 6px; font-size: clamp(1.4rem, 2.6vw, 1.85rem); }
.headmain p { margin: 0; }
.avail {
  margin-left: auto; flex: none; display: flex; flex-direction: column; align-items: center; min-width: 104px;
  padding: 14px 22px; border-radius: var(--r-md);
  background: var(--glass); border: 1px solid var(--glass-brd);
}
.avail strong { font-family: var(--font-display); font-size: 1.9rem; line-height: 1; color: var(--ok); }
.avail.tight strong { color: var(--held); }
.avail span { font-size: .7rem; text-transform: uppercase; letter-spacing: .1em; color: var(--muted); }

/* the panel sits BESIDE the map — it never floats over it */
.layout { display: grid; grid-template-columns: minmax(0, 1fr) 340px; gap: 24px; align-items: start; }

/* ---------- the venue ---------- */
.stagewrap { position: relative; }
.mapbar {
  display: flex; align-items: center; justify-content: space-between; gap: 12px; margin-bottom: 12px;
  min-height: 42px; padding: 5px 7px 5px 12px; border:1px solid var(--line-soft); border-radius:var(--r-md); background:rgba(15,5,7,.62);
}
.map-controls{display:flex;align-items:center;justify-content:flex-end;gap:8px;min-width:0;max-width:78%}
.map-zones{display:flex;align-items:center;gap:6px;min-width:0;overflow-x:auto;scrollbar-width:thin;padding:2px}
.map-zones .chip.zone{flex:none;min-height:32px;padding:0 10px;font-size:.73rem}
.viewlbl { display: inline-flex; align-items: center; gap: 8px; font-size: .78rem; font-weight: 700;
  letter-spacing: .14em; text-transform: uppercase; color: var(--muted); }
.viewlbl .pin { width: 8px; height: 8px; border-radius: 50%; background: var(--accent); box-shadow: 0 0 0 4px rgba(255, 107, 74, .18); }
.backvenue { min-height: 34px; padding: 0 14px; font-size: .82rem; font-weight: 700;
  background: var(--glass); border: 1px solid var(--glass-brd); color: var(--ink-2); border-radius: var(--r-pill); box-shadow: none; }
.backvenue:hover:not(:disabled) { background: var(--glass-2); border-color: rgba(255,255,255,.3); color: var(--ink); transform: none; filter: none; box-shadow: none; }

.hall {
  display: block; width: 100%; height: auto;
  border: 1px solid var(--line); border-radius: var(--r-lg);
  user-select: none; overflow: hidden;
  background:
    radial-gradient(ellipse 62% 46% at 50% 4%, rgba(255, 107, 74, .14), transparent 72%),
    linear-gradient(180deg, #1f0c11, #100608);
  box-shadow: var(--sh-2), inset 0 0 120px -20px rgba(0, 0, 0, .9);
  touch-action: pan-y pinch-zoom;
}
.hall.zoomed { touch-action: none; cursor: grab; }
.hall.zoomed:active { cursor: grabbing; }
/* smooth zoom / pan / section-to-section camera moves */
.view { transform-origin: 0 0; transition: transform .58s var(--ease); }
.view.still { transition: none; } /* while dragging, follow the pointer exactly */
.fieldglow { pointer-events: none; }

/* ---- venue structure ---- */
.bowlMass { fill: url(#bowlMassGrad); stroke: rgba(255, 255, 255, .05); stroke-width: 1.4; }
.bowlFloor { fill: #0c0406; stroke: rgba(255, 255, 255, .04); stroke-width: 1; }
/* tier separators + aisles: subtle, but clearly legible so stands read as blocks */
.tierRing { fill: none; stroke: rgba(255, 255, 255, .16); stroke-width: 2.4; stroke-dasharray: 3 8; }
.hallFloor { fill: url(#hallGrad); stroke: rgba(255, 255, 255, .05); stroke-width: 1.4; }
.aisle { stroke: rgba(255, 255, 255, .16); stroke-width: 2.4; stroke-dasharray: 2 7; stroke-linecap: round; }
.entrance { fill: rgba(255, 200, 120, .16); stroke: rgba(255, 200, 120, .4); stroke-width: 1; }
.entranceLabel { fill: rgba(255, 200, 120, .7); font-weight: 700; letter-spacing: .18em; }
.standLabel { fill: rgba(255, 255, 255, .5); font-weight: 800; letter-spacing: .22em; text-transform: uppercase; font-size: 13px; }
.sectionBand { fill: rgba(255, 255, 255, .4); font-weight: 700; letter-spacing: .16em; text-transform: uppercase; font-size: 11px; }
.tierArc { fill: none; stroke: rgba(255, 255, 255, .2); stroke-width: 2; stroke-dasharray: 4 8; }

/* ---- fields ---- */
.pitchGrass { fill: url(#pitchGrad); stroke: rgba(255, 255, 255, .12); stroke-width: 1.2; }
.pitchStripe { fill: rgba(255, 255, 255, .045); }
.courtWood { fill: url(#courtWoodGrad); stroke: rgba(255, 255, 255, .18); stroke-width: 1.2; }
.courtGreen { fill: #1d6b45; stroke: rgba(255, 255, 255, .12); stroke-width: 1; }
.courtBlue { fill: url(#courtBlueGrad); }
.hoopRim { fill: #ff8b69; }
.netBand { fill: rgba(255, 255, 255, .55); }
.arenaFloor { fill: #2a1116; stroke: rgba(255, 255, 255, .08); stroke-width: 1; }
.fieldLine { fill: none; stroke: rgba(255, 255, 255, .5); stroke-width: 1.6; }
.fieldSpot { fill: rgba(255, 255, 255, .7); }
.goalMouth { fill: rgba(255, 255, 255, .85); }

/* ---- stage ---- */
.stageBox { fill: url(#stageGrad); stroke: var(--accent); stroke-width: 1.4; filter: drop-shadow(0 0 18px rgba(255, 107, 74, .5)); }
.stageBig { fill: url(#stageGrad); stroke: var(--accent); stroke-width: 1.6; filter: drop-shadow(0 0 26px rgba(255, 107, 74, .6)); }
.truss { fill: #3a1b21; }
.beam { fill: rgba(255, 139, 105, .1); }
.screenPanel { fill: #1a2027; stroke: rgba(120, 190, 255, .35); stroke-width: 1; }
.stageLabel { fill: #fff; font-family: var(--font-display); font-weight: 700; letter-spacing: .34em; text-transform: uppercase; }
.gaZone { fill: rgba(255, 255, 255, .05); stroke: rgba(255, 255, 255, .12); stroke-width: 1; stroke-dasharray: 5 7; }
.gaLabel { fill: rgba(255, 255, 255, .55); font-weight: 700; letter-spacing: .24em; }

/* ---- circuit ---- */
.trackOuter { fill: none; stroke: #2b2b2f; stroke-width: 30; stroke-linecap: round; }
.trackLine { fill: none; stroke: #d8d8de; stroke-width: 2; stroke-dasharray: 8 10; }
.finishLine { stroke: #fff; stroke-width: 3; }

/* ---- seats: a restrained palette — no flashing, theme-consistent ---- */
.seat { color: #d9c6bd; --sk: #2a1013; --hi: #ffffff; cursor: pointer; outline: none;
  transition: color var(--t), opacity var(--t); }
.seat .body { transform-box: fill-box; transform-origin: 50% 50%;
  transform: rotate(var(--rot)) scale(var(--sc));
  transition: transform var(--t), opacity var(--t); }
.seat.dim { opacity: .26; }
.hall.ready .seat { animation: seatIn .42s var(--ease); }

.seat.available:hover .body, .seat.available:focus-visible .body {
  transform: rotate(var(--rot)) scale(calc(var(--sc) * 1.16));
}
.seat.available:hover, .seat.available:focus-visible { color: #f3ebe8; --sk: var(--accent-hi); }

.seat.selected { color: var(--accent); --sk: var(--gold-soft); }
.seat.selected .body { transform: rotate(var(--rot)) scale(calc(var(--sc) * 1.06)); }
.seat.selected .halo {
  fill: none; stroke: var(--gold-soft); stroke-width: 1.6; opacity: .8;
  transform-box: fill-box; transform-origin: 50% 50%;
  transition: opacity var(--t), transform var(--t);
}
.seat.held { color: var(--held); --sk: #8a6a1e; cursor: not-allowed; }
.seat.sold { color: #3d262b; --sk: #241114; cursor: not-allowed; opacity: .78; }
.seat .num { fill: rgba(28, 10, 12, .68); font-size: 8.5px; font-weight: 700; text-anchor: middle; dominant-baseline: central; pointer-events: none; }
.seat.selected .pickn { fill: var(--accent-ink); font-size: 11px; font-weight: 800; text-anchor: middle; dominant-baseline: central; pointer-events: none; }
.seat .sx { stroke: #a47a80; stroke-width: 1.6; fill: none; pointer-events: none; }

/* row labels — small and low-contrast so they sit under the seats, not over them */
.rowlabels { pointer-events: none; }
.rowlab { fill: rgba(255, 255, 255, .42); font-size: 10px; font-weight: 700; letter-spacing: .03em; text-anchor: middle; }

@keyframes seatIn { from { opacity: 0; } to { opacity: 1; } }

.zoom { display:flex;align-items:center;gap:4px;flex:none;padding:3px;border:1px solid var(--line-soft);border-radius:11px;background:rgba(10,4,5,.88); }
.zbtn {
  width: 32px; min-height: 32px; padding: 0; font-size: 1.1rem;
  background: rgba(12, 4, 6, .78); color: var(--ink);
  border: 1px solid var(--line); border-radius: var(--r-sm); box-shadow: var(--sh-2); backdrop-filter: blur(8px);
}
.zbtn:not(:disabled):hover { background: #4a1c23; border-color: var(--ink); transform: none; box-shadow: var(--sh-2); filter: none; }

.tip {
  position: absolute; z-index: 6; pointer-events: none; transform: translate(-50%, calc(-100% - 16px));
  display: flex; flex-direction: column; align-items: center;
  background: var(--ink); color: #1c0709; padding: 6px 11px; border-radius: 8px;
  font-size: .8rem; font-weight: 600; white-space: nowrap; box-shadow: var(--sh-3); text-align: center;
}
.tip strong { font-weight: 800; font-size: .7rem; letter-spacing: .07em; text-transform: uppercase; color: #7a4a12; }
.tipfade-enter-active, .tipfade-leave-active { transition: opacity var(--t-fast), transform var(--t-fast); }
.tipfade-enter-from, .tipfade-leave-to { opacity: 0; }

/* ---------- side panel ---------- */
.panel { display: flex; flex-direction: column; gap: 16px; position: sticky; top: 88px; }
.card { background: linear-gradient(180deg, var(--surface), #170a0d); border: 1px solid var(--line); border-radius: var(--r-lg); padding: 18px 20px; box-shadow: var(--sh-2); }
.card h2 { font-size: 1.35rem; margin: 0 0 12px; }
.waitlist-panel { padding: 17px; min-width: 0; }
.waitlist-heading { display:flex; align-items:center; justify-content:space-between; gap:12px; }
.waitlist-heading h2 { margin:2px 0 0; font:600 1.18rem/1.2 var(--font-display); }
.waitlist-eyebrow { margin:0; color:var(--gold-soft); font-size:.62rem; font-weight:800; letter-spacing:.13em; }
.waitlist-count { display:grid; place-items:center; width:30px; height:30px; border-radius:50%; background:var(--glass); color:var(--ink-2); font-size:.78rem; font-weight:700; }
.waitlist-copy { margin:10px 0 12px; color:var(--muted); font-size:.8rem; line-height:1.45; }
.seat-availability { display:flex; flex-wrap:wrap; gap:8px 14px; padding:9px 0; border-top:1px solid var(--line-soft); border-bottom:1px solid var(--line-soft); color:var(--muted); font-size:.7rem; }
.seat-availability span { display:inline-flex; align-items:center; gap:6px; }
.status-dot { width:7px; height:7px; border-radius:50%; }.status-dot.free{background:var(--ok)}.status-dot.busy{background:var(--held)}
.wait-selection{display:grid;gap:10px;margin-top:12px;padding:11px;border:1px solid rgba(255,180,166,.18);border-radius:12px;background:rgba(255,180,166,.045)}.wait-selection>div{display:flex;align-items:center;gap:7px;flex-wrap:wrap;font-size:.76rem}.wait-selection strong{font-weight:700;color:var(--ink-2)}.wait-price{margin-left:auto;color:var(--muted);font-variant-numeric:tabular-nums}.waitlist-manage{color:var(--link);font-size:.72rem;text-decoration:none;white-space:nowrap}
.wait-status { border-radius:99px; padding:3px 7px; font-size:.62rem; font-weight:700; text-transform:uppercase; letter-spacing:.04em; color:var(--muted); background:rgba(255,255,255,.045); }.wait-status.held{color:var(--gold-soft);background:rgba(242,184,75,.09)}.wait-status.sold{color:#d8b8ba;background:rgba(86,56,61,.38)}
.join-button { min-height:30px; padding:0 10px; border-radius:99px; border:1px solid rgba(255,139,105,.32); background:rgba(255,107,74,.1); color:var(--accent-hi); font-size:.72rem; font-weight:700; box-shadow:none; }.join-button:hover{background:rgba(255,107,74,.18);transform:none;box-shadow:none;filter:none}
.waitlist-none { margin:12px 0 0; color:var(--ok); font-size:.79rem; }
.seat.wait-target .body { filter: drop-shadow(0 0 5px var(--accent-hi)); }
.small { font-size: .88rem; }
.foot { margin: 10px 0 0; }

.stepper { display: flex; flex-direction: column; gap: 12px; margin-bottom: 14px; }
.countwrap { display: flex; align-items: baseline; gap: 8px; }
.count { font-family: var(--font-display); font-size: 1.7rem; font-weight: 800; line-height: 1; }
.chips { display: flex; flex-wrap: wrap; gap: 8px; }
.zonechips { display: flex; flex-wrap: wrap; gap: 8px; }
.chip {
  min-height: 40px; padding: 0 14px; font-size: .88rem; font-weight: 600;
  background: var(--glass); border: 1px solid var(--glass-brd); color: var(--ink-2);
  border-radius: var(--r-pill); box-shadow: none;
}
.chip:hover:not(:disabled) { background: var(--glass-2); border-color: rgba(255, 255, 255, .3); color: var(--ink); transform: none; box-shadow: none; filter: none; }
.chip.zone { font-size: .8rem; padding: 0 12px; }
.chip.zone.on { background: linear-gradient(180deg, var(--accent-hi), var(--accent)); color: var(--accent-ink); border-color: transparent; }

/* selected seats, grouped by section → row */
.groups { display: flex; flex-direction: column; gap: 12px; }
.group { border: 1px solid var(--line-soft); border-radius: var(--r-md); padding: 10px 12px; background: rgba(0, 0, 0, .18); }
.grouptitle { margin: 0 0 8px; font-size: .72rem; font-weight: 700; letter-spacing: .12em; text-transform: uppercase; color: var(--gold-soft); }
.row { display: flex; align-items: baseline; gap: 10px; padding: 5px 0; border-top: 1px solid var(--line-soft); }
.row:first-of-type { border-top: 0; }
.rowtag { flex: none; width: 62px; font-size: .8rem; font-weight: 700; color: var(--muted); }
.seatnums { list-style: none; display: flex; flex-wrap: wrap; gap: 7px; padding: 0; margin: 0; }
.seatpill {
  display: inline-flex; align-items: center; gap: 7px; min-height: 34px; padding: 0 9px;
  font-size: .82rem; font-weight: 600; color: var(--ink-2);
  background: var(--glass); border: 1px solid var(--glass-brd); border-radius: var(--r-pill); box-shadow: none;
}
.seatpill:hover:not(:disabled) { background: var(--glass-2); border-color: rgba(255, 255, 255, .3); transform: none; filter: none; box-shadow: none; }
.pillnum { display: grid; place-items: center; width: 20px; height: 20px; border-radius: 50%;
  background: linear-gradient(180deg, var(--accent-hi), var(--accent)); color: var(--accent-ink); font-weight: 800; font-size: .74rem; }
.pillprice { font-variant-numeric: tabular-nums; }
.pillx { color: var(--muted); font-size: 1.05rem; line-height: 1; }
.seatpill:hover .pillx { color: var(--danger); }

/* active reservation countdown */
.hold { display: flex; flex-direction: column; }
.hold.urgent { color: var(--danger); }
.holdlbl { margin: 0; font-size: .72rem; font-weight: 700; letter-spacing: .14em; text-transform: uppercase; color: var(--muted); }
.holdclock { margin: 2px 0 10px; font-family: var(--font-display); font-size: 1.9rem; line-height: 1;
  font-weight: 700; font-variant-numeric: tabular-nums; color: var(--gold-soft); }
.hold.urgent .holdclock { color: var(--danger); }
.holdseats { list-style: none; padding: 0; margin: 0 0 6px; }
.holdseats li { display: flex; justify-content: space-between; gap: 12px; padding: 6px 0; border-bottom: 1px solid var(--line-soft); font-size: .9rem; }
.holdseats li:last-child { border-bottom: 0; }
.holdseat { color: var(--ink-2); }

.sumline { display: flex; justify-content: space-between; align-items: baseline; margin: 14px 0 4px;
  padding-top: 14px; border-top: 1px solid var(--line); }
.sumline strong { font-family: var(--font-display); font-size: 1.7rem; color: var(--gold-soft); }
.totalnum { display: inline-block; animation: totalpop .32s var(--ease); }
@keyframes totalpop { 0% { transform: scale(.86); color: var(--accent-hi); } 100% { transform: scale(1); } }
.wide { width: 100%; margin-top: 8px; }

.legend { list-style: none; padding: 0; margin: 0; display: grid; gap: 11px; }
.legend li { display: flex; align-items: center; gap: 11px; font-size: .92rem; }
.sw { position: relative; flex: none; width: 22px; height: 20px; border-radius: 6px 6px 4px 4px; }
.sw.a { background: #d9c6bd; border: 1px solid #2a1013; box-shadow: inset 0 -5px 0 rgba(0,0,0,.12); }
.sw.s { background: var(--accent); border: 1px solid var(--gold-soft); }
.sw.h { background: var(--held); border: 1px solid #8a6a1e; box-shadow: inset 0 -5px 0 rgba(0,0,0,.14); }
.sw.x { background: #3d262b; border: 1px solid #241114; }
.sw.x::before, .sw.x::after { content: ''; position: absolute; left: 4px; right: 4px; top: 50%; height: 1.6px; margin-top: -.8px; background: #a47a80; }
.sw.x::before { transform: rotate(45deg); }
.sw.x::after { transform: rotate(-45deg); }

@media (max-width: 900px) {
  .layout { grid-template-columns: 1fr; }
  .panel { position: static; }
  .head { flex-wrap: wrap; }
  .poster { width: 88px; }
  .avail { margin-left: 0; }
}
@media (max-width: 480px) {
  .zoom { right: 8px; bottom: 8px; }
  .mapbar{align-items:flex-start;flex-direction:column;padding:10px;gap:8px}.map-controls{max-width:100%;width:100%;justify-content:space-between}.map-zones{flex:1}.zoom{flex:none}.zbtn{width:30px;min-height:30px}
  .rowtag { width: 54px; }
}
/* respect reduced motion: no transform / colour / entrance animation */
@media (prefers-reduced-motion: reduce) {
  .view { transition: none; }
  .seat, .seat .body, .seat.selected .halo { transition: none; }
  .hall.ready .seat { animation: none; }
  .totalnum { animation: none; }
}
</style>
