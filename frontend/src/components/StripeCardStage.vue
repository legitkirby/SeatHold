<script setup>
// Stripe (TEST mode) card authorisation for card / Apple Pay / Google Pay.
//
// The card details are entered straight into Stripe's own iframe — they never reach this app. A
// payment only becomes SUCCEEDED once the *backend* has confirmed it with Stripe, so after the
// element reports success we ask the server to reconcile (POST /api/payments/{id}/sync). The
// browser is never trusted to declare its own success.
import { ref, computed, onMounted, onBeforeUnmount } from 'vue'
import api from '../api'
import { money } from '../lib/format'
import { isTerminal } from '../lib/payment'
import { stripeForKey } from '../lib/stripe'
import { usePaymentConfig } from '../lib/paymentConfig'

const props = defineProps({
  intent: { type: Object, required: true }, // a created PaymentIntentView with mode === 'STRIPE'
  title: { type: String, default: '' }
})
const emit = defineEmits(['done'])

// loading → ready → confirming → settling → (done | pending | error)
const phase = ref('loading')
const error = ref('')
const host = ref(null)
const amount = computed(() => Number(props.intent.amount || 0))

const cfg = usePaymentConfig()
let stripe = null
let elements = null
let element = null
const sleep = ms => new Promise(r => setTimeout(r, ms))

// Match the app's "velvet theatre" palette so the card form doesn't look bolted on.
const appearance = {
  theme: 'night',
  variables: {
    colorPrimary: '#ff6b4a',
    colorBackground: '#1c0b0f',
    colorText: '#f8f0ed',
    colorTextSecondary: '#b69b98',
    colorDanger: '#ff9080',
    fontFamily: "'Archivo', system-ui, -apple-system, 'Segoe UI', sans-serif",
    borderRadius: '12px'
  },
  rules: {
    '.Input': { border: '1px solid rgba(255, 255, 255, .10)', backgroundColor: 'rgba(0, 0, 0, .24)', boxShadow: 'none' },
    '.Input:focus': { border: '1px solid #ff6b4a', boxShadow: '0 0 0 3px rgba(255, 107, 74, .22)' },
    '.Label': { color: '#b69b98', fontWeight: '700', fontSize: '.78rem', letterSpacing: '.04em' },
    '.Tab': { border: '1px solid rgba(255, 255, 255, .10)', backgroundColor: 'rgba(0, 0, 0, .18)' },
    '.Tab--selected': { borderColor: '#e8b45e', backgroundColor: 'rgba(242, 184, 75, .10)' }
  }
}

async function setup() {
  try {
    stripe = await stripeForKey(cfg.value?.publishableKey)
    if (!stripe) throw new Error('Card payments are not configured on the server.')
    if (!props.intent.clientSecret) throw new Error('This payment has no card session.')
    elements = stripe.elements({ clientSecret: props.intent.clientSecret, appearance })
    element = elements.create('payment', { layout: 'tabs' })
    element.mount(host.value)
    element.on('ready', () => { if (phase.value === 'loading') phase.value = 'ready' })
    // Belt and braces: never leave the form stuck if 'ready' fires before we subscribed.
    setTimeout(() => { if (phase.value === 'loading') phase.value = 'ready' }, 1500)
  } catch (e) {
    error.value = e.message || 'Could not start the card form.'
    phase.value = 'error'
  }
}

async function pay() {
  if (phase.value !== 'ready' || !stripe) return
  phase.value = 'confirming'
  error.value = ''
  let err
  try {
    ;({ error: err } = await stripe.confirmPayment({
      elements,
      confirmParams: { return_url: window.location.href },
      redirect: 'if_required' // stay on the page for card / wallet; only redirect when truly required
    }))
  } catch (e) {
    err = e
  }
  if (err) {
    error.value = err.message || 'The card was declined.'
    phase.value = 'ready'
    return
  }
  await reconcile()
}

// Ask our backend to confirm the charge with Stripe; it owns the single settlement path.
async function reconcile() {
  phase.value = 'settling'
  for (let i = 0; i < 12; i++) {
    try {
      const it = await api.post(`/api/payments/${props.intent.id}/sync`)
      if (isTerminal(it.status)) { emit('done', it.status); return }
    } catch { /* transient — keep trying */ }
    await sleep(1000)
  }
  phase.value = 'pending' // still not confirmed: stay honest rather than claim success
}

onMounted(setup)
onBeforeUnmount(() => { try { element?.destroy() } catch { /* already gone */ } })
</script>

<template>
  <div class="stripestage">
    <p v-if="title" class="samt">{{ title }}</p>

    <div ref="host" class="el" aria-label="Card payment form"></div>

    <p v-if="phase === 'loading'" class="note">
      <span class="spinner sm" aria-hidden="true"></span> Loading the secure card form…
    </p>

    <p v-if="error" class="error" role="alert">{{ error }}</p>

    <div v-if="phase !== 'error'" class="btns">
      <button :disabled="phase !== 'ready'" @click="pay">
        {{ phase === 'confirming' ? 'Processing…'
          : phase === 'settling' ? 'Confirming with the bank…'
            : `Pay ${money(amount)}` }}
      </button>
    </div>

    <p class="hint">
      Stripe test mode — use card <strong>4242 4242 4242 4242</strong>, any future expiry and any CVC.
      No real money moves.
    </p>

    <p v-if="phase === 'pending'" class="pending">
      Stripe accepted the card, but we're still confirming the payment.
      <button class="linkish" @click="reconcile">Check again</button>
    </p>
  </div>
</template>

<style scoped>
.stripestage { display: flex; flex-direction: column; gap: 14px; }
.samt { margin: 0; font-size: .95rem; color: var(--ink-2); }

.el {
  min-height: 96px; padding: 14px 14px 6px; border-radius: var(--r-md);
  border: 1px solid var(--line); background: rgba(0, 0, 0, .24);
}

.note { display: flex; align-items: center; gap: 8px; margin: 0; font-size: .86rem; color: var(--muted); }
.spinner { width: 16px; height: 16px; border-radius: 50%; border: 2px solid rgba(255, 255, 255, .16);
  border-top-color: var(--accent); animation: spin .8s linear infinite; }
@keyframes spin { to { transform: rotate(360deg); } }

.btns { display: flex; gap: 10px; }
.btns button { flex: 1 1 auto; }

.hint { margin: 0; font-size: .8rem; color: var(--muted); }
.hint strong { color: var(--gold-soft); font-variant-numeric: tabular-nums; }

.pending { margin: 0; font-size: .86rem; color: var(--held); }
.linkish { min-height: 0; padding: 0; background: none; border: 0; box-shadow: none; color: var(--link);
  text-decoration: underline; text-underline-offset: 3px; font-weight: 700; font-size: inherit; }
.linkish:hover:not(:disabled) { color: var(--ink-2); transform: none; filter: none; box-shadow: none; }

@media (prefers-reduced-motion: reduce) { .spinner { animation: none; } }
</style>
