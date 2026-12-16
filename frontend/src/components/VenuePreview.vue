<script setup>
// ---------------------------------------------------------------------------
// Compact, non-interactive preview of a venue's geometry. It reuses the same
// layout engine as the full seat map (venueMap.buildVenue) so what you see here
// is the exact shape you'll pick seats in — a stadium reads as a stadium, a
// concert hall as a hall. Seats keep their real availability colours.
// ---------------------------------------------------------------------------
import { computed } from 'vue'
import { buildVenue } from '../lib/venueMap'

let uid = 0

const props = defineProps({
  event: { type: Object, default: null },
  seats: { type: Array, default: () => [] }
})

const scene = computed(() => buildVenue(props.event, props.seats))
const W = computed(() => scene.value.w || 480)
const H = computed(() => scene.value.h || 360)
const seatList = computed(() => scene.value.seats)
const decor = computed(() => scene.value.decor)
const sid = `vp${++uid}`

const stateClass = s => (s.status === 'AVAILABLE' ? 'av' : s.status === 'HELD' ? 'hd' : 'sl')

// Local paint tables keep the preview independent of the seat-map component's
// scoped styles and of its per-SVG gradient defs.
const FILL = {
  pitchGrass: '#1c6b47', pitchStripe: 'rgba(255,255,255,.06)',
  courtWood: '#b0793d', courtGreen: '#1d6b45', courtBlue: '#15527f',
  bowlMass: '#220f13', bowlFloor: '#0c0406', hallFloor: '#1a0b0e',
  stageBox: '#c33a2b', stageBig: '#d6472f', truss: '#3a1b21',
  beam: 'rgba(255,139,105,.14)', screenPanel: '#1a2027',
  gaZone: 'rgba(255,255,255,.05)', arenaFloor: '#2a1116',
  entrance: 'rgba(255,200,120,.2)', goalMouth: 'rgba(255,255,255,.85)',
  fieldSpot: 'rgba(255,255,255,.7)', hoopRim: '#ff8b69', netBand: 'rgba(255,255,255,.5)'
}
const STROKE = {
  pitchGrass: 'rgba(255,255,255,.14)', courtWood: 'rgba(255,255,255,.2)',
  courtGreen: 'rgba(255,255,255,.12)', fieldLine: 'rgba(255,255,255,.55)',
  bowlMass: 'rgba(255,255,255,.06)', bowlFloor: 'rgba(255,255,255,.05)',
  hallFloor: 'rgba(255,255,255,.06)', gaZone: 'rgba(255,255,255,.16)',
  stageBox: '#ff6b4a', stageBig: '#ff6b4a', tierRing: 'rgba(255,255,255,.09)',
  tierArc: 'rgba(255,255,255,.13)', aisle: 'rgba(255,255,255,.09)',
  entrance: 'rgba(255,200,120,.45)', screenPanel: 'rgba(120,190,255,.35)',
  trackOuter: '#2b2b2f', trackLine: '#d8d8de', finishLine: '#fff'
}
const SW = {
  fieldLine: 1.3, pitchGrass: 1.1, courtWood: 1.1, courtGreen: 1, bowlMass: 1.2,
  bowlFloor: 1, hallFloor: 1.2, tierRing: 1.5, tierArc: 1.5, aisle: 1.1,
  gaZone: 1, entrance: 1, screenPanel: 1, stageBox: 1.4, stageBig: 1.6,
  trackOuter: 26, trackLine: 2, finishLine: 3
}
const DASH = { tierRing: '3 8', tierArc: '4 8', aisle: '2 7', gaZone: '5 7', trackLine: '8 10' }
const TEXT_FILL = {
  standLabel: 'rgba(255,255,255,.5)', sectionBand: 'rgba(255,255,255,.34)',
  entranceLabel: 'rgba(255,200,120,.7)', stageLabel: '#fff', gaLabel: 'rgba(255,255,255,.55)'
}

const fillOf = d => FILL[d.cls] ?? 'none'
const strokeOf = d => STROKE[d.cls] ?? 'none'
const swOf = d => SW[d.cls] ?? 0
const dashOf = d => DASH[d.cls]
const tfOf = d => TEXT_FILL[d.cls] ?? 'rgba(255,255,255,.5)'
</script>

<template>
  <svg class="vprev" :viewBox="`0 0 ${W} ${H}`" preserveAspectRatio="xMidYMid meet"
       role="img" :aria-label="event?.name ? `Venue layout for ${event.name}` : 'Venue layout'">
    <defs>
      <!-- miniature seat: backrest + base -->
      <g :id="`${sid}-seat`">
        <rect x="-4.2" y="-6.4" width="8.4" height="7.6" rx="2" />
        <rect x="-5.4" y="-1.2" width="10.8" height="6.4" rx="2.4" />
      </g>
    </defs>

    <!-- venue structure, field, aisles, labels -->
    <template v-for="(d, i) in decor" :key="'d' + i">
      <rect v-if="d.t === 'rect'" :x="d.x" :y="d.y" :width="d.w" :height="d.h" :rx="d.rx"
            :fill="fillOf(d)" :stroke="strokeOf(d)" :stroke-width="swOf(d)" :stroke-dasharray="dashOf(d)" />
      <ellipse v-else-if="d.t === 'ellipse'" :cx="d.cx" :cy="d.cy" :rx="d.rx" :ry="d.ry"
               :fill="fillOf(d)" :stroke="strokeOf(d)" :stroke-width="swOf(d)" :stroke-dasharray="dashOf(d)" />
      <circle v-else-if="d.t === 'circle'" :cx="d.cx" :cy="d.cy" :r="d.r" :fill="fillOf(d)" />
      <line v-else-if="d.t === 'line'" :x1="d.x1" :y1="d.y1" :x2="d.x2" :y2="d.y2"
            :stroke="strokeOf(d)" :stroke-width="swOf(d)" :stroke-dasharray="dashOf(d)" />
      <path v-else-if="d.t === 'path'" :d="d.d" :fill="fillOf(d)" :stroke="strokeOf(d)"
            :stroke-width="swOf(d)" :stroke-dasharray="dashOf(d)" :stroke-linecap="d.cls === 'trackOuter' ? 'round' : undefined"
            :transform="d.tx ? `translate(${d.tx} ${d.ty})` : undefined" />
      <text v-else-if="d.t === 'text'" :x="d.x" :y="d.y" :fill="tfOf(d)"
            :font-size="(d.size || 12) * 1.05" :font-weight="700" :text-anchor="d.anchor || 'middle'"
            :transform="d.rot ? `rotate(${d.rot} ${d.x} ${d.y})` : undefined">{{ d.text }}</text>
    </template>

    <!-- seats -->
    <g v-for="s in seatList" :key="s.id" class="s" :class="stateClass(s)" :transform="`translate(${s.x} ${s.y})`">
      <g class="b" :style="{ '--rot': s.rot + 'deg' }"><use :href="`#${sid}-seat`" /></g>
    </g>
  </svg>
</template>

<style scoped>
.vprev {
  display: block; width: 100%; height: auto;
  background:
    radial-gradient(ellipse 60% 46% at 50% 4%, rgba(255, 107, 74, .12), transparent 72%),
    linear-gradient(180deg, #1f0c11, #100608);
}
.s { --c: #efe0d8; }
.s.hd { --c: var(--held); }
.s.sl { --c: #3d262b; opacity: .85; }
.s .b { transform-box: fill-box; transform-origin: 50% 50%; transform: rotate(var(--rot)); }
.s use { fill: var(--c); }
</style>
