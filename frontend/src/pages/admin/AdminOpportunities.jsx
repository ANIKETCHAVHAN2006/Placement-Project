import { useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { Plus } from 'lucide-react'
import { api } from '../../lib/api'
import { useData, PageLoader, ErrorBox, PageHeader, Tabs, CompanyLogo, Pill, DisplayStatus } from '../../components/ui'
import { pay, JOB_TYPES, fmtDate, fmtDateTime } from '../../lib/format'
import { exportXlsx, exportCsv, exportPdf } from '../../lib/exporters'

export const STATUS_TONE = { DRAFT: 'grey', SCHEDULED: 'indigo', PUBLISHED: 'open', CLOSED: 'soon', ARCHIVED: 'grey' }
const LABEL = { DRAFT: 'Draft', SCHEDULED: 'Scheduled', PUBLISHED: 'Published', CLOSED: 'Closed', ARCHIVED: 'Archived' }

export default function AdminOpportunities() {
  const nav = useNavigate()
  const { data, loading, error, reload } = useData(() => api.get('/api/admin/opportunities'))
  const [tab, setTab] = useState('ALL')
  if (loading) return <PageLoader />
  if (error) return <ErrorBox error={error} onRetry={reload} />
  const count = (s) => data.filter((x) => x.opportunity.status === s).length
  const list = data.filter((x) => tab === 'ALL' || x.opportunity.status === tab)
  const cols = [
    { key: 'c', label: 'Company', value: (r) => r.opportunity.company.name }, { key: 'r', label: 'Role', value: (r) => r.opportunity.role },
    { key: 't', label: 'Type', value: (r) => JOB_TYPES[r.opportunity.jobType] }, { key: 'p', label: 'Package/Stipend', value: (r) => pay(r.opportunity) },
    { key: 'l', label: 'Location', value: (r) => r.opportunity.location }, { key: 'd', label: 'Deadline', value: (r) => fmtDate(r.opportunity.registrationDeadline) },
    { key: 's', label: 'Status', value: (r) => r.opportunity.status }, { key: 'a', label: 'Applications', value: (r) => r.applications },
  ]
  return (
    <div>
      <PageHeader title="Opportunities" subtitle="Drafts are only visible to the placement cell. Publishing notifies every eligible student."
        actions={<>
          <button className="btn-outline" onClick={() => exportXlsx('opportunities', list, cols)}>Excel</button>
          <button className="btn-outline" onClick={() => exportCsv('opportunities', list, cols)}>CSV</button>
          <button className="btn-outline" onClick={() => exportPdf('opportunities', 'Opportunities', list, cols)}>PDF</button>
          <Link to="/admin/opportunities/new" className="btn-primary"><Plus className="h-4 w-4" />New notice</Link>
        </>} />
      <Tabs value={tab} onChange={setTab} tabs={[{ value: 'ALL', label: 'All', count: data.length }, ...['DRAFT', 'SCHEDULED', 'PUBLISHED', 'CLOSED', 'ARCHIVED'].map((s) => ({ value: s, label: LABEL[s], count: count(s) }))]} />
      <div className="card table-wrap">
        <table className="tbl">
          <thead><tr><th>Opportunity</th><th>Type</th><th>Package</th><th>Deadline</th><th>Status</th><th className="text-right">Registered</th><th>Source</th></tr></thead>
          <tbody>
            {list.length === 0 && <tr><td colSpan={7} className="py-8 text-center text-ink-soft">Nothing here.</td></tr>}
            {list.map(({ opportunity: o, displayStatus, applications }) => (
              <tr key={o.id} className="cursor-pointer hover:bg-paper" onClick={() => nav(`/admin/opportunities/${o.id}`)}>
                <td><div className="flex items-center gap-2"><CompanyLogo company={o.company} size={32} /><div><div className="font-semibold">{o.company.name}</div><div className="text-xs text-ink-soft">{o.role}</div></div></div></td>
                <td className="whitespace-nowrap text-ink-soft">{JOB_TYPES[o.jobType]}</td>
                <td className="num whitespace-nowrap">{pay(o)}</td>
                <td className="num whitespace-nowrap">{fmtDate(o.registrationDeadline)}</td>
                <td className="whitespace-nowrap"><Pill tone={STATUS_TONE[o.status]}>{LABEL[o.status]}</Pill> {o.status === 'PUBLISHED' && <DisplayStatus status={displayStatus} />}
                  {o.status === 'SCHEDULED' && <div className="text-[11px] text-ink-faint">{fmtDateTime(o.publishAt)}</div>}</td>
                <td className="num text-right font-semibold">{applications}</td>
                <td className="text-xs text-ink-soft">{o.source === 'RECRUITER' ? <span className="font-semibold text-indigo-700">Company JNF{o.status === 'DRAFT' ? ' (review)' : ''}</span> : o.source === 'MANUAL' ? 'Manual' : o.source === 'EMAIL' ? 'Email import' : 'WhatsApp import'}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  )
}
