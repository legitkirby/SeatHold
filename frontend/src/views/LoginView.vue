<script setup>
import { ref } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import api from '../api'
import { loadUser, setToken } from '../session'
import MediaArt from '../components/MediaArt.vue'
import { toastOk, toastErr } from '../lib/toast'

const router = useRouter()
const route = useRoute()
const mode = ref('login')
const username = ref('')
const email = ref('')
const password = ref('')
const showPw = ref(false)
const error = ref('')
const busy = ref(false)

// decorative preview in the real seat states: a available, s sold, h held, p picked
const preview = ['aasshhaa', 'aaaaassa', 'ssaappaa', 'aahaaaas', 'aaaaaaaa']
// backdrop artwork for the poster (presentation only — the prompt maps to a concert scene)
const hero = { id: 3, name: 'Live concert', venue: '' }

function swap() {
  mode.value = mode.value === 'login' ? 'register' : 'login'
  error.value = ''
}

// Registration enforces the same rules the backend does, so the user sees the
// problem before a round-trip: a valid email and an 8+ char password with a
// letter and a number.
function validate() {
  if (mode.value !== 'register') return ''
  if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email.value.trim())) return 'Enter a valid email address.'
  if (password.value.length < 8) return 'Your password needs at least 8 characters.'
  if (!/[A-Za-z]/.test(password.value) || !/\d/.test(password.value)) {
    return 'Your password needs at least one letter and one number.'
  }
  return ''
}

async function submit() {
  error.value = ''
  const problem = validate()
  if (problem) { error.value = problem; return }
  busy.value = true
  try {
    const body = { username: username.value, password: password.value }
    if (mode.value === 'register') {
      await api.post('/api/users/register', { ...body, email: email.value.trim() })
    }
    const res = await api.post('/api/users/login', body)
    setToken(res.token)
    toastOk(mode.value === 'register' ? 'Account created — welcome aboard.' : 'Signed in. Good to see you.')
    // Return the user to wherever they were headed before the sign-in wall.
    const back = typeof route.query.redirect === 'string' ? route.query.redirect : '/'
    await router.replace(back.startsWith('/') ? back : '/')
    // Profile hydration is useful for the nav/dashboard, but must not hold the
    // sign-in screen open after the server has already issued a valid token.
    loadUser()
  } catch (e) { error.value = e.message; toastErr(e.message) } finally { busy.value = false }
}
</script>

<template>
  <section class="shell rise">
    <div class="poster">
      <MediaArt class="poster-art" :event="hero" size="portrait_4_3" />
      <span class="veil" aria-hidden="true"></span>
      <span class="glow" aria-hidden="true"></span>
      <p class="kicker"><span class="dot" aria-hidden="true"></span>Live seat booking</p>
      <h1 class="line">Pick your seats.<br /><em>We hold them</em><br />for three minutes.</h1>
      <div class="mini" aria-hidden="true">
        <div class="stage"><span>Stage</span></div>
        <div v-for="(row, r) in preview" :key="r" class="mrow">
          <span v-for="(c, i) in row" :key="i" class="m" :class="c"></span>
        </div>
      </div>
      <p class="note">Two buyers can never get the same seat.</p>
    </div>

    <form class="card" @submit.prevent="submit">
      <div class="tabs" role="tablist" aria-label="Sign in or create an account">
        <button type="button" role="tab" :aria-selected="mode === 'login'" :class="{ on: mode === 'login' }" @click="mode = 'login'; error = ''">Sign in</button>
        <button type="button" role="tab" :aria-selected="mode === 'register'" :class="{ on: mode === 'register' }" @click="mode = 'register'; error = ''">Create account</button>
      </div>

      <transition name="swap" mode="out-in">
        <div :key="mode">
          <h2>{{ mode === 'login' ? 'Welcome back' : 'Create your account' }}</h2>
          <p class="sub muted">{{ mode === 'login' ? 'Sign in to pick up where you left off.' : 'It takes less than a minute.' }}</p>
        </div>
      </transition>

      <label>{{ mode === 'register' ? 'Username' : 'Username or email' }}
        <input v-model="username" :autocomplete="mode === 'register' ? 'username' : 'username'"
               :placeholder="mode === 'register' ? 'your name' : 'your name or you@example.com'" required />
      </label>
      <label v-if="mode === 'register'">Email
        <input v-model="email" type="email" autocomplete="email" placeholder="you@example.com" required />
      </label>
      <label>Password <span class="muted hint">{{ mode === 'register' ? '(8+ characters, letters and a number)' : '(6 or more characters)' }}</span>
        <span class="pw">
          <input v-model="password" :type="showPw ? 'text' : 'password'" :minlength="mode === 'register' ? 8 : 6" placeholder="••••••••" required
                 :autocomplete="mode === 'login' ? 'current-password' : 'new-password'" />
          <button type="button" class="eye" :aria-label="showPw ? 'Hide password' : 'Show password'" :aria-pressed="showPw"
                  @click="showPw = !showPw">
            <svg viewBox="0 0 24 24" width="20" height="20" aria-hidden="true" fill="none" stroke="currentColor" stroke-width="1.8">
              <path d="M2 12s3.6-6.5 10-6.5S22 12 22 12s-3.6 6.5-10 6.5S2 12 2 12Z" />
              <circle cx="12" cy="12" r="2.6" />
              <line v-if="showPw" x1="3" y1="3" x2="21" y2="21" />
            </svg>
          </button>
        </span>
      </label>

      <p v-if="error" class="error" role="alert">{{ error }}</p>

      <button class="wide" :disabled="busy">
        {{ busy ? 'Please wait…' : mode === 'login' ? 'Sign in' : 'Create account' }}
      </button>
      <button class="quiet wide" type="button" @click="swap">
        {{ mode === 'login' ? 'New here? Create an account' : 'Have an account? Sign in' }}
      </button>
    </form>
  </section>
</template>

<style scoped>
.shell {
  display: grid; grid-template-columns: 1.08fr 1fr; gap: 0;
  border-radius: var(--r-xl); overflow: hidden;
  border: 1px solid var(--line);
  box-shadow: var(--sh-3);
  margin-top: 8px;
}

/* ---------- poster ---------- */
.poster {
  position: relative; overflow: hidden; isolation: isolate;
  padding: 32px 34px 30px;
  display: flex; flex-direction: column; gap: 22px;
  background: linear-gradient(160deg, #2a0a11, #14060a 70%);
}
.poster-art { position: absolute; inset: 0; z-index: 0; }
.poster-art :deep(img) { opacity: .42; }
.poster-art :deep(.sheen) { background: none; }
.veil {
  position: absolute; inset: 0; z-index: 1;
  background:
    radial-gradient(120% 90% at 12% 0%, rgba(172, 28, 45, .78), transparent 62%),
    radial-gradient(90% 80% at 100% 100%, rgba(232, 180, 94, .18), transparent 60%),
    linear-gradient(160deg, rgba(26, 6, 11, .72), rgba(12, 4, 7, .9));
}
.glow { position: absolute; top: -30%; right: -20%; width: 260px; height: 260px; border-radius: 50%; z-index: 1;
  background: radial-gradient(circle, rgba(255, 107, 74, .4), transparent 68%); filter: blur(8px);
  animation: drift 14s var(--ease) infinite alternate; pointer-events: none; }
.kicker { position: relative; z-index: 2; display: inline-flex; align-items: center; gap: 8px; margin: 0;
  font-size: .74rem; font-weight: 700; letter-spacing: .2em; text-transform: uppercase; color: var(--gold-soft); }
.dot { width: 7px; height: 7px; border-radius: 50%; background: var(--gold); box-shadow: 0 0 0 4px rgba(232, 180, 94, .22); }
.poster h1.line { position: relative; z-index: 2; font-size: clamp(1.6rem, 2.8vw, 2.15rem); margin: 0; color: var(--ink); }
.poster h1 em { font-style: italic; color: var(--accent-hi); }
.note { position: relative; z-index: 2; margin: 0; color: var(--ink-2); font-weight: 500; }

.mini { position: relative; z-index: 2; background: rgba(255, 255, 255, .06); border: 1px solid var(--glass-brd);
  border-radius: var(--r-md); padding: 18px; width: max-content; max-width: 100%;
  backdrop-filter: blur(6px); }
.stage { height: 26px; display: flex; align-items: center; justify-content: center;
  font-size: .72rem; font-weight: 700; letter-spacing: .18em; text-transform: uppercase;
  color: var(--accent-ink); background: linear-gradient(180deg, var(--gold-soft), var(--gold));
  border-radius: 0 0 22px 22px; margin-bottom: 16px; box-shadow: var(--sh-1); }
.mrow { display: flex; gap: 7px; margin-bottom: 7px; justify-content: center; }
.mrow:last-child { margin-bottom: 0; }
.m { width: 26px; height: 26px; border-radius: 6px; border: 2px solid rgba(255, 255, 255, .55); }
.m.p { background: var(--select); border-color: var(--select); box-shadow: 0 0 0 3px rgba(255, 107, 74, .3); }
.m.h { border-color: var(--held); background: repeating-linear-gradient(45deg, rgba(242, 184, 75, .85) 0 4px, rgba(243, 207, 143, .85) 4px 8px); }
.m.s { background: var(--sold); border-color: var(--sold); }

/* ---------- form ---------- */
.card { padding: 32px 34px; display: flex; flex-direction: column; justify-content: center;
  background: linear-gradient(180deg, var(--surface-2), var(--surface)); }

.tabs { display: flex; gap: 6px; padding: 5px; margin-bottom: 24px;
  border: 1px solid var(--line); border-radius: var(--r-pill); background: rgba(0, 0, 0, .3); }
.tabs button { flex: 1; min-height: 42px; padding: 0 12px; font-weight: 700; font-size: .92rem;
  color: var(--muted); background: transparent; border: 1px solid transparent; border-radius: var(--r-pill);
  box-shadow: none; }
.tabs button:hover:not(:disabled) { color: var(--ink); background: var(--glass); transform: none; box-shadow: none; filter: none; }
.tabs button.on, .tabs button.on:hover { color: var(--accent-ink); background: linear-gradient(180deg, var(--accent-hi), var(--accent)); border-color: rgba(255, 255, 255, .2); box-shadow: var(--sh-1); }

.card h2 { font-size: clamp(1.35rem, 2vw, 1.7rem); margin: 0 0 4px; }
.sub { font-size: .92rem; margin: 0 0 18px; }
.hint { font-weight: 400; font-size: .85rem; }

.pw { position: relative; display: block; }
.pw input { padding-right: 52px; }
.eye { position: absolute; right: 6px; top: 50%; transform: translateY(-50%); width: 40px; min-height: 40px; padding: 0;
  display: grid; place-items: center; color: var(--muted); background: transparent; border: 0; box-shadow: none; margin-top: 3px; }
.eye:hover:not(:disabled) { color: var(--ink); background: transparent; transform: translateY(-50%); box-shadow: none; filter: none; }

.wide { width: 100%; margin-top: 4px; }
.card .quiet { margin-top: 12px; }

.swap-enter-active, .swap-leave-active { transition: opacity .18s var(--ease), transform .18s var(--ease); }
.swap-enter-from { opacity: 0; transform: translateY(6px); }
.swap-leave-to { opacity: 0; transform: translateY(-6px); }

@media (max-width: 780px) {
  .shell { grid-template-columns: 1fr; }
  .poster, .card { padding: 28px 24px; }
  .mini { width: 100%; }
}
</style>
