import { reactive } from 'vue'
import api, { getToken, setToken } from './api'

// Single source of truth for "who is signed in".
//   session.user  — the signed-in user, or null
//   session.ready — true once the initial /me lookup has settled
export const session = reactive({ user: null, ready: false })

export { getToken, setToken }

// A soft-redirect registered by main.js. It only leaves the current page when
// that page actually needs a login, so browsing public pages never yanks you to
// the sign-in screen.
let redirect = null
export function setAuthRedirect(fn) { redirect = fn }

// Keep user and token in lockstep: whenever the session is lost, both are gone.
function clearSession() {
  setToken(null)
  session.user = null
  session.ready = true
  if (redirect) redirect()
}

// 401 from any request -> reconcile the in-memory session with the dead token.
api.onUnauthorized = clearSession

// De-duplicate concurrent /me calls (App mount + a view can both ask at once).
let inflight = null
export async function loadUser() {
  if (!getToken()) { session.user = null; session.ready = true; return null }
  if (inflight) return inflight
  inflight = api.get('/api/users/me')
    .then(user => { session.user = user; return user })
    .catch(() => { session.user = null; return null })
    .finally(() => { session.ready = true; inflight = null })
  return inflight
}

export function logout() {
  clearSession()
}
