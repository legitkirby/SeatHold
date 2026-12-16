<script setup>
import { ref, computed, onMounted, watch } from 'vue'
import { useRoute } from 'vue-router'
import api from '../api'
import { session } from '../session'
import MediaArt from '../components/MediaArt.vue'
import { money0, dayNum, monthShort, timeOfDay, fullWhen, relativeDay, isPast } from '../lib/format'
import { categoryOf, allCategories, CAT_TO_CATS } from '../lib/eventMeta'
import { CITIES } from '../catalog'
import { toastErr } from '../lib/toast'

const route = useRoute()
const SIZE = 24

const records = ref([])
const favoriteIds = ref(new Set())
const recommendations = ref([])
const interests = ref([])
const interestOptions = ['Music','Sports','Technology','Theatre','Festivals']
const interestSaved = ref(false)
const total = ref(0)
const page = ref(1)
const loading = ref(true)
const loadingMore = ref(false)
const error = ref('')

// ---- filters ---------------------------------------------------------------
// Server-side (see EventController.list): cat → `category`, city → `city`,
// q → `q`. The backend takes a single category value, so the free-text search
// and the category/city filters all run on the server.
const q = ref('')
const cat = ref('all')
const city = ref('')

// Client-only: the backend has no price/date filter, so these stay local.
const priceMax = ref('')
const when = ref('')

// Nav-bar "bucket" links (Sports / Music / Shows) span several backend
// categories, which the single-value endpoint can't express — applied locally.
const group = ref('')

const isAdmin = computed(() => session.user?.role === 'ADMIN')
const catOf = e => categoryOf(e)
const catChips = computed(() => allCategories())

const cap = s => String(s || '').replace(/(^|\s)\S/g, ch => ch.toUpperCase())
const cityOptions = computed(() => CITIES.map(c => ({ value: c, label: cap(c) })))

const upcoming = computed(() => records.value.filter(e => !isPast(e.startTime)))
const base = computed(() => (upcoming.value.length ? upcoming.value : records.value))

const shown = computed(() => {
  let list = base.value
  if (group.value) {
    const keys = CAT_TO_CATS[group.value] || []
    list = list.filter(e => keys.includes(catOf(e).key))
  }
  if (priceMax.value) list = list.filter(e => Number(e.price) <= Number(priceMax.value))
  if (when.value === 'week') { const t = Date.now() + 7 * 864e5; list = list.filter(e => new Date(e.startTime).getTime() <= t) }
  if (when.value === 'month') { const t = Date.now() + 31 * 864e5; list = list.filter(e => new Date(e.startTime).getTime() <= t) }
  return list
})

// Every event surface (hero, recommendations and rails) must use the same
// filtered list. Using `base` here made the page appear to ignore the nav
// category even though the catalogue grid itself was filtered correctly.
const featured = computed(() => shown.value[0] || null)
const soon = computed(() => (featured.value ? shown.value.filter(e => e.id !== featured.value.id) : shown.value).slice(0, 8))
const hasMore = computed(() => records.value.length < total.value)
const activeFilters = computed(() => !!(q.value || cat.value !== 'all' || city.value || priceMax.value || when.value || group.value))
const recommendationItems = computed(() => {
  if (!activeFilters.value) return recommendations.value
  const reason = q.value ? 'Matched your search' : city.value ? `In ${cap(city.value)}` : `Because you’re browsing ${group.value ? cap(group.value) : cat.value !== 'all' ? cap(cat.value) : 'events'}`
  return shown.value.slice(0,8).map(e => ({...e,reason}))
})

function selectCat(k) { cat.value = cat.value === k ? 'all' : k; group.value = ''; load() }

function clearFilters() {
  q.value = ''; cat.value = 'all'; city.value = ''; priceMax.value = ''; when.value = ''; group.value = ''
  load()
}

// Server query params for a given page.
function params(pageNum) {
  const p = { page: pageNum, size: SIZE }
  if (cat.value && cat.value !== 'all') p.category = cat.value
  if (city.value) p.city = cap(city.value)
  const term = q.value.trim()
  if (term) p.q = term
  return p
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    const d = await api.get('/api/events', { params: params(1) })
    records.value = d.records || []
    if (session.user) { const favs = await api.get('/api/users/me/favorites').catch(() => []); favoriteIds.value = new Set(favs.map(x => Number(x.eventId))) }
    if (session.user) {
      const [recs, selected] = await Promise.all([api.get('/api/users/me/recommendations').catch(()=>[]),api.get('/api/users/me/interests').catch(()=>[])])
      recommendations.value=recs; interests.value=selected
    } else { recommendations.value=[]; interests.value=[] }
    total.value = d.total || 0
    page.value = 1
  } catch (e) { error.value = e.message } finally { loading.value = false }
}
let interestSaveTimer
async function saveInterests(){clearTimeout(interestSaveTimer);interestSaveTimer=setTimeout(async()=>{try{interests.value=await api.put('/api/users/me/interests',{interests:interests.value});const recs=await api.get('/api/users/me/recommendations');recommendations.value=recs;interestSaved.value=true;setTimeout(()=>interestSaved.value=false,1600)}catch(e){toastErr(e.message)}},180)}
async function toggleFavorite(e, domEvent) {
  domEvent.preventDefault(); domEvent.stopPropagation()
  if (!session.user) { toastErr('Sign in to save favorites'); return }
  try {
    const id=Number(e.id)
    if (favoriteIds.value.has(id)) { await api.delete(`/api/users/me/favorites/${id}`); favoriteIds.value.delete(id) }
    else { await api.post(`/api/users/me/favorites/${id}`); favoriteIds.value.add(id) }
    favoriteIds.value=new Set(favoriteIds.value)
  } catch(err) { toastErr(err.message) }
}
async function loadMore() {
  loadingMore.value = true
  try {
    const d = await api.get('/api/events', { params: params(page.value + 1) })
    records.value = [...records.value, ...(d.records || [])]
    total.value = d.total || 0
    page.value++
  } catch (e) { toastErr(e.message) } finally { loadingMore.value = false }
}

// Debounce the search box so we hit the server once per pause, not per keystroke.
let searchTimer
function onSearch() { clearTimeout(searchTimer); searchTimer = setTimeout(load, 300) }

// The nav-bar genres map onto real backend category values; anything without a
// backend equivalent falls back to a free-text search.
const GENRE_TO_CATEGORY = {
  football: 'football', basketball: 'basketball', tennis: 'tennis', motorsport: 'motorsport', esports: 'esports',
  pop: 'concert', rock: 'concert', hiphop: 'concert', electronic: 'concert', classical: 'concert', jazz: 'concert',
  comedy: 'comedy', theatre: 'theatre', musical: 'theatre', dance: 'theatre', magic: 'live', circus: 'live'
}

// Honour the category / genre / city links from the nav bar.
function applyQuery(query) {
  query = query || {}
  // A nav selection is a new browse request. Clear stale local filters left
  // over from the previous browse session so they cannot silently narrow or
  // distort the selected category.
  q.value = ''
  city.value = ''
  priceMax.value = ''
  when.value = ''
  cat.value = 'all'
  group.value = ''
  if (query.genre) {
    const g = String(query.genre).toLowerCase()
    const bc = GENRE_TO_CATEGORY[g]
    if (bc) cat.value = bc
    else q.value = String(query.genre)
    group.value = ''
  } else if (query.category && CAT_TO_CATS[query.category]) {
    group.value = String(query.category)
    cat.value = 'all'
  }
  if (query.city) city.value = String(query.city).toLowerCase()
}

onMounted(() => { applyQuery(route.query); load() })
watch(() => route.query, nq => { applyQuery(nq); load() })
// App.vue resolves a saved token asynchronously; reload personalized content once it does.
watch(() => session.user?.id, id => {
  if (id) load()
  else { recommendations.value=[]; favoriteIds.value=new Set(); interests.value=[] }
})
</script>

<template>
  <!-- ---------- hero ---------- -->
  <transition name="heroswap" mode="out-in">
    <section v-if="featured" :key="featured.id" class="hero">
      <MediaArt class="hero-art" :event="featured" size="landscape_16_9" eager />
      <div class="hero-in">
        <p class="kicker"><span class="dot" aria-hidden="true"></span>{{ catOf(featured).label }} · {{ relativeDay(featured.startTime) }}</p>
        <h1>{{ featured.name }}</h1>
        <p class="hero-meta">
          <span>{{ fullWhen(featured.startTime) }}</span>
          <span class="sep" aria-hidden="true">·</span>
          <span>{{ featured.venue }}</span>
        </p>
        <div class="hero-cta">
          <router-link class="cta" :to="`/event/${featured.id}`">Get tickets <span class="arrow" aria-hidden="true">→</span></router-link>
          <span class="from"><span class="lbl">from</span> <strong>{{ money0(featured.price) }}</strong></span>
        </div>
      </div>
    </section>

    <!-- no data yet: still give a usable landing -->
    <section v-else key="bare" class="hero hero-bare">
      <div class="hero-in">
        <p class="kicker"><span class="dot" aria-hidden="true"></span>Live seat booking</p>
        <h1>Find your seats.<br />Hold them. Go.</h1>
        <p class="hero-meta">The best seats for concerts, sport and shows — held for you for three minutes.</p>
      </div>
    </section>
  </transition>

  <p v-if="error" class="error" role="alert">{{ error }}</p>

  <section v-if="session.user" class="recommend-section" v-reveal>
    <div class="section-head"><div><p class="kicker"><span class="dot"/> TAILORED TO YOUR TASTE</p><h2>Recommended for you</h2><p class="sub">{{activeFilters?'Suggestions update with the category and filters you selected.':'A few ideas for your next great night out.'}}</p></div></div>
    <div class="interest-controls"><span>Interests</span><label v-for="interest in interestOptions" :key="interest" class="interest-chip"><input v-model="interests" type="checkbox" :value="interest" @change="saveInterests"><span>{{interest}}</span></label><span v-if="interestSaved" class="interest-saved" role="status">Saved</span></div>
    <ul v-if="recommendationItems.length" class="recommend-rail"><li v-for="e in recommendationItems" :key="e.id"><router-link class="recommend-card" :to="`/event/${e.id}`"><MediaArt class="recommend-art" :event="e" size="landscape_4_3"/><div class="recommend-copy"><span class="recommend-reason">{{e.reason}}</span><h3>{{e.name}}</h3><p>{{e.venue}} · {{relativeDay(e.startTime)}}</p></div></router-link></li></ul>
    <p v-else class="sub">No upcoming events match these filters. Try another category.</p>
  </section>

  <!-- ---------- happening soon ---------- -->
  <template v-if="soon.length">
    <div class="section-head" v-reveal>
      <div>
        <h2>Happening soon</h2>
        <p class="sub">The next events to take place.</p>
      </div>
    </div>
    <ul class="rail">
      <li v-for="(e, i) in soon" :key="e.id" v-reveal="Math.min(i, 6) * 60">
        <router-link class="tile" :to="`/event/${e.id}`">
          <MediaArt class="tile-art" :event="e" size="landscape_4_3" />
          <div class="tile-body">
            <span class="tag">{{ catOf(e).label }}</span>
            <h3>{{ e.name }}</h3>
            <p class="muted">{{ relativeDay(e.startTime) }} · {{ timeOfDay(e.startTime) }}</p>
            <p class="tile-foot"><span class="muted">{{ e.venue }}</span> <strong>{{ money0(e.price) }}</strong></p>
          </div>
        </router-link>
      </li>
    </ul>
  </template>

  <!-- ---------- browse ---------- -->
  <div class="section-head" id="browse" v-reveal>
    <div>
      <h2>Browse all events</h2>
      <p v-if="!loading && !error" class="sub">{{ shown.length }} of {{ total }} events</p>
    </div>
    <router-link v-if="isAdmin" class="chip" to="/admin">Manage events</router-link>
  </div>

  <div class="filters">
    <label class="search">
      <svg width="20" height="20" viewBox="0 0 20 20" aria-hidden="true">
        <circle cx="8.5" cy="8.5" r="6" fill="none" stroke="currentColor" stroke-width="2" />
        <path d="M13 13l5 5" stroke="currentColor" stroke-width="2" />
      </svg>
      <span class="sr-only">Search events</span>
      <input v-model="q" type="search" placeholder="Search by event, venue or city" @input="onSearch" />
    </label>
    <select v-model="when" aria-label="Date">
      <option value="">Any date</option>
      <option value="week">Next 7 days</option>
      <option value="month">Next 30 days</option>
    </select>
    <select v-model="priceMax" aria-label="Price">
      <option value="">Any price</option>
      <option value="40">Under $40</option>
      <option value="100">Under $100</option>
      <option value="200">Under $200</option>
    </select>
    <select v-model="city" aria-label="City" @change="load">
      <option value="">All cities</option>
      <option v-for="c in cityOptions" :key="c.value" :value="c.value">{{ c.label }}</option>
    </select>
    <button v-if="activeFilters" class="quiet" type="button" @click="clearFilters">Clear</button>
  </div>

  <div class="catrow" role="group" aria-label="Categories">
    <button class="chip" :class="{ on: cat === 'all' && !group }" :aria-pressed="cat === 'all' && !group" @click="selectCat('all')">All</button>
    <button v-for="c in catChips" :key="c.key" class="chip" :class="{ on: cat === c.key }"
            :aria-pressed="cat === c.key" @click="selectCat(c.key)">{{ c.label }}</button>
  </div>

  <div v-if="loading" class="grid">
    <div v-for="n in 6" :key="n" class="card skel"></div>
  </div>

  <div v-else-if="shown.length" class="grid">
    <router-link v-for="(e, i) in shown" :key="e.id" class="card ev" :to="`/event/${e.id}`"
                 v-reveal="Math.min(i % 6, 5) * 70">
      <button class="favorite-toggle" type="button" :aria-label="favoriteIds.has(Number(e.id)) ? 'Remove from favorites' : 'Add to favorites'" @click="toggleFavorite(e, $event)">{{ favoriteIds.has(Number(e.id)) ? '♥' : '♡' }}</button>
      <MediaArt class="ev-art" :event="e" size="landscape_4_3">
        <div class="ev-art-in">
          <span class="date"><b>{{ dayNum(e.startTime) }}</b>{{ monthShort(e.startTime) }}</span>
          <span class="tag">{{ catOf(e).label }}</span>
        </div>
      </MediaArt>
      <div class="ev-body">
        <h3>{{ e.name }}</h3>
        <p class="muted ev-when">{{ relativeDay(e.startTime) }} · {{ timeOfDay(e.startTime) }}</p>
        <p class="muted ev-venue">
          {{ e.venue }}<template v-if="e.rowsCount && e.colsCount"> · {{ e.rowsCount }}×{{ e.colsCount }} seats</template>
        </p>
        <div class="ev-foot">
          <span class="on-sale">On sale</span>
          <span class="price"><span class="muted">from</span> <strong>{{ money0(e.price) }}</strong></span>
        </div>
      </div>
    </router-link>
  </div>

  <div v-else class="empty">
    <p class="big">{{ activeFilters ? 'No events match those filters' : 'Nothing is on sale yet' }}</p>
    <p class="muted">{{ activeFilters ? 'Try widening your search.' : 'Check back soon — new events appear here the moment they go live.' }}</p>
    <button v-if="activeFilters" class="quiet" type="button" @click="clearFilters">Clear filters</button>
  </div>

  <div v-if="hasMore && !loading" class="more">
    <button class="quiet" :disabled="loadingMore" @click="loadMore">
      {{ loadingMore ? 'Loading…' : `Load more events (${records.length} of ${total})` }}
    </button>
  </div>
</template>

<style scoped>
.recommend-section{margin:36px 0 42px}.interest-controls{display:flex;align-items:center;flex-wrap:wrap;gap:8px;margin:12px 0 18px;color:var(--muted);font-size:.82rem}.interest-chip input{position:absolute;opacity:0;pointer-events:none}.interest-chip span{display:inline-flex;padding:7px 12px;border:1px solid var(--glass-brd);border-radius:99px;background:var(--glass);color:var(--ink-2);cursor:pointer}.interest-chip input:checked+span{background:rgba(255,107,74,.15);border-color:rgba(255,107,74,.45);color:var(--accent-hi)}.interest-saved{color:var(--ok);font-size:.75rem}.recommend-rail{display:grid;grid-template-columns:repeat(auto-fit,minmax(210px,1fr));gap:14px;padding:0;list-style:none}.recommend-card{display:block;overflow:hidden;height:100%;border:1px solid var(--line);border-radius:var(--r-lg);background:linear-gradient(180deg,var(--surface-2),var(--surface));text-decoration:none;color:var(--ink);transition:transform var(--t),border-color var(--t)}.recommend-card:hover{transform:translateY(-3px);border-color:rgba(255,180,166,.38)}.recommend-art{display:block;aspect-ratio:4/2.5;overflow:hidden}.recommend-art :deep(img){width:100%;height:100%;object-fit:cover}.recommend-copy{padding:13px 15px}.recommend-reason{font-size:.68rem;color:var(--gold-soft);font-weight:700}.recommend-copy h3{margin:5px 0;font:600 1.18rem/1.2 var(--font-display)}.recommend-copy p{margin:0;color:var(--muted);font-size:.78rem}
.card.ev { position: relative; }
.favorite-toggle { position: absolute; z-index: 3; top: 12px; right: 12px; width: 38px; height: 38px; border-radius: 50%; display: grid; place-items: center; padding: 0; background: rgba(20, 10, 12, .82); color: #fff; font-size: 1.25rem; }
/* ---------- hero (full-bleed) ---------- */
.hero {
  position: relative; width: 100vw; margin-left: calc(50% - 50vw);
  margin-top: -26px; margin-bottom: 4px;
  min-height: clamp(340px, 50svh, 470px);
  display: grid; background: var(--deep); overflow: hidden;
}
.hero .hero-art { position: absolute; inset: 0; animation: kenburns 24s var(--ease) infinite alternate; }
.hero-art :deep(img) { object-position: center 32%; }
.heroswap-enter-active, .heroswap-leave-active { transition: opacity .45s var(--ease), transform .45s var(--ease); }
.heroswap-enter-from { opacity: 0; transform: translateY(14px); }
.heroswap-leave-to { opacity: 0; transform: translateY(-10px); }
.hero-in {
  position: relative; z-index: 2; align-self: end;
  width: 100%; max-width: 1080px; margin: 0 auto;
  padding: 38px 20px 34px;
  animation: rise .6s var(--ease) both;
}
.hero h1 {
  font-size: clamp(1.85rem, 4.2vw, 2.85rem); line-height: 1.02; margin: 0 0 10px;
  max-width: 20ch; text-shadow: 0 2px 30px rgba(0, 0, 0, .5);
}
.hero-meta { display: flex; flex-wrap: wrap; align-items: center; gap: 8px; margin: 0 0 18px;
  color: var(--ink-2); font-size: .92rem; font-weight: 500; }
.hero-meta .sep { color: var(--muted); }
.hero-cta { display: flex; align-items: center; gap: 18px; flex-wrap: wrap; }
.cta {
  display: inline-flex; align-items: center; gap: 9px; min-height: 44px; padding: 0 22px;
  font-weight: 700; font-size: .95rem; color: var(--accent-ink);
  background: linear-gradient(180deg, var(--accent-hi), var(--accent));
  border: 1px solid rgba(255, 255, 255, .22); border-radius: var(--r-pill);
  box-shadow: var(--sh-2), inset 0 1px 0 rgba(255, 255, 255, .3);
  transition: transform var(--t-fast), box-shadow var(--t-fast), filter var(--t-fast);
}
.cta:hover { text-decoration: none; transform: translateY(-2px); filter: brightness(1.06);
  box-shadow: 0 20px 36px -18px rgba(255, 107, 74, .85); }
.cta .arrow { transition: transform var(--t); }
.cta:hover .arrow { transform: translateX(4px); }
.from { display: inline-flex; align-items: baseline; gap: 8px; }
.from .lbl { color: var(--muted); font-size: .76rem; text-transform: uppercase; letter-spacing: .12em; font-weight: 700; }
.from strong { font-family: var(--font-display); font-size: 1.35rem; color: var(--gold-soft); }
.hero-bare { background: radial-gradient(120% 100% at 85% -10%, rgba(172, 28, 45, .6), transparent 60%), linear-gradient(160deg, #2b0b0f, #120506); }

/* ---------- happening soon rail ---------- */
.rail { list-style: none; padding: 4px 0 8px; margin: 0; display: flex; gap: 18px; overflow-x: auto;
  scroll-snap-type: x mandatory; scrollbar-width: thin; }
.rail li { flex: 0 0 262px; scroll-snap-align: start; }
.tile { display: block; color: var(--ink); text-decoration: none; overflow: hidden;
  border: 1px solid var(--line); border-radius: var(--r-lg); background: var(--surface);
  transition: transform var(--t), border-color var(--t), box-shadow var(--t); }
.tile:hover { text-decoration: none; transform: translateY(-5px); border-color: rgba(255, 107, 74, .45); box-shadow: var(--sh-2); }
.tile .tile-art { aspect-ratio: 16 / 10; }
.tile-art :deep(img) { transition: transform 1.2s var(--ease), opacity .8s var(--ease); }
.tile:hover .tile-art :deep(img) { transform: scale(1.07); }
.tile-body { padding: 12px 14px 14px; }
.tile h3 { font-size: 1.05rem; margin: 7px 0 4px; }
.tile p { margin: 0; font-size: .84rem; }
.tile-foot { display: flex; justify-content: space-between; align-items: baseline; margin-top: 9px !important; }
.tile-foot strong { color: var(--gold-soft); font-family: var(--font-display); font-size: 1.05rem; }
.tag { display: inline-flex; align-items: center; padding: 4px 11px; border-radius: var(--r-pill);
  font-size: .7rem; font-weight: 700; letter-spacing: .1em; text-transform: uppercase;
  color: var(--ink); background: rgba(0, 0, 0, .42); border: 1px solid var(--glass-brd); backdrop-filter: blur(6px); }

/* ---------- filters ---------- */
.filters { display: grid; grid-template-columns: minmax(220px, 1fr) repeat(3, minmax(140px, auto)); gap: 12px; align-items: center; }
.search { position: relative; margin: 0; }
.search svg { position: absolute; left: 16px; top: 50%; transform: translateY(-50%); color: var(--muted); pointer-events: none; }
.search input { margin: 0; min-height: 48px; padding-left: 46px; }
.filters select { margin: 0; }
.catrow { display: flex; flex-wrap: wrap; gap: 8px; margin: 16px 0 22px; }

/* ---------- grid ---------- */
.grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(232px, 1fr)); gap: 18px; }
.ev { position: relative; display: block; overflow: hidden; color: var(--ink); text-decoration: none;
  border: 1px solid var(--line); border-radius: var(--r-lg); background: linear-gradient(180deg, var(--surface), #170a0d);
  transition: transform var(--t), box-shadow var(--t), border-color var(--t); }
.ev::after { content: ''; position: absolute; left: 0; right: 0; top: 0; height: 2px; pointer-events: none;
  background: linear-gradient(90deg, transparent, var(--accent-hi), transparent);
  opacity: 0; transform: scaleX(.35); transform-origin: 50%; transition: opacity var(--t), transform var(--t); }
.ev:hover, .ev:focus-visible { text-decoration: none; transform: translateY(-7px); border-color: rgba(255, 107, 74, .5);
  box-shadow: 0 30px 54px -30px rgba(0, 0, 0, .95), 0 0 0 1px rgba(255, 107, 74, .25); }
.ev:hover::after, .ev:focus-visible::after { opacity: 1; transform: scaleX(1); }
.ev .ev-art { aspect-ratio: 16 / 10; }
.ev-art :deep(img) { transition: transform 1.2s var(--ease), opacity .8s var(--ease), filter var(--t); }
.ev:hover .ev-art :deep(img) { transform: scale(1.08); filter: brightness(1.06) saturate(1.05); }
.ev-art-in { display: flex; align-items: flex-start; justify-content: space-between; height: 100%; padding: 14px; }
.date { display: flex; flex-direction: column; align-items: center; min-width: 48px; padding: 5px 9px;
  background: rgba(255, 255, 255, .93); color: #1c0709; border-radius: 9px; font-weight: 700;
  font-size: .68rem; text-transform: uppercase; letter-spacing: .08em; line-height: 1.1; box-shadow: 0 6px 18px -8px rgba(0, 0, 0, .7); }
.date b { font-size: 1.2rem; letter-spacing: -.02em; }
.ev-body { padding: 13px 15px 15px; }
.ev-body h3 { font-family: var(--font-display); font-size: 1.12rem; margin: 0 0 5px; line-height: 1.16; }
.ev-when, .ev-venue { margin: 0; font-size: .85rem; }
.ev-venue { margin-top: 2px; }
.ev-foot { display: flex; align-items: baseline; justify-content: space-between; gap: 10px; margin-top: 12px;
  padding-top: 10px; border-top: 1px solid var(--line-soft); }
.on-sale { display: inline-flex; align-items: center; gap: 6px; color: var(--ok); font-weight: 700; font-size: .78rem; }
.on-sale::before { content: ''; width: 7px; height: 7px; border-radius: 50%; background: var(--ok); box-shadow: 0 0 0 3px rgba(116, 214, 164, .2); }
.price { display: inline-flex; align-items: baseline; gap: 6px; }
.price .muted { font-size: .7rem; text-transform: uppercase; letter-spacing: .1em; }
.price strong { font-family: var(--font-display); font-size: 1.15rem; color: var(--gold-soft); }

.skel { height: 296px; border: 0; background: linear-gradient(90deg, #241014 25%, #351a1f 50%, #241014 75%); background-size: 200% 100%; animation: shimmer 1.5s linear infinite; }
.empty { padding: 52px 24px; text-align: center; border: 1px dashed var(--line); border-radius: var(--r-lg); background: rgba(0, 0, 0, .18); }
.empty .big { font-family: var(--font-display); font-size: 1.6rem; margin-bottom: 6px; }
.more { display: flex; justify-content: center; margin: 34px 0 8px; }

@media (max-width: 860px) { .filters { grid-template-columns: 1fr 1fr; } .search { grid-column: 1 / -1; } }
@media (max-width: 640px) {
  .hero { margin-top: -24px; }
  .filters { grid-template-columns: 1fr; }
  .rail li { flex-basis: 78vw; }
}
</style>
