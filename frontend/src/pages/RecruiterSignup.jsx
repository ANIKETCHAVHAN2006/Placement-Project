import { useState } from 'react'
import { Link } from 'react-router-dom'
import { Building2, MailCheck, Clock } from 'lucide-react'
import { api } from '../lib/api'
import { ErrorBox, Field } from '../components/ui'

export default function RecruiterSignup() {
  const [f, setF] = useState({ companyName: '', website: '', contactName: '', designation: '', email: '', phone: '', password: '', confirm: '' })
  const [step, setStep] = useState('form')
  const [devCode, setDevCode] = useState(null)
  const [code, setCode] = useState('')
  const [err, setErr] = useState(null)
  const [busy, setBusy] = useState(false)
  const set = (k) => (e) => setF({ ...f, [k]: e.target.value })

  const signup = async (e) => {
    e.preventDefault(); setErr(null)
    if (f.password !== f.confirm) return setErr(new Error('The passwords don’t match'))
    setBusy(true)
    try { const { confirm, ...body } = f; const r = await api.post('/api/public/recruiters/signup', body); setDevCode(r.devCode || null); setStep('code') }
    catch (x) { setErr(x) } finally { setBusy(false) }
  }
  const verify = async (e) => {
    e.preventDefault(); setErr(null); setBusy(true)
    try { await api.post('/api/public/recruiters/verify', { email: f.email, code }); setStep('done') } catch (x) { setErr(x) } finally { setBusy(false) }
  }
  const resend = async () => {
    setErr(null)
    try { const r = await api.post('/api/public/recruiters/resend', { email: f.email }); setDevCode(r.devCode || null) } catch (x) { setErr(x) }
  }

  return (
    <div className="flex min-h-screen items-center justify-center bg-paper px-4 py-10">
      <div className="w-full max-w-[560px]">
        <Link to="/" className="mb-6 flex items-center gap-2.5">
          <img src="/favicon.svg" alt="" className="h-9 w-9" /><span className="font-display text-xl font-bold">PlaceHub</span>
          <img src="/college-logo.png" alt="PCCOE logo" className="ml-auto h-10 w-10 object-contain" />
        </Link>
        <div className="card p-6">
          {step === 'form' && (
            <form onSubmit={signup} className="space-y-4">
              <Building2 className="h-6 w-6 text-indigo-600" />
              <h1 className="font-display text-2xl font-bold">Recruit from PCCOE</h1>
              <p className="text-sm text-ink-soft">Create a company account to post drives, see applicants and share results. Use your company email; the placement cell approves every account.</p>
              <div className="grid gap-4 sm:grid-cols-2">
                <Field label="Company name"><input className="input" value={f.companyName} onChange={set('companyName')} required /></Field>
                <Field label="Company website"><input className="input" value={f.website} onChange={set('website')} placeholder="https://" /></Field>
                <Field label="Your name"><input className="input" value={f.contactName} onChange={set('contactName')} required autoComplete="name" /></Field>
                <Field label="Designation"><input className="input" value={f.designation} onChange={set('designation')} placeholder="Campus Hiring Lead" /></Field>
                <Field label="Work email" hint="Not Gmail, Yahoo or Outlook"><input className="input" type="email" value={f.email} onChange={set('email')} required autoComplete="email" /></Field>
                <Field label="Phone"><input className="input" type="tel" value={f.phone} onChange={set('phone')} autoComplete="tel" /></Field>
                <Field label="Password" hint="10+ characters, letters and numbers"><input className="input" type="password" value={f.password} onChange={set('password')} required minLength={10} autoComplete="new-password" /></Field>
                <Field label="Confirm password"><input className="input" type="password" value={f.confirm} onChange={set('confirm')} required autoComplete="new-password" /></Field>
              </div>
              <ErrorBox error={err} />
              <button className="btn-primary w-full py-2.5" disabled={busy}>{busy ? 'Creating…' : 'Create account'}</button>
              <p className="text-center text-sm text-ink-soft">Already approved? <Link to="/login?as=company" className="font-semibold text-indigo-600">Log in</Link></p>
            </form>
          )}
          {step === 'code' && (
            <form onSubmit={verify} className="space-y-4">
              <MailCheck className="h-6 w-6 text-indigo-600" />
              <h1 className="font-display text-2xl font-bold">Check your email</h1>
              <p className="text-sm text-ink-soft">We sent a 6-digit code to <b className="text-ink">{f.email}</b>. It’s valid for 15 minutes.</p>
              {devCode && <p className="rounded-lg border border-dashed border-soon/50 bg-soon-bg px-3 py-2 text-[13px] text-soon">Development mode (no mail server): your code is <b className="num tracking-widest">{devCode}</b></p>}
              <Field label="6-digit code"><input className="input num text-center text-xl tracking-[0.5em]" inputMode="numeric" maxLength={6} value={code} onChange={(e) => setCode(e.target.value.replace(/\D/g, ''))} required autoFocus /></Field>
              <ErrorBox error={err} />
              <button className="btn-primary w-full py-2.5" disabled={busy || code.length !== 6}>Verify email</button>
              <button type="button" className="w-full text-sm font-semibold text-indigo-600" onClick={resend}>Send a new code</button>
            </form>
          )}
          {step === 'done' && (
            <div className="space-y-3">
              <Clock className="h-6 w-6 text-indigo-600" />
              <h1 className="font-display text-2xl font-bold">Waiting for approval</h1>
              <p className="text-sm text-ink-soft">Your email is verified. The PCCOE Training & Placement cell will review your account, usually within one working day. You’ll get an email at <b className="text-ink">{f.email}</b> when you can log in.</p>
              <p className="text-sm text-ink-soft">At your first login you’ll set up an authenticator app, because company accounts can see student details.</p>
              <Link to="/" className="btn-outline w-full">Back to home</Link>
            </div>
          )}
        </div>
      </div>
    </div>
  )
}
