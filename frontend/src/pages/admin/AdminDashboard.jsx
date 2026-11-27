import { Link } from 'react-router-dom'
import { Plus, Inbox, FileCheck2 } from 'lucide-react'
import { api } from '../../lib/api'
import { useData, PageLoader, ErrorBox, PageHeader, Stat, CompanyLogo, Empty } from '../../components/ui'
import { fmtShort, fmtTime, countdown, pay } from '../../lib/format'
import { EVENT_TONE } from '../CalendarPage'
import { HealthBanner } from './SystemHealth'

export default function AdminDashboard() {
  const { data, loading, error, reload } = useData(() => api.get('/api/admin/dashboard'))
  if (loading) return <PageLoader />
  if (error) return <ErrorBox error={error} onRetry={reload} />
  const d = data
  return (
    <div className="space-y-7">
      <PageHeader title="Placement cell" subtitle="Today’s drives, deadlines and the things waiting on you."
        actions={<Link to="/admin/opportunities/new" className="btn-primary"><Plus className="h-4 w-4" />New notice</Link>} />
      <HealthBanner />

      {(d.pendingImports > 0 || d.pendingDocuments > 0 || d.drafts > 0) && (
        <div className="grid gap-3 sm:grid-cols-3">
          {d.pendingImports > 0 && <Link to="/admin/email-import" className="card flex items-center gap-3 border-soon/30 bg-soon-bg/50 p-4 hover:border-soon"><Inbox className="h-5 w-5 text-soon" /><span className="text-sm"><b className="num">{d.pendingImports}</b> imported {d.pendingImports === 1 ? 'notice needs' : 'notices need'} verification</span></Link>}
          {d.pendingDocuments > 0 && <Link to="/admin/settings?tab=documents" className="card flex items-center gap-3 p-4 hover:border-indigo-200"><FileCheck2 className="h-5 w-5 text-indigo-600" /><span className="text-sm"><b className="num">{d.pendingDocuments}</b> student {d.pendingDocuments === 1 ? 'document' : 'documents'} to verify</span></Link>}
          {d.drafts > 0 && <Link to="/admin/opportunities" className="card flex items-center gap-3 p-4 hover:border-indigo-200"><Plus className="h-5 w-5 text-indigo-600" /><span className="text-sm"><b className="num">{d.drafts}</b> draft {d.drafts === 1 ? 'notice' : 'notices'} not published</span></Link>}
        </div>
      )}

      <div className="grid grid-cols-2 gap-3 sm:grid-cols-4 lg:grid-cols-7">
        <Stat label="Opportunities" value={d.totalOpportunities} />
        <Stat label="Active now" value={d.activeOpportunities} tone="indigo" />
        <Stat label="Upcoming deadlines" value={d.upcomingDeadlines.length} />
        <Stat label="Applications" value={d.totalApplications} />
        <Stat label="Shortlisted" value={d.totalShortlisted} />
        <Stat label="Selected" value={d.totalSelected} tone="open" />
        <Stat label="Students placed" value={d.totalPlaced} tone="open" />
      </div>

      <div className="grid gap-6 lg:grid-cols-2">
        <section>
          <h2 className="h-section mb-3">Registration closing</h2>
          {d.upcomingDeadlines.length === 0 ? <Empty title="No open registrations" /> : (
            <div className="card divide-y divide-line">
              {d.upcomingDeadlines.map(({ opportunity: o, applications }) => {
                const cd = countdown(o.registrationDeadline)
                return (
                  <Link key={o.id} to={`/admin/opportunities/${o.id}`} className="flex items-center gap-3 px-4 py-3 hover:bg-paper">
                    <CompanyLogo company={o.company} size={36} />
                    <div className="min-w-0 flex-1"><div className="truncate text-sm font-semibold">{o.company.name}</div><div className="truncate text-xs text-ink-soft">{o.role}, {pay(o)}</div></div>
                    <div className="text-right"><div className="num text-sm font-bold">{applications}</div><div className="text-[11px] text-ink-faint">registered</div></div>
                    <div className={`num w-20 text-right text-sm font-semibold ${cd.urgent ? 'text-due' : 'text-ink-soft'}`}>{cd.value} {cd.unit.replace(' left', '')}</div>
                  </Link>
                )
              })}
            </div>
          )}
        </section>
        <section>
          <div className="mb-3 flex items-center justify-between"><h2 className="h-section">Coming up</h2><Link to="/admin/calendar" className="text-sm font-semibold text-indigo-600">Calendar</Link></div>
          {d.upcomingEvents.length === 0 ? <Empty title="Nothing scheduled" /> : (
            <ol className="card divide-y divide-line">
              {d.upcomingEvents.map((e, i) => (
                <li key={i}><Link to={`/admin/opportunities/${e.opportunityId}`} className="flex items-center gap-3 px-4 py-3 hover:bg-paper">
                  <span className="num w-14 text-sm font-semibold">{fmtShort(e.date)}</span>
                  <span className={`h-8 w-1 rounded-full ${EVENT_TONE[e.type]?.bar}`} />
                  <span className="min-w-0 flex-1"><span className="block truncate text-sm font-semibold">{e.title}</span><span className="block text-xs text-ink-soft">{fmtTime(e.date)}</span></span>
                </Link></li>
              ))}
            </ol>
          )}
        </section>
      </div>
    </div>
  )
}
