<script setup>
import { ref, computed, onMounted } from 'vue'
import api from '../api'
import { session, loadUser } from '../session'
import PaymentMethodPicker from '../components/PaymentMethodPicker.vue'
import PaymentStage from '../components/PaymentStage.vue'
import SandboxBadge from '../components/SandboxBadge.vue'
import PayLogo from '../components/PayLogo.vue'
import { money, money0, fullWhen } from '../lib/format'
import { methodLabel, outcomeReason } from '../lib/payment'
import { usePaymentConfig } from '../lib/paymentConfig'
import { toastOk, toastErr } from '../lib/toast'

// ---------------------------------------------------------------------------
// A real top-up flow: amount → method → review → confirm. A top-up only ever
// changes the balance once the *backend* reports the intent SUCCEEDED, so the
// balance and history below are always re-read from the server, never set from
// a local flag.
// ---------------------------------------------------------------------------
const QUICK = [50, 100, 200, 500]
const MAX = 10000 // payment.max-topup-amount in service-payment
const sleep = ms => new Promise(r => setTimeout(r, ms))

const amount = ref(100)
const method = ref('')
const step = ref(1)        // 1 amount · 2 method · 3 review
const stage = ref('form')  // form | pay | verifying | success | failed
const intent = ref(null)
const error = ref('')
const busy = ref(false)
const failReason = ref('')

// Whether the live card rail (Stripe, test mode) is configured — drives the badge copy.
const cfg = usePaymentConfig()
const stripeLive = computed(() => cfg.value?.mode === 'STRIPE')

const balance = computed(() => Number(session.user?.balance ?? 0))
const amt = computed(() => Number(amount.value))
const validAmount = computed(() => Number.isFinite(amt.value) && amt.value > 0 && amt.value <= MAX)
const tooBig = computed(() => Number.isFinite(amt.value) && amt.value > MAX)
// The backend credits the wallet the full amount (settle → userClient.credit),
// so a top-up carries no fee and nothing is deducted.
const fee = 0
const total = computed(() => amt.value + fee)

const marksFor = m => (m === 'card' ? ['visa', 'mastercard'] : [m])

// ------------------------------------------------------------ transactions
const txns = ref([])
const txLoading = ref(true)

async function loadTxns() {
  try {
    const list = await api.get('/api/users/me/transactions')
    txns.value = Array.isArray(list) ? list : (list?.items || [])
  } catch {
    txns.value = [] // the history endpoint is best-effort; failure just means "nothing to show"
  } finally { txLoading.value = false }
}

const txDir = t => {
  const raw = String(t.type ?? t.kind ?? t.category ?? '').toUpperCase()
  if (raw.includes('TOP') || raw.includes('CREDIT') || raw.includes('DEPOSIT')) return 1
  if (raw.includes('ORDER') || raw.includes('PAY') || raw.includes('DEBIT') || raw.includes('SPEND')) return -1
  return Number(t.amount ?? 0) < 0 ? -1 : 1
}
const txLabel = t => {
  const raw = String(t.type ?? t.kind ?? t.category ?? '').toUpperCase()
  if (raw.includes('TOP') || raw.includes('CREDIT') || raw.includes('DEPOSIT')) return 'Top-up'
  if (raw.includes('ORDER') || raw.includes('PAY') || raw.includes('DEBIT') || raw.includes('SPEND')) return 'Payment'
  return raw ? raw.charAt(0) + raw.slice(1).toLowerCase().replace(/_/g, ' ') : 'Wallet activity'
}
const txWhen = t => t.createdAt ?? t.date ?? t.time ?? t.timestamp ?? null
const txAmount = t => money(Math.abs(Number(t.amount ?? 0)))
const txClass = t => String(t.status ?? '').toLowerCase()

// ------------------------------------------------------------ step flow
function next() {
  error.value = ''
  if (step.value === 1 && !validAmount.value) { error.value = 'Enter an amount to continue.'; return }
  if (step.value === 2 && !method.value) { error.value = 'Choose a payment method to continue.'; return }
  if (step.value < 3) step.value++
}
function back() { error.value = ''; if (step.value > 1) step.value-- }

async function pay() {
  if (!validAmount.value || !method.value) return
  busy.value = true
  error.value = ''
  try {
    // TOPUP requires the client to send the amount (there is no order to derive it from).
    const it = await api.post('/api/payments/intents', {
      purpose: 'TOPUP',
      amount: amt.value,
      method: method.value
    })
    intent.value = it
    stage.value = 'pay'
  } catch (e) {
    error.value = e.message
    toastErr(e.message)
  } finally { busy.value = false }
}

// PaymentStage only reports a backend-terminal status.
async function onStageDone(status) {
  if (status === 'SUCCEEDED') { await verifySuccess(); return }
  failReason.value = outcomeReason(status)
  stage.value = 'failed'
}

// The balance is only trusted after the server reflects the credit.
async function verifySuccess() {
  stage.value = 'verifying'
  const before = balance.value
  try {
    for (let i = 0; i < 6; i++) {
      await loadUser()
      if (balance.value !== before) break
      await sleep(700)
    }
    await loadTxns()
    stage.value = 'success'
    toastOk(`Wallet topped up by ${money(amt.value)}.`)
  } catch (e) {
    failReason.value = e.message
    stage.value = 'failed'
  }
}

function retryPay() {
  intent.value = null; error.value = ''; failReason.value = ''
  stage.value = 'form'; step.value = 3
}
function again() {
  intent.value = null; error.value = ''; failReason.value = ''
  stage.value = 'form'; step.value = 1
}

onMounted(async () => {
  if (!session.user) await loadUser()
  await loadTxns()
})
</script>

<template>
  <header class="head rise">
    <p class="kicker">Funds</p>
    <h1>Top up wallet</h1>
    <p class="muted">Add credit so you can pay for seat holds in one tap.</p>
  </header>

  <div class="wrap">
    <!-- ---------------------------------------------------------- balance / history -->
    <div class="side">
      <section class="balance rise" aria-label="Current balance">
        <p class="lbl">Current balance</p>
        <p v-if="session.user" class="figure">{{ money(balance) }}</p>
        <p v-else class="figure muted">—</p>
      </section>

      <section class="card history rise" aria-label="Wallet activity">
        <h2 class="h2">Recent activity</h2>
        <p v-if="txLoading" class="muted small">Loading…</p>
        <p v-else-if="!txns.length" class="muted small">No wallet activity yet. Your top-ups will appear here.</p>
        <ul v-else class="txlist">
          <li v-for="(t, i) in txns" :key="t.id ?? i" class="txrow">
            <div class="txt">
              <span class="ttype">{{ txLabel(t) }}</span>
              <span class="tdate muted">{{ txWhen(t) ? fullWhen(txWhen(t)) : '—' }}</span>
            </div>
            <div class="tright">
              <span class="tamt" :class="{ neg: txDir(t) < 0 }">
                {{ txDir(t) < 0 ? '−' : '+' }}{{ txAmount(t) }}
              </span>
              <span v-if="t.status" class="badge" :class="txClass(t)">{{ t.status }}</span>
            </div>
          </li>
        </ul>
      </section>
    </div>

    <!-- ---------------------------------------------------------- top-up flow -->
    <section class="card flow rise">
      <SandboxBadge v-if="cfg && !stripeLive" />
      <p v-else-if="stripeLive" class="railnote">
        Card, Apple Pay and Google Pay top-ups are processed by Stripe (test mode).
        Alipay and WeChat Pay stay simulated.
      </p>

      <!-- form: amount → method → review -->
      <template v-if="stage === 'form'">
        <ol class="steps" aria-label="Top-up steps">
          <li v-for="n in 3" :key="n" :class="{ on: step === n, done: step > n }">
            <span class="num" aria-hidden="true">{{ step > n ? '✓' : n }}</span>
            <span class="slbl">{{ ['Amount', 'Method', 'Review'][n - 1] }}</span>
          </li>
        </ol>

        <!-- step 1 — amount -->
        <div v-if="step === 1" class="pane">
          <h2 class="ph">How much would you like to add?</h2>
          <div class="quick" role="group" aria-label="Quick amounts">
            <button v-for="q in QUICK" :key="q" type="button" class="quiet"
                    :class="{ on: amt === q }" @click="amount = q">{{ money0(q) }}</button>
          </div>
          <label class="amtfield">Amount
            <input v-model.number="amount" type="number" min="1" :max="MAX" step="1" inputmode="decimal" />
          </label>
          <p v-if="tooBig" class="error" role="alert">The maximum top-up is {{ money(MAX) }}.</p>
        </div>

        <!-- step 2 — method -->
        <div v-else-if="step === 2" class="pane">
          <h2 class="ph">Choose a payment method</h2>
          <p class="muted small mb">Paying {{ money(amt) }} into your wallet.</p>
          <PaymentMethodPicker v-model="method" :balance="balance" :need="amt" :allow-wallet="false" />
          <p class="tiny muted">You can't top up a wallet with the same wallet — pick any other method.</p>
        </div>

        <!-- step 3 — review -->
        <div v-else class="pane">
          <h2 class="ph">Review your top-up</h2>
          <dl class="review">
            <div class="rrow">
              <dt>Amount</dt><dd>{{ money(amt) }}</dd>
            </div>
            <div class="rrow">
              <dt>Method</dt>
              <dd class="rmethod">
                <span class="marks">
                  <PayLogo v-for="mk in marksFor(method)" :key="mk" :name="mk" :size="22" />
                </span>
                {{ methodLabel(method) }}
              </dd>
            </div>
            <div class="rrow">
              <dt>Fee</dt>
              <dd>{{ money(fee) }} <span class="muted tiny">(none — credited in full)</span></dd>
            </div>
            <div class="rrow total">
              <dt>Total to pay</dt><dd>{{ money(total) }}</dd>
            </div>
          </dl>
          <p class="muted small mt">{{ money(amt) }} will be credited to your wallet once the payment is confirmed.</p>
        </div>

        <p v-if="error" class="error" role="alert">{{ error }}</p>

        <div class="actions">
          <button v-if="step > 1" class="quiet" :disabled="busy" @click="back">Back</button>
          <button v-if="step < 3" :disabled="step === 1 ? !validAmount : !method" @click="next">Continue</button>
          <button v-else :disabled="busy || !validAmount || !method" @click="pay">
            {{ busy ? 'Starting…' : `Confirm & pay ${money(total)}` }}
          </button>
        </div>
      </template>

      <!-- per-method experience -->
      <PaymentStage v-else-if="stage === 'pay'" :intent="intent"
                    :title="`Topping up ${money(amt)}`"
                    @done="onStageDone" @retry="retryPay" />

      <!-- confirming with the backend (never a local success) -->
      <div v-else-if="stage === 'verifying'" class="centre">
        <span class="spinner" aria-hidden="true"></span>
        <p class="ptxt">Confirming your top-up…</p>
        <p class="muted small">Checking with the server — your balance updates only once it's confirmed.</p>
      </div>

      <!-- success: only after the backend reports SUCCEEDED -->
      <div v-else-if="stage === 'success'" class="centre">
        <span class="tick" aria-hidden="true">✓</span>
        <h2>Top-up complete</h2>
        <p class="muted">{{ money(amt) }} was added to your wallet.</p>
        <p class="newbal">New balance <strong>{{ money(balance) }}</strong></p>
        <div class="actions">
          <button @click="again">Top up again</button>
        </div>
      </div>

      <!-- failed / cancelled / expired -->
      <div v-else-if="stage === 'failed'" class="centre">
        <span class="xmark" aria-hidden="true">×</span>
        <h2>Top-up not completed</h2>
        <p class="muted">{{ failReason }}</p>
        <p class="muted small">Your balance is unchanged.</p>
        <div class="actions">
          <button @click="retryPay">Try again</button>
        </div>
      </div>
    </section>
  </div>
</template>

<style scoped>
.head { margin-bottom: 22px; }
.kicker { margin: 0 0 8px; font-size: .74rem; font-weight: 700; letter-spacing: .2em;
  text-transform: uppercase; color: var(--muted); }

.wrap { display: grid; grid-template-columns: 0.85fr 1.15fr; gap: 18px; align-items: start; max-width: 860px; }
.side { display: flex; flex-direction: column; gap: 18px; }

.balance {
  position: relative; overflow: hidden; padding: 22px 22px;
  border: 1px solid var(--line); border-radius: var(--r-lg);
  background:
    radial-gradient(120% 120% at 100% 0%, rgba(232, 180, 94, .2), transparent 58%),
    linear-gradient(160deg, var(--surface-2), var(--surface));
  box-shadow: var(--sh-2);
}
.balance::before { content: ''; position: absolute; left: 0; top: 0; bottom: 0; width: 5px;
  background: linear-gradient(180deg, var(--gold-soft), var(--accent)); }
.lbl { margin: 0; font-size: .74rem; font-weight: 700; letter-spacing: .18em;
  text-transform: uppercase; color: var(--muted); }
.figure { font-family: var(--font-display); font-size: clamp(1.7rem, 3.6vw, 2.2rem); line-height: 1;
  margin: 10px 0 0; color: var(--gold-soft); font-variant-numeric: tabular-nums; }

.card { padding: 24px; border: 1px solid var(--line); border-radius: var(--r-lg);
  background: linear-gradient(180deg, var(--surface-2), var(--surface)); box-shadow: var(--sh-2); }
.h2 { font-size: 1.15rem; margin: 0 0 12px; }
.small { font-size: .84rem; }
.tiny { font-size: .76rem; }
.railnote { margin: 0; font-size: .82rem; color: var(--muted); }
.mb { margin: 0 0 14px; }

/* history */
.txlist { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; }
.txrow { display: flex; justify-content: space-between; align-items: center; gap: 12px;
  padding: 11px 0; border-top: 1px solid var(--line-soft); }
.txrow:first-child { border-top: 0; }
.txt { display: flex; flex-direction: column; min-width: 0; }
.ttype { font-weight: 700; color: var(--ink); font-size: .92rem; }
.tdate { font-size: .78rem; }
.tright { display: flex; flex-direction: column; align-items: flex-end; gap: 4px; }
.tamt { font-variant-numeric: tabular-nums; font-weight: 700; color: var(--ok); }
.tamt.neg { color: var(--ink-2); }

/* flow */
.flow { display: flex; flex-direction: column; gap: 18px; }
.steps { list-style: none; display: flex; gap: 8px; margin: 0; padding: 0; }
.steps li { display: flex; align-items: center; gap: 8px; flex: 1; min-width: 0;
  font-size: .78rem; font-weight: 700; color: var(--muted); }
.steps .num { display: grid; place-items: center; width: 24px; height: 24px; border-radius: 50%;
  border: 1px solid var(--line); font-size: .78rem; flex: none; }
.steps li.on .num { border-color: var(--accent); background: linear-gradient(180deg, var(--accent-hi), var(--accent));
  color: var(--accent-ink); }
.steps li.on .slbl { color: var(--ink); }
.steps li.done .num { border-color: var(--ok); color: var(--ok); }
.slbl { white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }

.ph { font-size: 1.3rem; margin: 0 0 14px; }
.quick { display: flex; flex-wrap: wrap; gap: 8px; margin-bottom: 18px; }
.quick .quiet { min-height: 42px; padding: 0 16px; font-variant-numeric: tabular-nums; }
.quick .on { background: linear-gradient(180deg, var(--accent-hi), var(--accent));
  color: var(--accent-ink); border-color: rgba(255, 255, 255, .25); box-shadow: var(--sh-2); }
.amtfield { margin-bottom: 0; }

.review { margin: 0; }
.rrow { display: flex; justify-content: space-between; align-items: baseline; gap: 12px; padding: 9px 0;
  border-top: 1px solid var(--line-soft); }
.rrow:first-child { border-top: 0; }
.rrow dt { color: var(--muted); }
.rrow dd { margin: 0; font-variant-numeric: tabular-nums; color: var(--ink-2); }
.rmethod { display: inline-flex; align-items: center; gap: 10px; }
.marks { display: inline-flex; gap: 5px; }
.rrow.total { margin-top: 6px; padding-top: 14px; border-top: 1px solid var(--line); }
.rrow.total dt { color: var(--ink); font-weight: 700; }
.rrow.total dd { font-family: var(--font-display); font-size: 1.7rem; color: var(--gold-soft); }
.mt { margin: 14px 0 0; }

.actions { display: flex; gap: 12px; flex-wrap: wrap; align-items: center; margin-top: 18px; }
.actions button { flex: 1 1 auto; }

.centre { text-align: center; display: flex; flex-direction: column; align-items: center; gap: 6px; }
.ptxt { margin: 0; font-family: var(--font-display); font-size: 1.25rem; font-weight: 700; }
.centre h2 { font-size: 1.45rem; margin: 4px 0 0; }
.newbal { margin: 6px 0 0; color: var(--muted); }
.newbal strong { color: var(--gold-soft); font-family: var(--font-display); font-size: 1.4rem; }

.spinner { width: 42px; height: 42px; border-radius: 50%; margin: 6px auto 12px; display: block;
  border: 3px solid rgba(255, 255, 255, .16); border-top-color: var(--accent); animation: spin .8s linear infinite; }
@keyframes spin { to { transform: rotate(360deg); } }

.tick { position: relative; display: grid; place-items: center; width: 62px; height: 62px; border-radius: 50%; margin-bottom: 8px;
  font-size: 2rem; color: var(--accent-ink); background: linear-gradient(180deg, #9ff0c6, var(--ok));
  box-shadow: 0 0 0 6px rgba(116, 214, 164, .16);
  animation: tickpop .5s var(--ease) both; }
@keyframes tickpop { 0% { transform: scale(.4); opacity: 0; } 60% { transform: scale(1.14); } 100% { transform: scale(1); opacity: 1; } }
.xmark { display: grid; place-items: center; width: 54px; height: 54px; margin: 0 auto 10px; border-radius: 50%;
  font-size: 1.9rem; line-height: 1; color: var(--danger); border: 2px solid var(--danger); background: rgba(255, 144, 128, .1);
  animation: pop .4s var(--ease) both; }

@media (max-width: 720px) { .wrap { grid-template-columns: 1fr; } }
@media (prefers-reduced-motion: reduce) {
  .tick, .xmark, .spinner { animation: none; }
}
</style>
