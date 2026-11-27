import { Link } from 'react-router-dom'
import { MapPin, GraduationCap, Check, X } from 'lucide-react'
import { CompanyLogo, DisplayStatus, AppStatus } from './ui'
import { pay, ppoText, JOB_TYPES, fmtShort, countdown, split, shortDept } from '../lib/format'
import { useT } from '../lib/i18n'

/** Admit-card style opportunity card. The stub on the right counts down to the registration deadline. */
export default function OpportunityCard({ view, to }) {
  const { t } = useT()
  const o = view.opportunity
  const cd = countdown(o.registrationDeadline)
  const closed = view.displayStatus === 'CLOSED'
  const depts = split(o.eligibleDepartments)
  const stubTone = closed ? 'text-ink-faint' : cd?.urgent ? 'text-due' : 'text-indigo-600'
  return (
    <Link to={to} className={`ticket group transition-colors hover:border-indigo-200 ${closed ? 'opacity-75' : ''}`}>
      <div className="min-w-0 flex-1 p-4">
        <div className="flex items-start gap-3">
          <CompanyLogo company={o.company} />
          <div className="min-w-0 flex-1">
            <div className="truncate text-[13px] font-medium text-ink-soft">{o.company.name}</div>
            <div className="line-clamp-2 font-display text-[17px] font-semibold leading-snug group-hover:text-indigo-700">{o.role}</div>
          </div>
        </div>
        <div className="mt-3 flex flex-wrap items-baseline gap-x-3 gap-y-1">
          <span className="num font-display text-lg font-bold">{pay(o)}</span>
          <span className="text-[13px] text-ink-soft">{t(JOB_TYPES[o.jobType])}{o.duration ? `, ${o.duration}` : ''}{ppoText(o) && o.ppoPackageLpa != null ? `, ${ppoText(o)}` : ''}</span>
        </div>
        <div className="mt-2 space-y-1 text-[13px] text-ink-soft">
          <div className="flex items-center gap-1.5"><MapPin className="h-3.5 w-3.5 shrink-0" /><span className="truncate">{o.location || '—'}</span></div>
          <div className="flex items-center gap-1.5"><GraduationCap className="h-3.5 w-3.5 shrink-0" />
            <span className="truncate">{depts.length ? depts.map(shortDept).join(', ') : t('All departments')}{o.eligiblePassoutYears ? ` (${t('batch {years}', { years: o.eligiblePassoutYears.replace(/,/g, ', ') })})` : ''}</span>
          </div>
        </div>
        <div className="mt-3 flex flex-wrap items-center gap-1.5">
          <DisplayStatus status={view.displayStatus} />
          {view.application ? <AppStatus status={view.application.status} />
            : view.eligible ? <span className="inline-flex items-center gap-1 text-xs font-semibold text-open"><Check className="h-3.5 w-3.5" />{t('Eligible')}</span>
            : <span className="inline-flex items-center gap-1 text-xs font-semibold text-ink-faint"><X className="h-3.5 w-3.5" />{t('Not eligible')}</span>}
        </div>
      </div>
      <div className={`ticket-stub ${closed ? 'bg-[#F3F4F8]' : cd?.urgent ? 'bg-due-bg/60' : 'bg-indigo-50/60'}`}>
        {cd && !cd.past ? (
          <>
            <div className={`num font-display text-[34px] font-extrabold leading-none ${stubTone}`}>{cd.value}</div>
            <div className={`mt-1 text-[11.5px] font-semibold ${stubTone}`}>{cd.unit}</div>
            <div className="mt-2 text-[11px] text-ink-faint">{t('closes {date}', { date: fmtShort(o.registrationDeadline) })}</div>
          </>
        ) : (
          <>
            <div className="font-display text-sm font-semibold text-ink-faint">{t('Closed')}</div>
            {o.registrationDeadline && <div className="mt-1 text-[11px] text-ink-faint">{fmtShort(o.registrationDeadline)}</div>}
          </>
        )}
      </div>
    </Link>
  )
}
