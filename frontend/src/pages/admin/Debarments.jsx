import { useState } from 'react'
import { Ban, Plus } from 'lucide-react'
import { api } from '../../lib/api'
import { useData, PageLoader, ErrorBox, PageHeader, Pill, Modal, Field, Empty, useToast } from '../../components/ui'
import { fmtDate } from '../../lib/format'

const active = (d) => !d.liftedAt && (!d.until || new Date(d.until) > new Date())

export default function Debarments() {
  const toast = useToast()
  const { data, loading, error, reload } = useData(() => api.get('/api/admin/debarments'), [])
  const [show, setShow] = useState('active')
  const [dialog, setDialog] = useState(null)
  const [form, setForm] = useState({})
  const [err, setErr] = useState(null)
  const [busy, setBusy] = useState(false)
  if (loading) return <PageLoader />
  if (error) return <ErrorBox error={error} onRetry={reload} />
  const list = data.filter((d) => (show === 'active' ? active(d) : !active(d)))

  const save = async () => {
    setBusy(true); setErr(null)
    try {
      if (dialog.kind === 'add') await api.post('/api/admin/debarments', { prn: form.prn, reason: form.reason, until: form.until ? `${form.until}T23:59:00` : null })
      else await api.post(`/api/admin/debarments/${dialog.d.id}/lift`, { reason: form.reason })
      toast(dialog.kind === 'add' ? 'Student debarred. They were notified.' : 'Debarment lifted'); setDialog(null); reload()
    } catch (x) { setErr(x) } finally { setBusy(false) }
  }

  return (
    <div>
      <PageHeader title="Debarred students" subtitle="Debarred students can’t register for any drive. Students who miss drives they registered for are added automatically (see Settings → Placement policy)."
        actions={<button className="btn-primary" onClick={() => { setDialog({ kind: 'add' }); setForm({ prn: '', reason: '', until: '' }); setErr(null) }}><Plus className="h-4 w-4" />Debar a student</button>} />
      <div className="mb-3 flex gap-2">
        {[['active', `Active (${data.filter(active).length})`], ['past', 'Ended or lifted']].map(([k, l]) => (
          <button key={k} className={`rounded-full border px-3 py-1 text-sm font-semibold ${show === k ? 'border-indigo-600 bg-indigo-50 text-indigo-700' : 'border-line text-ink-soft'}`} onClick={() => setShow(k)}>{l}</button>
        ))}
      </div>
      {list.length === 0 ? <Empty icon={Ban} title={show === 'active' ? 'No one is debarred' : 'Nothing here yet'} /> : (
        <div className="card table-wrap">
          <table className="tbl">
            <thead><tr><th>Student</th><th>Reason</th><th>Added</th><th>Until</th><th /></tr></thead>
            <tbody>
              {list.map((d) => (
                <tr key={d.id}>
                  <td><div className="font-semibold">{d.student.name}</div><div className="num text-xs text-ink-faint">{d.student.prn}, {d.student.department}</div></td>
                  <td className="max-w-[360px] text-sm">{d.reason}{d.liftReason && <div className="mt-1 text-xs text-ink-faint">Lifted by {d.liftedBy}: {d.liftReason}</div>}</td>
                  <td className="whitespace-nowrap text-sm">{fmtDate(d.createdAt)} <Pill tone={d.automatic ? 'soon' : 'grey'} className="ml-1">{d.automatic ? 'Automatic' : d.createdBy}</Pill></td>
                  <td className="whitespace-nowrap text-sm">{d.liftedAt ? `Lifted ${fmtDate(d.liftedAt)}` : d.until ? fmtDate(d.until) : 'Until lifted'}</td>
                  <td className="text-right">{active(d) && <button className="btn-outline py-1 text-sm" onClick={() => { setDialog({ kind: 'lift', d }); setForm({ reason: '' }); setErr(null) }}>Lift</button>}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      <Modal open={!!dialog} onClose={() => setDialog(null)} title={dialog?.kind === 'add' ? 'Debar a student' : `Lift debarment: ${dialog?.d?.student.name}`}
        footer={<><button className="btn-ghost" onClick={() => setDialog(null)}>Cancel</button><button className={dialog?.kind === 'add' ? 'btn-danger' : 'btn-primary'} disabled={busy} onClick={save}>{dialog?.kind === 'add' ? 'Debar' : 'Lift debarment'}</button></>}>
        <div className="space-y-4">
          {dialog?.kind === 'add' && <>
            <Field label="Student PRN"><input className="input num" value={form.prn} onChange={(e) => setForm({ ...form, prn: e.target.value })} placeholder="23CE1001" /></Field>
            <Field label="Until" hint="Leave empty to keep it until you lift it"><input className="input" type="date" value={form.until} onChange={(e) => setForm({ ...form, until: e.target.value })} /></Field>
          </>}
          <Field label={dialog?.kind === 'add' ? 'Reason (the student sees it)' : 'Why are you lifting it? (audit log)'}>
            <textarea className="input" value={form.reason} onChange={(e) => setForm({ ...form, reason: e.target.value })} />
          </Field>
          <ErrorBox error={err} />
        </div>
      </Modal>
    </div>
  )
}
