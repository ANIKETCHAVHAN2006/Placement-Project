// Fetch wrapper. The login session lives in an httpOnly cookie that page scripts cannot read;
// every request sends the X-Requested-With header the server requires for cookie logins (CSRF protection).
let onUnauthorized = () => {}
export const setUnauthorizedHandler = (fn) => { onUnauthorized = fn }

async function request(method, url, body, { raw = false } = {}) {
  const headers = { 'X-Requested-With': 'PlaceHub' }
  let payload
  if (body instanceof FormData) payload = body
  else if (body !== undefined) { headers['Content-Type'] = 'application/json'; payload = JSON.stringify(body) }
  const res = await fetch(url, { method, headers, body: payload, credentials: 'same-origin' })
  if (res.status === 401 && !url.startsWith('/api/auth/')) { onUnauthorized(); throw new Error('Your session has ended. Log in again.') }
  if (!res.ok) {
    let msg = `Request failed (${res.status})`
    try { const j = await res.json(); if (j.error) msg = j.error } catch { /* not json */ }
    const err = new Error(msg); err.status = res.status
    throw err
  }
  if (raw) return res
  const text = await res.text()
  return text ? JSON.parse(text) : null
}

export const api = {
  get: (u) => request('GET', u),
  post: (u, b) => request('POST', u, b),
  put: (u, b) => request('PUT', u, b),
  del: (u) => request('DELETE', u),
  raw: (u) => request('GET', u, undefined, { raw: true }),
}

/** Fetches a private file (session cookie) and returns an object URL (for preview / download). */
export async function fetchBlobUrl(url) {
  const res = await api.raw(url)
  const blob = await res.blob()
  return URL.createObjectURL(blob)
}

export async function downloadPrivate(url, filename) {
  const href = await fetchBlobUrl(url)
  const a = document.createElement('a')
  a.href = href
  a.download = filename || 'download'
  document.body.appendChild(a)
  a.click()
  a.remove()
  setTimeout(() => URL.revokeObjectURL(href), 4000)
}

export const qs = (obj) => {
  const p = new URLSearchParams()
  Object.entries(obj).forEach(([k, v]) => { if (v !== undefined && v !== null && v !== '') p.set(k, v) })
  const s = p.toString()
  return s ? `?${s}` : ''
}
