import { useState } from 'react'
import { Link } from 'react-router-dom'
import { ClipboardList, QrCode, Clock, DoorOpen } from 'lucide-react'
import { DrivePass, SlotPicker, LiveStatus } from '../../components/DriveDay'
import { api } from '../../lib/api'
import { useData, PageLoader, ErrorBox, PageHeader, Empty, CompanyLogo, AppStatus } from '../../components/ui'
import { fmtDate, fmtDateTime, pay, JOB_TYPES, PROGRESS, APP_LABEL } from '../../lib/format'
import { useT } from '../../lib/i18n'

/** Registered → … → Joined, with the student's current step highlighted. Rejected/waitlisted stop the bar. */
export function ProgressTrack({ status }) {
  const { t } = useT()
  const terminal = status === 'REJECTED' || status === 'WAITLISTED'
  const idx = PROGRESS.indexOf(status)
  return (
    <ol className="flex items-center gap-1" aria-label={`${t('Progress')}: ${t(APP_LABEL[status])}`}>
      {PROGRESS.map((s, i) => {
        const done = idx >= i
        return (
          <li key={s} className="flex flex-1 flex-col items-center gap-1" title={t(APP_LABEL[s])}>
            <span className={`h-1.5 w-full rounded-full ${done ? (s === 'SELECTED' || s === 'JOINED' ? 'bg-open' : 'bg-indigo-600') : 'bg-line'}`} />
            <span className={`hidden text-[10.5px] md:block ${done ? 'font-semibold text-ink' : 'text-ink-faint'}`}>{t(APP_LABEL[s] + ' (short)') === APP_LABEL[s] + ' (short)' ? t(APP_LABEL[s]).replace(' interview', ' int.') : t(APP_LABEL[s] + ' (short)')}</span>
          </li>
        )
      })}
      {terminal && <li className="ml-2"><AppStatus status={status} /></li>}
    </ol>
  )
}

const ACTIVE = ['REGISTERED', 'SHORTLISTED', 'TEST', 'TECHNICAL_INTERVIEW', 'HR_INTERVIEW', 'WAITLISTED']

export default function Applications() {
  const { t } = useT()
  const { data, loading, error, reload } = useData(() => api.get('/api/student/applications'))
  const [pass, setPass] = useState(null)
  const [slots, setSlots] = useState(null)
  if (loading) return <PageLoader />
  if (error) return <ErrorBox error={error} onRetry={reload} />
  return (
    <div>
      <DrivePass app={pass} onClose={() => setPass(null)} />
      <SlotPicker app={slots} onClose={() => setSlots(null)} onBooked={reload} />
      <PageHeader title={t('My applications')} subtitle={t('Every company you registered for and where you stand.')} />
      {data.length === 0 ? (
        <Empty icon={ClipboardList} title={t('You haven’t registered anywhere yet')} action={<Link to="/opportunities" className="btn-primary">{t('Browse opportunities')}</Link>}>
          {t('Once you register for an opportunity, its tests, interviews and result show up here.')}
        </Empty>
      ) : (
        <>
          {/* Desktop table */}
          <div className="card hidden lg:block">
            <div className="table-wrap">
              <table className="tbl">
                <thead><tr><th>{t('Company')}</th><th>{t('Role')}</th><th>{t('Type')}</th><th>{t('Package')}</th><th>{t('Applied')}</th><th>{t('Test')}</th><th>{t('Interview')}</th><th>{t('Status')}</th></tr></thead>
                <tbody>
                  {data.map((a) => (
                    <tr key={a.id} className="hover:bg-paper">
                      <td><Link to={`/opportunities/${a.opportunity.id}`} className="flex items-center gap-2 font-semibold hover:text-indigo-700"><CompanyLogo company={a.opportunity.company} size={30} />{a.opportunity.company.name}</Link></td>
                      <td>{a.opportunity.role}</td>
                      <td className="whitespace-nowrap text-ink-soft">{t(JOB_TYPES[a.opportunity.jobType])}</td>
                      <td className="num whitespace-nowrap">{pay(a.opportunity)}</td>
                      <td className="num whitespace-nowrap">{fmtDate(a.appliedAt)}</td>
                      <td className="num whitespace-nowrap">{a.testDate ? fmtDate(a.testDate) : '—'}</td>
                      <td className="num whitespace-nowrap">{a.interviewDate ? fmtDate(a.interviewDate) : '—'}</td>
                      <td><AppStatus status={a.status} /></td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
          {/* Progress cards (all sizes) */}
          <h2 className="h-section mb-3 mt-8 hidden lg:block">{t('Progress')}</h2>
          <div className="grid gap-4 lg:grid-cols-2">
            {data.map((a) => (
              <div key={a.id} className="card p-4">
                <Link to={`/opportunities/${a.opportunity.id}`} className="block hover:opacity-90">
                <div className="flex items-start gap-3">
                  <CompanyLogo company={a.opportunity.company} size={40} />
                  <div className="min-w-0 flex-1">
                    <div className="truncate font-semibold">{a.opportunity.company.name}</div>
                    <div className="truncate text-sm text-ink-soft">{a.opportunity.role}, {pay(a.opportunity)}</div>
                  </div>
                  <AppStatus status={a.status} />
                </div>
                <div className="mt-4"><ProgressTrack status={a.status} /></div>
                <div className="mt-3 grid grid-cols-3 gap-2 text-xs text-ink-soft">
                  <div>{t('Applied')}<div className="num font-semibold text-ink">{fmtDate(a.appliedAt)}</div></div>
                  <div>{t('Test')}<div className="num font-semibold text-ink">{a.testDate ? fmtDateTime(a.testDate) : '—'}</div></div>
                  <div>{t('Interview')}<div className="num font-semibold text-ink">{a.interviewDate ? fmtDateTime(a.interviewDate) : '—'}</div></div>
                </div>
                {a.remarks && <p className="mt-3 rounded-lg bg-paper px-3 py-2 text-sm text-ink-soft">{t('Note from placement cell:')} {a.remarks}</p>}
                {a.resume && <p className="mt-2 text-xs text-ink-faint">{t('Resume sent:')} {a.resume.label}</p>}
              </Link>
                {ACTIVE.includes(a.status) && (
                  <div className="mt-3 space-y-2 border-t border-line pt-3">
                    <LiveStatus o={a.opportunity} />
                    {a.panel && <div className="flex items-start gap-2 rounded-lg bg-indigo-50 px-3 py-2 text-sm"><DoorOpen className="mt-0.5 h-4 w-4 shrink-0 text-indigo-600" />
                      <div><b>{t('Interview panel: {name}', { name: a.panel.name })}</b>
                        <div className="text-ink-soft">{a.panel.venue || t('Room to be announced')}{a.panel.startsAt ? ` · ${t('from {time}', { time: fmtDateTime(a.panel.startsAt) })}` : ''}</div></div></div>}
                    <div className="flex flex-wrap items-center gap-2">
                      <button className="btn-outline py-1.5 text-sm" onClick={() => setPass(a)}><QrCode className="h-4 w-4" />{t(a.checkedInAt ? 'Checked in' : 'Drive pass')}</button>
                      {(a.slotsOpen || a.slotId) && <button className={a.slotId ? 'btn-outline py-1.5 text-sm' : 'btn-primary py-1.5 text-sm'} onClick={() => setSlots(a)}><Clock className="h-4 w-4" />{t(a.slotId ? 'My slot' : 'Book a slot')}</button>}
                    </div>
                  </div>
                )}
              </div>
            ))}
          </div>
        </>
      )}
    </div>
  )
}
