<script setup>
import { ref, watch, nextTick } from 'vue'

const props = defineProps({
  open: Boolean,
  title: { type: String, default: 'Are you sure?' },
  message: { type: String, default: '' },
  confirmLabel: { type: String, default: 'Confirm' },
  cancelLabel: { type: String, default: 'Cancel' },
  tone: { type: String, default: 'default' },
  busy: Boolean
})
const emit = defineEmits(['confirm', 'cancel'])
const btn = ref(null)

watch(() => props.open, async open => {
  if (open) { await nextTick(); btn.value?.focus() }
})
function onKey(e) { if (e.key === 'Escape') emit('cancel') }
</script>

<template>
  <teleport to="body">
    <transition name="dlg">
      <div v-if="open" class="scrim" @keydown="onKey" @click.self="emit('cancel')">
        <div class="box" role="alertdialog" aria-modal="true" :aria-label="title">
          <h2>{{ title }}</h2>
          <p v-if="message" class="muted">{{ message }}</p>
          <div class="row">
            <button class="quiet" type="button" :disabled="busy" @click="emit('cancel')">{{ cancelLabel }}</button>
            <button ref="btn" type="button" :class="{ danger: tone === 'danger' }" :disabled="busy" @click="emit('confirm')">
              {{ busy ? 'Working…' : confirmLabel }}
            </button>
          </div>
        </div>
      </div>
    </transition>
  </teleport>
</template>

<style scoped>
.scrim {
  position: fixed; inset: 0; z-index: 190; display: grid; place-items: center; padding: 20px;
  background: rgba(6, 2, 3, .68); backdrop-filter: blur(6px); animation: fade-in .2s var(--ease) both;
}
.box {
  width: min(92vw, 420px); padding: 26px; border-radius: var(--r-lg);
  background: linear-gradient(180deg, var(--surface-2), var(--surface));
  border: 1px solid var(--line); box-shadow: var(--sh-3);
  animation: dialog-in .26s var(--ease) both;
}
.box h2 { margin: 0 0 8px; font-size: 1.5rem; }
.box p { margin: 0 0 20px; }
.row { display: flex; gap: 12px; justify-content: flex-end; }
.danger { background: linear-gradient(180deg, #ffb3a6, var(--danger)); color: #2a0602; border-color: rgba(255, 255, 255, .25); }
.dlg-enter-from, .dlg-leave-to { opacity: 0; }
.dlg-leave-active { transition: opacity .18s var(--ease); }
</style>
