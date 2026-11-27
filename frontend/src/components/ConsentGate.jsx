import { useState } from 'react'
import { ShieldCheck } from 'lucide-react'
import { api } from '../lib/api'
import { useAuth } from '../lib/auth'
import { ErrorBox } from './ui'
import { PURPOSES } from '../pages/alumni/Privacy'

/** DPDP privacy notice shown once (and again when the notice changes) before a student uses the portal. */
export default function ConsentGate({ children }) {
  const { user, setUser, logout } = useAuth()
  const [gallery, setGallery] = useState(!!user?.student?.publicGalleryConsent)
  const [err, setErr] = useState(null)
  if (!user || user.role !== 'STUDENT' || user.privacyNoticeAccepted !== false) return children
  const accept = async () => {
    try { await api.post('/api/student/privacy/consent', { publicGallery: gallery }); setUser({ ...user, privacyNoticeAccepted: true }) } catch (x) { setErr(x) }
  }
  return (
    <div className="flex min-h-screen items-center justify-center bg-paper px-4 py-10">
      <div className="card w-full max-w-xl space-y-4 p-6">
        <ShieldCheck className="h-7 w-7 text-indigo-600" />
        <h1 className="font-display text-2xl font-bold">How your data is used</h1>
        <p className="text-sm text-ink-soft">Before you continue, please read how the placement portal uses your personal data (Digital Personal Data Protection Act, 2023).</p>
        <ul className="space-y-2 text-sm">{PURPOSES.map(([t, d]) => <li key={t}><b>{t}.</b> <span className="text-ink-soft">{d}</span></li>)}</ul>
        <p className="text-sm text-ink-soft">You can download your data or ask for it to be erased at any time from <b>My data &amp; privacy</b>.</p>
        <label className="flex items-start gap-2 rounded-xl bg-paper p-3 text-sm"><input type="checkbox" className="mt-0.5 accent-indigo-600" checked={gallery} onChange={(e) => setGallery(e.target.checked)} />
          <span><b>Optional:</b> if I’m placed, show my name, branch and company on the college website’s “Placed students” page.</span></label>
        <ErrorBox error={err} />
        <div className="flex flex-wrap gap-2"><button className="btn-primary flex-1" onClick={accept}>I agree, continue</button><button className="btn-ghost" onClick={logout}>Log out</button></div>
      </div>
    </div>
  )
}
