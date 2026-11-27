import { useState } from 'react'
import { Megaphone } from 'lucide-react'
import { api } from '../../lib/api'
import { useAuth } from '../../lib/auth'
import { PageHeader, Field, ErrorBox, useToast } from '../../components/ui'
import { shortDept } from '../../lib/format'

export default function AdminNotifications() {
  const { meta } = useAuth()
  const toast = useToast()
  const [a, setA] = useState({ title: '', message: '', department: '', college: '', passoutYear: '' })
  const [busy, setBusy] = useState(false)
  const [err, setErr] = useState(null)
  const set = (k) => (e) => setA({ ...a, [k]: e.target.value })
  const send = async (e) => {
    e.preventDefault()
    setBusy(true); setErr(null)
    try {
      const r = await api.post('/api/admin/announcements', { ...a, passoutYear: a.passoutYear ? Number(a.passoutYear) : null })
      toast(`Sent to ${r.sent} students`); setA({ ...a, title: '', message: '' })
    } catch (x) { setErr(x) } finally { setBusy(false) }
  }
  return (
    <div>
      <PageHeader title="Announcements" subtitle="Send a placement cell announcement to students. Deadline reminders and status updates go out automatically." />
      <div className="grid gap-6 lg:grid-cols-[1fr_340px]">
        <form onSubmit={send} className="card space-y-4 p-5">
          <Field label="Title"><input className="input" value={a.title} onChange={set('title')} required placeholder="Pre-placement training on Saturday" /></Field>
          <Field label="Message"><textarea className="input min-h-[140px]" value={a.message} onChange={set('message')} required /></Field>
          <div className="grid gap-3 sm:grid-cols-3">
            <Field label="Department"><select className="input" value={a.department} onChange={set('department')}><option value="">All</option>{meta.departments.map((d) => <option key={d} value={d}>{shortDept(d)}</option>)}</select></Field>
            <Field label="College"><select className="input" value={a.college} onChange={set('college')}><option value="">All</option>{meta.colleges.map((c) => <option key={c}>{c}</option>)}</select></Field>
            <Field label="Pass-out year"><select className="input" value={a.passoutYear} onChange={set('passoutYear')}><option value="">All</option>{[2026, 2027, 2028].map((y) => <option key={y}>{y}</option>)}</select></Field>
          </div>
          <ErrorBox error={err} />
          <button className="btn-primary" disabled={busy}><Megaphone className="h-4 w-4" />{busy ? 'Sending…' : 'Send announcement'}</button>
        </form>
        <aside className="card self-start p-5 text-sm text-ink-soft">
          <h2 className="h-section mb-2 text-ink">Sent automatically</h2>
          <ul className="list-disc space-y-1.5 pl-5">
            <li>New drive or internship, to eligible students when you publish</li>
            <li>Deadline reminders 7 days, 3 days, 24 hours and 2 hours before closing, only to eligible students who haven’t registered</li>
            <li>Shortlisted, test, interview, selected and rejected updates when you change an application</li>
          </ul>
          <p className="mt-3">Email copies are sent when SMTP is configured on the server. Official WhatsApp notifications are planned for Phase 2.</p>
        </aside>
      </div>
    </div>
  )
}
