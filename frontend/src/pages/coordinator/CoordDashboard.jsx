import { Link } from 'react-router-dom'
import { api } from '../../lib/api'
import { useAuth } from '../../lib/auth'
import { useData, PageLoader, ErrorBox, PageHeader, Stat, CompanyLogo } from '../../components/ui'
import { fmtLpa } from '../../lib/format'

export default function CoordDashboard() {
  const { user } = useAuth()
  const { data: d, loading, error, reload } = useData(() => api.get('/api/analytics/department'))
  if (loading) return <PageLoader />
  if (error) return <ErrorBox error={error} onRetry={reload} />
  return (
    <div className="space-y-7">
      <PageHeader title={user.department} subtitle="Placement progress for your department." />
      <div className="grid grid-cols-2 gap-3 md:grid-cols-3 xl:grid-cols-5">
        <Stat label="Total students" value={d.totalStudents} />
        <Stat label="Eligible" value={d.eligibleStudents} />
        <Stat label="Registered" value={d.registeredStudents} />
        <Stat label="Placed" value={d.placedStudents} tone="open" />
        <Stat label="Placement %" value={`${d.placementPercentage}%`} tone="indigo" />
        <Stat label="Highest package" value={fmtLpa(d.highestPackage)} />
        <Stat label="Average package" value={fmtLpa(d.averagePackage)} />
        <Stat label="Companies" value={[...d.recruitingCompanies].length} />
        <Stat label="Internship offers" value={d.internshipOffers} />
      </div>
      <section>
        <h2 className="h-section mb-3">Companies recruiting {user.department}</h2>
        <div className="card table-wrap">
          <table className="tbl">
            <thead><tr><th>Company</th><th>Roles</th><th className="text-right">Students selected</th></tr></thead>
            <tbody>
              {[...d.recruitingCompanies].map((r) => (
                <tr key={r.company.id}>
                  <td><Link to={`/companies/${r.company.id}`} className="flex items-center gap-2 font-semibold hover:text-indigo-700"><CompanyLogo company={r.company} size={28} />{r.company.name}</Link></td>
                  <td className="text-ink-soft">{[...r.roles].join(', ')}</td>
                  <td className="num text-right font-semibold">{r.selected}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </section>
    </div>
  )
}
