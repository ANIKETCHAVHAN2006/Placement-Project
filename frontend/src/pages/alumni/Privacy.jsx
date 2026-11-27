import { useState } from 'react'
import { Download, ShieldCheck, Trash2 } from 'lucide-react'
import { api, downloadPrivate } from '../../lib/api'
import { useData, PageLoader, ErrorBox, PageHeader, Pill, Field, useToast } from '../../components/ui'
import { fmtDateTime } from '../../lib/format'

export const PURPOSES = [
  ['Placement processing (required)', 'We use your ERP record (name, PRN, branch, marks, contact) and what you add (resume profile, documents, answers) to check eligibility, run drives and record results.'],
  ['Sharing with recruiters (only when you register)', 'When you register for a drive, that company sees your name, PRN, branch, marks, contact details, answers and the resume you chose.'],
  ['Placement statistics', 'Anonymous counts and packages are used for NIRF/NAAC reports and the public placement record. Your name is not shown there.'],
]

export default function Privacy() {
  const toast = useToast()
  const { data, loading, error, reload } = useData(() => api.get('/api/student/privacy'), [])
  const [reason, setReason] = useState('')
  if (loading) return <PageLoader />
  if (error) return <ErrorBox error={error} onRetry={reload} />
  const erase = async () => {
    if (!window.confirm('Ask the placement cell to erase your personal data? Your login will stop working once it is done.')) return
    try { await api.post('/api/student/privacy/erasure', { reason }); toast('Request sent to the placement cell'); reload() } catch (x) { toast(x.message, 'error') }
  }
  return (
    <div className="max-w-3xl space-y-5">
      <PageHeader title="My data and privacy" subtitle="Your rights under the Digital Personal Data Protection Act, 2023." />
      <section className="card space-y-3 p-5">
        <h2 className="h-section flex items-center gap-2"><ShieldCheck className="h-5 w-5 text-open" />What we use your data for</h2>
        <ul className="space-y-2 text-sm">{PURPOSES.map(([t, d]) => <li key={t}><b>{t}.</b> <span className="text-ink-soft">{d}</span></li>)}</ul>
        <p className="text-sm text-ink-soft">You accepted privacy notice version {data.version}{data.consentAt ? ` on ${fmtDateTime(data.consentAt)}` : ''}. Appearing on the public “Placed students” page: <b>{data.publicGallery ? 'yes' : 'no'}</b> (change it in My Placements). Alerts: change in Notifications.</p>
      </section>
      <section className="card space-y-3 p-5">
        <h2 className="h-section">Get a copy of your data</h2>
        <p className="text-sm text-ink-soft">One file with everything the portal holds about you: ERP details, resume profile, applications and answers, offers, placements, document list, notifications and help-desk queries.</p>
        <button className="btn-outline" onClick={() => downloadPrivate('/api/student/privacy/export', 'placehub-my-data.json')}><Download className="h-4 w-4" />Download my data</button>
      </section>
      <section className="card space-y-3 p-5">
        <h2 className="h-section">Erase my data</h2>
        <p className="text-sm text-ink-soft">The placement cell reviews erasure requests. Some records (for example offers made through the college) may have to be kept for audit; anything kept is stored without your name. Your documents, resume profile and contact details are deleted.</p>
        {data.requests.map((r) => <p key={r.id} className="text-sm">Request of {fmtDateTime(r.createdAt)}: <Pill tone={{ PENDING: 'soon', DONE: 'open', REJECTED: 'grey' }[r.status]}>{{ PENDING: 'Waiting', DONE: 'Done', REJECTED: 'Declined' }[r.status]}</Pill> {r.response && <span className="text-ink-soft">“{r.response}”</span>}</p>)}
        {!data.requests.some((r) => r.status === 'PENDING') && <>
          <Field label="Reason (optional)"><textarea className="input" value={reason} onChange={(e) => setReason(e.target.value)} /></Field>
          <button className="btn-danger" onClick={erase}><Trash2 className="h-4 w-4" />Request erasure</button>
        </>}
      </section>
    </div>
  )
}
