<script setup>
import MediaArt from './MediaArt.vue'
defineProps({
  code: String,
  event: String,
  venue: String,
  when: String,
  seat: String,
  section: String,
  art: { type: Object, default: null }
})
</script>

<template>
  <article class="stub">
    <div class="rip" aria-hidden="true"><span /><span /><span /><span /><span /><span /><span /><span /><span /><span /><span /><span /></div>
    <div v-if="art" class="art"><MediaArt :event="art" size="landscape_4_3" /></div>
    <div class="main">
      <p class="kicker">Admit one</p>
      <h3>{{ event }}</h3>
      <p class="meta">{{ venue }} · {{ when }}</p>
      <p class="seat">
        <span v-if="section" class="chip">{{ section }}</span>
        <span class="chip">{{ seat }}</span>
      </p>
    </div>
    <div class="code">
      <span class="lbl">Ticket code</span>
      <strong>{{ code }}</strong>
      <span class="stamp" aria-hidden="true">SEATHOLD</span>
    </div>
  </article>
</template>

<style scoped>
.stub {
  position: relative;
  display: grid;
  grid-template-columns: auto 1fr auto;
  background:
    radial-gradient(120% 140% at 100% 0%, rgba(255, 107, 74, .14), transparent 58%),
    linear-gradient(180deg, var(--surface-2), var(--surface));
  border: 1px solid var(--line);
  border-radius: var(--r-lg);
  box-shadow: var(--sh-2);
  margin-bottom: 14px;
  overflow: hidden;
  animation: rise .4s var(--ease) both;
}
.stub::before {
  content: '';
  position: absolute; left: 0; top: 0; bottom: 0; width: 5px; z-index: 3;
  background: linear-gradient(180deg, var(--accent-hi), var(--gold));
}

/* event artwork */
.art { width: 132px; }
.art :deep(.media) { height: 100%; }
.art :deep(.sheen) { background: linear-gradient(to right, transparent 30%, rgba(6, 2, 3, .55) 100%); }

/* perforation between body and code */
.rip {
  position: absolute; top: 10px; bottom: 10px; right: 174px;
  width: 0; border-left: 2px dashed var(--line);
  display: flex; flex-direction: column; justify-content: space-between; align-items: center;
  pointer-events: none; z-index: 3;
}
.rip span { width: 8px; height: 8px; border-radius: 50%; background: var(--paper); }

.main { padding: 20px 24px 20px 26px; min-width: 0; }
.kicker {
  margin: 0 0 6px;
  font-size: .72rem; font-weight: 700; letter-spacing: .22em; text-transform: uppercase;
  color: var(--gold);
}
h3 { font-family: var(--font-display); font-size: 1.5rem; font-weight: 700; margin: 0; letter-spacing: -.02em; }
.meta { margin: 6px 0 0; color: var(--muted); font-size: .95rem; }
.seat { margin: 14px 0 0; display: flex; flex-wrap: wrap; gap: 8px; }
.chip {
  display: inline-flex; align-items: center;
  padding: 6px 13px; font-weight: 700; font-size: .88rem; font-stretch: 90%;
  color: var(--ink); background: var(--glass); border: 1px solid var(--glass-brd);
  border-radius: var(--r-pill);
}

.code {
  position: relative;
  display: flex; flex-direction: column; justify-content: center; align-items: center;
  gap: 6px;
  padding: 20px 26px;
  background: rgba(0, 0, 0, .28);
  text-align: center;
}
.lbl { font-size: .7rem; font-weight: 700; letter-spacing: .18em; text-transform: uppercase; color: var(--muted); }
.code strong {
  font-family: var(--font-display);
  font-size: 1.3rem; letter-spacing: .08em; color: var(--gold-soft);
}
.stamp {
  margin-top: 4px;
  font-size: .6rem; font-weight: 800; letter-spacing: .28em;
  color: transparent;
  -webkit-text-stroke: 1px rgba(255, 255, 255, .22);
}

@media (max-width: 560px) {
  .stub { grid-template-columns: 1fr; }
  .art { width: 100%; height: 120px; }
  .rip { left: 10px; right: 10px; top: auto; bottom: 84px; height: 0; border-left: 0; border-top: 2px dashed var(--line); flex-direction: row; width: auto; }
  .code { border-top: 1px solid var(--line); padding: 16px 20px 20px; }
}
</style>
