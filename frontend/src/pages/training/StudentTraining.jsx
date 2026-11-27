import { useState } from 'react'
import { CalendarClock, CheckCircle2, XCircle, MapPin, QrCode, Ban } from 'lucide-react'
import { api } from '../../lib/api'
import { useData, PageLoader, ErrorBox, PageHeader, Pill, Empty, useToast } from '../../components/ui'
import { fmtDateTime } from '../../lib/format'
import { useT } from '../../lib/i18n'

export const CATEGORY = { APTITUDE: 'Aptitude', SOFT_SKILLS: 'Soft skills', TECHNICAL: 'Technical', MOCK_INTERVIEW: 'Mock interviews', OTHER: 'Other' }

export function when(s) {
  const a = new Date(s.startsAt), b = new Date(s.endsAt)
  return `${a.toLocaleDateString('en-IN', { weekday: 'short', day: 'numeric', month: 'short' })}, ${a.toLocaleTimeString('en-IN', { hour: 'numeric', minute: '2-digit' })}–${b.toLocaleTimeString('en-IN', { hour: 'numeric', minute: '2-digit' })}`
}

/** Student: attendance %, the requirement, mark attendance with a code, upcoming and past sessions. */
export default function StudentTraining() {
  const toast = useToast()
  const { t } = useT()
  const { data, loading, error, reload } = useData(() => api.get('/api/student/training'))
  const [code, setCode] = useState('')
  const [busy, setBusy] = useState(false)
  if (loading) return <PageLoader />
  if (error) return <ErrorBox error={error} onRetry={reload} />
  const d = data
  const a = d.attendance
  const need = d.requiredPercent || 0
  const open = d.upcoming.filter((u) => u.state === 'OPEN' && !u.present)
  const submit = async (e) => {
    e.preventDefault()
    if (!open.length) return
    setBusy(true)
    try {
      const r = await api.post(`/api/student/training/${open[0].session.id}/attend`, { code: code.trim() })
      toast(r.alreadyMarked ? t('You were already marked present') : t('Marked present: {title}', { title: r.title })); setCode(''); reload()
    } catch (x) { toast(x.message, 'error') } finally { setBusy(false) }
  }
  const low = need > 0 && a.percent != null && a.percent < need
  return (
    <div className="space-y-6">
      <PageHeader title={t('Training')} subtitle={t('Aptitude, soft-skills and technical sessions run by the placement cell.')} />
      <div className="grid gap-4 md:grid-cols-2">
        <section className={`card p-5 ${low ? 'border-red-200' : ''}`}>
          <div className="text-sm text-ink-soft">{t('Your attendance at compulsory sessions')}</div>
          <div className={`num mt-1 text-4xl font-bold ${low ? 'text-red-700' : 'text-ink'}`}>{a.percent == null ? '—' : `${a.percent}%`}</div>
          <div className="text-sm text-ink-soft">{a.held ? t('{a} of {h} sessions', { a: a.attended, h: a.held }) : t('No compulsory session has taken place yet')}</div>
          {need > 0 && (
            <>
              <div className="relative mt-3 h-2 rounded-full bg-line">
                <div className={`h-full rounded-full ${low ? 'bg-red-500' : 'bg-emerald-500'}`} style={{ width: `${a.percent ?? 0}%` }} />
                <span className="absolute -top-1 h-4 w-0.5 bg-ink" style={{ left: `${need}%` }} title={t('{n}% needed', { n: need })} />
              </div>
              <p className={`mt-2 text-sm ${low ? 'font-semibold text-red-700' : 'text-ink-soft'}`}>
                {low ? t('You need at least {n}% to register for placement drives. Attend the coming sessions to catch up.', { n: need }) : t('At least {n}% is needed to register for placement drives.', { n: need })}
              </p>
            </>
          )}
        </section>
        <section className="card p-5">
          <div className="flex items-center gap-2 font-semibold"><QrCode className="h-5 w-5 text-indigo-600" />{t('Mark your attendance')}</div>
          <p className="mt-1 text-sm text-ink-soft">{t('In the session, scan the QR code on the screen with your phone camera. If it won’t scan, type the 6-digit code shown under it.')}</p>
          {open.length ? (
            <form onSubmit={submit} className="mt-3 flex gap-2">
              <input className="input num w-40 text-center text-lg tracking-[0.3em]" inputMode="numeric" maxLength={6} placeholder="000000" aria-label={t('6-digit code')}
                value={code} onChange={(e) => setCode(e.target.value.replace(/\D/g, ''))} />
              <button className="btn-primary" disabled={busy || code.length !== 6}>{t(busy ? 'Checking…' : 'Mark present')}</button>
            </form>
          ) : <p className="mt-3 text-sm text-ink-faint">{t('Codes work only during a session you’re part of.')}</p>}
          {open.length > 0 && <p className="mt-2 text-xs text-ink-soft">{t('For:')} <b>{open[0].session.title}</b></p>}
        </section>
      </div>

      <section>
        <h2 className="mb-2 font-semibold">{t('Coming up')}</h2>
        {d.upcoming.length === 0 ? <Empty icon={CalendarClock} title={t('No sessions scheduled')}>{t('New sessions appear here and in your notifications.')}</Empty> : (
          <ul className="space-y-2">{d.upcoming.map(({ session: s, state, present }) => (
            <li key={s.id} className="card flex flex-wrap items-center gap-3 p-4">
              <div className="min-w-0 flex-1">
                <div className="flex flex-wrap items-center gap-2"><b>{s.title}</b><Pill tone="indigo">{t(CATEGORY[s.category])}</Pill>{!s.mandatory && <Pill tone="grey">{t('Optional')}</Pill>}{state === 'OPEN' && <Pill tone="open">{t('Now')}</Pill>}</div>
                <div className="mt-0.5 text-sm text-ink-soft">{when(s)}{s.venue && <> · <MapPin className="inline h-3.5 w-3.5" /> {s.venue}</>}{s.trainer && ` · ${s.trainer}`}</div>
              </div>
              {present && <span className="flex items-center gap-1 text-sm font-semibold text-emerald-700"><CheckCircle2 className="h-4 w-4" />{t('Present')}</span>}
            </li>
          ))}</ul>
        )}
      </section>

      {d.past.length > 0 && (
        <section>
          <h2 className="mb-2 font-semibold">{t('Earlier sessions')}</h2>
          <div className="card divide-y divide-line">{d.past.map(({ session: s, present }) => (
            <div key={s.id} className="flex items-center gap-3 px-4 py-3 text-sm">
              {s.cancelled ? <Ban className="h-4 w-4 text-ink-faint" /> : present ? <CheckCircle2 className="h-4 w-4 text-emerald-600" /> : <XCircle className="h-4 w-4 text-red-500" />}
              <div className="min-w-0 flex-1"><b>{s.title}</b> <span className="text-ink-faint">· {when(s)}</span></div>
              <span className={s.cancelled ? 'text-ink-faint' : present ? 'text-emerald-700' : 'text-red-700'}>{t(s.cancelled ? 'Cancelled' : present ? 'Present' : s.mandatory ? 'Absent' : 'Absent (optional)')}</span>
            </div>
          ))}</div>
        </section>
      )}
    </div>
  )
}
