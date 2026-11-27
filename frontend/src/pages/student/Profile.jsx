import { useSearchParams } from 'react-router-dom'
import { api } from '../../lib/api'
import { useData, PageLoader, ErrorBox, PageHeader, Pill, Tabs } from '../../components/ui'
import ResumeBuilder from './ResumeBuilder'
import { fmtDateTime } from '../../lib/format'

export default function Profile() {
  const [params, setParams] = useSearchParams()
  const tab = params.get('tab') || 'resume'
  return (
    <div>
      <PageHeader title="Profile and resume" subtitle="Build your resume profile here. Academic details come from the college ERP." />
      <Tabs value={tab} onChange={(t) => setParams({ tab: t })} tabs={[{ value: 'resume', label: 'Resume profile' }, { value: 'erp', label: 'ERP details' }]} />
      <div className="mt-5">{tab === 'resume' ? <ResumeBuilder /> : <ErpDetails />}</div>
    </div>
  )
}

function ErpDetails() {
  const { data: s, loading, error, reload } = useData(() => api.get('/api/student/profile'))
  if (loading) return <PageLoader />
  if (error) return <ErrorBox error={error} onRetry={reload} />
  const rows = [
    ['Name', s.name], ['Student ID / PRN', s.prn], ['College', s.college], ['Department', s.department], ['Course', s.course],
    ['College email', s.collegeEmail ? `${s.collegeEmail} (verified)` : 'Not verified'],
    ['Current year', s.currentYear], ['Batch', s.batch], ['Pass-out year', s.passoutYear], ['ERP email', s.email], ['Mobile', s.mobile],
    ['CGPA', s.cgpa], ['Percentage', s.percentage != null ? `${s.percentage}%` : null], ['Total backlogs', s.totalBacklogs],
    ['Active backlogs', s.activeBacklogs], ['Direct second-year (diploma)', s.diplomaHolder ? 'Yes' : 'No'],
  ]
  const status = { PLACED: ['open', 'Placed'], INTERNSHIP: ['indigo', 'Internship'], NOT_PLACED: ['grey', 'Not placed yet'], HIGHER_STUDIES: ['grey', 'Higher studies'], OPTED_OUT: ['grey', 'Opted out'] }[s.placementStatus]
  return (
    <div>
      <p className="mb-4 text-sm text-ink-soft">This information comes from the college ERP. To correct anything, contact the ERP office; it updates here next time you log in.</p>
      <div className="card max-w-3xl p-5 sm:p-6">
        <div className="mb-4 flex flex-wrap items-center justify-between gap-2">
          <h2 className="h-section">{s.name}</h2>
          <Pill tone={status[0]}>{status[1]}</Pill>
        </div>
        <dl className="grid gap-x-8 sm:grid-cols-2">
          {rows.map(([k, v]) => (
            <div key={k} className="flex justify-between gap-4 border-b border-line py-2.5 text-sm">
              <dt className="text-ink-soft">{k}</dt><dd className="num text-right font-medium">{v ?? '—'}</dd>
            </div>
          ))}
        </dl>
        <p className="mt-4 text-xs text-ink-faint">Last synced from ERP: {fmtDateTime(s.erpSyncedAt)}</p>
      </div>
    </div>
  )
}
