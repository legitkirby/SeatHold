<script setup>
import { ref, computed, onMounted } from 'vue'
import { session } from '../session'
import api from '../api'
import { money0, fullWhen, relativeDay, isPast } from '../lib/format'
import { categoryOf } from '../lib/eventMeta'
import { toastOk, toastErr } from '../lib/toast'

const isAdmin = computed(() => session.user?.role === 'ADMIN')

const events = ref([])
const total = ref(0)
const loading = ref(true)
const error = ref('')
const saving = ref(false)
const formError = ref('')

// system settings owned by the order service (read-only here)
const SETTINGS = { holdSeconds: 180, maxSeats: 4 }

const blank = () => ({ name: '', venue: '', startTime: '', price: 50, rows: 10, cols: 14 })
const form = ref(blank())

const seatCount = computed(() => Number(form.value.rows || 0) * Number(form.value.cols || 0))

const totals = computed(() => {
  const seats = events.value.reduce((a, e) => a + Number(e.rowsCount || 0) * Number(e.colsCount || 0), 0)
  const upcoming = events.value.filter(e => !isPast(e.startTime)).length
  return { events: total.value, seats, upcoming }
})

async function load() {
  loading.value = true
  error.value = ''
  try {
    const d = await api.get('/api/events', { params: { page: 1, size: 50 } })
    events.value = d.records
    total.value = d.total
  } catch (e) { error.value = e.message } finally { loading.value = false }
}
onMounted(load)

async function create() {
  formError.value = ''
  const f = form.value
  if (!f.name.trim() || !f.venue.trim()) { formError.value = 'Name and venue are required.'; return }
  if (!f.startTime) { formError.value = 'Pick a start date and time.'; return }
  saving.value = true
  try {
    const body = {
      name: f.name.trim(),
      venue: f.venue.trim(),
      startTime: f.startTime.length === 16 ? `${f.startTime}:00` : f.startTime,
      price: Number(f.price),
      rows: Number(f.rows),
      cols: Number(f.cols)
    }
    const created = await api.post('/api/events', body, { headers: { 'X-User-Role': session.user.role } })
    toastOk(`“${created.name}” created with ${created.rowsCount * created.colsCount} seats.`)
    form.value = blank()
    await load()
  } catch (e) { formError.value = e.message; toastErr(e.message) } finally { saving.value = false }
}
</script>

<template>
  <header class="head rise">
    <p class="kicker"><span class="dot" aria-hidden="true"></span>Administration</p>
    <h1>Manage events</h1>
    <p class="muted">Create events, generate seating and keep an eye on what's on sale.</p>
  </header>

  <div v-if="!isAdmin" class="state">
    <p class="big">Administrator only</p>
    <p class="muted">This area is restricted. <router-link to="/">Back to events</router-link>.</p>
  </div>

  <template v-else>
    <p v-if="error" class="error" role="alert">{{ error }}</p>

    <!-- summary -->
    <div class="stats">
      <div class="stat"><span class="n">{{ totals.events }}</span><span class="t">Events</span></div>
      <div class="stat"><span class="n">{{ totals.upcoming }}</span><span class="t">Upcoming</span></div>
      <div class="stat"><span class="n">{{ totals.seats.toLocaleString() }}</span><span class="t">Seats generated</span></div>
      <div class="stat"><span class="n">{{ Math.round(SETTINGS.holdSeconds / 60) }} min</span><span class="t">Hold window</span></div>
    </div>

    <div class="cols">
      <!-- create -->
      <section class="card">
        <h2>Create event</h2>
        <p class="muted sub">Publishing an event generates its full seat map automatically.</p>
        <form @submit.prevent="create">
          <label>Event name <input v-model="form.name" required maxlength="100" placeholder="e.g. Midnight Orchestra Live" /></label>
          <label>Venue <input v-model="form.venue" required maxlength="100" placeholder="e.g. Grand Hall" /></label>
          <label>Start date &amp; time <input v-model="form.startTime" type="datetime-local" required /></label>
          <div class="row3">
            <label>Price ($)<input v-model="form.price" type="number" min="0.01" max="100000" step="0.01" required /></label>
            <label>Rows<input v-model="form.rows" type="number" min="1" max="50" required /></label>
            <label>Seats / row<input v-model="form.cols" type="number" min="1" max="50" required /></label>
          </div>
          <p class="gen">Generates <strong>{{ seatCount }}</strong> individually seated tickets.</p>
          <p v-if="formError" class="error" role="alert">{{ formError }}</p>
          <button class="wide" :disabled="saving">{{ saving ? 'Creating…' : 'Create event & seats' }}</button>
        </form>
      </section>

      <!-- settings -->
      <section class="card">
        <h2>System settings</h2>
        <p class="muted sub">Managed by the order service and applied to every booking.</p>
        <ul class="settings">
          <li>
            <div><strong>Hold duration</strong><p class="muted">How long seats are reserved before payment.</p></div>
            <span class="val">{{ SETTINGS.holdSeconds }}s</span>
          </li>
          <li>
            <div><strong>Max seats per order</strong><p class="muted">The most seats one buyer can hold at once.</p></div>
            <span class="val">{{ SETTINGS.maxSeats }}</span>
          </li>
        </ul>
        <p class="muted note">These values come from the service configuration and are read-only here.</p>
      </section>
    </div>

    <!-- event table -->
    <section class="block">
      <div class="section-head">
        <div><h2>Events</h2><p class="sub">{{ total }} total</p></div>
      </div>

      <div v-if="loading" class="skel-block" aria-hidden="true"></div>

      <div v-else-if="events.length" class="table-wrap">
        <table class="table">
          <thead>
            <tr>
              <th scope="col">Event</th>
              <th scope="col">When</th>
              <th scope="col">Venue</th>
              <th scope="col" class="num">Price</th>
              <th scope="col" class="num">Seats</th>
              <th scope="col">Status</th>
              <th scope="col" class="act">Seating</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="e in events" :key="e.id">
              <td>
                <span class="ename">{{ e.name }}</span>
                <span class="ecat">{{ categoryOf(e).label }}</span>
              </td>
              <td><span class="when">{{ relativeDay(e.startTime) }}</span><span class="edate">{{ fullWhen(e.startTime) }}</span></td>
              <td>{{ e.venue }}</td>
              <td class="num">{{ money0(e.price) }}</td>
              <td class="num">{{ e.rowsCount }} × {{ e.colsCount }}</td>
              <td>
                <span v-if="!isPast(e.startTime)" class="badge on-sale">On sale</span>
                <span v-else class="badge">Past</span>
              </td>
              <td class="act"><router-link class="row-link" :to="`/events/${e.id}`">View map →</router-link></td>
            </tr>
          </tbody>
        </table>
      </div>

      <div v-else class="empty-mini">
        <p class="big">No events yet</p>
        <p class="muted">Create your first event using the form above.</p>
      </div>
    </section>
  </template>
</template>

<style scoped>
.head { margin-bottom: 22px; }
.kicker { display: inline-flex; align-items: center; gap: 8px; margin: 0 0 10px;
  font-size: .74rem; font-weight: 700; letter-spacing: .2em; text-transform: uppercase; color: var(--gold-soft); }
.dot { width: 7px; height: 7px; border-radius: 50%; background: var(--accent); box-shadow: 0 0 0 4px rgba(255, 107, 74, .2); }

.stats { display: grid; grid-template-columns: repeat(4, 1fr); gap: 14px; margin-bottom: 24px; }
.stat { padding: 18px 20px; border: 1px solid var(--line); border-radius: var(--r-lg); background: rgba(0, 0, 0, .2); }
.stat .n { display: block; font-family: var(--font-display); font-size: 2rem; line-height: 1; }
.stat .t { display: block; margin-top: 6px; font-size: .78rem; letter-spacing: .1em; text-transform: uppercase; color: var(--muted); }

.cols { display: grid; grid-template-columns: 1.25fr 1fr; gap: 20px; align-items: start; }
.card { padding: 24px; border: 1px solid var(--line); border-radius: var(--r-lg);
  background: linear-gradient(180deg, var(--surface-2), var(--surface)); box-shadow: var(--sh-2); }
.card h2 { font-size: 1.5rem; margin: 0 0 4px; }
.sub { margin: 0 0 18px; font-size: .92rem; }
.row3 { display: grid; grid-template-columns: repeat(3, 1fr); gap: 12px; }
.gen { margin: 4px 0 16px; font-size: .9rem; color: var(--ink-2); }
.gen strong { color: var(--gold-soft); }
.wide { width: 100%; }

.settings { list-style: none; padding: 0; margin: 0; display: grid; gap: 12px; }
.settings li { display: flex; align-items: center; justify-content: space-between; gap: 14px;
  padding: 14px 16px; border: 1px solid var(--line); border-radius: var(--r-md); background: rgba(0, 0, 0, .2); }
.settings strong { display: block; }
.settings p { margin: 2px 0 0; font-size: .84rem; }
.settings .val { font-family: var(--font-display); font-size: 1.5rem; color: var(--gold-soft); white-space: nowrap; }
.note { margin: 16px 0 0; font-size: .84rem; }

.block { margin-top: 30px; }
.section-head { margin-top: 0; }

.table-wrap { border: 1px solid var(--line); border-radius: var(--r-lg); overflow: hidden; background: rgba(0, 0, 0, .18); }
.table { width: 100%; border-collapse: collapse; }
.table th, .table td { padding: 14px 16px; text-align: left; border-bottom: 1px solid var(--line-soft); vertical-align: middle; }
.table thead th { font-size: .72rem; letter-spacing: .12em; text-transform: uppercase; color: var(--muted);
  background: rgba(255, 255, 255, .03); font-weight: 700; }
.table tbody tr { transition: background-color var(--t-fast); }
.table tbody tr:hover { background: rgba(255, 255, 255, .035); }
.table tbody tr:last-child td { border-bottom: 0; }
.num { text-align: right; font-variant-numeric: tabular-nums; }
.act { text-align: right; white-space: nowrap; }
.ename { display: block; font-weight: 700; }
.ecat { display: block; font-size: .74rem; letter-spacing: .1em; text-transform: uppercase; color: var(--gold-soft); margin-top: 2px; }
.when { display: block; font-weight: 600; }
.edate { display: block; font-size: .82rem; color: var(--muted); }
.row-link { font-weight: 700; }
.badge.on-sale { color: var(--ok); border-color: rgba(116, 214, 164, .45); background: rgba(116, 214, 164, .1); }

.empty-mini { padding: 40px 22px; text-align: center; border: 1px dashed var(--line); border-radius: var(--r-lg); background: rgba(0, 0, 0, .16); }
.empty-mini .big { font-family: var(--font-display); font-size: 1.4rem; margin-bottom: 4px; }
.state { padding: 60px 24px; text-align: center; border: 1px dashed var(--line); border-radius: var(--r-xl); background: rgba(0, 0, 0, .16); }
.state .big { font-family: var(--font-display); font-size: 1.7rem; margin-bottom: 6px; }

.skel-block { height: 240px; border-radius: var(--r-lg);
  background: linear-gradient(90deg, var(--surface) 25%, var(--surface-2) 37%, var(--surface) 63%);
  background-size: 200% 100%; animation: shimmer 1.5s linear infinite; }

@media (max-width: 900px) {
  .stats { grid-template-columns: repeat(2, 1fr); }
  .cols { grid-template-columns: 1fr; }
  .table-wrap { overflow-x: auto; }
  .table { min-width: 720px; }
}
@media (max-width: 560px) { .row3 { grid-template-columns: 1fr; } }
</style>
