<script setup>
import { computed } from 'vue'
import PayLogo from './PayLogo.vue'
import { PAY_METHODS } from '../lib/payment'
import { money } from '../lib/format'

const props = defineProps({
  modelValue: { type: String, default: '' },
  balance: { type: Number, default: 0 },     // current wallet balance
  need: { type: Number, default: 0 },        // amount required (wallet sufficiency)
  allowWallet: { type: Boolean, default: true }
})
defineEmits(['update:modelValue'])

// Each option is a real, selectable radio — nothing decorative.
const options = computed(() => PAY_METHODS.filter(m => props.allowWallet || m.id !== 'wallet'))
const walletShort = computed(() => props.balance < props.need)
const disabled = m => m.id === 'wallet' && walletShort.value
const marksFor = m => (m.id === 'card' ? ['visa', 'mastercard'] : [m.id])
</script>

<template>
  <div class="methods" role="radiogroup" aria-label="Payment method">
    <label v-for="m in options" :key="m.id" class="opt"
           :class="{ on: modelValue === m.id, off: disabled(m), wallet: m.id === 'wallet' }">
      <input class="radio" type="radio" :value="m.id" :checked="modelValue === m.id"
             :disabled="disabled(m)" @change="$emit('update:modelValue', m.id)" />
      <span class="marks">
        <PayLogo v-for="mk in marksFor(m)" :key="mk" :name="mk" :size="24" />
      </span>
      <span class="txt">
        <strong>{{ m.label }}</strong>
        <small v-if="m.id === 'wallet'" class="sub">
          {{ walletShort ? `Insufficient — ${money(need - balance)} short` : `${money(balance)} available` }}
        </small>
        <small v-else-if="m.hint" class="sub">{{ m.hint }}</small>
      </span>
      <span class="pick" aria-hidden="true">
        <svg viewBox="0 0 24 24"><path d="M5 12.5l4.2 4.2L19 7" fill="none" stroke="currentColor"
          stroke-width="2.6" stroke-linecap="round" stroke-linejoin="round" /></svg>
      </span>
    </label>
  </div>
</template>

<style scoped>
.methods { display: grid; gap: 10px; }
.opt {
  position: relative; display: grid; grid-template-columns: 56px minmax(0, 1fr) 24px; align-items: center; gap: 12px;
  margin: 0; padding: 13px 15px; cursor: pointer;
  border: 1px solid var(--line); border-radius: var(--r-md);
  background: rgba(0, 0, 0, .22);
  transition: border-color var(--t-fast), background-color var(--t-fast), transform var(--t-fast), box-shadow var(--t-fast);
}
.opt:hover { border-color: var(--line-soft); background: rgba(0, 0, 0, .32); }
.opt:focus-within { border-color: var(--accent); box-shadow: 0 0 0 3px rgba(255, 107, 74, .22); }
.opt.on { border-color: var(--gold-soft); background: rgba(242, 184, 75, .1); }
.opt.off { opacity: .55; cursor: not-allowed; }
/* the wallet leads the list: give it a distinct gold accent so the balance reads
   as a first-class way to pay, not just another option */
.opt.wallet { background: linear-gradient(180deg, rgba(242, 184, 75, .1), rgba(0, 0, 0, .18)); border-color: rgba(242, 184, 75, .4); }
.opt.wallet:hover { border-color: rgba(242, 184, 75, .6); }
.opt.wallet.off { background: rgba(0, 0, 0, .22); border-color: var(--line); }

.radio { position: absolute; width: 1px; height: 1px; opacity: 0; pointer-events: none; }

.marks { display: inline-flex; gap: 5px; align-items: center; justify-content: flex-start; min-width: 0; }

.txt { display: flex; flex-direction: column; min-width: 0; }
.txt strong { font-size: .94rem; line-height: 1.3; color: var(--ink); overflow-wrap: anywhere; }
.sub { color: var(--muted); font-size: .76rem; font-weight: 600; line-height: 1.4; }
.opt.off .sub { color: var(--danger); }

.pick {
  display: grid; place-items: center; width: 24px; height: 24px; border-radius: 50%;
  border: 2px solid var(--line); color: transparent; transition: all var(--t-fast);
}
.pick svg { width: 15px; height: 15px; }
.opt.on .pick { border-color: var(--gold); background: linear-gradient(180deg, var(--gold-soft), var(--gold)); color: var(--accent-ink); }
@media(max-width:480px){.methods{gap:8px}.opt{grid-template-columns:42px minmax(0,1fr) 22px;gap:10px;padding:12px}.marks{gap:3px}.marks :deep(svg){max-width:20px}.pick{width:22px;height:22px}}
</style>
