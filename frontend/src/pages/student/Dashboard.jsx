import { Link } from 'react-router-dom'
import { AlarmClock, ArrowUpRight, BadgeCheck, Ban } from 'lucide-react'
import { api } from '../../lib/api'
import { useData, PageLoader, ErrorBox, Stat, CompanyLogo, AppStatus, Empty } from '../../components/ui'
import { fmtShort, fmtTime, countdown, pay } from '../../lib/format'
import { EVENT_TONE } from '../CalendarPage'
import Suggestions from '../../components/Suggestions'
import { useT } from '../../lib/i18n'

export default function StudentDashboard() {
  const { t } = useT()
  const { data, loading, error, reload } = useData(() => api.get('/api/student/dashboard'))
  const offers = useData(() => api.get('/api/student/offers'), [])
  if (loading) return <PageLoader />
  if (error) return <ErrorBox error={error} onRetry={reload} />
  const { student: s, stats, upcoming, closingSoon, recentApplications } = data

  return (
    <div className="space-y-8">
      {/* Profile summary */}
      <section className="flex flex-col gap-5 sm:flex-row sm:items-center">
        <div className="flex h-16 w-16 shrink-0 items-center justify-center rounded-2xl bg-indigo-600 font-display text-2xl font-bold text-white">
          {s.photoUrl ? <img src={s.photoUrl} alt="" className="h-full w-full rounded-2xl object-cover" /> : s.name.split(' ').map((w) => w[0]).slice(0, 2).join('')}
        </div>
        <div className="flex-1">
          <h1 className="h-page">{t('Hi, {name}', { name: s.name.split(' ')[0] })}</h1>
          <p className="text-ink-soft">{s.department}, {s.college}. {t('Year {year}, pass-out {passout}', { year: s.currentYear, passout: s.passoutYear })}. PRN {s.prn}</p>
        </div>
        {s.placementStatus === 'PLACED' && <Link to="/placements" className="btn-outline">{t('View my placement poster')}</Link>}
      </section>

      {offers.data?.offers?.filter((x) => x.status === 'PENDING').map((x) => (
        <Link key={x.id} to="/offers" className="flex flex-wrap items-center gap-3 rounded-xl2 border border-open/30 bg-open-bg p-4 hover:shadow-card">
          <BadgeCheck className="h-6 w-6 text-open" />
          <div className="flex-1"><div className="font-display font-semibold text-open">{t('You have an offer from {company}!', { company: x.companyName })}</div><div className="text-sm text-ink-soft">{x.role}. {t('Accept or decline it by {when}.', { when: `${fmtShort(x.respondBy)}, ${fmtTime(x.respondBy)}` })}</div></div>
          <span className="btn-primary">{t('Answer now')}</span>
        </Link>
      ))}
      {offers.data?.debarment && (
        <section className="flex gap-3 rounded-xl2 border border-due/30 bg-due-bg p-4 text-sm text-due"><Ban className="h-5 w-5 shrink-0" /><div><b>{t('You can’t register for drives right now.')}</b> {offers.data.debarment.reason}</div></section>
      )}

      <Suggestions />

      {/* Urgent deadlines first: these are the thing students miss */}
      {closingSoon.length > 0 && (
        <section className="rounded-xl2 border border-due/25 bg-due-bg/70 p-4">
          <div className="flex items-center gap-2 font-display font-semibold text-due"><AlarmClock className="h-5 w-5" />{t('You are eligible and haven’t registered')}</div>
          <div className="mt-2 divide-y divide-due/15">
            {closingSoon.map(({ opportunity: o }) => {
              const cd = countdown(o.registrationDeadline)
              return (
                <Link key={o.id} to={`/opportunities/${o.id}`} className="flex items-center justify-between gap-3 py-2 hover:underline">
                  <span className="text-sm"><b>{o.company.name}</b>, {o.role} ({pay(o)})</span>
                  <span className="num whitespace-nowrap text-sm font-bold text-due">{t('{n} {unit}', { n: cd.value, unit: cd.unit })}</span>
                </Link>
              )
            })}
          </div>
        </section>
      )}

      <section className="grid grid-cols-2 gap-3 sm:grid-cols-4 lg:grid-cols-7">
        <Stat label={t('Open opportunities')} value={stats.totalOpportunities} />
        <Stat label={t('Eligible for you')} value={stats.eligibleOpportunities} tone="indigo" />
        <Stat label={t('Applied')} value={stats.applied} />
        <Stat label={t('Tests scheduled')} value={stats.testsScheduled} />
        <Stat label={t('Interviews')} value={stats.interviewsScheduled} />
        <Stat label={t('Selected')} value={stats.selected} tone="open" />
        <Stat label={t('Placed')} value={stats.placed} tone="open" />
      </section>

      <div className="grid gap-6 lg:grid-cols-[1.2fr_1fr]">
        <section>
          <div className="mb-3 flex items-center justify-between">
            <h2 className="h-section">{t('Coming up')}</h2>
            <Link to="/calendar" className="text-sm font-semibold text-indigo-600">{t('Open calendar')}</Link>
          </div>
          {upcoming.length === 0 ? <Empty title={t('Nothing scheduled')}>{t('Deadlines, tests and interviews for opportunities you can apply to will appear here.')}</Empty> : (
            <ol className="card divide-y divide-line">
              {upcoming.map((e, i) => (
                <li key={i}>
                  <Link to={`/opportunities/${e.opportunityId}`} className="flex items-center gap-4 px-4 py-3 hover:bg-paper">
                    <div className="w-14 shrink-0 text-center">
                      <div className="num font-display text-xl font-bold leading-none">{new Date(e.date).getDate()}</div>
                      <div className="text-[11.5px] text-ink-faint">{fmtShort(e.date).split(' ')[1]}</div>
                    </div>
                    <span className={`h-9 w-1 shrink-0 rounded-full ${EVENT_TONE[e.type]?.bar || 'bg-indigo-500'}`} />
                    <div className="min-w-0 flex-1">
                      <div className="truncate text-sm font-semibold">{e.title}</div>
                      <div className="truncate text-xs text-ink-soft">{e.role}, {fmtTime(e.date)}</div>
                    </div>
                  </Link>
                </li>
              ))}
            </ol>
          )}
        </section>

        <section>
          <div className="mb-3 flex items-center justify-between">
            <h2 className="h-section">{t('Recent applications')}</h2>
            <Link to="/applications" className="text-sm font-semibold text-indigo-600">{t('All applications')}</Link>
          </div>
          {recentApplications.length === 0 ? (
            <Empty title={t('No applications yet')} action={<Link className="btn-primary" to="/opportunities">{t('Browse opportunities')}</Link>}>{t('Register for an opportunity and track it here.')}</Empty>
          ) : (
            <div className="card divide-y divide-line">
              {recentApplications.map((a) => (
                <Link key={a.id} to={`/opportunities/${a.opportunity.id}`} className="flex items-center gap-3 px-4 py-3 hover:bg-paper">
                  <CompanyLogo company={a.opportunity.company} size={36} />
                  <div className="min-w-0 flex-1">
                    <div className="truncate text-sm font-semibold">{a.opportunity.company.name}</div>
                    <div className="truncate text-xs text-ink-soft">{a.opportunity.role}</div>
                  </div>
                  <AppStatus status={a.status} />
                  <ArrowUpRight className="h-4 w-4 text-ink-faint" />
                </Link>
              ))}
            </div>
          )}
        </section>
      </div>
    </div>
  )
}
