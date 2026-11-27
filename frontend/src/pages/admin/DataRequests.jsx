import { api } from '../../lib/api'
import { useData, PageLoader, ErrorBox, Pill, useToast } from '../../components/ui'
import { fmtDateTime } from '../../lib/format'

export default function DataRequests() {
  const toast = useToast()
  const { data, loading, error, reload } = useData(() => api.get('/api/admin/data-requests'), [])
  if (loading) return <PageLoader />
  if (error) return <ErrorBox error={error} onRetry={reload} />
  const handle = async (r, approve) => {
    const response = approve ? (window.prompt('Note for the record (optional)', 'Erased as requested') || 'Erased') : window.prompt('Why can’t it be erased? The student sees this. (e.g. records the college must keep by law)')
    if (!approve && !response) return
    if (approve && !window.confirm(`Erase ${r.studentName}’s personal data? Documents, resume profile and contact details are deleted, and placement records are kept only as anonymous statistics. This can’t be undone.`)) return
    try { await api.post(`/api/admin/data-requests/${r.id}`, { approve, response }); toast(approve ? 'Personal data erased' : 'Request declined'); reload() } catch (x) { toast(x.message, 'error') }
  }
  return (
    <div className="space-y-3">
      <p className="text-sm text-ink-soft">Requests from students under the Digital Personal Data Protection Act, 2023. Students can download their own data any time from <b>My data &amp; privacy</b>.</p>
      {data.length === 0 ? <p className="text-sm text-ink-faint">No requests.</p> : (
        <div className="card table-wrap"><table className="tbl">
          <thead><tr><th>Student</th><th>Request</th><th>Received</th><th>Status</th><th /></tr></thead>
          <tbody>{data.map((r) => (
            <tr key={r.id}><td><div className="font-semibold">{r.studentName}</div><div className="num text-xs text-ink-faint">{r.prn}</div></td>
              <td className="text-sm">Erase my data{r.reason && <div className="text-xs text-ink-soft">“{r.reason}”</div>}</td>
              <td className="text-sm">{fmtDateTime(r.createdAt)}</td>
              <td><Pill tone={{ PENDING: 'soon', DONE: 'open', REJECTED: 'grey' }[r.status]}>{{ PENDING: 'Waiting', DONE: 'Erased', REJECTED: 'Declined' }[r.status]}</Pill>{r.response && <div className="text-xs text-ink-faint">{r.response}</div>}</td>
              <td className="whitespace-nowrap text-right">{r.status === 'PENDING' && <><button className="btn-danger py-1 text-xs" onClick={() => handle(r, true)}>Erase</button> <button className="btn-ghost py-1 text-xs" onClick={() => handle(r, false)}>Decline</button></>}</td></tr>
          ))}</tbody>
        </table></div>
      )}
    </div>
  )
}
