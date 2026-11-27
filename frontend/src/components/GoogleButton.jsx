import { useEffect, useRef, useState } from 'react'
import { useAuth } from '../lib/auth'

let gisPromise = null
function loadGis() {
  if (window.google?.accounts?.id) return Promise.resolve()
  if (!gisPromise) {
    gisPromise = new Promise((resolve, reject) => {
      const s = document.createElement('script')
      s.src = 'https://accounts.google.com/gsi/client'
      s.async = true
      s.onload = resolve
      s.onerror = () => { gisPromise = null; reject(new Error('Could not load Google sign-in')) }
      document.head.appendChild(s)
    })
  }
  return gisPromise
}

/**
 * Official "Sign in with Google" button, limited to the college Google Workspace domain.
 * onCredential receives the ID token, which the server verifies (signature, audience, domain).
 * Renders nothing when the server has no Google client ID configured.
 */
export default function GoogleButton({ onCredential, text = 'signin_with', width = 320 }) {
  const { meta } = useAuth()
  const ref = useRef(null)
  const cb = useRef(onCredential)
  const [failed, setFailed] = useState(false)
  cb.current = onCredential
  const clientId = meta.googleClientId
  const domain = meta.emailDomains?.[0]

  useEffect(() => {
    if (!clientId) return
    let alive = true
    loadGis().then(() => {
      if (!alive || !ref.current) return
      window.google.accounts.id.initialize({
        client_id: clientId,
        callback: (r) => cb.current(r.credential),
        hd: domain, // asks Google to show college accounts only; the server enforces it
        ux_mode: 'popup',
        use_fedcm_for_prompt: true,
      })
      window.google.accounts.id.renderButton(ref.current, { theme: 'outline', size: 'large', shape: 'pill', text, width })
    }).catch(() => setFailed(true))
    return () => { alive = false }
  }, [clientId, domain, text, width])

  if (!clientId) return null
  if (failed) return <p className="text-center text-xs text-ink-faint">Google sign-in could not load. Check your connection.</p>
  return <div ref={ref} className="flex justify-center" />
}
