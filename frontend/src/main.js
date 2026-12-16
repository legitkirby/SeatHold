import { createApp } from 'vue'
import './style.css'
import App from './App.vue'
import router, { needsAuth } from './router'
import { setAuthRedirect } from './session'

// When a session ends (token expired, or an explicit sign-out), soft-navigate to
// the sign-in screen with vue-router instead of reloading the page — and only if
// the current page actually needs a login, so public browsing is never interrupted.
setAuthRedirect(() => {
  const current = router.currentRoute.value
  if (current.path !== '/login' && needsAuth(current.path)) {
    router.replace({ path: '/login', query: { redirect: current.fullPath } })
  }
})

const app = createApp(App)

/*
 * v-reveal — adds `.reveal` immediately and `.in` once the element scrolls
 * into view. Purely additive: it never touches component `transform`s, so
 * hover/selection animations keep working. Elements start hidden only when
 * IntersectionObserver is available, so older browsers still show content.
 */
const reduce =
  typeof window !== 'undefined' &&
  window.matchMedia &&
  window.matchMedia('(prefers-reduced-motion: reduce)').matches

let observer = null
if (typeof IntersectionObserver !== 'undefined' && !reduce) {
  observer = new IntersectionObserver(
    (entries) => {
      for (const entry of entries) {
        if (entry.isIntersecting) {
          entry.target.classList.add('in')
          observer.unobserve(entry.target)
        }
      }
    },
    { rootMargin: '0px 0px -8% 0px', threshold: 0.08 }
  )
}

app.directive('reveal', {
  mounted(el, binding) {
    if (!observer) return
    el.classList.add('reveal')
    if (binding.value && typeof binding.value === 'number') {
      el.style.transitionDelay = `${binding.value}ms`
    }
    observer.observe(el)
  },
  unmounted(el) {
    if (observer) observer.unobserve(el)
  },
})

app.use(router).mount('#app')
