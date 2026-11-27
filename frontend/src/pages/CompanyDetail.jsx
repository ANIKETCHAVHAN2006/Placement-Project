import { Link, useParams } from 'react-router-dom'
import { ArrowLeft, Globe } from 'lucide-react'
import { api } from '../lib/api'
import { useAuth } from '../lib/auth'
import { useData, PageLoader, ErrorBox, CompanyLogo, Stat, DisplayStatus } from '../components/ui'
import { fmtLpa, fmtStipend, JOB_TYPES, pay, fmtDate } from '../lib/format'

export default function CompanyDetail() {
  const { id } = useParams()
  const { user } = useAuth()
  const { data, loading, error, reload } = useData(() => api.get(`/api/companies/${id}`), [id])
  if (loading) return <PageLoader />
  if (error) return <ErrorBox error={error} onRetry={reload} />
  const { company: c, history, opportunities, studentsSelected, departmentsRecruited, rolesOffered, internships, yearsVisited } = data
  const oppLink = (o) => (user.role === 'ADMIN' ? `/admin/opportunities/${o.id}` : user.role === 'STUDENT' ? `/opportunities/${o.id}` : null)
  return (
    <div>
      <Link to={user.role === 'ADMIN' ? '/admin/companies' : '/companies'} className="mb-4 inline-flex items-center gap-1.5 text-sm font-semibold text-ink-soft hover:text-ink"><ArrowLeft className="h-4 w-4" />Companies</Link>
      <div className="card mb-6 flex flex-col gap-4 p-5 sm:flex-row sm:items-start sm:p-6">
        <CompanyLogo company={c} size={72} />
        <div className="flex-1">
          <h1 className="h-page">{c.name}</h1>
          <p className="text-ink-soft">{[c.industry, c.sector, c.headquarters || c.location, c.companySize && `${c.companySize} employees`].filter(Boolean).join(', ')}</p>
          {c.whatTheyDo && <p className="mt-3 font-medium">{c.whatTheyDo}</p>}
          {c.description && <p className="mt-1 max-w-3xl text-ink-soft">{c.description}</p>}
          {c.website && <a href={c.website} target="_blank" rel="noreferrer" className="mt-3 inline-flex items-center gap-1.5 text-sm font-semibold text-indigo-600"><Globe className="h-4 w-4" />{c.website.replace(/^https?:\/\//, '')}</a>}
        </div>
      </div>
      <div className="mb-6 grid grid-cols-2 gap-3 md:grid-cols-4">
        <Stat label="Students selected" value={studentsSelected} tone="open" />
        <Stat label="Years visited" value={yearsVisited.length} hint={yearsVisited.join(', ')} />
        <Stat label="Internship drives" value={internships} />
        <Stat label="Departments recruited" value={departmentsRecruited.length} />
      </div>
      <div className="grid gap-6 lg:grid-cols-[1.4fr_1fr]">
        <section>
          <h2 className="h-section mb-3">Placement history</h2>
          <div className="card table-wrap">
            <table className="tbl">
              <thead><tr><th>Year</th><th>Role</th><th>Department</th><th>Package</th><th className="text-right">Selected</th></tr></thead>
              <tbody>
                {[...history].length === 0 && <tr><td colSpan={5} className="text-ink-soft">No selections recorded yet.</td></tr>}
                {[...history].map((h, i) => (
                  <tr key={i}><td className="num">{h.year}</td><td>{h.role}</td><td>{h.department}</td><td className="num whitespace-nowrap">{h.packageLpa != null ? fmtLpa(h.packageLpa) : fmtStipend(h.stipendPerMonth) || '—'}</td><td className="num text-right font-semibold">{h.selected}</td></tr>
                ))}
              </tbody>
            </table>
          </div>
        </section>
        <section>
          <h2 className="h-section mb-3">Drives at the college</h2>
          <div className="card divide-y divide-line">
            {opportunities.length === 0 && <p className="p-4 text-sm text-ink-soft">No drives yet.</p>}
            {opportunities.map((o) => {
              const inner = (
                <div className="flex items-center justify-between gap-3 px-4 py-3">
                  <div className="min-w-0"><div className="truncate text-sm font-semibold">{o.role}</div><div className="text-xs text-ink-soft">{JOB_TYPES[o.jobType]}, {pay(o)}. Notice {fmtDate(o.noticeDate)}</div></div>
                  <DisplayStatus status={o.status === 'PUBLISHED' && (!o.registrationDeadline || new Date(o.registrationDeadline) > new Date()) ? 'OPEN' : 'CLOSED'} />
                </div>
              )
              return oppLink(o) ? <Link key={o.id} to={oppLink(o)} className="block hover:bg-paper">{inner}</Link> : <div key={o.id}>{inner}</div>
            })}
          </div>
          {rolesOffered.length > 0 && <p className="mt-3 text-sm text-ink-soft"><b className="text-ink">Roles offered:</b> {rolesOffered.join(', ')}</p>}
          {departmentsRecruited.length > 0 && <p className="mt-1 text-sm text-ink-soft"><b className="text-ink">Departments recruited:</b> {departmentsRecruited.join(', ')}</p>}
        </section>
      </div>
    </div>
  )
}
