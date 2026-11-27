import { Link } from 'react-router-dom'
import { Plus, Briefcase } from 'lucide-react'
import { api } from '../../lib/api'
import { useData, PageLoader, ErrorBox, PageHeader, Pill, Stat, Empty } from '../../components/ui'
import { pay, fmtDate, JOB_TYPES } from '../../lib/format'

export const STAGE = {
  UNDER_REVIEW: ['soon', 'With placement cell for review'], DRAFT: ['grey', 'Draft'], PUBLISHED: ['open', 'Open to students'],
  CLOSED: ['indigo', 'Registration closed'], ARCHIVED: ['grey', 'Archived'],
}

export default function RecruiterDashboard() {
  const { data, loading, error, reload } = useData(() => api.get('/api/recruiter/dashboard'), [])
  if (loading) return <PageLoader />
  if (error) return <ErrorBox error={error} onRetry={reload} />
  const { company, drives } = data
  const sum = (k) => drives.reduce((n, d) => n + d[k], 0)
  return (
    <div>
      <PageHeader title={company.name} subtitle="Your drives at PCCOE. Submit a new drive and the placement cell will publish it to eligible students."
        actions={<Link to="/recruiter/jnf" className="btn-primary"><Plus className="h-4 w-4" />Submit a new drive</Link>} />
      <div className="mb-6 grid grid-cols-2 gap-3 md:grid-cols-4">
        <Stat label="Drives" value={drives.length} />
        <Stat label="Applicants" value={sum('applications')} tone="indigo" />
        <Stat label="In process" value={sum('shortlisted')} />
        <Stat label="Selected" value={sum('selected')} tone="open" />
      </div>
      {drives.length === 0 ? <Empty icon={Briefcase} title="No drives yet" action={<Link to="/recruiter/jnf" className="btn-primary">Submit your first drive</Link>}>Fill in the job notification form (JNF). The placement cell checks it and opens registration.</Empty> : (
        <div className="card table-wrap">
          <table className="tbl">
            <thead><tr><th>Role</th><th>Package</th><th>Status</th><th>Deadline</th><th>Applicants</th><th>Selected</th></tr></thead>
            <tbody>
              {drives.map(({ opportunity: o, stage, applications, selected }) => (
                <tr key={o.id}>
                  <td><Link to={`/recruiter/drives/${o.id}`} className="font-semibold text-indigo-700 hover:underline">{o.role}</Link><div className="text-xs text-ink-faint">{JOB_TYPES[o.jobType]}, {o.location}</div></td>
                  <td className="num">{pay(o)}</td>
                  <td><Pill tone={STAGE[stage][0]}>{STAGE[stage][1]}</Pill></td>
                  <td className="text-sm">{fmtDate(o.registrationDeadline)}</td>
                  <td className="num">{applications}</td>
                  <td className="num">{selected}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  )
}
