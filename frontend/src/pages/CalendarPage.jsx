import { useMemo, useState } from 'react'
import { googleLink, downloadIcs } from '../lib/calendarExport'
import { Link } from 'react-router-dom'
import { ChevronLeft, ChevronRight, CalendarPlus } from 'lucide-react'
import { api } from '../lib/api'
import { useData, PageLoader, ErrorBox, PageHeader, Tabs } from '../components/ui'
import { fmtTime } from '../lib/format'

export const EVENT_TONE = {
  DEADLINE: { label: 'Registration deadline', bar: 'bg-due', chip: 'bg-due-bg text-due' },
  DRIVE: { label: 'Recruitment drive', bar: 'bg-[#0E9384]', chip: 'bg-[#E0F4F1] text-[#0B6F63]' },
  PRESENTATION: { label: 'Company presentation', bar: 'bg-[#7C5CD6]', chip: 'bg-[#EFEAFB] text-[#5B3FB5]' },
  APTITUDE_TEST: { label: 'Aptitude test', bar: 'bg-soon', chip: 'bg-soon-bg text-soon' },
  TECHNICAL_TEST: { label: 'Technical test', bar: 'bg-soon', chip: 'bg-soon-bg text-soon' },
  GD: { label: 'Group discussion', bar: 'bg-soon', chip: 'bg-soon-bg text-soon' },
  INTERVIEW: { label: 'Interview', bar: 'bg-indigo-600', chip: 'bg-indigo-50 text-indigo-700' },
  RESULT: { label: 'Result', bar: 'bg-ink-soft', chip: 'bg-[#EEF0F5] text-ink-soft' },
  JOINING: { label: 'Joining date', bar: 'bg-open', chip: 'bg-open-bg text-open' },
}
const LEGEND = ['DEADLINE', 'DRIVE', 'APTITUDE_TEST', 'INTERVIEW', 'JOINING']
const WEEKDAYS = ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun']
const key = (d) => `${d.getFullYear()}-${d.getMonth()}-${d.getDate()}`
const startOfWeek = (d) => { const x = new Date(d); const day = (x.getDay() + 6) % 7; x.setDate(x.getDate() - day); x.setHours(0, 0, 0, 0); return x }
const addDays = (d, n) => { const x = new Date(d); x.setDate(x.getDate() + n); return x }

function EventChip({ e, admin }) {
  const t = EVENT_TONE[e.type] || EVENT_TONE.INTERVIEW
  return (
    <Link to={admin ? `/admin/opportunities/${e.opportunityId}` : `/opportunities/${e.opportunityId}`}
      className={`block truncate rounded-md px-1.5 py-0.5 text-[11.5px] font-semibold ${t.chip}`} title={`${e.title} (${fmtTime(e.date)})`}>
      {e.company}
    </Link>
  )
}

export default function CalendarPage({ admin = false }) {
  const { data, loading, error, reload } = useData(() => api.get(admin ? '/api/admin/calendar' : '/api/student/calendar'), [admin])
  const [view, setView] = useState('month')
  const [cursor, setCursor] = useState(() => { const d = new Date(); d.setHours(0, 0, 0, 0); return d })

  const byDay = useMemo(() => {
    const m = {}
    ;(data || []).forEach((e) => { const k = key(new Date(e.date)); (m[k] ||= []).push(e) })
    return m
  }, [data])

  const move = (dir) => {
    const d = new Date(cursor)
    if (view === 'month') d.setMonth(d.getMonth() + dir)
    else d.setDate(d.getDate() + (view === 'week' ? 7 : 1) * dir)
    setCursor(d)
  }
  const today = key(new Date())
  const title = view === 'month' ? cursor.toLocaleDateString('en-IN', { month: 'long', year: 'numeric' })
    : view === 'week' ? `Week of ${startOfWeek(cursor).toLocaleDateString('en-IN', { day: 'numeric', month: 'short' })}`
    : cursor.toLocaleDateString('en-IN', { weekday: 'long', day: 'numeric', month: 'long' })

  if (loading) return <PageLoader />
  if (error) return <ErrorBox error={error} onRetry={reload} />

  let body
  if (view === 'month') {
    const first = new Date(cursor.getFullYear(), cursor.getMonth(), 1)
    const start = startOfWeek(first)
    const days = Array.from({ length: 42 }, (_, i) => addDays(start, i))
    body = (
      <div className="card overflow-hidden">
        <div className="grid grid-cols-7 border-b border-line bg-paper text-center text-xs font-semibold text-ink-soft">{WEEKDAYS.map((d) => <div key={d} className="py-2">{d}</div>)}</div>
        <div className="grid grid-cols-7">
          {days.map((d) => {
            const ev = byDay[key(d)] || []
            const other = d.getMonth() !== cursor.getMonth()
            return (
              <div key={key(d)} className={`min-h-[64px] border-b border-r border-line p-1 sm:min-h-[96px] ${other ? 'bg-paper/60' : ''}`}>
                <button onClick={() => { setCursor(d); setView('day') }}
                  className={`num mb-1 flex h-6 w-6 items-center justify-center rounded-full text-xs font-semibold ${key(d) === today ? 'bg-indigo-600 text-white' : other ? 'text-ink-faint' : ''}`}>{d.getDate()}</button>
                <div className="hidden space-y-0.5 sm:block">
                  {ev.slice(0, 3).map((e, i) => <EventChip key={i} e={e} admin={admin} />)}
                  {ev.length > 3 && <div className="px-1 text-[11px] text-ink-faint">+{ev.length - 3} more</div>}
                </div>
                <div className="flex flex-wrap gap-0.5 sm:hidden">{ev.map((e, i) => <span key={i} className={`h-1.5 w-1.5 rounded-full ${EVENT_TONE[e.type]?.bar}`} />)}</div>
              </div>
            )
          })}
        </div>
      </div>
    )
  } else {
    const days = view === 'week' ? Array.from({ length: 7 }, (_, i) => addDays(startOfWeek(cursor), i)) : [cursor]
    body = (
      <div className="space-y-3">
        {days.map((d) => {
          const ev = (byDay[key(d)] || []).sort((a, b) => a.date.localeCompare(b.date))
          return (
            <div key={key(d)} className="card p-4">
              <div className={`mb-2 font-display font-semibold ${key(d) === today ? 'text-indigo-700' : ''}`}>{d.toLocaleDateString('en-IN', { weekday: 'long', day: 'numeric', month: 'short' })}</div>
              {ev.length === 0 ? <p className="text-sm text-ink-faint">Nothing scheduled.</p> : (
                <ul className="space-y-2">
                  {ev.map((e, i) => (
                    <li key={i}>
                      <Link to={admin ? `/admin/opportunities/${e.opportunityId}` : `/opportunities/${e.opportunityId}`} className="flex items-center gap-3 rounded-lg p-1 hover:bg-paper">
                        <span className="num w-16 shrink-0 text-sm font-semibold">{fmtTime(e.date)}</span>
                        <span className={`h-8 w-1 shrink-0 rounded-full ${EVENT_TONE[e.type]?.bar}`} />
                        <span className="min-w-0 flex-1"><span className="block truncate text-sm font-semibold">{e.title}</span><span className="block truncate text-xs text-ink-soft">{e.role}</span></span>
                        {!admin && <a href={googleLink(e)} target="_blank" rel="noreferrer" onClick={(ev) => ev.stopPropagation()} className="shrink-0 text-xs font-semibold text-indigo-600 hover:underline" title="Add to Google Calendar">+ Google</a>}
                      </Link>
                    </li>
                  ))}
                </ul>
              )}
            </div>
          )
        })}
      </div>
    )
  }

  return (
    <div>
      <PageHeader title="Placement calendar" subtitle={admin ? 'All scheduled placement activity.' : 'Deadlines for drives you can join, plus every test and interview for drives you registered for.'} />
      <Tabs value={view} onChange={setView} tabs={[{ value: 'day', label: 'Day' }, { value: 'week', label: 'Week' }, { value: 'month', label: 'Month' }]} />
      <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
        <div className="flex items-center gap-1">
          <button className="btn-outline p-2" onClick={() => move(-1)} aria-label="Previous"><ChevronLeft className="h-4 w-4" /></button>
          <button className="btn-outline px-3 py-2" onClick={() => setCursor(new Date())}>Today</button>
          <button className="btn-outline p-2" onClick={() => move(1)} aria-label="Next"><ChevronRight className="h-4 w-4" /></button>
          <h2 className="ml-2 font-display text-lg font-semibold">{title}</h2>
        </div>
        <div className="flex flex-wrap items-center gap-3 text-xs text-ink-soft">
          {!admin && data?.length > 0 && <button className="btn-outline px-3 py-1.5 text-sm" onClick={() => downloadIcs(data.filter((e) => new Date(e.date) >= new Date(Date.now() - 86400000)))} title="Import into Google Calendar, Outlook or your phone"><CalendarPlus className="h-4 w-4" />Download .ics</button>}
          {LEGEND.map((t) => <span key={t} className="flex items-center gap-1.5"><span className={`h-2.5 w-2.5 rounded-full ${EVENT_TONE[t].bar}`} />{EVENT_TONE[t].label.replace('Registration ', '')}</span>)}
        </div>
      </div>
      {body}
    </div>
  )
}
