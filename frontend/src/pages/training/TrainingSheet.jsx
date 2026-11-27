import { useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { ArrowLeft, MonitorPlay, Pencil, Ban, UserPlus, X, Download } from 'lucide-react'
import { api } from '../../lib/api'
import { useData, PageLoader, ErrorBox, Pill, Modal, useToast } from '../../components/ui'
import { shortDept, fmtDateTime } from '../../lib/format'
import { exportXlsx } from '../../lib/exporters'
import { CATEGORY, when } from './StudentTraining'
import { SessionForm } from './StaffTraining'

const METHOD = { QR: 'QR', CODE: 'Code', STAFF: 'By staff' }

/** One session: projector QR, attendance list, mark or remove students by hand. */
export default function TrainingSheet() {
  const { id } = useParams()
  const toast = useToast()
  const { data, loading, error, reload } = useData(() => api.get(`/api/staff/training/${id}`), [id])
  const [prn, setPrn] = useState('')
  const [edit, setEdit] = useState(false)
  const [cancel, setCancel] = useState(false)
  const [filter, setFilter] = useState('all')
  if (loading) return <PageLoader />
  if (error) return <ErrorBox error={error} onRetry={reload} />
  const s = data.session
  const present = data.students.filter((r) => r.present).length
  const rows = data.students.filter((r) => filter === 'all' || (filter === 'present') === r.present)
  const mark = async (e) => {
    e.preventDefault()
    try {
      const r = await api.post(`/api/staff/training/${id}/mark`, { prn: prn.trim() })
      toast(r.added ? `${r.name} marked present${r.appliesToStudent ? '' : ' (not in this session’s branch/batch)'}` : `${r.name} was already present`); setPrn(''); reload()
    } catch (x) { toast(x.message, 'error') }
  }
  const remove = async (r) => { try { await api.del(`/api/staff/training/${id}/mark/${r.studentId}`); toast(`${r.name} removed`); reload() } catch (x) { toast(x.message, 'error') } }
  const doCancel = async () => { try { await api.post(`/api/staff/training/${id}/cancel`); setCancel(false); toast('Session cancelled; students notified'); reload() } catch (x) { toast(x.message, 'error') } }
  const exportRows = () => exportXlsx(`attendance-${s.title}`.replace(/[^\w-]+/g, '-').slice(0, 60), data.students,
    [['prn', 'PRN'], ['name', 'Name'], ['department', 'Branch'], ['present', 'Present'], ['method', 'How'], ['markedAt', 'Time']].map(([key, label]) => ({ key, label, value: key === 'present' ? (r) => (r.present ? 'Yes' : 'No') : key === 'method' ? (r) => METHOD[r.method] || '' : undefined })))
  return (
    <div className="space-y-5">
      <Link to="/staff/training" className="inline-flex items-center gap-1 text-sm text-ink-soft hover:text-ink"><ArrowLeft className="h-4 w-4" />Training</Link>
      <div className="flex flex-wrap items-start gap-4">
        <div className="min-w-0 flex-1">
          <h1 className="font-display text-2xl font-bold">{s.title}</h1>
          <p className="mt-1 text-sm text-ink-soft">{when(s)}{s.venue && ` · ${s.venue}`}{s.trainer && ` · ${s.trainer}`}</p>
          <div className="mt-2 flex flex-wrap gap-1.5"><Pill tone="indigo">{CATEGORY[s.category]}</Pill><Pill tone="grey">{s.departments.length ? s.departments.map(shortDept).join(', ') : 'All branches'}{s.passoutYear ? ` · ${s.passoutYear}` : ''}</Pill>
            {s.mandatory ? <Pill tone="grey">Compulsory</Pill> : <Pill tone="grey">Optional</Pill>}{data.state === 'CANCELLED' && <Pill tone="due">Cancelled</Pill>}</div>
        </div>
        <div className="flex flex-wrap gap-2">
          {data.state === 'OPEN' && <Link to={`/staff/training/${id}/screen`} target="_blank" className="btn-primary"><MonitorPlay className="h-4 w-4" />Show QR on screen</Link>}
          {data.state === 'UPCOMING' && <span className="self-center text-sm text-ink-faint">The QR code is available from 15 minutes before the start.</span>}
          {data.state !== 'CANCELLED' && <button className="btn-outline" onClick={() => setEdit(true)}><Pencil className="h-4 w-4" />Edit</button>}
          {data.state === 'UPCOMING' && <button className="btn-outline text-red-700" onClick={() => setCancel(true)}><Ban className="h-4 w-4" />Cancel</button>}
        </div>
      </div>

      <section className="card">
        <div className="flex flex-wrap items-center gap-3 border-b border-line p-4">
          <div className="mr-auto"><b className="num text-2xl">{present}</b> <span className="text-ink-soft">of {data.students.length} present</span></div>
          <div className="flex rounded-lg border border-line text-sm">{[['all', 'All'], ['present', 'Present'], ['absent', 'Absent']].map(([v, l]) => (
            <button key={v} onClick={() => setFilter(v)} className={`px-3 py-1.5 ${filter === v ? 'bg-indigo-50 font-semibold text-indigo-700' : 'text-ink-soft'}`}>{l}</button>))}</div>
          {data.state !== 'CANCELLED' && data.state !== 'UPCOMING' && (
            <form onSubmit={mark} className="flex gap-2">
              <input className="input w-36 py-1.5" placeholder="PRN" value={prn} onChange={(e) => setPrn(e.target.value)} aria-label="PRN to mark present" />
              <button className="btn-outline py-1.5" disabled={!prn.trim()}><UserPlus className="h-4 w-4" />Mark present</button>
            </form>
          )}
          <button className="btn-outline py-1.5" onClick={exportRows}><Download className="h-4 w-4" />Excel</button>
        </div>
        <div className="max-h-[60vh] overflow-auto">
          <table className="w-full text-sm">
            <thead className="sticky top-0 bg-white text-left text-xs text-ink-faint"><tr><th className="px-4 py-2">Student</th><th className="px-4 py-2">Branch</th><th className="px-4 py-2">Status</th><th className="px-4 py-2" /></tr></thead>
            <tbody>{rows.map((r) => (
              <tr key={r.studentId} className="border-t border-line">
                <td className="px-4 py-2"><b>{r.name}</b> <span className="text-ink-faint">{r.prn}</span></td>
                <td className="px-4 py-2">{shortDept(r.department)}</td>
                <td className="px-4 py-2">{r.present ? <span className="text-emerald-700">Present <span className="text-xs text-ink-faint">· {METHOD[r.method]} · {fmtDateTime(r.markedAt)}</span></span> : <span className="text-ink-faint">Absent</span>}</td>
                <td className="px-4 py-2 text-right">{r.present && <button className="text-ink-faint hover:text-red-600" title="Remove" aria-label={`Remove ${r.name}`} onClick={() => remove(r)}><X className="h-4 w-4" /></button>}</td>
              </tr>
            ))}</tbody>
          </table>
        </div>
      </section>
      {edit && <SessionForm open initial={s} onClose={() => setEdit(false)} onSaved={() => { setEdit(false); reload() }} />}
      <Modal open={cancel} onClose={() => setCancel(false)} title="Cancel this session?"
        footer={<><button className="btn-outline" onClick={() => setCancel(false)}>Keep it</button><button className="btn-primary bg-red-600 hover:bg-red-700" onClick={doCancel}>Cancel session</button></>}>
        <p className="text-sm">Students it was for are notified. A cancelled session doesn’t count towards anyone’s attendance.</p>
      </Modal>
    </div>
  )
}
