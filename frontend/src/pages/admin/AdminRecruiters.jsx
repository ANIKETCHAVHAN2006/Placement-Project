import { useState } from 'react'
import { AlertTriangle } from 'lucide-react'
import { api } from '../../lib/api'
import { useData, PageLoader, ErrorBox, PageHeader, Pill, Modal, Field, useToast, Tabs } from '../../components/ui'
import { fmtDate, fmtDateTime } from '../../lib/format'

const ST = { PENDING_EMAIL: ['grey', 'Email not verified'], PENDING_APPROVAL: ['soon', 'Waiting for approval'], APPROVED: ['open', 'Approved'], REJECTED: ['due', 'Rejected'], DISABLED: ['grey', 'Disabled'] }

const TABS = (data) => [{ value: 'pending', label: `Waiting (${data.filter((r) => ['PENDING_APPROVAL', 'PENDING_EMAIL'].includes(r.profile.status)).length})` }, { value: 'all', label: 'Approved and closed' }, { value: 'enquiries', label: 'Website enquiries' }]
const EST = { NEW: ['soon', 'New'], CONTACTED: ['indigo', 'Contacted'], CLOSED: ['grey', 'Closed'] }

function Enquiries() {
  const toast = useToast()
  const { data, loading, error, reload } = useData(() => api.get('/api/admin/enquiries'), [])
  if (loading) return <PageLoader />
  if (error) return <ErrorBox error={error} onRetry={reload} />
  const set = async (e, status) => { try { await api.post(`/api/admin/enquiries/${e.id}`, { status }); reload() } catch (x) { toast(x.message, 'error') } }
  return (
    <div className="mt-4 space-y-3">
      {data.length === 0 && <p className="text-sm text-ink-soft">No enquiries from the “Recruit from PCCOE” page yet.</p>}
      {data.map((e) => (
        <article key={e.id} className="card p-4 text-sm">
          <div className="flex flex-wrap items-start gap-2"><div className="flex-1"><div className="font-semibold">{e.companyName}</div>
            <div className="text-ink-soft">{e.contactName} · <a className="text-indigo-600" href={`mailto:${e.email}`}>{e.email}</a>{e.phone && ` · ${e.phone}`} · {fmtDateTime(e.createdAt)}</div></div>
            <Pill tone={EST[e.status][0]}>{EST[e.status][1]}</Pill></div>
          {(e.roles || e.hires) && <p className="mt-2"><b>Roles:</b> {e.roles || '—'} · <b>Hires:</b> {e.hires || '—'}</p>}
          {e.message && <p className="mt-1 whitespace-pre-wrap text-ink-soft">{e.message}</p>}
          <div className="mt-3 flex gap-2">{e.status !== 'CONTACTED' && <button className="btn-outline py-1 text-xs" onClick={() => set(e, 'CONTACTED')}>Mark contacted</button>}{e.status !== 'CLOSED' && <button className="btn-ghost py-1 text-xs" onClick={() => set(e, 'CLOSED')}>Close</button>}</div>
        </article>
      ))}
    </div>
  )
}

export default function AdminRecruiters() {
  const toast = useToast()
  const { data, loading, error, reload } = useData(() => api.get('/api/admin/recruiters'), [])
  const companies = useData(() => api.get('/api/companies'), [])
  const [tab, setTab] = useState('pending')
  const [dialog, setDialog] = useState(null)
  const [companyId, setCompanyId] = useState('')
  const [note, setNote] = useState('')
  const [err, setErr] = useState(null)
  if (loading) return <PageLoader />
  if (error) return <ErrorBox error={error} onRetry={reload} />
  if (tab === 'enquiries') return <div><PageHeader title="Recruiter accounts" subtitle="Company sign-ups and website enquiries." /><Tabs value={tab} onChange={setTab} tabs={TABS(data)} /><Enquiries /></div>
  const pending = data.filter((r) => ['PENDING_APPROVAL', 'PENDING_EMAIL'].includes(r.profile.status))
  const list = tab === 'pending' ? pending : data.filter((r) => !['PENDING_APPROVAL', 'PENDING_EMAIL'].includes(r.profile.status))
  const open = (kind, r) => { setDialog({ kind, r }); setCompanyId(r.profile.companyId ? String(r.profile.companyId) : ''); setNote(''); setErr(null) }
  const save = async () => {
    const { kind, r } = dialog
    setErr(null)
    try {
      if (kind === 'approve') await api.post(`/api/admin/recruiters/${r.profile.id}/approve`, { companyId: companyId ? Number(companyId) : null })
      else await api.post(`/api/admin/recruiters/${r.profile.id}/status`, { status: kind === 'reject' ? 'REJECTED' : 'DISABLED', note })
      toast(kind === 'approve' ? 'Approved. The recruiter was emailed.' : 'Saved'); setDialog(null); reload()
    } catch (x) { setErr(x) }
  }

  return (
    <div>
      <PageHeader title="Recruiter accounts" subtitle="Company HR contacts who signed up with a work email. Approve only people you can confirm work for the company." />
      <Tabs value={tab} onChange={setTab} tabs={TABS(data)} />
      <div className="card table-wrap mt-4">
        <table className="tbl">
          <thead><tr><th>Contact</th><th>Company</th><th>Status</th><th>Signed up</th><th /></tr></thead>
          <tbody>
            {list.length === 0 && <tr><td colSpan={5} className="py-8 text-center text-ink-soft">Nothing here.</td></tr>}
            {list.map((r) => {
              const p = r.profile
              return (
                <tr key={p.id}>
                  <td><div className="font-semibold">{p.contactName}</div><div className="text-xs text-ink-soft">{p.designation}</div><div className="text-xs text-ink-faint">{p.email} · {p.phone}</div></td>
                  <td><div className="font-medium">{r.company?.name || p.companyName}</div>{p.website && <div className="text-xs text-ink-faint">{p.website}</div>}
                    {p.domainMismatch && <div className="mt-1 inline-flex items-center gap-1 text-xs font-semibold text-soon"><AlertTriangle className="h-3.5 w-3.5" />Email domain differs from website</div>}</td>
                  <td><Pill tone={ST[p.status][0]}>{ST[p.status][1]}</Pill>{p.reviewNote && <div className="mt-1 text-xs text-ink-faint">{p.reviewNote}</div>}</td>
                  <td className="text-sm">{fmtDate(p.createdAt)}{r.lastLoginAt && <div className="text-xs text-ink-faint">Last login {fmtDateTime(r.lastLoginAt)}</div>}</td>
                  <td className="whitespace-nowrap text-right">
                    {p.status === 'PENDING_APPROVAL' && <><button className="btn-primary py-1 text-sm" onClick={() => open('approve', r)}>Approve</button> <button className="btn-ghost py-1 text-sm" onClick={() => open('reject', r)}>Reject</button></>}
                    {p.status === 'APPROVED' && <button className="btn-ghost py-1 text-sm text-due" onClick={() => open('disable', r)}>Disable</button>}
                    {['DISABLED', 'REJECTED'].includes(p.status) && <button className="btn-outline py-1 text-sm" onClick={() => open('approve', r)}>Re-enable</button>}
                  </td>
                </tr>
              )
            })}
          </tbody>
        </table>
      </div>
      <Modal open={!!dialog} onClose={() => setDialog(null)} title={dialog?.kind === 'approve' ? `Approve ${dialog.r.profile.contactName}` : dialog?.kind === 'reject' ? 'Reject sign-up' : 'Disable account'}
        footer={<><button className="btn-ghost" onClick={() => setDialog(null)}>Cancel</button><button className={dialog?.kind === 'approve' ? 'btn-primary' : 'btn-danger'} onClick={save}>{dialog?.kind === 'approve' ? 'Approve' : 'Confirm'}</button></>}>
        {dialog && (
          <div className="space-y-4 text-sm">
            {dialog.kind === 'approve' ? (
              <Field label="Link to company" hint={`They typed “${dialog.r.profile.companyName}”. Leave as new to create that company.`}>
                <select className="input" value={companyId} onChange={(e) => setCompanyId(e.target.value)}>
                  <option value="">Create “{dialog.r.profile.companyName}”</option>
                  {(companies.data || []).map(({ company: c }) => <option key={c.id} value={c.id}>{c.name}</option>)}
                </select>
              </Field>
            ) : <Field label="Note (kept in the audit log)"><textarea className="input" value={note} onChange={(e) => setNote(e.target.value)} /></Field>}
            {dialog.kind === 'approve' && <p className="text-ink-soft">They will see applicants’ names, contact details, marks, answers and resumes for this company’s drives only.</p>}
            <ErrorBox error={err} />
          </div>
        )}
      </Modal>
    </div>
  )
}
