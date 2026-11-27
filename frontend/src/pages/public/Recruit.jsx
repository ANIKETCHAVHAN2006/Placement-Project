import { useState } from 'react'
import { Link } from 'react-router-dom'
import { CheckCircle2, Users, Building2, CalendarCheck, ShieldCheck } from 'lucide-react'
import { api } from '../../lib/api'
import { useData, ErrorBox, Field } from '../../components/ui'
import PublicLayout from '../../components/PublicLayout'

const WHY = [[Users, 'A large, verified talent pool', 'Engineering students across 9+ branches, with marks synced from the college ERP.'],
  [CalendarCheck, 'Drives handled for you', 'Registration forms, eligibility checks, shortlists, slot booking and QR check-in.'],
  [Building2, 'Your own recruiter portal', 'Post drives, see applicants, download resume books and upload results.'],
  [ShieldCheck, 'Clean data', 'Every account is verified; only eligible students can apply.']]

export default function Recruit() {
  const record = useData(() => api.get('/api/public/site/record'), [])
  const quotes = useData(() => api.get('/api/public/site/testimonials'), [])
  const [f, setF] = useState({ companyName: '', contactName: '', email: '', phone: '', roles: '', hires: '', message: '', website2: '' })
  const [sent, setSent] = useState(false)
  const [err, setErr] = useState(null)
  const [busy, setBusy] = useState(false)
  const set = (k) => (e) => setF({ ...f, [k]: e.target.value })
  const submit = async (e) => {
    e.preventDefault(); setErr(null); setBusy(true)
    try { await api.post('/api/public/site/enquiry', f); setSent(true) } catch (x) { setErr(x) } finally { setBusy(false) }
  }
  const s = record.data?.summary
  return (
    <PublicLayout>
      <section className="mx-auto grid max-w-6xl gap-10 px-4 py-10 sm:px-6 lg:grid-cols-[1.1fr_1fr]">
        <div>
          <h1 className="font-display text-[34px] font-extrabold leading-tight tracking-tight sm:text-[42px]">Recruit from PCCOE</h1>
          <p className="mt-3 text-lg text-ink-soft">Hire engineers from Pimpri Chinchwad College of Engineering. Tell us what you’re looking for, or create a recruiter account and submit a job notification form directly.</p>
          {s && <div className="mt-6 grid grid-cols-3 gap-3">
            {[[s.placementPercent != null ? `${s.placementPercent}%` : s.placed, 'placed'], [s.companies, 'recruiters'], [s.highestLpa ? `₹${s.highestLpa} LPA` : '—', 'highest']].map(([v, l]) => (
              <div key={l} className="card p-4 text-center"><div className="num font-display text-2xl font-extrabold">{v}</div><div className="text-xs text-ink-soft">{l}, batch {record.data.batch}</div></div>))}
          </div>}
          <ul className="mt-8 space-y-4">{WHY.map(([Icon, t, d]) => (
            <li key={t} className="flex gap-3"><Icon className="mt-0.5 h-5 w-5 shrink-0 text-indigo-600" /><div><div className="font-semibold">{t}</div><div className="text-sm text-ink-soft">{d}</div></div></li>
          ))}</ul>
          <div className="mt-8 flex flex-wrap gap-2"><Link to="/recruit/signup" className="btn-primary">Create a recruiter account</Link><Link to="/record" className="btn-outline">See placement record</Link></div>
        </div>
        <div className="card self-start p-6">
          {sent ? (
            <div className="space-y-3 text-center"><CheckCircle2 className="mx-auto h-10 w-10 text-open" /><h2 className="font-display text-xl font-bold">Thanks, we’ve got your message</h2>
              <p className="text-sm text-ink-soft">The Training & Placement cell will reply to {f.email} within two working days.</p></div>
          ) : (
            <form onSubmit={submit} className="space-y-3">
              <h2 className="font-display text-xl font-bold">Contact the placement cell</h2>
              <div className="grid gap-3 sm:grid-cols-2">
                <Field label="Company"><input className="input" value={f.companyName} onChange={set('companyName')} required /></Field>
                <Field label="Your name"><input className="input" value={f.contactName} onChange={set('contactName')} required autoComplete="name" /></Field>
                <Field label="Work email"><input className="input" type="email" value={f.email} onChange={set('email')} required autoComplete="email" /></Field>
                <Field label="Phone"><input className="input" type="tel" value={f.phone} onChange={set('phone')} autoComplete="tel" /></Field>
                <Field label="Roles"><input className="input" value={f.roles} onChange={set('roles')} placeholder="GET, Software Engineer…" /></Field>
                <Field label="Approx. hires"><input className="input" value={f.hires} onChange={set('hires')} placeholder="10-15" /></Field>
              </div>
              <Field label="Message"><textarea className="input min-h-[100px]" value={f.message} onChange={set('message')} placeholder="Preferred dates, branches, process…" /></Field>
              <div className="hidden" aria-hidden="true"><label>Leave empty<input tabIndex={-1} autoComplete="off" value={f.website2} onChange={set('website2')} /></label></div>
              <ErrorBox error={err} />
              <button className="btn-primary w-full" disabled={busy}>{busy ? 'Sending…' : 'Send'}</button>
            </form>
          )}
        </div>
      </section>
      {quotes.data?.length > 0 && (
        <section className="mx-auto max-w-6xl px-4 pb-12 sm:px-6">
          <h2 className="mb-4 font-display text-2xl font-bold">What recruiters say</h2>
          <div className="grid gap-4 md:grid-cols-3">{quotes.data.map((q, i) => (
            <figure key={i} className="card p-5"><blockquote className="text-ink">“{q.quote}”</blockquote>
              <figcaption className="mt-3 text-sm text-ink-soft">{q.role ? `${q.role}, ` : ''}<b className="text-ink">{q.company}</b></figcaption></figure>
          ))}</div>
        </section>
      )}
    </PublicLayout>
  )
}
