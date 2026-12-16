<script setup>
import { ref, computed, onMounted } from 'vue'
import { session } from '../session'
import api from '../api'
import MediaArt from '../components/MediaArt.vue'
import StatusBadge from '../components/StatusBadge.vue'
import TicketStub from '../components/TicketStub.vue'
import { money, money0, fullWhen, relativeDay, timeOfDay, dayNum, monthShort, isPast } from '../lib/format'
import { categoryOf, sectionForRow } from '../lib/eventMeta'

const user = computed(() => session.user)
const balance = computed(() => Number(user.value?.balance ?? 0))

const loading = ref(true)
const error = ref('')
const orders = ref([])
const events = ref([])
const tickets = ref([])

// seatId -> { row, col } and eventId -> row count, for labelling tickets
const seatInfo = ref({})
const rowCount = ref({})

const activeHolds = computed(() => orders.value.filter(o => o.status === 'HELD'))
const recentOrders = computed(() => orders.value.slice(0, 5))
const upcoming = computed(() => events.value.filter(e => !isPast(e.startTime)).slice(0, 8))
const initials = computed(() => (user.value?.username || '?').slice(0, 1).toUpperCase())

const seatLabel = seatId => {
  const s = seatInfo.value[seatId]
  return s ? `Row ${s.row}, seat ${s.col}` : `Seat ${seatId}`
}
const sectionLabel = (eventId, seatId) => {
  const s = seatInfo.value[seatId]
  const ev = tickets.value.find(t => t.event?.id === eventId)?.event
  if (!s || !ev) return ''
  return sectionForRow(ev, s.row, rowCount.value[eventId])
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    const [orderList, evPage] = await Promise.all([
      api.get('/api/orders'),
      api.get('/api/events', { params: { page: 1, size: 8 } })
    ])
    orders.value = orderList
    events.value = evPage.records

    // pull details for the most recent paid orders to surface their tickets
    const paid = orderList.filter(o => o.status === 'PAID').slice(0, 6)
    const details = (await Promise.all(paid.map(o => api.get(`/api/orders/${o.id}`).catch(() => null)))).filter(Boolean)
    tickets.value = details.flatMap(d => (d.tickets || []).map(t => ({ ...t, event: d.event })))

    // seat lookups for every event that appears on a ticket
    const evIds = [...new Set(tickets.value.map(t => t.event.id))]
    const seatLists = await Promise.all(evIds.map(id => api.get(`/api/events/${id}/seats`).catch(() => [])))
    const info = {}
    const rc = {}
    evIds.forEach((id, i) => {
      const list = Array.isArray(seatLists[i]) ? seatLists[i] : []
      list.forEach(s => { info[s.id] = { row: s.row, col: s.col } })
      rc[id] = list.reduce((m, s) => Math.max(m, s.row), 1)
    })
    seatInfo.value = info
    rowCount.value = rc
  } catch (e) { error.value = e.message } finally { loading.value = false }
}
onMounted(load)
</script>

<template>
  <p v-if="error" class="error" role="alert">{{ error }}</p>

  <!-- ---------- welcome ---------- -->
  <section class="welcome rise">
    <div class="who">
      <span class="ava" aria-hidden="true">{{ initials }}</span>
      <div>
        <p class="kicker"><span class="dot" aria-hidden="true"></span>Your dashboard</p>
        <h1>Welcome back, {{ user?.username || 'guest' }}</h1>
        <p class="muted sub">
          {{ user?.role === 'ADMIN' ? 'Administrator' : 'Member' }} ·
          {{ activeHolds.length }} active {{ activeHolds.length === 1 ? 'hold' : 'holds' }}
        </p>
      </div>
    </div>
    <div class="wallet-tile">
      <p class="lbl">Wallet balance</p>
      <p class="figure">{{ user ? money(balance) : '—' }}</p>
      <router-link class="mini-btn" to="/wallet">Top up</router-link>
    </div>
  </section>

  <!-- ---------- quick stats ---------- -->
  <div class="stats">
    <div class="stat"><span class="n">{{ activeHolds.length }}</span><span class="t">Active holds</span></div>
    <div class="stat"><span class="n">{{ tickets.length }}</span><span class="t">Tickets</span></div>
    <div class="stat"><span class="n">{{ orders.length }}</span><span class="t">Orders</span></div>
    <div class="stat"><span class="n">{{ upcoming.length }}</span><span class="t">Upcoming</span></div>
  </div>

  <div v-if="loading" class="skel-block" aria-hidden="true"></div>

  <template v-else>
    <!-- ---------- active reservations ---------- -->
    <section v-if="activeHolds.length" class="block">
      <div class="section-head">
        <div><h2>Active reservations</h2><p class="sub">Seats held for you right now — complete payment before they expire.</p></div>
        <router-link class="chip" to="/orders">All orders</router-link>
      </div>
      <ul class="holds">
        <li v-for="o in activeHolds" :key="o.id">
          <span class="rail held" aria-hidden="true"></span>
          <div class="hold-main">
            <h3>Order {{ o.orderNo }}</h3>
            <p class="muted">Held for you · {{ money(o.total) }}</p>
          </div>
          <StatusBadge :status="o.status" />
          <router-link class="solid-link" :to="`/checkout/${o.id}`">Pay now →</router-link>
        </li>
      </ul>
    </section>

    <!-- ---------- upcoming events ---------- -->
    <section class="block">
      <div class="section-head">
        <div><h2>Upcoming events</h2><p class="sub">What's next on the calendar.</p></div>
        <router-link class="chip" to="/browse">Explore</router-link>
      </div>
      <div v-if="upcoming.length" class="grid">
        <router-link v-for="e in upcoming" :key="e.id" class="ev" :to="`/event/${e.id}`">
          <MediaArt class="ev-art" :event="e" size="landscape_4_3">
            <div class="ev-art-in">
              <span class="date"><b>{{ dayNum(e.startTime) }}</b>{{ monthShort(e.startTime) }}</span>
              <span class="tag">{{ categoryOf(e).label }}</span>
            </div>
          </MediaArt>
          <div class="ev-body">
            <h3>{{ e.name }}</h3>
            <p class="muted ev-when">{{ relativeDay(e.startTime) }} · {{ timeOfDay(e.startTime) }}</p>
            <p class="muted ev-venue">{{ e.venue }}</p>
            <div class="ev-foot">
              <span class="muted from">from</span>
              <strong>{{ money0(e.price) }}</strong>
            </div>
          </div>
        </router-link>
      </div>
      <div v-else class="empty-mini">
        <p class="big">Nothing on sale yet</p>
        <p class="muted">New events will appear here.</p>
      </div>
    </section>

    <!-- ---------- recent orders ---------- -->
    <section class="block">
      <div class="section-head">
        <div><h2>Recent orders</h2></div>
        <router-link class="chip" to="/orders">View all</router-link>
      </div>
      <ul v-if="recentOrders.length" class="orders">
        <li v-for="o in recentOrders" :key="o.id">
          <div>
            <h3>Order {{ o.orderNo }}</h3>
            <p class="muted amt">{{ money(o.total) }}</p>
          </div>
          <StatusBadge :status="o.status" />
          <router-link class="row-link" :to="`/checkout/${o.id}`">
            {{ o.status === 'HELD' ? 'Pay' : 'View' }} →
          </router-link>
        </li>
      </ul>
      <div v-else class="empty-mini">
        <p class="big">No orders yet</p>
        <p class="muted">Pick your first seats to get started.</p>
        <router-link class="chip" to="/">Browse events</router-link>
      </div>
    </section>

    <!-- ---------- my tickets ---------- -->
    <section class="block">
      <div class="section-head">
        <div><h2>My tickets</h2></div>
        <router-link class="chip" to="/orders">All orders</router-link>
      </div>
      <template v-if="tickets.length">
        <TicketStub v-for="t in tickets.slice(0, 3)" :key="t.id" :code="t.code" :event="t.event.name"
                    :venue="t.event.venue" :when="fullWhen(t.event.startTime)"
                    :seat="seatLabel(t.seatId)" :section="sectionLabel(t.event.id, t.seatId)" :art="t.event" />
      </template>
      <div v-else class="empty-mini">
        <p class="big">No tickets yet</p>
        <p class="muted">Once you pay for a hold, your tickets show up here.</p>
        <router-link class="chip" to="/">Find an event</router-link>
      </div>
    </section>
  </template>
</template>

<style scoped>
/* ---------- welcome ---------- */
.welcome {
  display: flex; align-items: center; justify-content: space-between;
  gap: 20px; flex-wrap: wrap; padding: 20px 22px; border-radius: var(--r-lg);
  border: 1px solid var(--line);
  background:
    radial-gradient(120% 130% at 92% 0%, rgba(255, 107, 74, .16), transparent 58%),
    linear-gradient(160deg, var(--surface-2), var(--surface));
  box-shadow: var(--sh-2);
}
.who { display: flex; align-items: center; gap: 14px; }
.ava { display: grid; place-items: center; width: 48px; height: 48px; border-radius: 50%; flex: none;
  font-family: var(--font-display); font-weight: 700; font-size: 1.25rem; color: var(--accent-ink);
  background: linear-gradient(180deg, var(--accent-hi), var(--accent)); box-shadow: var(--sh-2); }
.who h1 { margin: 0 0 1px; font-size: 1.35rem; }
.who p { margin: 0; }
.who .sub { font-size: .86rem; }

.wallet-tile { text-align: right; }
.wallet-tile .lbl { margin: 0; font-size: .68rem; font-weight: 700; letter-spacing: .16em; text-transform: uppercase; color: var(--muted); }
.wallet-tile .figure { font-family: var(--font-display); font-size: 1.5rem; line-height: 1.1; margin: 2px 0 8px; color: var(--gold-soft); }
.mini-btn { display: inline-flex; align-items: center; min-height: 34px; padding: 0 15px; font-weight: 700; font-size: .88rem;
  color: var(--accent-ink); background: linear-gradient(180deg, var(--accent-hi), var(--accent));
  border-radius: var(--r-pill); box-shadow: var(--sh-1); }
.mini-btn:hover { text-decoration: none; filter: brightness(1.06); }

/* ---------- stats ---------- */
.stats { display: grid; grid-template-columns: repeat(4, 1fr); gap: 12px; margin: 16px 0 6px; }
.stat { padding: 13px 16px; border: 1px solid var(--line); border-radius: var(--r-md); background: rgba(0, 0, 0, .2); }
.stat .n { display: block; font-family: var(--font-display); font-size: 1.5rem; line-height: 1; }
.stat .t { display: block; margin-top: 5px; font-size: .72rem; letter-spacing: .1em; text-transform: uppercase; color: var(--muted); }

/* ---------- blocks ---------- */
.block { margin-top: 28px; }
.block .section-head { margin-top: 0; }

/* active holds */
.holds { list-style: none; padding: 0; margin: 0; display: grid; gap: 10px; }
.holds li {
  display: grid; grid-template-columns: auto 1fr auto auto; gap: 14px; align-items: center;
  padding: 13px 16px; border: 1px solid var(--line); border-radius: var(--r-md);
  background: linear-gradient(180deg, var(--surface-2), var(--surface)); box-shadow: var(--sh-1);
}
.rail { width: 4px; align-self: stretch; border-radius: var(--r-pill); background: var(--muted); }
.rail.held { background: var(--held); }
.hold-main h3 { margin: 0; font-size: 1rem; }
.hold-main p { margin: 2px 0 0; font-size: .86rem; }
.solid-link { display: inline-flex; align-items: center; min-height: 36px; padding: 0 14px; font-weight: 700; font-size: .9rem;
  color: var(--accent-ink); background: linear-gradient(180deg, var(--accent-hi), var(--accent));
  border-radius: var(--r-pill); white-space: nowrap; box-shadow: var(--sh-1); }
.solid-link:hover { text-decoration: none; filter: brightness(1.06); }

/* ---------- upcoming events ---------- */
.grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(min(212px, 100%), 1fr)); grid-auto-rows: 1fr; gap: 16px; align-items: stretch; }
.ev { position: relative; display: flex; flex-direction:column; min-width:0; height:100%; overflow: hidden; color: var(--ink); text-decoration: none;
  border: 1px solid var(--line); border-radius: var(--r-md); background: linear-gradient(180deg, var(--surface), #170a0d);
  transition: transform var(--t), box-shadow var(--t), border-color var(--t); }
.ev:hover, .ev:focus-visible { text-decoration: none; transform: translateY(-4px); border-color: rgba(255, 107, 74, .5);
  box-shadow: 0 22px 42px -26px rgba(0, 0, 0, .95); }
.ev .ev-art { display:block; flex:none; width:100%; aspect-ratio: 16 / 10; overflow:hidden; }
.ev-art :deep(img) { transition: transform 1.2s var(--ease), opacity .8s var(--ease); }
.ev:hover .ev-art :deep(img) { transform: scale(1.06); }
.ev-art-in { display: flex; align-items: flex-start; justify-content: space-between; height: 100%; padding: 11px; }
.date { display: flex; flex-direction: column; align-items: center; min-width: 42px; padding: 4px 8px;
  background: rgba(255, 255, 255, .93); color: #1c0709; border-radius: 8px; font-weight: 700;
  font-size: .62rem; text-transform: uppercase; letter-spacing: .06em; line-height: 1.1; box-shadow: 0 6px 18px -8px rgba(0, 0, 0, .7); }
.date b { font-size: 1.05rem; letter-spacing: -.02em; }
.tag { display: inline-flex; padding: 3px 9px; border-radius: var(--r-pill); font-size: .62rem; font-weight: 700;
  letter-spacing: .08em; text-transform: uppercase; color: var(--ink); background: rgba(0, 0, 0, .45);
  border: 1px solid var(--glass-brd); backdrop-filter: blur(6px); }
.ev-body { display:flex; flex:1; flex-direction:column; min-width:0; padding: 11px 13px 13px; }
.ev-body h3 { display:-webkit-box; -webkit-box-orient:vertical; -webkit-line-clamp:2; overflow:hidden; min-height:2.32em; font-family: var(--font-display); font-size: .98rem; margin: 0 0 4px; line-height: 1.16; }
.ev-when, .ev-venue { margin: 0; font-size: .8rem; }
.ev-venue { margin-top: 2px; overflow:hidden; text-overflow:ellipsis; white-space:nowrap; }
.ev-foot { display: flex; align-items: baseline; justify-content: space-between; gap: 10px; margin-top: auto;
  padding-top: 10px; border-top: 1px solid var(--line-soft); }
.ev-foot .from { font-size: .68rem; text-transform: uppercase; letter-spacing: .1em; }
.ev-foot strong { font-family: var(--font-display); font-size: 1rem; color: var(--gold-soft); }

/* orders list */
.orders { list-style: none; padding: 0; margin: 0; display: grid; gap: 9px; }
.orders li { display: grid; grid-template-columns: 1fr auto auto; gap: 14px; align-items: center;
  padding: 12px 15px; border: 1px solid var(--line); border-radius: var(--r-md); background: rgba(0, 0, 0, .2); }
.orders h3 { margin: 0; font-size: .95rem; font-family: var(--font-body); font-weight: 700; }
.amt { margin: 2px 0 0; font-size: .86rem; font-variant-numeric: tabular-nums; }
.row-link { font-weight: 700; white-space: nowrap; font-size: .9rem; }

/* empty */
.empty-mini { padding: 28px 20px; text-align: center; border: 1px dashed var(--line); border-radius: var(--r-md); background: rgba(0, 0, 0, .16); }
.empty-mini .big { font-family: var(--font-display); font-size: 1.15rem; margin-bottom: 4px; }
.empty-mini .chip { margin-top: 12px; }

.skel-block { height: 220px; margin-top: 26px; border-radius: var(--r-md);
  background: linear-gradient(90deg, var(--surface) 25%, var(--surface-2) 37%, var(--surface) 63%);
  background-size: 200% 100%; animation: shimmer 1.5s linear infinite; }

@media (max-width: 860px) {
  .stats { grid-template-columns: repeat(2, 1fr); }
  .wallet-tile { text-align: left; }
  .holds li { grid-template-columns: 1fr; }
}
</style>
