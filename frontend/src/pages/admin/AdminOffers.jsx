import { useRef, useState } from 'react'
import { Upload, FileText, CalendarClock, CheckCircle2, XCircle, Undo2 } from 'lucide-react'
import { api, downloadPrivate } from '../../lib/api'
import { useData, PageLoader, ErrorBox, PageHeader, Pill, Stat, Modal, Field, useToast } from '../../components/ui'
import { fmtLpa, fmtStipend, fmtDate, fmtDateTime, TIER_LABEL, TIER_TONE, OFFER_STATUS, OFFER_TONE } from '../../lib/format'
import { exportXlsx } from '../../lib/exporters'

const STAFF_STATUS = { ...OFFER_STATUS, PENDING: 'Waiting for student' }

export default function AdminOffers() {
  const toast = useToast()
  const { data, loading, error, reload } = useData(() => api.get('/api/admin/offers'), [])
  const [filter, setFilter] = useState('')
  const [q, setQ] = useState('')
  const [dialog, setDialog] = useState(null)
  const [form, setForm] = useState({})
  const [err, setErr] = useState(null)
  const [busy, setBusy] = useState(false)
  const fileRef = useRef(null)
  const [uploadFor, setUploadFor] = useState(null)
  if (loading) return <PageLoader />
  if (error) return <ErrorBox error={error} onRetry={reload} />

  const count = (s) => data.filter((o) => o.status === s).length
  const list = data.filter((o) => (!filter || o.status === filter) && (!q || `${o.student.name} ${o.student.prn} ${o.companyName}`.toLowerCase().includes(q.toLowerCase())))
  const open = (kind, o) => { setDialog({ kind, o }); setErr(null); setForm(kind === 'deadline' ? { respondBy: o.respondBy?.slice(0, 16) } : { note: '' }) }
  const run = async () => {
    const { kind, o } = dialog
    setBusy(true); setErr(null)
    try {
      if (kind === 'deadline') await api.put(`/api/admin/offers/${o.id}`, { respondBy: `${form.respondBy}:00` })
      else if (kind === 'revoke') await api.post(`/api/admin/offers/${o.id}/revoke`, { reason: form.note })
      else await api.post(`/api/admin/offers/${o.id}/respond`, { accept: kind === 'accept', note: form.note })
      toast('Saved'); setDialog(null); reload()
    } catch (x) { setErr(x) } finally { setBusy(false) }
  }
  const upload = async (e) => {
    const f = e.target.files[0]; e.target.value = ''
    if (!f || !uploadFor) return
    const fd = new FormData(); fd.append('file', f)
    try { await api.post(`/api/admin/offers/${uploadFor.id}/letter`, fd); toast('Offer letter uploaded. The student was notified.'); reload() } catch (x) { toast(x.message, 'error') }
  }
  const titles = { deadline: 'Change the answer deadline', accept: 'Record acceptance for the student', decline: 'Record decline for the student', revoke: 'Withdraw this offer' }
  const cols = [{ key: 'p', label: 'PRN', value: (o) => o.student.prn }, { key: 'n', label: 'Name', value: (o) => o.student.name }, { key: 'd', label: 'Department', value: (o) => o.student.department },
    { key: 'c', label: 'Company', value: (o) => o.companyName }, { key: 'r', label: 'Role', value: (o) => o.role }, { key: 'k', label: 'Package (LPA)', value: (o) => o.packageLpa },
    { key: 't', label: 'Tier', value: (o) => TIER_LABEL[o.tier] }, { key: 's', label: 'Status', value: (o) => STAFF_STATUS[o.status] }, { key: 'b', label: 'Answer by', value: (o) => fmtDateTime(o.respondBy) },
    { key: 'a', label: 'Answered', value: (o) => (o.respondedAt ? fmtDate(o.respondedAt) : '') }, { key: 'x', label: 'Note', value: (o) => o.responseNote || '' }]

  return (
    <div>
      <PageHeader title="Offers" subtitle="Offers are created when you mark a student Selected. Only accepted offers count as placements." />
      <div className="mb-5 grid grid-cols-2 gap-3 md:grid-cols-4">
        <Stat label="Waiting for students" value={count('PENDING')} tone="soon" />
        <Stat label="Accepted" value={count('ACCEPTED')} tone="open" />
        <Stat label="Declined" value={count('DECLINED')} />
        <Stat label="Expired" value={count('EXPIRED')} tone="due" />
      </div>
      <div className="mb-3 flex flex-wrap gap-2">
        <input className="input w-auto min-w-[220px]" placeholder="Search student, PRN or company" value={q} onChange={(e) => setQ(e.target.value)} aria-label="Search" />
        <select className="input w-auto" value={filter} onChange={(e) => setFilter(e.target.value)} aria-label="Filter by status">
          <option value="">All offers</option>{Object.keys(STAFF_STATUS).map((s) => <option key={s} value={s}>{STAFF_STATUS[s]} ({count(s)})</option>)}
        </select>
        <button className="btn-outline ml-auto" onClick={() => exportXlsx('offers', list, cols)}>Excel</button>
      </div>
      <input ref={fileRef} type="file" accept="application/pdf,image/png,image/jpeg" className="hidden" onChange={upload} />
      <div className="card table-wrap">
        <table className="tbl">
          <thead><tr><th>Student</th><th>Offer</th><th>Tier</th><th>Status</th><th>Answer by / answered</th><th>Letter</th><th /></tr></thead>
          <tbody>
            {list.length === 0 && <tr><td colSpan={7} className="py-8 text-center text-ink-soft">No offers.</td></tr>}
            {list.map((o) => (
              <tr key={o.id}>
                <td><div className="font-semibold">{o.student.name}</div><div className="num text-xs text-ink-faint">{o.student.prn}, {o.student.department}</div></td>
                <td><div className="font-medium">{o.companyName}</div><div className="text-xs text-ink-soft">{o.role}, {o.packageLpa != null ? fmtLpa(o.packageLpa) : fmtStipend(o.stipendPerMonth)}</div></td>
                <td><Pill tone={TIER_TONE[o.tier]}>{TIER_LABEL[o.tier]}</Pill></td>
                <td><Pill tone={OFFER_TONE[o.status]}>{STAFF_STATUS[o.status]}</Pill>{o.responseNote && <div className="mt-1 max-w-[220px] truncate text-xs text-ink-faint" title={o.responseNote}>{o.responseNote}</div>}</td>
                <td className="num whitespace-nowrap text-sm">{o.status === 'PENDING' ? fmtDateTime(o.respondBy) : o.respondedAt ? fmtDate(o.respondedAt) : '—'}</td>
                <td>
                  {o.hasLetter && <button className="mr-2 inline-flex items-center gap-1 text-xs font-semibold text-indigo-600" onClick={() => downloadPrivate(`/api/admin/offers/${o.id}/letter`, o.letterFileName)}><FileText className="h-3.5 w-3.5" />View</button>}
                  <button className="inline-flex items-center gap-1 text-xs font-semibold text-ink-soft hover:text-ink" onClick={() => { setUploadFor(o); fileRef.current.click() }}><Upload className="h-3.5 w-3.5" />{o.hasLetter ? 'Replace' : 'Upload'}</button>
                </td>
                <td className="whitespace-nowrap text-right">
                  {o.status === 'PENDING' && <>
                    <button className="btn-ghost p-2" title="Change deadline" aria-label="Change deadline" onClick={() => open('deadline', o)}><CalendarClock className="h-4 w-4" /></button>
                    <button className="btn-ghost p-2 text-open" title="Record acceptance" aria-label="Record acceptance" onClick={() => open('accept', o)}><CheckCircle2 className="h-4 w-4" /></button>
                    <button className="btn-ghost p-2" title="Record decline" aria-label="Record decline" onClick={() => open('decline', o)}><XCircle className="h-4 w-4" /></button>
                  </>}
                  {o.status !== 'REVOKED' && <button className="btn-ghost p-2 text-due" title="Withdraw offer" aria-label="Withdraw offer" onClick={() => open('revoke', o)}><Undo2 className="h-4 w-4" /></button>}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      <Modal open={!!dialog} onClose={() => setDialog(null)} title={dialog ? titles[dialog.kind] : ''}
        footer={<><button className="btn-ghost" onClick={() => setDialog(null)}>Cancel</button><button className={dialog?.kind === 'revoke' ? 'btn-danger' : 'btn-primary'} disabled={busy} onClick={run}>Save</button></>}>
        {dialog && (
          <div className="space-y-3 text-sm">
            <p><b>{dialog.o.student.name}</b> ({dialog.o.student.prn}): {dialog.o.companyName}, {dialog.o.role}</p>
            {dialog.kind === 'deadline'
              ? <Field label="Student must answer by"><input className="input" type="datetime-local" value={form.respondBy || ''} onChange={(e) => setForm({ respondBy: e.target.value })} /></Field>
              : <Field label={dialog.kind === 'revoke' ? 'Reason (the student sees it)' : 'How did the student answer? (kept in the audit log)'}>
                  <textarea className="input" value={form.note} onChange={(e) => setForm({ note: e.target.value })} placeholder={dialog.kind === 'revoke' ? 'Company withdrew the role' : 'Signed acceptance form submitted at the T&P office'} />
                </Field>}
            {dialog.kind === 'revoke' && dialog.o.status === 'ACCEPTED' && <p className="text-due">The student’s placement record for this offer will be removed.</p>}
            <ErrorBox error={err} />
          </div>
        )}
      </Modal>
    </div>
  )
}
