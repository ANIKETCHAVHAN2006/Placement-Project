// Installable app + push notification helpers.
import { api } from './api'

let deferredInstall = null
const listeners = new Set()
const emit = () => listeners.forEach((fn) => fn())

export function initPwa() {
  if ('serviceWorker' in navigator && (location.protocol === 'https:' || location.hostname === 'localhost')) {
    window.addEventListener('load', () => navigator.serviceWorker.register('/sw.js').catch(() => {}))
  }
  window.addEventListener('beforeinstallprompt', (e) => { e.preventDefault(); deferredInstall = e; emit() })
  window.addEventListener('appinstalled', () => { deferredInstall = null; emit() })
}

export const onPwaChange = (fn) => { listeners.add(fn); return () => listeners.delete(fn) }
export const isInstalled = () => window.matchMedia?.('(display-mode: standalone)').matches || window.navigator.standalone === true
export const isIos = () => /iPhone|iPad|iPod/.test(navigator.userAgent)
export const canInstall = () => !!deferredInstall
export async function install() {
  if (!deferredInstall) return false
  deferredInstall.prompt()
  const { outcome } = await deferredInstall.userChoice
  deferredInstall = null; emit()
  return outcome === 'accepted'
}

export const pushSupported = () => 'serviceWorker' in navigator && 'PushManager' in window && 'Notification' in window

function keyBytes(b64) {
  const s = (b64 + '='.repeat((4 - (b64.length % 4)) % 4)).replace(/-/g, '+').replace(/_/g, '/')
  return Uint8Array.from(atob(s), (c) => c.charCodeAt(0))
}

export async function currentSubscription() {
  if (!pushSupported()) return null
  const reg = await navigator.serviceWorker.getRegistration('/')
  return reg ? reg.pushManager.getSubscription() : null
}

/** Asks permission, subscribes this browser and registers it with the server. */
export async function enablePush(publicKey) {
  if (!pushSupported()) throw new Error(isIos() ? 'On iPhone, first add PlaceHub to your Home Screen (Share → Add to Home Screen), then turn on notifications from the app.' : 'This browser does not support push notifications.')
  if (!publicKey) throw new Error('Push notifications are turned off on the server.')
  const perm = await Notification.requestPermission()
  if (perm !== 'granted') throw new Error('Notifications are blocked. Allow them in your browser’s site settings and try again.')
  const reg = await navigator.serviceWorker.register('/sw.js')
  await navigator.serviceWorker.ready
  let sub = await reg.pushManager.getSubscription()
  if (!sub) sub = await reg.pushManager.subscribe({ userVisibleOnly: true, applicationServerKey: keyBytes(publicKey) })
  const j = sub.toJSON()
  return api.post('/api/student/push/subscribe', { endpoint: j.endpoint, keys: j.keys })
}

export async function disablePush() {
  const sub = await currentSubscription()
  if (!sub) return null
  const endpoint = sub.endpoint
  await sub.unsubscribe()
  return api.post('/api/student/push/unsubscribe', { endpoint })
}
