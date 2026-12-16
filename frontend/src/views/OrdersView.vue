<script setup>
import { ref, onMounted, watch } from 'vue'
import api from '../api'

const FILTERS = [['', 'All'], ['HELD', 'Waiting for payment'], ['PAID', 'Paid'], ['CANCELLED', 'Cancelled'], ['EXPIRED', 'Expired']]
const STATUS = { HELD: 'Waiting for payment', PAID: 'Paid', CANCELLED: 'Cancelled', EXPIRED: 'Expired', FAILED: 'Payment refunded' }

const status = ref('')
const orders = ref([])
const names = ref({})
const loading = ref(true)
const error = ref('')

async function load() {
  loading.value = true
  error.value = ''
  try {
    orders.value = await api.get('/api/orders', { params: status.value ? { status: status.value } : {} })
    const ids = [...new Set(orders.value.map(o => o.eventId))].filter(i => !names.value[i])
    const events = await Promise.all(ids.map(i => api.get(`/api/events/${i}`).catch(() => null)))
    ids.forEach((i, n) => { if (events[n]) names.value[i] = events[n].name })
  } catch (e) { error.value = e.message } finally { loading.value = false }
}
onMounted(load)
watch(status, load)
</script>

<template>
  <header class="head rise">
    <p class="kicker">Your history</p>
    <h1>My orders</h1>
  </header>

  <div class="filters" role="group" aria-label="Filter orders">
    <button v-for="[value, text] in FILTERS" :key="value" class="quiet" :aria-pressed="status === value"
            :class="{ on: status === value }" @click="status = value">{{ text }}</button>
  </div>

  <p v-if="error" class="error" role="alert">{{ error }}</p>
  <div v-else-if="loading" class="list" aria-hidden="true">
    <div v-for="n in 3" :key="n" class="skel"></div>
  </div>
  <div v-else-if="!orders.length" class="empty rise">
    <p class="big">Nothing here yet</p>
    <p class="muted">No orders in this view. <router-link to="/">Browse events</router-link> to pick your first seats.</p>
  </div>

  <ul v-else class="list">
    <li v-for="o in orders" :key="o.id">
      <div class="left">
        <span class="rail" :class="o.status.toLowerCase()" aria-hidden="true"></span>
        <div>
          <h2>{{ names[o.eventId] || `Event ${o.eventId}` }}</h2>
          <p class="muted">Order {{ o.orderNo }} · <strong class="amt">${{ Number(o.total).toFixed(2) }}</strong></p>
        </div>
      </div>
      <span class="badge" :class="o.status.toLowerCase()">{{ STATUS[o.status] }}</span>
      <router-link class="open" :class="{ solid: o.status === 'HELD' }" :to="`/checkout/${o.id}`">
        {{ o.status === 'HELD' ? 'Pay now' : 'View' }} <span aria-hidden="true">→</span>
      </router-link>
    </li>
  </ul>
</template>

<style scoped>
.head { margin-bottom: 18px; }
.kicker { margin: 0 0 8px; font-size: .74rem; font-weight: 700; letter-spacing: .2em;
  text-transform: uppercase; color: var(--muted); }

.filters { display: flex; flex-wrap: wrap; gap: 8px; margin: 0 0 20px; }
.filters .quiet { min-height: 40px; padding: 0 16px; font-size: .92rem; }
.filters .on { background: linear-gradient(180deg, var(--accent-hi), var(--accent));
  color: var(--accent-ink); border-color: rgba(255, 255, 255, .25); box-shadow: var(--sh-2); }

.list { list-style: none; padding: 0; margin: 0; display: grid; gap: 12px; }
.list li {
  display: grid; grid-template-columns: 1fr auto auto; gap: 16px; align-items: center;
  padding: 18px 20px; background: linear-gradient(180deg, var(--surface-2), var(--surface));
  border: 1px solid var(--line); border-radius: var(--r-lg);
  box-shadow: var(--sh-1); transition: transform var(--t-fast), border-color var(--t-fast), box-shadow var(--t-fast);
  animation: rise .4s var(--ease) both;
}
.list li:hover { transform: translateY(-2px); border-color: var(--line-soft); box-shadow: var(--sh-2); }
.left { display: flex; gap: 14px; align-items: center; min-width: 0; }
.rail { width: 4px; align-self: stretch; border-radius: var(--r-pill); background: var(--muted); }
.rail.paid { background: var(--ok); }
.rail.held { background: var(--held); }
.rail.cancelled, .rail.expired, .rail.failed { background: var(--sold); }
h2 { font-size: 1.25rem; margin: 0; }
.amt { color: var(--gold-soft); font-variant-numeric: tabular-nums; }
.list p { margin: 3px 0 0; }

.badge { padding: 6px 13px; border-radius: var(--r-pill); border: 1px solid var(--line);
  font-weight: 700; font-size: .82rem; white-space: nowrap; color: var(--muted); background: rgba(0, 0, 0, .24); }
.badge.paid { color: var(--ok); border-color: rgba(116, 214, 164, .45); }
.badge.held { color: var(--gold-soft); border-color: rgba(242, 184, 75, .5); }

.open { display: inline-flex; align-items: center; gap: 6px; min-height: 44px; padding: 0 16px;
  font-weight: 700; font-size: .92rem; color: var(--ink); border: 1px solid var(--glass-brd);
  border-radius: var(--r-pill); background: var(--glass); transition: all var(--t-fast); white-space: nowrap; }
.open:hover { text-decoration: none; background: var(--glass-2); transform: translateY(-1px); }
.open.solid { color: var(--accent-ink); background: linear-gradient(180deg, var(--accent-hi), var(--accent));
  border-color: rgba(255, 255, 255, .25); box-shadow: var(--sh-2); }
.open span { transition: transform var(--t-fast); }
.open:hover span { transform: translateX(3px); }

.empty { padding: 44px 24px; text-align: center; border: 1px dashed var(--line); border-radius: var(--r-lg);
  background: rgba(0, 0, 0, .18); }
.empty .big { font-family: var(--font-display); font-size: 1.6rem; margin-bottom: 6px; }

.skel { height: 76px; border-radius: var(--r-lg); border: 1px solid var(--line);
  background: linear-gradient(90deg, var(--surface) 25%, var(--surface-2) 37%, var(--surface) 63%);
  background-size: 200% 100%; animation: shimmer 1.4s linear infinite; }

@media (max-width: 640px) { .list li { grid-template-columns: 1fr auto; }
  .badge { grid-column: 1 / -1; justify-self: start; } }
</style>
