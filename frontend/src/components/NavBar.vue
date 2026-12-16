<script setup>
import { ref, onMounted, onUnmounted } from 'vue'
import { useRouter } from 'vue-router'
import { CATALOG, CITIES } from '../catalog'
import { t, locale, setLocale } from '../i18n'
import { session, logout } from '../session'
import api from '../api'

const router = useRouter()
const root = ref(null)
const open = ref('')
const unread = ref(0)
let noticeTimer
async function refreshUnread(){ if(session.user) try { const r=await api.get('/api/users/me/notifications/unread-count'); unread.value=r.count||0 } catch {} }

const toggle = name => { open.value = open.value === name ? '' : name }
function go(query) { open.value = ''; router.push({ path: '/browse', query }) }
function pick(l) { setLocale(l); open.value = '' }
const onDoc = e => { if (root.value && !root.value.contains(e.target)) open.value = '' }
const onKey = e => { if (e.key === 'Escape') open.value = '' }
onMounted(() => { document.addEventListener('click', onDoc); document.addEventListener('keydown', onKey); refreshUnread(); noticeTimer=setInterval(refreshUnread,30000) })
onUnmounted(() => { document.removeEventListener('click', onDoc); document.removeEventListener('keydown', onKey); clearInterval(noticeTimer) })
</script>

<template>
  <header class="bar" ref="root">
    <router-link to="/" class="brand">
      <span class="mark" aria-hidden="true">
        <i class="s"></i><i class="s"></i><i class="s"></i><i class="s hot"></i>
      </span>
      <span class="wordmark">SeatHold</span>
    </router-link>

    <nav class="main" aria-label="Browse events">
      <div v-for="c in Object.keys(CATALOG)" :key="c" class="dd">
        <button class="top" :aria-expanded="open === c" @click="toggle(c)">{{ t('cat.' + c) }} <span class="chev">▾</span></button>
        <div v-if="open === c" class="panel">
          <button class="item strong" @click="go({ category: c })">{{ t('nav.all') }} · {{ t('cat.' + c) }}</button>
          <button v-for="g in CATALOG[c]" :key="g" class="item" @click="go({ category: c, genre: g })">{{ t('genre.' + g) }}</button>
        </div>
      </div>
      <div class="dd">
        <button class="top" :aria-expanded="open === 'cities'" @click="toggle('cities')">{{ t('nav.cities') }} <span class="chev">▾</span></button>
        <div v-if="open === 'cities'" class="panel">
          <button v-for="c in CITIES" :key="c" class="item" @click="go({ city: c })">{{ t('city.' + c) }}</button>
        </div>
      </div>
    </nav>

    <div class="right">
      <div class="dd">
        <button class="top" :aria-expanded="open === 'lang'" :aria-label="t('nav.language')" @click="toggle('lang')">
          <span class="globe">◍</span> {{ locale === 'zh' ? '中文' : 'EN' }}
        </button>
        <div v-if="open === 'lang'" class="panel end">
          <button class="item" :class="{ strong: locale === 'en' }" @click="pick('en')">English</button>
          <button class="item" :class="{ strong: locale === 'zh' }" @click="pick('zh')">中文</button>
        </div>
      </div>

      <div v-if="session.user" class="dd">
        <button class="top feature-trigger" :aria-expanded="open === 'library'" @click="toggle('library')"><span class="feature-icon">✦</span> My SeatHold <span v-if="unread" class="notice-count">{{unread}}</span><span class="chev">▾</span></button>
        <div v-if="open === 'library'" class="panel end feature-menu">
          <router-link class="item" to="/favorites" @click="open = ''"><span>♡</span> Favorite events</router-link>
          <router-link class="item" to="/waitlist" @click="open = ''"><span>⌁</span> My waitlists</router-link>
          <router-link class="item" to="/alerts" @click="open = ''"><span>◉</span> Event alerts</router-link>
          <router-link class="item" to="/notifications" @click="open = ''"><span>♢</span> Notifications <b v-if="unread" class="notice-count">{{unread}}</b></router-link>
        </div>
      </div>
      <div v-if="session.user" class="dd">
        <button class="pill" :aria-expanded="open === 'me'" @click="toggle('me')">
          <span class="ava">{{ session.user.username.slice(0, 1).toUpperCase() }}</span>
          <span class="uname">{{ session.user.username }}</span>
          <span class="bal">${{ Number(session.user.balance).toFixed(2) }}</span>
          <span class="chev">▾</span>
        </button>
        <div v-if="open === 'me'" class="panel end">
          <router-link class="item strong" to="/dashboard" @click="open = ''">{{ t('nav.dashboard') }}</router-link>
          <router-link class="item" to="/wallet" @click="open = ''">{{ t('nav.wallet') }}</router-link>
          <router-link class="item" to="/orders" @click="open = ''">{{ t('nav.orders') }}</router-link>
          <router-link class="item" to="/waitlist" @click="open = ''">My waitlists</router-link>
          <router-link v-if="session.user.role === 'ADMIN'" class="item" to="/admin" @click="open = ''">{{ t('nav.admin') }}</router-link>
          <button class="item" @click="logout">{{ t('nav.signout') }}</button>
        </div>
      </div>
      <router-link v-else class="pill solid" to="/login">{{ t('nav.signin') }}</router-link>
    </div>
  </header>
</template>

<style scoped>
.bar {
  position: sticky; top: 0; z-index: 50;
  display: flex; align-items: center; flex-wrap: wrap; gap: 8px 18px;
  padding: 10px 20px;
  background: linear-gradient(180deg, rgba(22, 8, 11, .94), rgba(12, 4, 6, .78));
  backdrop-filter: blur(18px) saturate(140%);
  border-bottom: 1px solid var(--line-soft);
  box-shadow: 0 18px 40px -30px #000;
}

.brand { display: flex; align-items: center; gap: 11px; color: var(--ink); text-decoration: none; }
.brand:hover { text-decoration: none; }
.mark { display: grid; grid-template-columns: repeat(2, 9px); grid-auto-rows: 9px; gap: 3px; }
.mark .s { border-radius: 3px; background: rgba(255, 255, 255, .92); transition: background var(--t), box-shadow var(--t); }
.mark .s.hot { background: linear-gradient(180deg, var(--accent-hi), var(--accent)); box-shadow: 0 0 12px rgba(255, 107, 74, .7); }
.brand:hover .mark .s { background: rgba(255, 255, 255, .65); }
.brand:hover .mark .s.hot { background: linear-gradient(180deg, var(--accent-hi), var(--accent)); box-shadow: 0 0 18px rgba(255, 107, 74, .95); }
.wordmark { font-family: var(--font-display); font-weight: 700; font-size: 1.28rem; letter-spacing: -.02em; }

.main { display: flex; gap: 2px; }
.right { margin-left: auto; display: flex; align-items: center; gap: 8px; }
.feature-trigger { border-color: var(--glass-brd); background: rgba(255,255,255,.035); color: var(--ink); }
.feature-icon { color: var(--gold-soft); }
.notice-count { display: inline-grid; place-items: center; min-width: 20px; height: 20px; padding: 0 5px; border-radius: 99px; background: var(--accent); color: var(--accent-ink); font-size: .68rem; font-weight: 800; }
.feature-menu { min-width: 220px; }
.feature-menu .item { gap: 12px; }
.feature-menu .item > span { width: 18px; color: var(--gold-soft); font-size: 1.1rem; text-align: center; }
.feature-menu .notice-count { margin-left: auto; }
.dd { position: relative; }

.top, .pill {
  display: inline-flex; align-items: center; gap: 7px;
  min-height: 36px; padding: 0 13px;
  background: transparent; color: var(--ink-2); border: 1px solid transparent;
  border-radius: var(--r-pill); box-shadow: none; font-weight: 600;
}
.top:hover, .top[aria-expanded='true'] {
  background: var(--glass); color: var(--ink); border-color: var(--glass-brd);
  transform: none; box-shadow: none; filter: none;
}
.pill { color: var(--ink); border-color: var(--glass-brd); background: var(--glass); }
.pill:hover, .pill[aria-expanded='true'] { background: var(--glass-2); border-color: rgba(255, 255, 255, .3); transform: none; box-shadow: none; filter: none; }
.pill.solid {
  background: linear-gradient(180deg, var(--accent-hi), var(--accent)); color: var(--accent-ink);
  border-color: rgba(255, 255, 255, .22);
}
.pill.solid:hover { background: linear-gradient(180deg, var(--accent-hi), var(--accent)); filter: brightness(1.06); }
.chev { font-size: .75rem; opacity: .75; }
.globe { font-size: 1rem; }

.ava {
  display: grid; place-items: center; width: 24px; height: 24px; border-radius: 50%;
  background: linear-gradient(180deg, var(--accent-hi), var(--accent)); color: var(--accent-ink);
  font-size: .78rem; font-weight: 800;
}
.uname { max-width: 12ch; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.bal { color: var(--gold-soft); font-weight: 700; }
@media (max-width: 640px) { .uname { display: none; } }

.panel {
  position: absolute; top: calc(100% + 10px); left: 0; z-index: 60;
  min-width: 236px; padding: 8px;
  background: linear-gradient(180deg, rgba(40, 18, 22, .98), rgba(26, 11, 15, .98));
  border: 1px solid var(--line); border-radius: var(--r-md);
  box-shadow: var(--sh-3); backdrop-filter: blur(14px);
  animation: rise .18s var(--ease) both;
}
.panel.end { left: auto; right: 0; }
.item {
  display: flex; align-items: center; width: 100%; min-height: 44px; padding: 0 14px;
  background: transparent; color: var(--ink-2); border: 0; border-radius: var(--r-sm);
  font-weight: 500; text-align: left; text-decoration: none; justify-content: flex-start;
  box-shadow: none;
}
.item.strong { font-weight: 800; color: var(--ink); }
.item:hover, .item:focus-visible {
  background: var(--glass); color: var(--ink); transform: none; box-shadow: none; filter: none;
  border-color: transparent; text-decoration: none;
}

@media (max-width: 860px) {
  .bar { padding: 10px 14px; }
  .main { order: 3; width: 100%; flex-wrap: wrap; }
  .panel { position: fixed; left: 12px; right: 12px; top: auto; min-width: 0; max-height: 62vh; overflow-y: auto; }
  .panel.end { left: 12px; right: 12px; }
}
</style>
