<script setup>
import { computed, ref, watch } from 'vue'
import { gradientOf, imageUrlOf } from '../lib/eventMeta'

const props = defineProps({
  event: { type: Object, required: true },
  size: { type: String, default: 'landscape_4_3' },  // kept for compatibility; no longer affects the source
  eager: { type: Boolean, default: false }
})

// Deterministic gradient: the instant backdrop and the fallback when the real
// cover image is missing or fails to load.
const grad = computed(() => gradientOf(props.event))

const failed = ref(false)
const loaded = ref(false)

// The backend supplies the real artwork URL; when blank we show the gradient.
const src = computed(() => (failed.value ? '' : imageUrlOf(props.event)))

watch(
  () => [props.event?.imageUrl, props.event?.id],
  () => { failed.value = false; loaded.value = false }
)

function onError() { loaded.value = false; failed.value = true }
</script>

<template>
  <div class="media" :class="{ ready: loaded }" :style="grad">
    <img
      v-if="src"
      class="media-img"
      :class="{ in: loaded }"
      :src="src"
      :alt="event?.name ? `Artwork for ${event.name}` : 'Event artwork'"
      :loading="eager ? 'eager' : 'lazy'"
      decoding="async"
      @load="loaded = true"
      @error="onError"
    />
    <span v-if="!loaded" class="shimmer" aria-hidden="true"></span>
    <span class="sheen" aria-hidden="true"></span>
    <div class="overlay"><slot /></div>
  </div>
</template>

<style scoped>
.media { position: relative; overflow: hidden; isolation: isolate; }
.media-img {
  position: absolute; inset: 0; width: 100%; height: 100%; object-fit: cover;
  opacity: 0; transform: scale(1.06);
  transition: opacity .8s var(--ease), transform 1.2s var(--ease);
}
.media-img.in { opacity: 1; transform: scale(1); }
.shimmer {
  position: absolute; inset: 0; pointer-events: none;
  background: linear-gradient(100deg, transparent 20%, rgba(255, 255, 255, .14) 46%, transparent 72%);
  background-size: 220% 100%;
  animation: shimmer 1.6s linear infinite;
}
.sheen {
  position: absolute; inset: 0; pointer-events: none;
  background: linear-gradient(to top, rgba(6, 2, 3, .82) 2%, rgba(6, 2, 3, .18) 46%, transparent 70%);
}
.overlay { position: relative; z-index: 2; height: 100%; width: 100%; }
@media (prefers-reduced-motion: reduce) { .shimmer { animation: none; } }
</style>
