import { useState } from 'react'
import { api } from '../../lib/api'
import { useData, PageLoader, ErrorBox, PageHeader, CompanyLogo, DisplayStatus, AppStatus, Modal, useToast, Pill } from '../../components/ui'
import { pay, fmtDate, APP_STATUSES, APP_LABEL } from '../../lib/format'

export default function CoordOpportunities() {
  const toast = useToast()
  const { data, loading, error, reload } = useData(() => api.get('/api/coordinator/opportunities'))
  const [open, setOpen] = useState(null)
  const load = async (o) => { try { setOpen(await api.get(`/api/coordinator/opportunities/${o.id}/students`)) } catch (e) { toast(e.message, 'error') } }
  const update = async (appId, body) => {
    try { await api.put(`/api/coordinator/applications/${appId}`, body); toast('Updated'); load(open.opportunity); reload() } catch (e) { toast(e.message, 'error') }
  }
  if (loading) return <PageLoader />
  if (error) return <ErrorBox error={error} onRetry={reload} />
  return (
    <div>
      <PageHeader title="Opportunities" subtitle="Drives open to your department. Open one to see eligible students and record who appeared." />
      <div className="card table-wrap">
        <table className="tbl">
          <thead><tr><th>Drive</th><th>Package</th><th>Deadline</th><th>Status</th><th className="text-right">Eligible</th><th className="text-right">Registered</th><th className="text-right">Appeared</th><th className="text-right">Selected</th></tr></thead>
          <tbody>
            {data.map(({ opportunity: o, displayStatus, eligibleStudents, registered, appeared, selected }) => (
              <tr key={o.id} className="cursor-pointer hover:bg-paper" onClick={() => load(o)}>
                <td><div className="flex items-center gap-2"><CompanyLogo company={o.company} size={30} /><div><div className="font-semibold">{o.company.name}</div><div className="text-xs text-ink-soft">{o.role}</div></div></div></td>
                <td className="num whitespace-nowrap">{pay(o)}</td>
                <td className="num whitespace-nowrap">{fmtDate(o.registrationDeadline)}</td>
                <td><DisplayStatus status={displayStatus} /></td>
                <td className="num text-right">{eligibleStudents}</td>
                <td className="num text-right font-semibold">{registered}</td>
                <td className="num text-right">{appeared}</td>
                <td className="num text-right text-open">{selected}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      <Modal wide open={!!open} onClose={() => setOpen(null)} title={open ? `${open.opportunity.company.name}: ${open.opportunity.role}` : ''}>
        {open && (
          <div className="table-wrap">
            <table className="tbl">
              <thead><tr><th>Student</th><th>CGPA</th><th>Registered</th><th>Appeared</th><th>Status</th></tr></thead>
              <tbody>
                {open.students.map(({ student: s, application: a }) => (
                  <tr key={s.id}>
                    <td><div className="font-semibold">{s.name}</div><div className="num text-xs text-ink-faint">{s.prn}</div></td>
                    <td className="num">{s.cgpa}</td>
                    <td>{a ? <Pill tone="open">Yes</Pill> : <Pill tone="soon">Not yet</Pill>}</td>
                    <td>{a && <select className="input w-auto py-1 text-xs" value={a.appeared == null ? '' : String(a.appeared)} onChange={(e) => update(a.id, { appeared: e.target.value === 'true' })} aria-label="Appeared"><option value="" disabled>—</option><option value="true">Yes</option><option value="false">No</option></select>}</td>
                    <td>{a && <div className="flex items-center gap-2"><AppStatus status={a.status} /><select className="input w-auto py-1 text-xs" value={a.status} onChange={(e) => update(a.id, { status: e.target.value })} aria-label="Status">{APP_STATUSES.map((st) => <option key={st} value={st}>{APP_LABEL[st]}</option>)}</select></div>}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </Modal>
    </div>
  )
}
