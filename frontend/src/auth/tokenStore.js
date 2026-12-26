import axios from 'axios'

const KEY = 'expense.refreshToken'
export const baseURL = import.meta.env.VITE_API_URL
if (!baseURL) throw new Error('VITE_API_URL is not set. Copy .env.example to .env')

let accessToken = null
let inFlight = null
const listeners = new Set()

export const getAccessToken = () => accessToken
export const subscribe = (fn) => (listeners.add(fn), () => listeners.delete(fn))

export function decode(token) {
  if (!token) return null
  const part = token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/')
  const bytes = Uint8Array.from(atob(part), (c) => c.charCodeAt(0))
  const c = JSON.parse(new TextDecoder().decode(bytes))
  return { id: c.sub, tenantId: c.tenantId, role: c.role, email: c.email }
}

function setAccess(token) {
  accessToken = token
  listeners.forEach((fn) => fn(decode(token)))
}

// One lock across all tabs, because a refresh token works only once.
const withLock = (fn) => navigator.locks.request('expense-auth', fn)

function store(tokens) {
  localStorage.setItem(KEY, tokens.refreshToken)
  setAccess(tokens.accessToken)
}

export function clearSession() {
  localStorage.removeItem(KEY)
  setAccess(null)
}

export const signIn = (path, body) =>
  withLock(async () => store((await axios.post(path, body, { baseURL })).data))

export function refresh() {
  inFlight ??= withLock(async () => {
    const refreshToken = localStorage.getItem(KEY) // read inside the lock: always the newest
    if (!refreshToken) return clearSession()
    try {
      store((await axios.post('/auth/refresh', { refreshToken }, { baseURL })).data)
    } catch (error) {
      // Keep the session on network errors and 429; drop it only if the server rejects it.
      if ([400, 401, 403].includes(error.response?.status)) clearSession()
      throw error
    }
  }).finally(() => { inFlight = null })
  return inFlight
}

export const signOut = () =>
  withLock(async () => {
    const refreshToken = localStorage.getItem(KEY)
    clearSession()
    if (refreshToken) await axios.post('/auth/logout', { refreshToken }, { baseURL }).catch(() => {})
  })

export const hasSession = () => Boolean(localStorage.getItem(KEY))

// Logout in another tab logs this tab out too.
window.addEventListener('storage', (e) => {
  if ((e.key === KEY && !e.newValue) || e.key === null) setAccess(null)
})
