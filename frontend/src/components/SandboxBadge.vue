<script setup>
// A persistent, unmissable label making clear the payment layer is a simulated
// sandbox — there are no real provider credentials behind any method.
import { SANDBOX_LABEL } from '../lib/payment'
defineProps({ compact: Boolean })
</script>

<template>
  <span class="sandbox" :class="{ compact }" role="note" :aria-label="SANDBOX_LABEL">
    <svg class="ic" viewBox="0 0 24 24" aria-hidden="true">
      <path d="M9 2.5h6M10 2.5v4.2L5.6 15.4A2 2 0 0 0 7.4 18.5h9.2a2 2 0 0 0 1.8-3.1L14 6.7V2.5"
            fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round" />
      <path d="M7.4 13.6h9.2" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" />
    </svg>
    <span class="tx">{{ SANDBOX_LABEL }}</span>
  </span>
</template>

<style scoped>
.sandbox {
  display: inline-flex; align-items: center; gap: 8px; max-width: 100%;
  padding: 7px 13px; border-radius: var(--r-pill);
  font-size: .78rem; font-weight: 800; letter-spacing: .02em; line-height: 1.25;
  color: var(--gold-soft);
  background: rgba(242, 184, 75, .12);
  border: 1px dashed rgba(242, 184, 75, .55);
}
.sandbox .ic { flex: none; width: 17px; height: 17px; }
.sandbox.compact { padding: 5px 10px; font-size: .71rem; }
.sandbox.compact .ic { width: 14px; height: 14px; }
</style>
