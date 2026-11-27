// Offline drive check-in. A scanner phone downloads each drive's list of registered students ("kit") while online.
// Without internet it reads the application id inside a student's QR pass, checks it against the list and queues the
// check-in on the phone; the queue is uploaded (and each pass's signature verified by the server) once it's back online.
// Stored in this browser only, for the staff member who downloaded it; cleared at logout and after KIT_HOURS.
import { api } from './api'

const KEY = 'ph-checkin-offline'
export const KIT_HOURS = 36

const empty = () => ({ owner: null, kits: {}, queue: [], problems: [] })
function load() {
  try { const v = JSON.parse(localStorage.getItem(KEY)); return v && v.kits ? { ...empty(), ...v } : empty() } catch { return empty() }
}
function save(s) {
  try { localStorage.setItem(KEY, JSON.stringify(s)); return true } catch { return false }
}

let listeners = []
export function subscribe(fn) { listeners.push(fn); return () => { listeners = listeners.filter((x) => x !== fn) } }
const emit = () => listeners.forEach((fn) => fn())

/** Current state, with expired kits dropped (queued scans are never dropped). */
export function state() {
  const s = load()
  const cutoff = Date.now() - KIT_HOURS * 3600 * 1000
  let changed = false
  for (const [id, k] of Object.entries(s.kits)) if (new Date(k.savedAt).getTime() < cutoff) { delete s.kits[id]; changed = true }
  if (changed) save(s)
  return s
}

export const hasKits = () => { const s = state(); return Object.keys(s.kits).length > 0 || s.queue.length > 0 }

/** Another staff member signing in on this phone must not see the previous one's lists. */
export function claim(username) {
  const s = load()
  if (s.owner && s.owner !== username && !s.queue.length) { save({ ...empty(), owner: username }); emit(); return }
  if (!s.owner) { s.owner = username; save(s) }
}

/** At logout: the student lists go; check-ins not yet uploaded stay so they aren't lost (they upload at the next login). */
export function clearForLogout() {
  const s = load()
  if (!s.queue.length) { try { localStorage.removeItem(KEY) } catch { /* ignore */ } }
  else save({ ...empty(), owner: s.owner, queue: s.queue })
  emit()
}

export async function download(driveId, username) {
  const r = await api.get(`/api/driveday/drives/${driveId}/roster`)
  const s = load()
  s.owner = username
  // check-ins still waiting to upload stay visible in the fresh list
  for (const q of s.queue) {
    const st = q.opportunityId === r.drive.id && r.students.find((x) => x.applicationId === q.applicationId)
    if (st && !st.checkedInAt) { st.checkedInAt = q.scannedAt; st.checkedInHere = true }
  }
  s.kits[driveId] = { ...r, savedAt: new Date().toISOString() }
  if (!save(s)) throw new Error('This phone has no room left to store the list')
  emit()
  cachePage()
  return s.kits[driveId]
}

/** Makes sure this page itself opens without internet (the service worker's cache, same name as in public/sw.js). */
function cachePage() {
  try {
    if (!('caches' in window)) return
    const urls = [...document.querySelectorAll('script[src], link[rel="stylesheet"], link[rel="modulepreload"]')]
      .map((e) => e.src || e.href).filter((u) => u && new URL(u).origin === location.origin)
    caches.open('placehub-v1').then((c) => c.addAll(['/', ...urls])).catch(() => {})
  } catch { /* not available */ }
}

export function removeKit(driveId) { const s = load(); delete s.kits[driveId]; save(s); emit() }

/** Reads a pass without the server: { applicationId, prn, expired } or null if it isn't a PlaceHub pass. */
export function readPass(token) {
  try {
    const part = token.trim().split('.')[1]
    const json = JSON.parse(decodeURIComponent(escape(atob(part.replace(/-/g, '+').replace(/_/g, '/')))))
    if (json.purpose !== 'checkin') return null
    return { applicationId: Number(json.sub), prn: json.username, expired: json.exp && json.exp * 1000 < Date.now() }
  } catch { return null }
}

function find(s, pred) {
  for (const k of Object.values(s.kits)) { const st = k.students.find(pred); if (st) return { kit: k, st } }
  return null
}

/**
 * Checks a student in on this phone. Returns a result shaped like the server's, plus { offline: true },
 * or throws an Error with the reason.
 */
export function checkInOffline({ token, driveId, prn }) {
  const s = state()
  let hit
  if (token) {
    const p = readPass(token)
    if (!p) throw new Error('This QR code is not a PlaceHub drive pass')
    if (p.expired) throw new Error('This QR pass has expired')
    hit = find(s, (x) => x.applicationId === p.applicationId)
    if (!hit) throw new Error(`${p.prn || 'This student'} is not on the downloaded lists. Download this drive's list, or check them in when back online.`)
  } else {
    const k = s.kits[driveId]
    if (!k) throw new Error('Download this drive’s list first')
    const st = k.students.find((x) => x.prn.toUpperCase() === String(prn).trim().toUpperCase())
    if (!st) throw new Error(`${String(prn).toUpperCase()} did not register for this drive (as of the downloaded list)`)
    hit = { kit: k, st }
  }
  const { kit, st } = hit
  const already = st.checkedInAt
  if (!already) {
    const now = new Date().toISOString()
    st.checkedInAt = now
    st.checkedInHere = true
    s.queue.push({ clientId: `${Date.now()}-${Math.random().toString(36).slice(2, 8)}`, opportunityId: kit.drive.id,
      token: token || null, prn: token ? null : st.prn, scannedAt: now, applicationId: st.applicationId, name: st.name, company: kit.drive.company })
    if (!save(s)) throw new Error('This phone has no room left to store check-ins')
    emit()
  }
  return {
    offline: true, alreadyCheckedIn: !!already, checkedInAt: st.checkedInAt, status: st.status, rejected: st.rejected,
    student: { name: st.name, prn: st.prn, department: st.department },
    drive: kit.drive, slot: st.slot || null,
  }
}

/** Keeps the downloaded list in step with check-ins made online. */
export function noteOnline(result) {
  const s = load()
  const k = s.kits[result?.drive?.id]
  const st = k?.students.find((x) => x.prn === result.student.prn)
  if (st && !st.checkedInAt) { st.checkedInAt = result.checkedInAt; save(s); emit() }
}

let syncing = null
/** Uploads queued check-ins. Network trouble keeps them queued; anything the server refuses is listed as a problem. */
export function sync() {
  if (syncing) return syncing
  syncing = (async () => {
    const s0 = load()
    if (!s0.queue.length) return { uploaded: 0 }
    const batch = s0.queue.slice(0, 200)
    const r = await api.post('/api/driveday/checkin/sync', { scans: batch.map(({ clientId, opportunityId, token, prn, scannedAt }) => ({ clientId, opportunityId, token, prn, scannedAt })) })
    const s = load()
    const done = new Set(r.results.map((x) => x.clientId))
    for (const x of r.results) {
      if (x.ok) continue
      const q = batch.find((b) => b.clientId === x.clientId)
      s.problems.unshift({ ...q, token: undefined, error: x.error, at: new Date().toISOString() })
      const k = s.kits[q?.opportunityId]
      const st = k?.students.find((y) => y.applicationId === q?.applicationId)
      if (st?.checkedInHere) { st.checkedInAt = null; st.checkedInHere = false }
    }
    s.problems = s.problems.slice(0, 50)
    s.queue = s.queue.filter((q) => !done.has(q.clientId))
    save(s)
    emit()
    return { uploaded: r.results.filter((x) => x.ok).length, refused: r.results.filter((x) => !x.ok).length, more: s.queue.length }
  })().finally(() => { syncing = null })
  return syncing
}

export function dismissProblems() { const s = load(); s.problems = []; save(s); emit() }

/** True for "couldn't reach the server" (no network, or the server/proxy down), not for a refusal. */
export const unreachable = (e) => e instanceof TypeError || [502, 503, 504].includes(e?.status) || (!e?.status && !navigator.onLine)
