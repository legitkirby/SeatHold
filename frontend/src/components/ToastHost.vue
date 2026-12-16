<script setup>
import { toasts, dismiss } from '../lib/toast'
const icon = t => (t === 'ok' ? '✓' : t === 'err' ? '!' : 'i')
</script>

<template>
  <teleport to="body">
    <div class="toasts" role="status" aria-live="polite" aria-atomic="false">
      <transition-group name="toast">
        <div v-for="t in toasts" :key="t.id" class="toast" :class="t.type">
          <span class="ic" aria-hidden="true">{{ icon(t.type) }}</span>
          <p class="msg">{{ t.message }}</p>
          <button class="x" type="button" aria-label="Dismiss" @click="dismiss(t.id)">×</button>
        </div>
      </transition-group>
    </div>
  </teleport>
</template>

<style scoped>
.toasts {
  position: fixed; z-index: 200; left: 50%; bottom: 24px; transform: translateX(-50%);
  display: flex; flex-direction: column; gap: 10px; width: min(92vw, 440px); pointer-events: none;
}
.toast {
  pointer-events: auto; display: grid; grid-template-columns: auto 1fr auto; align-items: center; gap: 12px;
  padding: 13px 14px 13px 16px; border-radius: var(--r-md);
  background: linear-gradient(180deg, rgba(40, 18, 22, .98), rgba(24, 10, 13, .98));
  border: 1px solid var(--line); box-shadow: var(--sh-3); backdrop-filter: blur(14px);
  animation: toast-in .3s var(--ease) both;
}
.toast.ok { border-color: rgba(116, 214, 164, .5); }
.toast.err { border-color: rgba(255, 144, 128, .55); }
.ic {
  display: grid; place-items: center; width: 26px; height: 26px; border-radius: 50%;
  font-weight: 800; font-size: .9rem; color: var(--accent-ink);
  background: linear-gradient(180deg, var(--accent-hi), var(--accent));
}
.toast.ok .ic { background: linear-gradient(180deg, #9ff0c6, var(--ok)); }
.toast.err .ic { background: linear-gradient(180deg, #ffb3a6, var(--danger)); }
.msg { margin: 0; font-size: .94rem; font-weight: 600; color: var(--ink); }
.x {
  width: 34px; min-height: 34px; padding: 0; font-size: 1.2rem; line-height: 1;
  background: transparent; color: var(--muted); border: 0; box-shadow: none;
}
.x:hover:not(:disabled) { background: var(--glass); color: var(--ink); transform: none; box-shadow: none; filter: none; }

.toast-enter-from, .toast-leave-to { opacity: 0; transform: translateY(14px) scale(.98); }
.toast-leave-active { transition: all .22s var(--ease); }
</style>
