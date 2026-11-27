import { Link } from 'react-router-dom'
import { api } from '../../lib/api'
import { useData, PageLoader, ErrorBox, PageHeader, CompanyLogo, DisplayStatus } from '../../components/ui'
import { fmtDate, pay } from '../../lib/format'

export default function AdminApplications() {
  const { data, loading, error, reload } = useData(() => api.get('/api/admin/opportunities'))
  if (loading) return <PageLoader />
  if (error) return <ErrorBox error={error} onRetry={reload} />
  const list = data.filter((x) => x.opportunity.status !== 'DRAFT' && x.opportunity.status !== 'SCHEDULED')
  return (
    <div>
      <PageHeader title="Applications" subtitle="Open a drive to update statuses, mark attendance and export the registration list." />
      <div className="card table-wrap">
        <table className="tbl">
          <thead><tr><th>Drive</th><th>Package</th><th>Deadline</th><th>Status</th><th className="text-right">Registered</th><th /></tr></thead>
          <tbody>
            {list.map(({ opportunity: o, displayStatus, applications }) => (
              <tr key={o.id} className="hover:bg-paper">
                <td><div className="flex items-center gap-2"><CompanyLogo company={o.company} size={30} /><div><div className="font-semibold">{o.company.name}</div><div className="text-xs text-ink-soft">{o.role}</div></div></div></td>
                <td className="num">{pay(o)}</td>
                <td className="num">{fmtDate(o.registrationDeadline)}</td>
                <td><DisplayStatus status={displayStatus} /></td>
                <td className="num text-right font-semibold">{applications}</td>
                <td className="text-right"><Link to={`/admin/opportunities/${o.id}`} className="btn-outline py-1">Manage</Link></td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  )
}
