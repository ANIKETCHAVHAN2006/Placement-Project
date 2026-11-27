import { Link, useParams } from 'react-router-dom'
import { useState } from 'react'
import { ArrowLeft, LifeBuoy } from 'lucide-react'
import { api } from '../../lib/api'
import { useData, PageLoader, ErrorBox, PageHeader, Pill, Empty } from '../../components/ui'
import { fmtDateTime } from '../../lib/format'
import { CATS, TSTATUS, Thread } from './HelpDesk'

function StaffThread({ id }) {
  const { data, loading, error, reload, setData } = useData(() => api.get(`/api/staff/helpdesk/${id}`), [id])
  if (loading) return <PageLoader />
  if (error) return <ErrorBox error={error} onRetry={reload} />
  return (
    <div className="mx-auto max-w-3xl">
      <Link to="/staff/help" className="mb-4 inline-flex items-center gap-1.5 text-sm font-semibold text-ink-soft hover:text-ink"><ArrowLeft className="h-4 w-4" />Help desk</Link>
      <Thread data={data} staff onSend={async (body, close) => setData(await api.post(`/api/staff/helpdesk/${id}/messages`, { body, close }))}
        onStatus={async (status) => { await api.post(`/api/staff/helpdesk/${id}/status`, { status }); reload() }} />
    </div>
  )
}

export default function StaffHelpDesk() {
  const { id } = useParams()
  const [status, setStatus] = useState('WAITING')
  const { data, loading, error, reload } = useData(() => api.get(`/api/staff/helpdesk?status=${status}`), [status])
  if (id) return <StaffThread id={id} />
  return (
    <div>
      <PageHeader title="Help desk" subtitle="Student queries. Coordinators see their department’s queries only." />
      <div className="mb-3 flex gap-2">{[['WAITING', 'Waiting for reply'], ['ANSWERED', 'Answered'], ['CLOSED', 'Closed'], ['', 'All']].map(([k, l]) => (
        <button key={k} className={`rounded-full border px-3 py-1 text-sm font-semibold ${status === k ? 'border-indigo-600 bg-indigo-50 text-indigo-700' : 'border-line text-ink-soft'}`} onClick={() => setStatus(k)}>{l}</button>
      ))}</div>
      {loading ? <PageLoader /> : error ? <ErrorBox error={error} onRetry={reload} /> : data.length === 0 ? <Empty icon={LifeBuoy} title="Nothing here" /> : (
        <ul className="card divide-y divide-line">{data.map((t) => (
          <li key={t.id}><Link to={`/staff/help/${t.id}`} className="flex flex-wrap items-center gap-3 p-4 hover:bg-paper">
            <div className="min-w-0 flex-1"><div className="truncate font-semibold">{t.subject}</div>
              <div className="text-xs text-ink-soft">{t.studentName} ({t.studentPrn}), {t.department} · {CATS[t.category]} · {fmtDateTime(t.updatedAt)}</div></div>
            {t.waitingForStaff && t.status !== 'CLOSED' && <span className="h-2 w-2 rounded-full bg-due" title="Waiting for a reply" />}
            <Pill tone={TSTATUS[t.status][0]}>{TSTATUS[t.status][1]}</Pill>
          </Link></li>
        ))}</ul>
      )}
    </div>
  )
}
