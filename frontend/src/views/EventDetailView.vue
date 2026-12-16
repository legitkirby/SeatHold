<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import api from '../api'
import MediaArt from '../components/MediaArt.vue'
import VenuePreview from '../components/VenuePreview.vue'
import { money, money0, longWhen, relativeDay, timeOfDay, isPast } from '../lib/format'
import { categoryOf, blurb, venueInfo } from '../lib/eventMeta'

const route = useRoute()
const id = route.params.id

const event = ref(null)
const seats = ref([])
const reviewData = ref({ reviews: [], average: 0, count: 0 })
const reviewRating = ref(5), reviewComment = ref(''), reviewMessage = ref('')
const favorite = ref(false)
const seatQueues = ref([])
const isLoggedIn = computed(() => !!localStorage.getItem('token'))
const alertAvailability = ref(true), alertPrice = ref(false), alertThreshold=ref(20), alertMaxPrice=ref(''), alertMessage=ref('')
const alertOpen = ref(false)
const loading = ref(true)
const error = ref('')

const cat = computed(() => (event.value ? categoryOf(event.value) : null))
const venue = computed(() => (event.value ? venueInfo(event.value) : null))
const past = computed(() => (event.value ? isPast(event.value.startTime) : false))

const counts = computed(() => {
  const c = { AVAILABLE: 0, HELD: 0, SOLD: 0 }
  for (const s of seats.value) c[s.status] = (c[s.status] || 0) + 1
  return c
})
const totalSeats = computed(() => seats.value.length)
const available = computed(() => counts.value.AVAILABLE || 0)
const pct = computed(() => (totalSeats.value ? Math.round((available.value / totalSeats.value) * 100) : 0))
const scarcity = computed(() => (pct.value === 0 ? 'soldout' : pct.value < 15 ? 'low' : 'ok'))

const minPrice = computed(() => {
  const prices = seats.value.map(s => Number(s.price)).filter(n => !Number.isNaN(n))
  return prices.length ? Math.min(...prices) : Number(event.value?.price || 0)
})
const maxPrice = computed(() => {
  const prices = seats.value.map(s => Number(s.price)).filter(n => !Number.isNaN(n))
  return prices.length ? Math.max(...prices) : Number(event.value?.price || 0)
})
const priceRange = computed(() =>
  maxPrice.value > minPrice.value ? `${money0(minPrice.value)} – ${money0(maxPrice.value)}` : money0(minPrice.value))

async function load() {
  loading.value = true
  error.value = ''
  try {
    const [ev, list] = await Promise.all([
      api.get(`/api/events/${id}`),
      api.get(`/api/events/${id}/seats`).catch(() => [])
    ])
    event.value = ev
    if (localStorage.getItem('token')) { const favs=await api.get('/api/users/me/favorites').catch(()=>[]); favorite.value=favs.some(x=>Number(x.eventId)===Number(id)) }
    seats.value = Array.isArray(list) ? list : []
    seatQueues.value = await api.get(`/api/waitlist/events/${id}/queue`).catch(() => [])
    reviewData.value = await api.get(`/api/events/${id}/reviews`).catch(() => reviewData.value)
  } catch (e) { error.value = e.message } finally { loading.value = false }
}
onMounted(load)
async function toggleFavorite() {
  try { if(favorite.value) await api.delete(`/api/users/me/favorites/${id}`); else await api.post(`/api/users/me/favorites/${id}`); favorite.value=!favorite.value }
  catch(e) { reviewMessage.value=e.message }
}
async function createAlert(){try{const payload={eventId:Number(id),availabilityBelow:alertAvailability.value?Number(alertThreshold.value):null,maxPrice:alertPrice.value?Number(alertMaxPrice.value):null};await api.post('/api/users/me/alerts',payload);alertMessage.value='Alert saved. We’ll notify you when it matches.'}catch(e){alertMessage.value=e.message}}
async function submitReview() {
  try { await api.post(`/api/events/${id}/reviews`, { rating: reviewRating.value, comment: reviewComment.value }); reviewMessage.value = 'Review submitted'; reviewComment.value = ''; reviewData.value = await api.get(`/api/events/${id}/reviews`) }
  catch (e) { reviewMessage.value = e.message }
}
</script>

<template>
  <router-link class="back" to="/">← All events</router-link>

  <div v-if="error" class="state error" role="alert">{{ error }}</div>
  <div v-else-if="loading" class="skeleton" aria-hidden="true">
    <div class="sk-banner"></div>
    <div class="sk-row"><div class="sk-block"></div><div class="sk-side"></div></div>
  </div>

  <template v-else-if="event">
    <!-- ---------- banner ---------- -->
    <section class="banner rise">
      <MediaArt class="banner-art" :event="event" size="landscape_16_9" eager />
      <div class="banner-in">
        <p class="kicker"><span class="dot" aria-hidden="true"></span>{{ cat.label }} · {{ relativeDay(event.startTime) }}</p>
        <h1>{{ event.name }}</h1>
        <button v-if="isLoggedIn" @click="toggleFavorite">{{ favorite ? '♥ Saved' : '♡ Favorite' }}</button>
        <p class="meta">
          <span>{{ longWhen(event.startTime) }}</span>
          <span class="sep" aria-hidden="true">·</span>
          <span>{{ event.venue }}</span>
        </p>
      </div>
    </section>

    <div class="cols">
      <!-- ---------- main ---------- -->
      <div class="main">
        <section class="block" v-reveal>
          <h2>Seat waitlists</h2>
          <p v-if="!seatQueues.length" class="muted">No one is waiting for seats yet.</p>
          <ul v-else class="facts"><li v-for="q in seatQueues" :key="q.seatId"><span class="lbl">Seat {{q.seatId}}</span><span class="val">{{q.waiting}} waiting</span></li></ul>
          <router-link v-if="isLoggedIn" to="/waitlist">Manage my waitlists →</router-link>
        </section>
        <section class="block" v-reveal>
          <h2>Reviews <span class="muted">{{ Number(reviewData.average).toFixed(1) }} ★ · {{ reviewData.count }}</span></h2>
          <form @submit.prevent="submitReview"><label>Rating <select v-model.number="reviewRating"><option v-for="n in 5" :key="n" :value="n">{{n}} stars</option></select></label><textarea v-model="reviewComment" maxlength="500" placeholder="Share your experience"/><button type="submit">Submit review</button><small>{{reviewMessage}}</small></form>
          <article v-for="review in reviewData.reviews" :key="review.id"><strong>{{review.username}} · {{review.rating}} ★</strong><p>{{review.comment}}</p></article>
        </section>
        <section class="block" v-reveal>
          <h2>About this event</h2>
          <p class="lede">{{ blurb(event) }}</p>
          <p class="muted">
            Doors open ahead of the start time. Your seat is reserved from the moment you
            continue, and every ticket carries its own unique code.
          </p>
        </section>

        <section v-if="venue && seats.length" class="block" v-reveal>
          <h2>Venue preview</h2>
          <p class="muted">A look at the {{ venue.label.toLowerCase() }} before you pick. Every seat on the map is a real, bookable seat.</p>
          <div class="vpreview">
            <VenuePreview :event="event" :seats="seats" />
          </div>
          <div class="vtiers">
            <span v-for="t in venue.tiers" :key="t" class="badge">{{ t }}</span>
            <router-link class="vlink" :to="`/events/${event.id}`">Open the full seat map →</router-link>
          </div>
        </section>

        <section class="block" v-reveal>
          <h2>At a glance</h2>
          <ul class="facts">
            <li>
              <span class="lbl">Date &amp; time</span>
              <span class="val">{{ longWhen(event.startTime) }}</span>
            </li>
            <li>
              <span class="lbl">Venue</span>
              <span class="val">{{ event.venue }}</span>
            </li>
            <li>
              <span class="lbl">Category</span>
              <span class="val">{{ cat.label }}</span>
            </li>
            <li>
              <span class="lbl">Seating</span>
              <span class="val">{{ event.rowsCount }} rows × {{ event.colsCount }} seats</span>
            </li>
            <li>
              <span class="lbl">Tickets from</span>
              <span class="val">{{ money0(minPrice) }}</span>
            </li>
            <li>
              <span class="lbl">On sale</span>
              <span class="val">{{ event.status === 'ON_SALE' ? 'Yes — seats available' : event.status }}</span>
            </li>
          </ul>
        </section>

        <section class="block" v-reveal>
          <h2>How it works</h2>
          <ol class="steps">
            <li><span class="n">1</span><div><strong>Pick your seats</strong><p class="muted">Choose up to 4 seats on the live venue map.</p></div></li>
            <li><span class="n">2</span><div><strong>We hold them for you</strong><p class="muted">Your seats are locked for three minutes while you check out — no one else can take them.</p></div></li>
            <li><span class="n">3</span><div><strong>Pay from your wallet</strong><p class="muted">Confirm the payment and your digital tickets appear instantly.</p></div></li>
          </ol>
        </section>
      </div>

      <!-- ---------- purchase panel ---------- -->
      <aside class="buy">
        <div class="panel">
          <section v-if="isLoggedIn" class="alert-box">
            <button class="alert-toggle" type="button" :aria-expanded="alertOpen" @click="alertOpen=!alertOpen"><span class="alert-bell">◉</span><span><strong>Event alerts</strong><small>Get notified when seats or prices change</small></span><span class="alert-chevron">{{alertOpen?'−':'+'}}</span></button>
            <div v-if="alertOpen" class="alert-content">
              <label class="alert-row"><input v-model="alertAvailability" type="checkbox"><span>Seats get low</span><span class="alert-control">Below <input v-model.number="alertThreshold" type="number" min="1" max="100000"> left</span></label>
              <label class="alert-row"><input v-model="alertPrice" type="checkbox"><span>Price drops</span></label>
              <label v-if="alertPrice" class="alert-price">Maximum ticket price <span>¥</span><input v-model="alertMaxPrice" type="number" min="0.01" step="0.01" placeholder="Enter amount"></label>
              <button class="alert-save" :disabled="!alertAvailability&&!alertPrice||alertPrice&&!alertMaxPrice" @click="createAlert">Save alert</button>
              <small v-if="alertMessage" class="alert-message" role="status">{{alertMessage}}</small>
              <router-link class="alert-manage" to="/alerts">Manage alerts →</router-link>
            </div>
          </section>
          <p class="lbl">Tickets from</p>
          <p class="price">{{ priceRange }}</p>

          <div class="avail">
            <div class="bar" :class="scarcity" aria-hidden="true"><span :style="{ width: pct + '%' }"></span></div>
            <p class="avail-txt">
              <template v-if="available > 0"><strong>{{ available }}</strong> of {{ totalSeats }} seats available</template>
              <template v-else>Sold out</template>
            </p>
          </div>

          <router-link v-if="!past && available > 0" class="select" :to="`/events/${event.id}`">
            Select seats <span class="arrow" aria-hidden="true">→</span>
          </router-link>
          <button v-else class="select" disabled>{{ past ? 'This event has passed' : 'Sold out' }}</button>

          <p class="note">Up to <strong>4 seats</strong> per order. Held free for 3 minutes after you continue.</p>
        </div>

        <div class="mini-card">
          <p class="lbl">Venue</p>
          <p class="venue">{{ event.venue }}</p>
          <p class="muted small">{{ cat.label }} · {{ relativeDay(event.startTime) }} at {{ timeOfDay(event.startTime) }}</p>
        </div>
      </aside>
    </div>
  </template>

  <div v-else class="state">
    <p class="big">Event not found</p>
    <p class="muted">It may have been removed. <router-link to="/">Browse events</router-link>.</p>
  </div>
</template>

<style scoped>
.alert-box{margin-bottom:18px;border:1px solid var(--line);border-radius:var(--r-md);background:rgba(255,255,255,.025);overflow:hidden}.alert-toggle{width:100%;display:grid;grid-template-columns:30px minmax(0,1fr) 22px;align-items:center;gap:10px;padding:13px 14px;text-align:left;background:transparent;border:0;border-radius:0;color:var(--ink);box-shadow:none}.alert-toggle:hover{background:rgba(255,255,255,.035);transform:none;box-shadow:none;filter:none}.alert-bell{color:var(--gold-soft);font-size:1.05rem}.alert-toggle strong,.alert-toggle small{display:block}.alert-toggle strong{font-size:.86rem}.alert-toggle small{margin-top:2px;color:var(--muted);font-size:.7rem;line-height:1.35}.alert-chevron{color:var(--muted);font-size:1.1rem;text-align:center}.alert-content{padding:0 14px 14px;border-top:1px solid var(--line-soft)}.alert-row{display:flex;align-items:center;gap:8px;min-height:40px;color:var(--ink-2);font-size:.78rem}.alert-row>input{accent-color:var(--accent)}.alert-control{margin-left:auto;display:inline-flex;align-items:center;gap:5px;color:var(--muted);white-space:nowrap}.alert-control input{width:48px;padding:5px 6px;border:1px solid var(--line);border-radius:7px;background:var(--deep);color:var(--ink)}.alert-price{display:grid;grid-template-columns:1fr 15px minmax(0,1fr);align-items:center;gap:6px;margin:2px 0 8px;color:var(--muted);font-size:.74rem}.alert-price input{min-width:0;width:100%;padding:8px;border-radius:8px;border:1px solid var(--line);background:var(--deep);color:var(--ink)}.alert-save{width:100%;margin-top:8px;min-height:36px;font-size:.82rem}.alert-message{display:block;color:var(--ok);margin:8px 0 2px;font-size:.75rem}.alert-manage{display:block;margin-top:10px;color:var(--link);font-size:.75rem;text-decoration:none}
/* ---------- banner ---------- */
.banner {
  position: relative; display: grid; overflow: hidden;
  min-height: clamp(270px, 38svh, 380px);
  border: 1px solid var(--line); border-radius: var(--r-xl);
  box-shadow: var(--sh-3); background: var(--deep);
}
.banner .banner-art { position: absolute; inset: 0; animation: kenburns 26s var(--ease) infinite alternate; }
.banner-art :deep(img) { object-position: center 38%; }
.banner-in { position: relative; z-index: 2; align-self: end; padding: 24px 26px; }
.banner-in h1 { font-size: clamp(1.65rem, 3.6vw, 2.35rem); margin: 0 0 10px; max-width: 20ch; text-shadow: 0 2px 30px rgba(0, 0, 0, .55); }
.meta { display: flex; flex-wrap: wrap; align-items: center; gap: 8px; margin: 0; color: var(--ink-2); font-weight: 500; }
.meta .sep { color: var(--muted); }

/* ---------- columns ---------- */
.cols { display: grid; grid-template-columns: minmax(0, 1fr) 340px; gap: 26px; align-items: start; margin-top: 30px; }
.block { padding-bottom: 26px; margin-bottom: 26px; border-bottom: 1px solid var(--line-soft); }
.block:last-child { border-bottom: 0; margin-bottom: 0; }
.block h2 { font-size: 1.3rem; margin: 0 0 10px; }
.lede { font-size: 1rem; color: var(--ink); margin: 0 0 12px; }
.main p { color: var(--ink-2); }

.facts { list-style: none; padding: 0; margin: 0; display: grid; grid-template-columns: repeat(auto-fit, minmax(190px, 1fr)); gap: 12px; }
.facts li { padding: 14px 16px; border: 1px solid var(--line); border-radius: var(--r-md); background: rgba(0, 0, 0, .2); }
.facts .lbl { display: block; font-size: .72rem; font-weight: 700; letter-spacing: .14em; text-transform: uppercase; color: var(--muted); margin-bottom: 5px; }
.facts .val { font-weight: 600; }

/* venue preview */
.vpreview { margin: 14px 0 12px; border: 1px solid var(--line); border-radius: var(--r-lg);
  overflow: hidden; box-shadow: var(--sh-2); }
.vtiers { display: flex; flex-wrap: wrap; align-items: center; gap: 8px; }
.vlink { margin-left: auto; font-weight: 700; font-size: .9rem; }

.steps { list-style: none; padding: 0; margin: 0; display: grid; gap: 16px; }
.steps li { display: grid; grid-template-columns: auto 1fr; gap: 14px; align-items: start; }
.steps .n { display: grid; place-items: center; width: 34px; height: 34px; border-radius: 50%;
  font-family: var(--font-display); font-weight: 800; color: var(--accent-ink);
  background: linear-gradient(180deg, var(--accent-hi), var(--accent)); box-shadow: var(--sh-1); }
.steps strong { display: block; }
.steps p { margin: 2px 0 0; }

/* ---------- purchase panel ---------- */
.buy { display: flex; flex-direction: column; gap: 16px; position: sticky; top: 88px; }
.panel {
  padding: 24px; border: 1px solid var(--line); border-radius: var(--r-lg);
  background:
    radial-gradient(120% 130% at 100% 0%, rgba(255, 107, 74, .14), transparent 58%),
    linear-gradient(180deg, var(--surface-2), var(--surface));
  box-shadow: var(--sh-2);
}
.panel .lbl, .mini-card .lbl { margin: 0; font-size: .72rem; font-weight: 700; letter-spacing: .16em; text-transform: uppercase; color: var(--muted); }
.price { font-family: var(--font-display); font-size: 1.8rem; line-height: 1.05; margin: 5px 0 16px; color: var(--gold-soft); }

.avail { margin-bottom: 20px; }
.bar { height: 8px; border-radius: var(--r-pill); background: rgba(0, 0, 0, .42); border: 1px solid var(--line); overflow: hidden; }
.bar span { display: block; height: 100%; border-radius: inherit; background: linear-gradient(90deg, var(--ok), #3fae7c); transition: width var(--t-slow); }
.bar.low span { background: linear-gradient(90deg, var(--held), var(--accent)); }
.bar.soldout span { background: var(--sold); }
.avail-txt { margin: 9px 0 0; font-size: .9rem; color: var(--muted); }
.avail-txt strong { color: var(--ink); font-size: 1.05rem; }

.select {
  display: flex; align-items: center; justify-content: center; gap: 10px; width: 100%;
  min-height: 54px; font-weight: 700; font-size: 1.05rem; color: var(--accent-ink);
  background: linear-gradient(180deg, var(--accent-hi), var(--accent));
  border: 1px solid rgba(255, 255, 255, .22); border-radius: var(--r-pill);
  box-shadow: var(--sh-2), inset 0 1px 0 rgba(255, 255, 255, .3);
  transition: transform var(--t-fast), box-shadow var(--t-fast), filter var(--t-fast);
}
.select:hover { text-decoration: none; transform: translateY(-2px); filter: brightness(1.06);
  box-shadow: 0 20px 36px -18px rgba(255, 107, 74, .85); }
.select .arrow { transition: transform var(--t); }
.select:hover .arrow { transform: translateX(4px); }
.select[disabled] { opacity: .5; cursor: not-allowed; filter: saturate(.7); transform: none; }
.note { margin: 16px 0 0; font-size: .86rem; color: var(--muted); }
.note strong { color: var(--ink-2); }

.mini-card { padding: 18px 20px; border: 1px solid var(--line); border-radius: var(--r-lg); background: var(--glass); }
.venue { font-family: var(--font-display); font-size: 1.35rem; margin: 8px 0 4px; }
.small { font-size: .88rem; margin: 0; }

/* ---------- states ---------- */
.state { padding: 60px 24px; text-align: center; border: 1px dashed var(--line); border-radius: var(--r-xl); background: rgba(0, 0, 0, .18); }
.state .big { font-family: var(--font-display); font-size: 1.7rem; margin-bottom: 6px; }

.skeleton { display: grid; gap: 26px; }
.sk-banner { height: clamp(270px, 38svh, 380px); border-radius: var(--r-xl); background: linear-gradient(90deg, var(--surface) 25%, var(--surface-2) 37%, var(--surface) 63%); background-size: 200% 100%; animation: shimmer 1.5s linear infinite; }
.sk-row { display: grid; grid-template-columns: 1fr 340px; gap: 26px; }
.sk-block, .sk-side { height: 220px; border-radius: var(--r-lg); background: linear-gradient(90deg, var(--surface) 25%, var(--surface-2) 37%, var(--surface) 63%); background-size: 200% 100%; animation: shimmer 1.5s linear infinite; }

@media (max-width: 900px) {
  .cols, .sk-row { grid-template-columns: 1fr; }
  .buy { position: static; }
  .banner-in { padding: 24px 22px; }
}
</style>
