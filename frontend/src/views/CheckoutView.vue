<script setup>
import { ref, computed, watch, onMounted, onUnmounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import api from '../api'
import { session, loadUser } from '../session'
import MediaArt from '../components/MediaArt.vue'
import TicketStub from '../components/TicketStub.vue'
import ConfirmDialog from '../components/ConfirmDialog.vue'
import PaymentMethodPicker from '../components/PaymentMethodPicker.vue'
import PaymentStage from '../components/PaymentStage.vue'
import SandboxBadge from '../components/SandboxBadge.vue'
import { money, fullWhen } from '../lib/format'
import { sectionForRow } from '../lib/eventMeta'
import { ORDER_STATUS, ORDER_NOTE } from '../lib/orders'
import { toastOk, toastErr } from '../lib/toast'
import { outcomeReason } from '../lib/payment'
import { usePaymentConfig } from '../lib/paymentConfig'

const route = useRoute()
const router = useRouter()
const id = route.params.orderId
const sleep = ms => new Promise(r => setTimeout(r, ms))

const detail = ref(null)
const eventFull = ref(null)          // the full event (adds city + artwork to the order's slim event)
const seatMapInfo = ref({})          // seatId -> { row, col }
const rowCount = ref(1)
const loadError = ref('')
const error = ref('')
const busy = ref(false)
const now = ref(Date.now())
const confirmCancel = ref(false)
const announce = ref('')
let ticker

const TOTAL = 180 // seconds — matches seathold.order.hold-seconds

const order = computed(() => detail.value?.order)
const ev = computed(() => eventFull.value || detail.value?.event || null)
const held = computed(() => order.value?.status === 'HELD')
const paid = computed(() => order.value?.status === 'PAID')
const balance = computed(() => Number(session.user?.balance ?? 0))
const total = computed(() => Number(order.value?.total ?? 0))
const affordable = computed(() => balance.value >= total.value)

const deadline = computed(() =>
  order.value ? new Date(order.value.deadline.replace(/(\.\d{3})\d+/, '$1')).getTime() : 0)
const remaining = computed(() => Math.max(0, Math.floor((deadline.value - now.value) / 1000)))
const progress = computed(() => Math.min(100, Math.max(0, (remaining.value / TOTAL) * 100)))
const expiredNow = computed(() => held.value && remaining.value === 0)
const urgent = computed(() => remaining.value <= 20)
const clock = computed(() =>
  `${String(Math.floor(remaining.value / 60)).padStart(2, '0')}:${String(remaining.value % 60).padStart(2, '0')}`)
const CIRC = 2 * Math.PI * 54
const dashOffset = computed(() => CIRC * (1 - progress.value / 100))
const deadlineText = computed(() =>
  new Date(deadline.value).toLocaleTimeString([], { hour: 'numeric', minute: '2-digit', second: '2-digit' }))

// ---------- reservation summary ----------
const seatOf = seatId => seatMapInfo.value[seatId]
const sectionLabel = seatId => {
  const s = seatOf(seatId)
  if (!s || !ev.value) return ''
  return sectionForRow(ev.value, s.row, rowCount.value)
}
const seatLabel = seatId => {
  const s = seatOf(seatId)
  return s ? `Row ${s.row}, seat ${s.col}` : `Seat ${seatId}`
}

// selected seats grouped by section → row → seat, with real per-seat prices
const grouped = computed(() => {
  const bySection = new Map()
  for (const it of detail.value?.items || []) {
    const info = seatOf(it.seatId)
    const row = info?.row ?? 0
    const col = info?.col ?? it.seatId
    const sec = sectionLabel(it.seatId) || 'Your seats'
    if (!bySection.has(sec)) bySection.set(sec, new Map())
    const byRow = bySection.get(sec)
    if (!byRow.has(row)) byRow.set(row, [])
    byRow.get(row).push({ id: it.id, seatId: it.seatId, col, price: Number(it.price) })
  }
  return [...bySection.entries()].map(([section, byRow]) => ({
    section,
    rows: [...byRow.entries()]
      .sort((a, b) => a[0] - b[0])
      .map(([row, seats]) => ({ row, seats: seats.slice().sort((a, b) => a.col - b.col) }))
  }))
})
const qty = computed(() => (detail.value?.items || []).length)
const subtotal = computed(() => (detail.value?.items || []).reduce((a, i) => a + Number(i.price || 0), 0))
// The backend's order.total is the authoritative charge. Any difference from the
// seat subtotal is shown itemised as a fee — we never invent one.
const fee = computed(() => Math.max(0, Math.round((total.value - subtotal.value) * 100) / 100))

// ---------- payment flow ----------
// Whether the live card rail (Stripe, test mode) is configured — drives the badge copy below.
const cfg = usePaymentConfig()
const stripeLive = computed(() => cfg.value?.mode === 'STRIPE')
const method = ref('')
const flow = ref('select')           // select | pay | verifying | failed  (done === the order being PAID)
const intent = ref(null)
const failReason = ref('')
const walletShort = computed(() => !affordable.value)

async function load() {
  try {
    const d = await api.get(`/api/orders/${id}`)
    detail.value = d
    if (!eventFull.value) {
      try { eventFull.value = await api.get(`/api/events/${d.order.eventId}`) } catch { /* keep the order's event */ }
    }
    const list = await api.get(`/api/events/${d.order.eventId}/seats`)
    seatMapInfo.value = Object.fromEntries(list.map(s => [s.id, { row: s.row, col: s.col }]))
    rowCount.value = list.reduce((m, s) => Math.max(m, s.row), 1)
    loadError.value = ''
  } catch (e) { loadError.value = e.message }
}

onMounted(async () => {
  await Promise.all([load(), loadUser()])
  ticker = setInterval(() => { now.value = Date.now() }, 1000)
  if (held.value && remaining.value === 0) setTimeout(load, 6000)
})
onUnmounted(() => clearInterval(ticker))

watch(remaining, n => {
  if (!held.value) return
  if (n === 60) announce.value = 'One minute left to pay.'
  else if (n === 20) announce.value = '20 seconds left to pay.'
  else if (n === 0) {
    announce.value = 'The hold has expired. The seats are being released.'
    setTimeout(load, 6000)
  }
})

async function pay() {
  if (!method.value) { error.value = 'Choose a payment method first.'; return }
  busy.value = true
  error.value = ''
  try {
    // The amount is derived server-side from the order — we never send one.
    const it = await api.post('/api/payments/intents', {
      purpose: 'ORDER',
      orderId: Number(id),
      method: method.value
    })
    intent.value = it
    flow.value = 'pay'
  } catch (e) {
    error.value = e.message
    toastErr(e.message)
    await load()
  } finally { busy.value = false }
}

// Called by PaymentStage only after the backend reports a terminal status.
async function onStageDone(status) {
  if (status === 'SUCCEEDED') { await verifyPaid(); return }
  failReason.value = outcomeReason(status)
  flow.value = 'failed'
}

// Success is only ever shown after the *order* comes back PAID from the backend.
async function verifyPaid() {
  flow.value = 'verifying'
  try {
    for (let i = 0; i < 6; i++) {
      await load()
      if (paid.value) break
      await sleep(700)
    }
    await loadUser()
    if (paid.value) {
      flow.value = 'select'
      toastOk(`Payment complete — ${qty.value} ${qty.value === 1 ? 'ticket' : 'tickets'} ready.`)
    } else {
      failReason.value = 'Your payment was accepted, but the order is still being confirmed. Check My orders in a moment.'
      flow.value = 'failed'
    }
  } catch (e) { failReason.value = e.message; flow.value = 'failed' }
}

function retry() {
  intent.value = null
  error.value = ''
  failReason.value = ''
  flow.value = 'select'
  load()
}

async function cancel() {
  busy.value = true
  error.value = ''
  try {
    await api.post(`/api/orders/${id}/cancel`)
    confirmCancel.value = false
    toastOk('Hold cancelled — the seats are available again.')
    router.push('/orders')
  } catch (e) { error.value = e.message; toastErr(e.message); await load() } finally { busy.value = false }
}
</script>

<template>
  <p v-if="loadError" class="error" role="alert">{{ loadError }}</p>
  <p v-else-if="!detail" class="muted">Loading your order…</p>

  <template v-else>
    <header class="head rise">
      <p class="kicker">
        <span class="dot" :class="{ live: held }" aria-hidden="true"></span>
        Order {{ order.orderNo }}
      </p>
      <h1>{{ paid ? 'Payment complete' : held ? 'Pay for your seats' : ORDER_STATUS[order.status] }}</h1>
      <p class="muted">
        Status · <span class="badge" :class="order.status.toLowerCase()">{{ ORDER_STATUS[order.status] }}</span>
      </p>
    </header>

    <!-- CONFIRMED: shown only once the backend reports the order PAID -->
    <template v-if="paid">
      <section class="card done rise">
        <span class="tick" aria-hidden="true">✓</span>
        <h2>You're going!</h2>
        <p class="muted">Your tickets are confirmed. Show the codes at the door.</p>
        <router-link class="link" to="/orders">See all orders →</router-link>
      </section>

      <section class="tickets rise">
        <h2>Your tickets</h2>
        <TicketStub v-for="t in detail.tickets" :key="t.id" :code="t.code" :event="ev?.name"
                    :venue="ev?.venue" :when="fullWhen(ev?.startTime)"
                    :seat="seatLabel(t.seatId)" :section="sectionLabel(t.seatId)" :art="ev" />
      </section>
    </template>

    <div v-else class="grid">
      <!-- order summary -->
      <section class="card summary rise">
        <MediaArt class="summary-art" :event="ev" size="landscape_16_9" />
        <div class="summary-body">
          <h2>{{ ev?.name }}</h2>
          <p class="muted meta">
            <span>{{ ev?.venue }}</span><template v-if="ev?.city"> · {{ ev.city }}</template>
            · {{ fullWhen(ev?.startTime) }}
          </p>

          <div class="breakdown">
            <div v-for="g in grouped" :key="g.section" class="grp">
              <p class="gsec">{{ g.section }}</p>
              <div v-for="r in g.rows" :key="r.row" class="grow">
                <span class="growtag">Row {{ r.row }}</span>
                <ul class="seatnums">
                  <li v-for="s in r.seats" :key="s.id" class="spill">
                    <span class="snum">{{ s.col }}</span>
                    <span class="sprice">{{ money(s.price) }}</span>
                  </li>
                </ul>
              </div>
            </div>
          </div>
          <p class="qty muted">{{ qty }} {{ qty === 1 ? 'seat' : 'seats' }}</p>

          <dl class="totals">
            <div class="trow"><dt>Subtotal</dt><dd>{{ money(subtotal) }}</dd></div>
            <div class="trow">
              <dt>Booking fee <span class="muted" v-if="fee === 0">(included in seat price)</span></dt>
              <dd>{{ money(fee) }}</dd>
            </div>
            <div class="trow total"><dt>Total</dt><dd>{{ money(total) }}</dd></div>
          </dl>
        </div>
      </section>

      <!-- payment panel -->
      <section class="card pay rise" :class="{ urgent: held && urgent }">
        <template v-if="held">
          <p class="lbl">Time left to pay</p>
          <div class="ringwrap">
            <svg class="ring" viewBox="0 0 120 120" aria-hidden="true">
              <circle class="rtrack" cx="60" cy="60" r="54" />
              <circle class="rprog" :class="{ urgent }" cx="60" cy="60" r="54"
                      :stroke-dasharray="CIRC" :stroke-dashoffset="dashOffset" />
            </svg>
            <p class="clock" :class="{ urgent }" role="timer">{{ expiredNow ? '00:00' : clock }}</p>
          </div>
          <p class="muted small centre">Your hold ends at {{ deadlineText }}. Seats are released automatically after that.</p>
          <div class="wallet">
            <span class="lbl">Wallet balance</span>
            <span class="bal" :class="{ short: !affordable }">{{ money(balance) }}</span>
          </div>
        </template>

        <template v-if="held && !expiredNow">
          <!-- step 1: choose a method -->
          <template v-if="flow === 'select'">
            <div class="payment-intro"><h2 class="payhead">Choose how to pay</h2><p class="payment-subtitle">Select a payment method to complete your reservation.</p></div>
            <p v-if="walletShort" class="warn">
              Your wallet is {{ money(total - balance) }} short —
              <router-link to="/wallet">top up</router-link>, or pay by card or QR.
            </p>
            <PaymentMethodPicker v-model="method" :balance="balance" :need="total" />
            <SandboxBadge v-if="cfg && !stripeLive" />
            <p v-else-if="stripeLive" class="railnote">
              Card, Apple Pay and Google Pay are processed by Stripe (test mode).
              Alipay, WeChat Pay and the wallet stay simulated.
            </p>
            <p v-if="error" class="error" role="alert">{{ error }}</p>
            <div class="actions">
              <button :disabled="busy || !method || (method === 'wallet' && walletShort)" @click="pay">
                {{ busy ? 'Starting…' : `Pay ${money(total)}` }}
              </button>
              <button class="quiet" :disabled="busy" @click="confirmCancel = true">Cancel hold</button>
            </div>
          </template>

          <!-- step 2: run the selected method -->
          <PaymentStage v-else-if="flow === 'pay'" :intent="intent"
                        :title="`Paying for ${qty} ${qty === 1 ? 'seat' : 'seats'} at ${ev?.name || 'the event'}`"
                        @done="onStageDone" @retry="retry" />

          <!-- confirming with the backend (never a local success) -->
          <div v-else-if="flow === 'verifying'" class="centre">
            <span class="spinner" aria-hidden="true"></span>
            <p class="ptxt">Confirming your payment…</p>
            <p class="muted small">Checking with the server — we only show a ticket once the backend confirms it.</p>
          </div>

          <!-- failed / cancelled / expired -->
          <div v-else-if="flow === 'failed'" class="centre">
            <span class="xmark" aria-hidden="true">×</span>
            <h2>Payment not completed</h2>
            <p class="muted">{{ failReason }}</p>
            <div class="actions">
              <button @click="retry">Try again</button>
              <router-link class="link2" to="/orders">See my orders</router-link>
            </div>
          </div>
        </template>

        <p v-else-if="held" class="error" role="alert">
          This hold has expired. The seats are being released.
          <router-link to="/">Back to events</router-link>
        </p>
      </section>
    </div>

    <p v-if="!held && !paid" class="card note muted rise">
      {{ ORDER_NOTE[order.status] }} <router-link to="/">Browse events</router-link>
    </p>

    <p class="sr-only" aria-live="polite">{{ announce }}</p>

    <ConfirmDialog :open="confirmCancel" tone="danger" title="Cancel this hold?"
                   message="Your seats will be released and other buyers can take them."
                   confirm-label="Yes, cancel" cancel-label="Keep my seats" :busy="busy"
                   @confirm="cancel" @cancel="confirmCancel = false" />
  </template>
</template>

<style scoped>
.head { margin-bottom: 22px; }
.kicker { display: inline-flex; align-items: center; gap: 8px; margin: 0 0 10px;
  font-size: .74rem; font-weight: 700; letter-spacing: .2em; text-transform: uppercase; color: var(--muted); }
.dot { width: 7px; height: 7px; border-radius: 50%; background: var(--muted); }
.dot.live { background: var(--held); box-shadow: 0 0 0 4px rgba(242, 184, 75, .2); animation: pulse 1.6s var(--ease) infinite; }

.grid { display: grid; grid-template-columns: 1fr 1fr; gap: 18px; align-items: start; }
.card { background: linear-gradient(180deg, var(--surface-2), var(--surface)); border: 1px solid var(--line);
  border-radius: var(--r-lg); padding: 24px; box-shadow: var(--sh-2); }
.card h2 { font-size: 1.35rem; margin-bottom: 4px; }

/* summary */
.summary { padding: 0; overflow: hidden; }
.summary-art { height: 168px; }
.summary-body { padding: 22px 24px 24px; }
.meta { margin: 4px 0 0; font-size: .95rem; }

.breakdown { display: flex; flex-direction: column; gap: 14px; margin: 18px 0 0; }
.grp { border: 1px solid var(--line-soft); border-radius: var(--r-md); padding: 10px 12px; background: rgba(0, 0, 0, .18); }
.gsec { margin: 0 0 8px; font-size: .72rem; font-weight: 700; letter-spacing: .12em; text-transform: uppercase; color: var(--gold-soft); }
.grow { display: flex; align-items: baseline; gap: 10px; padding: 6px 0; border-top: 1px solid var(--line-soft); }
.grow:first-of-type { border-top: 0; }
.growtag { flex: none; width: 62px; font-size: .8rem; font-weight: 700; color: var(--muted); }
.seatnums { list-style: none; display: flex; flex-wrap: wrap; gap: 8px; padding: 0; margin: 0; }
.spill { display: inline-flex; align-items: center; gap: 7px; min-height: 32px; padding: 0 10px;
  font-size: .82rem; color: var(--ink-2); background: var(--glass); border: 1px solid var(--glass-brd); border-radius: var(--r-pill); }
.snum { display: grid; place-items: center; width: 20px; height: 20px; border-radius: 50%;
  background: linear-gradient(180deg, var(--accent-hi), var(--accent)); color: var(--accent-ink); font-weight: 800; font-size: .72rem; }
.sprice { color: var(--muted); font-variant-numeric: tabular-nums; }
.qty { margin: 14px 0 0; font-size: .9rem; }

.totals { margin: 16px 0 0; padding-top: 14px; border-top: 1px solid var(--line); }
.trow { display: flex; justify-content: space-between; align-items: baseline; padding: 5px 0; }
.trow dt { color: var(--muted); }
.trow dd { margin: 0; font-variant-numeric: tabular-nums; color: var(--ink-2); }
.trow.total { margin-top: 8px; padding-top: 12px; border-top: 1px solid var(--line); font-size: 1.05rem; }
.trow.total dt { color: var(--ink); font-weight: 700; }
.trow.total dd { font-family: var(--font-display); font-size: 1.6rem; color: var(--gold-soft); }

/* payment panel */
.pay.urgent { border-color: rgba(255, 144, 128, .5); box-shadow: 0 0 0 1px rgba(255, 144, 128, .25), var(--sh-2); }
.payment-intro { margin: 0 0 16px; }
.payhead { font-size: clamp(1.2rem,2vw,1.42rem); line-height:1.25; margin: 0 0 5px; }
.payment-subtitle { margin:0; max-width:42ch; color:var(--muted); font-size:.86rem; line-height:1.5; }
.lbl { margin: 0; font-size: .72rem; font-weight: 700; letter-spacing: .16em; text-transform: uppercase; color: var(--muted); }
.small { font-size: .82rem; margin: 0; }
.centre { text-align: center; }
.ptxt { margin: 0; font-family: var(--font-display); font-size: 1.25rem; font-weight: 700; }
.clock { font-family: var(--font-display); font-size: clamp(1.85rem, 4.4vw, 2.4rem); line-height: 1;
  font-weight: 700; font-variant-numeric: tabular-nums; margin: 0; letter-spacing: -.02em; }
.clock.urgent { color: var(--danger); }
.ringwrap { position: relative; width: 150px; height: 150px; margin: 12px auto 16px; }
.ring { width: 100%; height: 100%; transform: rotate(-90deg); }
.rtrack { fill: none; stroke: rgba(0, 0, 0, .45); stroke-width: 8; }
.rprog { fill: none; stroke: var(--gold); stroke-width: 8; stroke-linecap: round;
  transition: stroke-dashoffset .6s linear, stroke var(--t); }
.rprog.urgent { stroke: var(--danger); }
.ringwrap .clock { position: absolute; inset: 0; display: grid; place-items: center; }

.wallet { display: flex; justify-content: space-between; align-items: baseline; margin-top: 16px;
  padding: 14px 16px; border: 1px solid var(--line); border-radius: var(--r-md); background: rgba(0, 0, 0, .22); }
.wallet .bal { font-family: var(--font-display); font-size: 1.5rem; color: var(--gold-soft); }
.wallet .bal.short { color: var(--danger); }
.warn { margin: 0 0 14px; padding:10px 12px; border-radius:var(--r-sm); background:rgba(242,184,75,.08); font-size: .86rem; line-height:1.5; color: var(--held); }

.actions { display: flex; gap: 12px; flex-wrap: wrap; align-items: center; margin-top: 18px; }
.actions button { flex: 1 1 auto; }
.link2 { font-weight: 700; }
.pay :deep(.sandbox) { margin-top: 16px; }
.pay :deep(.methods) { margin-top: 0; }
.railnote { margin: 16px 0 0; font-size: .82rem; color: var(--muted); }

/* spinner */
.spinner { width: 42px; height: 42px; border-radius: 50%; margin: 6px auto 12px; display: block;
  border: 3px solid rgba(255, 255, 255, .16); border-top-color: var(--accent); animation: spin .8s linear infinite; }
@keyframes spin { to { transform: rotate(360deg); } }

/* paid confirmation */
.done { text-align: center; display: flex; flex-direction: column; align-items: center; gap: 4px; padding: 40px 24px; }
.tick { position: relative; display: grid; place-items: center; width: 62px; height: 62px; border-radius: 50%; margin-bottom: 8px;
  font-size: 2rem; color: var(--accent-ink); background: linear-gradient(180deg, #9ff0c6, var(--ok));
  box-shadow: 0 0 0 6px rgba(116, 214, 164, .16);
  animation: tickpop .5s var(--ease) both, glowpulse 2.6s var(--ease) .6s infinite; }
.tick::after { content: ''; position: absolute; inset: 0; border-radius: 50%; border: 2px solid var(--ok);
  animation: burst .9s var(--ease) .12s both; }
@keyframes tickpop { 0% { transform: scale(.4); opacity: 0; } 60% { transform: scale(1.14); } 100% { transform: scale(1); opacity: 1; } }
.done h2 { margin: 6px 0 2px; }
.link { font-weight: 700; }

.xmark { display: grid; place-items: center; width: 54px; height: 54px; margin: 0 auto 10px; border-radius: 50%;
  font-size: 1.9rem; line-height: 1; color: var(--danger); border: 2px solid var(--danger); background: rgba(255, 144, 128, .1);
  animation: pop .4s var(--ease) both; }
.centre h2 { font-size: 1.4rem; }

.note { margin-top: 18px; }
.tickets { margin-top: 28px; max-width: 760px; }

@media (max-width: 720px) {
  .grid { grid-template-columns: 1fr; }
  .card { padding:20px; }
}
@media (max-width: 480px) {
  .rowtag, .growtag { width: 54px; }
}
@media (prefers-reduced-motion: reduce) {
  .dot.live, .tick, .tick::after, .xmark, .spinner { animation: none; }
  .rprog { transition: none; }
}
</style>
