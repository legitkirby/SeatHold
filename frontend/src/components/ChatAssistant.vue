<script setup>
import { computed, nextTick, ref, watch } from 'vue'
import api from '../api'
import { session } from '../session'

const open = ref(false)
const input = ref('')
const busy = ref(false)
const error = ref('')
const mode = ref('RULES')
const thread = ref([])
const scrollArea = ref(null)
const visible = computed(() => session.ready && !!session.user)

watch(thread, async () => {
  await nextTick()
  if (scrollArea.value) scrollArea.value.scrollTop = scrollArea.value.scrollHeight
}, { deep: true })

watch(visible, value => {
  if (!value) {
    open.value = false
    thread.value = []
  }
})

async function send(text = input.value) {
  const content = String(text || '').trim().slice(0, 1200)
  if (!content || busy.value) return
  input.value = ''
  error.value = ''
  thread.value.push({ role: 'user', content })
  busy.value = true
  try {
    const messages = thread.value.slice(-8).map(({ role, content }) => ({ role, content }))
    const result = await api.post('/api/assistant/chat', { messages }, { timeout: 30000 })
    mode.value = result.mode || 'RULES'
    thread.value.push({ role: 'assistant', content: result.reply })
  } catch (e) {
    error.value = e.message || 'The assistant is unavailable. Try again shortly.'
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <div v-if="visible" class="seat-chat">
    <Transition name="chat-pop">
      <section v-if="open" class="chat-panel" aria-label="SeatHold assistant">
        <header class="chat-head">
          <div class="chat-avatar" aria-hidden="true">✦</div>
          <div class="chat-title">
            <strong>SeatHold assistant</strong>
            <span>{{ mode === 'QWEN' ? 'Qwen · Alibaba Cloud' : 'Rules mode · SeatHold data' }}</span>
          </div>
          <button class="chat-close" aria-label="Close assistant" @click="open = false">×</button>
        </header>

        <div ref="scrollArea" class="chat-messages" aria-live="polite">
          <div class="chat-message assistant-message">
            Hi {{ session.user?.username }}. I can help you find an event or explain how booking works.
          </div>
          <div v-for="(message, index) in thread" :key="index" class="chat-message" :class="`${message.role}-message`">
            {{ message.content }}
          </div>
          <div v-if="busy" class="chat-message assistant-message typing">Thinking…</div>
        </div>

        <div v-if="!thread.length" class="chat-suggestions">
          <button @click="send('What events are coming up?')">Upcoming events</button>
          <button @click="send('How does the waitlist work?')">How the waitlist works</button>
        </div>
        <p v-if="error" class="chat-error" role="alert">{{ error }}</p>
        <form class="chat-compose" @submit.prevent="send()">
          <input v-model="input" aria-label="Message the SeatHold assistant" maxlength="1200" placeholder="Ask about SeatHold…" :disabled="busy">
          <button type="submit" aria-label="Send message" :disabled="busy || !input.trim()">➤</button>
        </form>
        <p class="chat-footnote">Don't share passwords or payment details.</p>
      </section>
    </Transition>

    <button class="chat-launch" :aria-expanded="open" @click="open = !open">
      <span aria-hidden="true">{{ open ? '×' : '✦' }}</span>
      <span>{{ open ? 'Close' : 'Ask SeatHold' }}</span>
    </button>
  </div>
</template>

<style scoped>
.seat-chat { position: fixed; right: 24px; bottom: 24px; z-index: 80; display: grid; justify-items: end; gap: 12px; font-family: var(--font-body); }
.chat-launch { display: inline-flex; align-items: center; gap: 9px; min-height: 48px; padding: 0 19px; border: 1px solid rgba(255,255,255,.2); border-radius: 999px; background: linear-gradient(135deg,var(--accent-hi),var(--accent)); color: var(--accent-ink); box-shadow: 0 12px 35px rgba(0,0,0,.42); cursor: pointer; }
.chat-launch span:first-child { font-size: 1.15rem; }
.chat-panel { width: min(370px, calc(100vw - 28px)); height: min(510px, calc(100dvh - 110px)); display: flex; flex-direction: column; overflow: hidden; border: 1px solid rgba(243,207,143,.2); border-radius: 22px; background: linear-gradient(165deg,rgba(49,20,25,.98),rgba(17,7,10,.99)); box-shadow: 0 24px 70px rgba(0,0,0,.55); backdrop-filter: blur(20px); }
.chat-head { display: flex; align-items: center; gap: 11px; padding: 16px; border-bottom: 1px solid var(--line-soft); }
.chat-avatar { display: grid; place-items: center; width: 38px; height: 38px; border-radius: 50%; color: var(--accent-ink); background: linear-gradient(135deg,var(--gold-soft),var(--accent)); }
.chat-title { display: grid; gap: 2px; flex: 1; }
.chat-title strong { font-family: var(--font-display); font-size: 1.03rem; }
.chat-title span,.chat-footnote { color: var(--muted); font-size: .75rem; }
.chat-close { width: 34px; min-height: 34px; padding: 0; border: 0; background: transparent; color: var(--ink-2); font-size: 1.55rem; cursor: pointer; }
.chat-messages { display: flex; flex: 1; flex-direction: column; gap: 10px; overflow-y: auto; padding: 16px; }
.chat-message { max-width: 88%; padding: 10px 12px; border-radius: 14px; font-size: .9rem; line-height: 1.5; white-space: pre-wrap; overflow-wrap: anywhere; }
.assistant-message { align-self: flex-start; border: 1px solid var(--glass-brd); border-bottom-left-radius: 5px; background: rgba(255,255,255,.055); color: var(--ink-2); }
.user-message { align-self: flex-end; border-bottom-right-radius: 5px; background: rgba(255,107,74,.19); color: var(--ink); }
.typing { color: var(--gold-soft); }
.chat-suggestions { display: flex; flex-wrap: wrap; gap: 7px; padding: 0 14px 12px; }
.chat-suggestions button { min-height: 32px; padding: 5px 10px; border: 1px solid var(--glass-brd); border-radius: 999px; background: transparent; color: var(--ink-2); font-size: .76rem; cursor: pointer; }
.chat-error { margin: 0; padding: 0 15px 8px; color: var(--danger); font-size: .8rem; }
.chat-compose { display: flex; align-items: center; gap: 8px; padding: 12px; border-top: 1px solid var(--line-soft); }
.chat-compose input { min-width: 0; flex: 1; height: 42px; padding: 0 13px; border: 1px solid var(--glass-brd); border-radius: 999px; outline: 0; background: rgba(0,0,0,.2); color: var(--ink); font: inherit; }
.chat-compose input:focus { border-color: var(--accent); }
.chat-compose button { width: 42px; min-height: 42px; padding: 0; border: 0; border-radius: 50%; background: var(--accent); color: var(--accent-ink); cursor: pointer; }
.chat-compose button:disabled { opacity: .45; cursor: default; }
.chat-footnote { margin: 0; padding: 0 14px 11px; text-align: center; }
.chat-pop-enter-active,.chat-pop-leave-active { transition: opacity .16s ease, transform .16s ease; }
.chat-pop-enter-from,.chat-pop-leave-to { opacity: 0; transform: translateY(8px) scale(.98); }
@media (max-width: 540px) { .seat-chat { right: 12px; bottom: max(12px, env(safe-area-inset-bottom)); } .chat-panel { width: calc(100vw - 24px); height: min(490px, calc(100dvh - 85px)); } }
</style>
