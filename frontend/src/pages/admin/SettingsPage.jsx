import WeeklyReport from './WeeklyReport'
import { useEffect, useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import { Download, Check, X } from 'lucide-react'
import { api, downloadPrivate } from '../../lib/api'
import { useAuth } from '../../lib/auth'
import { useData, PageLoader, ErrorBox, PageHeader, Tabs, Field, useToast, Empty } from '../../components/ui'
import { fmtDateTime, fmtSize } from '../../lib/format'
import MailboxSettings from './MailboxSettings'
import StaffAccounts from './StaffAccounts'
import DataRequests from './DataRequests'
import EmailUsage from './EmailUsage'
import SystemHealth from './SystemHealth'

function General() {
  const { refreshMeta } = useAuth()
  const toast = useToast()
  const { data, loading, error, reload } = useData(() => api.get('/api/admin/settings'))
  const [s, setS] = useState(null)
  useEffect(() => { if (data) setS(data) }, [data])
  if (loading || !s) return <PageLoader />
  if (error) return <ErrorBox error={error} onRetry={reload} />
  const save = async () => { await api.put('/api/admin/settings', s); refreshMeta(); toast('Settings saved') }
  const logo = async (e) => {
    const f = e.target.files[0]; if (!f) return
    const fd = new FormData(); fd.append('file', f)
    try { const r = await api.post('/api/admin/settings/college-logo', fd); setS(r); refreshMeta(); toast('College logo updated') } catch (x) { toast(x.message, 'error') }
  }
  return (
    <div className="card max-w-2xl space-y-4 p-5">
      <Field label="College name"><input className="input" value={s.collegeName} onChange={(e) => setS({ ...s, collegeName: e.target.value })} /></Field>
      <Field label="Short name" hint="Shown in the sidebar and on posters when no logo is set"><input className="input" value={s.collegeShortName} onChange={(e) => setS({ ...s, collegeShortName: e.target.value })} /></Field>
      <Field label="College logo" hint="Used on every placement poster">
        <div className="flex items-center gap-3">
          {s.collegeLogoUrl ? <img src={s.collegeLogoUrl} alt="College logo" className="h-14 w-14 rounded-lg border border-line object-contain p-1" /> : <div className="flex h-14 w-14 items-center justify-center rounded-lg border border-dashed border-line text-xs text-ink-faint">None</div>}
          <input type="file" accept="image/png,image/jpeg,image/svg+xml,image/webp" className="input py-1.5" onChange={logo} />
        </div>
      </Field>
      <button className="btn-primary" onClick={save}>Save settings</button>
    </div>
  )
}

function Documents() {
  const toast = useToast()
  const { data, loading, error, reload } = useData(() => api.get('/api/admin/documents/pending'))
  if (loading) return <PageLoader />
  if (error) return <ErrorBox error={error} onRetry={reload} />
  const verify = async (id, status) => { await api.put(`/api/admin/documents/${id}/verify`, { status }); toast(status === 'VERIFIED' ? 'Marked verified' : 'Marked rejected'); reload() }
  if (!data.length) return <Empty title="No documents waiting">Marksheets and certificates students upload appear here for verification.</Empty>
  return (
    <div className="card table-wrap">
      <table className="tbl">
        <thead><tr><th>Student</th><th>Document</th><th>Uploaded</th><th /></tr></thead>
        <tbody>
          {data.map(({ document: d, studentName, prn, department }) => (
            <tr key={d.id}>
              <td><div className="font-semibold">{studentName}</div><div className="num text-xs text-ink-faint">{prn}, {department}</div></td>
              <td><div className="font-medium">{d.docType}</div><div className="text-xs text-ink-faint">{d.fileName}, {fmtSize(d.sizeBytes)}</div></td>
              <td className="num text-ink-soft">{fmtDateTime(d.uploadedAt)}</td>
              <td className="whitespace-nowrap text-right">
                <button className="btn-ghost py-1" onClick={() => downloadPrivate(`/api/admin/documents/${d.id}/download`, d.fileName)}><Download className="h-4 w-4" />Open</button>
                <button className="btn-ghost py-1 text-open" onClick={() => verify(d.id, 'VERIFIED')}><Check className="h-4 w-4" />Verify</button>
                <button className="btn-ghost py-1 text-due" onClick={() => verify(d.id, 'REJECTED')}><X className="h-4 w-4" />Reject</button>
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  )
}

function Audit() {
  const { data, loading, error, reload } = useData(() => api.get('/api/admin/audit'))
  if (loading) return <PageLoader />
  if (error) return <ErrorBox error={error} onRetry={reload} />
  return (
    <div className="card table-wrap">
      <table className="tbl">
        <thead><tr><th>When</th><th>Who</th><th>Action</th><th>Details</th></tr></thead>
        <tbody>{data.map((l) => <tr key={l.id}><td className="num whitespace-nowrap text-ink-soft">{fmtDateTime(l.at)}</td><td>{l.actor}</td><td className="whitespace-nowrap font-medium">{l.action.replace(/_/g, ' ').toLowerCase()}</td><td className="text-ink-soft">{l.details}</td></tr>)}</tbody>
      </table>
    </div>
  )
}

function Policy() {
  const toast = useToast()
  const { refreshMeta } = useAuth()
  const { data, loading, error, reload, setData } = useData(() => api.get('/api/admin/policy'))
  const [err, setErr] = useState(null)
  if (loading) return <PageLoader />
  if (error) return <ErrorBox error={error} onRetry={reload} />
  const p = data
  const num = (k) => (e) => setData({ ...p, [k]: e.target.value === '' ? '' : Number(e.target.value) })
  const flag = (k) => (e) => setData({ ...p, [k]: e.target.checked })
  const save = async (e) => {
    e.preventDefault(); setErr(null)
    try { setData(await api.put('/api/admin/policy', p)); refreshMeta(); toast('Placement policy saved') } catch (x) { setErr(x) }
  }
  const Check = ({ k, children }) => <label className="flex items-start gap-2 text-sm"><input type="checkbox" className="mt-0.5 accent-indigo-600" checked={!!p[k]} onChange={flag(k)} /><span>{children}</span></label>
  return (
    <form onSubmit={save} className="card max-w-3xl space-y-6 p-5">
      <Check k="enabled"><b>Use the placement policy.</b> After accepting an offer, a student can only apply for higher-tier jobs. Turn off to let everyone apply everywhere.</Check>
      <div className="grid gap-4 sm:grid-cols-3">
        <Field label="Dream from (LPA)" hint="Below this is Regular"><input className="input num" type="number" step="0.5" min="0" value={p.dreamMinLpa} onChange={num('dreamMinLpa')} /></Field>
        <Field label="Super Dream from (LPA)"><input className="input num" type="number" step="0.5" min="0" value={p.superDreamMinLpa} onChange={num('superDreamMinLpa')} /></Field>
        <Field label="Most offers a student can accept"><input className="input num" type="number" min="1" max="5" value={p.maxAcceptedOffers} onChange={num('maxAcceptedOffers')} /></Field>
      </div>
      <p className="-mt-3 text-xs text-ink-faint">A drive’s tier comes from its package. You can set a different tier on any drive (Edit → Basics → Policy tier).</p>
      <div className="space-y-3">
        <Check k="declinedCountsAsPlaced">A declined or unanswered offer counts the same as an accepted one (stops students collecting and declining offers).</Check>
        <Check k="internshipsExempt">Internships don’t count (only full-time, apprenticeship and internship + PPO).</Check>
      </div>
      <div className="grid gap-4 sm:grid-cols-3">
        <Field label="Days to answer an offer" hint="The deadline is 11:59 pm on the last day"><input className="input num" type="number" min="1" max="30" value={p.offerResponseDays} onChange={num('offerResponseDays')} /></Field>
        <Field label="Missed drives before debarment" hint="0 = never debar automatically"><input className="input num" type="number" min="0" max="10" value={p.noShowLimit} onChange={num('noShowLimit')} /></Field>
        <Field label="Automatic debarment lasts (days)"><input className="input num" type="number" min="1" max="365" value={p.noShowDebarDays} onChange={num('noShowDebarDays')} /></Field>
      </div>
      <div className="space-y-3 border-t border-line pt-5">
        <div className="grid gap-4 sm:grid-cols-3">
          <Field label="Minimum training attendance (%)" hint="0 = no minimum">
            <input className="input num" type="number" min="0" max="100" step="5" value={p.trainingMinPercent} onChange={num('trainingMinPercent')} />
          </Field>
        </div>
        <p className="-mt-2 text-xs text-ink-faint">Share of <b>compulsory</b> training sessions (Training page) a student must have attended to register for drives. It applies once a student’s first compulsory session has taken place. Students see their percentage and the requirement on their Training page and in each drive’s eligibility.</p>
        <Check k="trainingIncludesInternships">Apply the attendance minimum to internships too.</Check>
      </div>
      <ErrorBox error={err} />
      <button className="btn-primary">Save policy</button>
    </form>
  )
}

export default function SettingsPage() {
  const [params, setParams] = useSearchParams()
  const tab = params.get('tab') || 'general'
  return (
    <div>
      <PageHeader title="Settings" />
      <Tabs value={tab} onChange={(t) => setParams({ tab: t })} tabs={[{ value: 'general', label: 'College' }, { value: 'policy', label: 'Placement policy' }, { value: 'staff', label: 'Staff accounts' }, { value: 'privacy', label: 'Privacy requests' }, { value: 'inbox', label: 'College inbox' }, { value: 'email', label: 'Email sending' }, { value: 'weekly', label: 'Weekly HOD report' }, { value: 'health', label: 'System health' }, { value: 'documents', label: 'Document verification' }, { value: 'audit', label: 'Audit log' }]} />
      {tab === 'general' && <General />}
      {tab === 'policy' && <Policy />}
      {tab === 'staff' && <StaffAccounts />}
      {tab === 'privacy' && <DataRequests />}
      {tab === 'inbox' && <MailboxSettings />}
      {tab === 'email' && <EmailUsage />}
      {tab === 'weekly' && <WeeklyReport />}
      {tab === 'health' && <SystemHealth />}
      {tab === 'documents' && <Documents />}
      {tab === 'audit' && <Audit />}
    </div>
  )
}
