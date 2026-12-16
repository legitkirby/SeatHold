<script setup>
// The shared in-progress payment experience.
//
// Live card payments (mode STRIPE) are delegated to StripeCardStage, which renders Stripe Elements
// and lets the backend confirm the charge. Every other method keeps the sandbox experience, which is
// deliberately sandbox-honest: it carries the persistent "simulated payment" badge, and a payment
// only ever completes through the same backend verification path a real provider webhook would use
// (POST /api/payments/{id}/simulate). The component never declares success on its own — it reports
// the backend status to the parent via `done`.
import { ref, computed, watch, onMounted, onUnmounted } from 'vue'
import api from '../api'
import PayLogo from './PayLogo.vue'
import SandboxBadge from './SandboxBadge.vue'
import StripeCardStage from './StripeCardStage.vue'
import { money } from '../lib/format'
import { methodKind, methodLabel, isTerminal, qrImageUrl } from '../lib/payment'

const props = defineProps({
  intent: { type: Object, required: true }, // a created PaymentIntentView
  title: { type: String, default: '' }
})
const emit = defineEmits(['done', 'retry'])

const kind = computed(() => methodKind(props.intent.method))
const method = computed(() => props.intent.method)
const amount = computed(() => Number(props.intent.amount || 0))
// mode STRIPE means the card rails are live: Stripe Elements drives the whole interaction.
const isStripe = computed(() => props.intent.mode === 'STRIPE')

const status = ref(props.intent.status)
const busy = ref(false)
const error = ref('')
const qrFailed = ref(false)
// card: a realistic "authorising" beat before the explicit sandbox step
const cardPhase = ref(kind.value === 'card' ? 'processing' : 'ready')

const now = ref(Date.now())
let ticker = null, poller = null, phaseTimer = null

const expiresAt = computed(() => (props.intent.expiresAt ? new Date(props.intent.expiresAt).getTime() : 0))
const hasExpiry = computed(() => expiresAt.value > 0)
const secsLeft = computed(() => (hasExpiry.value ? Math.max(0, Math.floor((expiresAt.value - now.value) / 1000)) : 0))
const clock = computed(() =>
  `${String(Math.floor(secsLeft.value / 60)).padStart(2, '0')}:${String(secsLeft.value % 60).padStart(2, '0')}`)
const pending = computed(() => !isTerminal(status.value))
const qr = computed(() => qrImageUrl(props.intent.qrPayload))

function stop() {
  clearInterval(ticker); clearInterval(poller); clearTimeout(phaseTimer)
  ticker = poller = phaseTimer = null
}
function finish(s) { stop(); emit('done', s || status.value) }

function apply(it) {
  if (!it) return
  status.value = it.status
  if (isTerminal(it.status)) finish(it.status)
}

async function poll() {
  try { apply(await api.get(`/api/payments/${props.intent.id}`)) } catch { /* transient: keep polling */ }
}

async function simulate(outcome) {
  if (busy.value || !pending.value) return
  busy.value = true; error.value = ''
  try {
    apply(await api.post(`/api/payments/${props.intent.id}/simulate`, { outcome }))
  } catch (e) { error.value = e.message } finally { busy.value = false }
}

onMounted(() => {
  if (isTerminal(status.value)) { finish(status.value); return }
  ticker = setInterval(() => { now.value = Date.now() }, 1000)
  if (isStripe.value) return   // Stripe Elements reports the outcome itself, then we reconcile
  if (kind.value === 'card') phaseTimer = setTimeout(() => { cardPhase.value = 'await' }, 1500)
  // poll for server-side transitions (QR scan, expiry) — not for the wallet, which settles inline
  if (kind.value !== 'wallet') poller = setInterval(poll, 2000)
})
watch(secsLeft, n => {
  if (hasExpiry.value && pending.value && n === 0) { status.value = 'EXPIRED'; finish('EXPIRED') }
})
onUnmounted(stop)
</script>

<template>
  <div class="stage">
    <SandboxBadge v-if="!isStripe" />
    <p v-else class="railbadge" role="note">
      <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 3l7 3v5c0 4.4-3 8.3-7 9.5C8 19.3 5 15.4 5 11V6l7-3z"
        fill="none" stroke="currentColor" stroke-width="1.7" stroke-linejoin="round" />
        <path d="M8.8 12l2.2 2.2L15.4 10" fill="none" stroke="currentColor" stroke-width="1.7"
          stroke-linecap="round" stroke-linejoin="round" /></svg>
      Secured by Stripe · test mode
    </p>

    <header class="shead">
      <span class="glyph"><PayLogo :name="method === 'card' ? 'card' : method" :size="30" /></span>
      <div class="smeta">
        <p class="skicker">{{ methodLabel(method) }}</p>
        <p class="samt" v-if="title">{{ title }}</p>
        <p class="samt muted" v-else>Amount due</p>
      </div>
      <p class="svalue">{{ money(amount) }}</p>
    </header>

    <p v-if="hasExpiry && pending" class="expiry" :class="{ urgent: secsLeft <= 30 }">
      <span>Expires in</span> <strong role="timer">{{ clock }}</strong>
    </p>

    <!-- STRIPE (test mode): card / Apple Pay / Google Pay confirmed in Stripe Elements -->
    <StripeCardStage v-if="isStripe && pending" :intent="intent" :title="title" @done="finish" />

    <!-- CARD: processing → explicit sandbox authorisation -->
    <template v-else-if="kind === 'card' && pending">
      <div v-if="cardPhase === 'processing'" class="centre">
        <span class="spinner" aria-hidden="true"></span>
        <p class="big">Authorising your card…</p>
        <p class="muted small">Contacting your provider. Please keep this page open.</p>
      </div>
      <div v-else class="centre">
        <p class="big">Confirm payment</p>
        <p class="muted small">
          {{ methodLabel(method) }} · {{ money(amount) }}. This is a demo checkout — no real money moves.
        </p>
        <div class="btns">
          <button :disabled="busy" @click="simulate('success')">
            {{ busy ? 'Processing…' : `Pay ${money(amount)}` }}
          </button>
          <button class="quiet" :disabled="busy" @click="simulate('cancel')">Cancel</button>
        </div>
      </div>
    </template>

    <!-- QR: alipay / wechat -->
    <template v-else-if="kind === 'qr' && pending">
      <div class="qrbox">
        <div class="qrimgwrap">
          <img v-if="!qrFailed" :src="qr" width="240" height="240"
               :alt="`Simulated ${methodLabel(method)} payment QR code`" @error="qrFailed = true" />
          <div v-else class="qrfail">
            <p class="big">QR service unavailable</p>
            <p class="muted small">Scan payload:</p>
            <code>{{ intent.qrPayload }}</code>
          </div>
          <span class="qrscrim" aria-hidden="true">DEMO</span>
        </div>
        <p class="big">Scan to pay {{ money(amount) }}</p>
        <p class="muted small">
          Open {{ methodLabel(method) }} and scan the code to complete your booking.
          Demo checkout — no real money moves.
        </p>
      </div>
      <p class="polling"><span class="spinner sm" aria-hidden="true"></span> Waiting for confirmation…</p>
      <div class="btns">
        <button :disabled="busy" @click="simulate('success')">
          {{ busy ? 'Processing…' : "I've paid" }}
        </button>
        <button class="linkish" :disabled="busy" @click="simulate('cancel')">Cancel payment</button>
      </div>
    </template>

    <!-- WALLET / fallback: wait for the backend to settle -->
    <template v-else-if="pending">
      <div class="centre">
        <span class="spinner" aria-hidden="true"></span>
        <p class="big">Processing {{ methodLabel(method) }}…</p>
      </div>
      <div class="btns"><button class="quiet" @click="poll">Refresh status</button></div>
    </template>

    <p v-if="error" class="error" role="alert">{{ error }}</p>
  </div>
</template>

<style scoped>
.stage { display: flex; flex-direction: column; gap: 16px; }
.shead { display: grid; grid-template-columns: auto 1fr auto; align-items: center; gap: 14px;
  padding: 14px 16px; border: 1px solid var(--line); border-radius: var(--r-md); background: rgba(0, 0, 0, .24); }
.railbadge { display: inline-flex; align-items: center; gap: 8px; align-self: flex-start;
  margin: 0; padding: 7px 13px; border-radius: var(--r-pill);
  font-size: .78rem; font-weight: 800; letter-spacing: .02em;
  color: var(--ok); background: rgba(116, 214, 164, .1); border: 1px solid rgba(116, 214, 164, .4); }
.railbadge svg { width: 16px; height: 16px; }
.glyph { display: grid; place-items: center; width: 46px; height: 46px; border-radius: var(--r-sm);
  background: rgba(0, 0, 0, .35); border: 1px solid var(--line); }
.skicker { margin: 0; font-size: .72rem; font-weight: 800; letter-spacing: .14em; text-transform: uppercase; color: var(--muted); }
.samt { margin: 2px 0 0; font-size: .95rem; color: var(--ink-2); }
.svalue { margin: 0; font-family: var(--font-display); font-size: 1.6rem; font-weight: 700; color: var(--gold-soft); font-variant-numeric: tabular-nums; }

.expiry { margin: 0; text-align: center; font-size: .86rem; color: var(--muted); font-variant-numeric: tabular-nums; }
.expiry strong { color: var(--ink); font-size: 1rem; }
.expiry.urgent, .expiry.urgent strong { color: var(--danger); }

.centre { text-align: center; display: flex; flex-direction: column; align-items: center; gap: 8px; padding: 8px 0; }
.big { font-family: var(--font-display); font-size: 1.25rem; font-weight: 700; margin: 0; }
.small { font-size: .84rem; margin: 0; max-width: 42ch; }
.btns { display: flex; flex-wrap: wrap; gap: 10px; }
.btns button { flex: 1 1 auto; }
.linkish { min-height: 38px; padding: 0 12px; background: none; border: 0; box-shadow: none; color: var(--muted);
  text-decoration: underline; text-underline-offset: 3px; font-weight: 600; }
.linkish:hover:not(:disabled) { color: var(--ink-2); transform: none; filter: none; box-shadow: none; }

/* processing spinner */
.spinner { width: 42px; height: 42px; border-radius: 50%;
  border: 3px solid rgba(255, 255, 255, .16); border-top-color: var(--accent);
  animation: spin .8s linear infinite; }
.spinner.sm { width: 16px; height: 16px; border-width: 2px; }
@keyframes spin { to { transform: rotate(360deg); } }

/* QR */
.qrbox { display: flex; flex-direction: column; align-items: center; gap: 10px; text-align: center; }
.qrimgwrap { position: relative; padding: 12px; border-radius: var(--r-md);
  background: #fff; box-shadow: var(--sh-2); }
.qrimgwrap img { display: block; border-radius: 6px; }
.qrfail { width: 240px; padding: 18px; color: #111; }
.qrfail .big { color: #111; font-size: 1.05rem; }
.qrfail code { display: block; margin-top: 6px; font-size: .7rem; word-break: break-all; color: #333; }
.qrscrim { position: absolute; right: 8px; bottom: 8px; padding: 4px 9px; border-radius: var(--r-pill);
  font-size: .62rem; font-weight: 800; letter-spacing: .16em; color: #7a4a12; background: rgba(242, 184, 75, .9); }
.polling { display: flex; align-items: center; justify-content: center; gap: 8px; margin: 0;
  font-size: .86rem; color: var(--muted); }
</style>
