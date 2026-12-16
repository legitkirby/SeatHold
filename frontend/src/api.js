import axios from 'axios'

const api = axios.create({ baseURL: 'http://localhost:7001', timeout: 15000 })

const TOKEN_KEY = 'token'

// Token helpers live with the HTTP client so every caller reads/writes the same
// place. `session.js` re-exports them, so components never touch localStorage.
export const getToken = () => localStorage.getItem(TOKEN_KEY)
export const setToken = token => {
  if (token) localStorage.setItem(TOKEN_KEY, token)
  else localStorage.removeItem(TOKEN_KEY)
}

// Set by session.js. Fired once per 401 so the app can clear its in-memory user
// and soft-navigate instead of doing a jarring full-page reload.
api.onUnauthorized = null

// attach the login token to every request
api.interceptors.request.use(config => {
  const token = getToken()
  if (token) config.headers.Authorization = `Bearer ${token}`
  return config
})

// unwrap {code, message, data}; turn errors into readable messages
api.interceptors.response.use(
  res => {
    const body = res.data
    if (body && typeof body.code === 'number') {
      if (body.code !== 0) return Promise.reject(new Error(body.message || 'Request failed'))
      return body.data
    }
    return body
  },
  err => {
    if (err.response?.status === 401) {
      // Drop the dead token and let the app reconcile (clear the user, leave the
      // page only if the current route actually needs a login).
      setToken(null)
      api.onUnauthorized?.()
    }
    return Promise.reject(new Error(err.response?.data?.message || 'Cannot reach the server. Is the gateway running?'))
  }
)

export default api
