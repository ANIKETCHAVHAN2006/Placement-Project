import { useState } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import { Plus, CalendarClock, Download, Users } from 'lucide-react'
import { api } from '../../lib/api'
import { useAuth } from '../../lib/auth'
import { useData, PageLoader, ErrorBox, PageHeader, Tabs, Pill, Modal, Field, Empty, useToast } from '../../components/ui'
import { DEPARTMENTS, shortDept } from '../../lib/format'
import { exportXlsx } from '../../lib/exporters'
import { CATEGORY, when } from './StudentTraining'

const STATE = { OPEN: ['open', 'Now'], UPCOMING: ['indigo', 'Upcoming'], ENDED: ['grey', 'Ended'], CANCELLED: ['due', 'Cancelled'] }

function toLocalInput(d) {
  const x = new Date(d.getTime() - d.getTimezoneOffset() * 60000)
  return x.toISOString().slice(0, 16)
}

/** Create / edit a session. Coordinators' sessions are always for their own branch (the server enforces it). */
export function SessionForm({ open, onClose, onSaved, initial }) {
  const { user } = useAuth()
  const toast = useToast()
  const coordinator = user.role === 'COORDINATOR'
  const start = new Date(); start.setDate(start.getDate() + 1); start.setHours(10, 0, 0, 0)
  const [f, setF] = useState(() => initial ? { ...initial, startsAt: initial.startsAt.slice(0, 16), endsAt: initial.endsAt.slice(0, 16), passoutYear: initial.passoutYear || '' } : {
    title: '', category: 'APTITUDE', description: '', startsAt: toLocalInput(start), endsAt: toLocalInput(new Date(start.getTime() + 2 * 3600000)),
    venue: '', trainer: '', departments: coordinator ? [user.department] : [], passoutYear: '', mandatory: true, notifyStudents: true,
  })
  const [busy, setBusy] = useState(false)
  const set = (k) => (e) => setF({ ...f, [k]: e.target.type === 'checkbox' ? e.target.checked : e.target.value })
  const toggleDept = (d) => setF({ ...f, departments: f.departments.includes(d) ? f.departments.filter((x) => x !== d) : [...f.departments, d] })
  const year = new Date().getFullYear()
  const save = async () => {
    setBusy(true)
    try {
      const body = { ...f, passoutYear: f.passoutYear ? Number(f.passoutYear) : null }
      const r = initial ? await api.put(`/api/staff/training/${initial.id}`, body) : await api.post('/api/staff/training', body)
      toast(initial ? 'Saved' : f.notifyStudents ? 'Session created and students notified' : 'Session created'); onSaved(r)
    } catch (e) { toast(e.message, 'error') } finally { setBusy(false) }
  }
  return (
    <Modal open={open} onClose={onClose} title={initial ? 'Edit session' : 'New training session'} wide
      footer={<><button className="btn-outline" onClick={onClose}>Cancel</button><button className="btn-primary" disabled={busy || !f.title.trim()} onClick={save}>{busy ? 'Saving…' : initial ? 'Save' : 'Create session'}</button></>}>
      <div className="grid gap-4 sm:grid-cols-2">
        <Field label="Title" className="sm:col-span-2"><input className="input" value={f.title} onChange={set('title')} placeholder="Quantitative aptitude: percentages and ratios" maxLength={150} /></Field>
        <Field label="Type"><select className="input" value={f.category} onChange={set('category')}>{Object.entries(CATEGORY).map(([k, v]) => <option key={k} value={k}>{v}</option>)}</select></Field>
        <Field label="Trainer"><input className="input" value={f.trainer || ''} onChange={set('trainer')} placeholder="Name or company" /></Field>
        <Field label="Starts"><input className="input" type="datetime-local" value={f.startsAt} onChange={set('startsAt')} /></Field>
        <Field label="Ends"><input className="input" type="datetime-local" value={f.endsAt} onChange={set('endsAt')} /></Field>
        <Field label="Venue"><input className="input" value={f.venue || ''} onChange={set('venue')} placeholder="Seminar Hall, Block A" /></Field>
        <Field label="Batch (pass-out year)" hint="Empty = every batch">
          <select className="input" value={f.passoutYear} onChange={set('passoutYear')}><option value="">Every batch</option>{[year, year + 1, year + 2, year + 3].map((y) => <option key={y} value={y}>{y}</option>)}</select>
        </Field>
        <Field label="Branches" hint={coordinator ? 'Your branch' : 'None ticked = every branch'} className="sm:col-span-2">
          <div className="flex flex-wrap gap-1.5">{DEPARTMENTS.map((d) => (
            <button type="button" key={d} disabled={coordinator} onClick={() => toggleDept(d)}
              className={`rounded-full border px-3 py-1 text-sm ${f.departments.includes(d) ? 'border-indigo-600 bg-indigo-50 text-indigo-700' : 'border-line text-ink-soft'} disabled:opacity-60`}>{shortDept(d)}</button>
          ))}</div>
        </Field>
        <Field label="About (optional)" className="sm:col-span-2"><textarea className="input" rows={2} value={f.description || ''} onChange={set('description')} /></Field>
        <label className="flex items-start gap-2 text-sm sm:col-span-2"><input type="checkbox" className="mt-1 accent-indigo-600" checked={f.mandatory} onChange={set('mandatory')} />
          <span><b>Compulsory.</b> Counts towards the minimum training attendance for placement eligibility (Settings → Placement policy).</span></label>
        {!initial && <label className="flex items-center gap-2 text-sm sm:col-span-2"><input type="checkbox" className="accent-indigo-600" checked={f.notifyStudents} onChange={set('notifyStudents')} />Notify the students it’s for</label>}
      </div>
    </Modal>
  )
}

function Sessions() {
  const nav = useNavigate()
  const { data, loading, error, reload } = useData(() => api.get('/api/staff/training'))
  const [form, setForm] = useState(false)
  if (loading) return <PageLoader />
  if (error) return <ErrorBox error={error} onRetry={reload} />
  return (
    <div className="space-y-3">
      <div className="flex justify-end"><button className="btn-primary" onClick={() => setForm(true)}><Plus className="h-4 w-4" />New session</button></div>
      {data.length === 0 ? <Empty icon={CalendarClock} title="No training sessions yet">Create a session; students see it on their Training page and attendance is taken by QR code.</Empty> : (
        <div className="card overflow-x-auto">
          <table className="w-full text-sm">
            <thead className="text-left text-xs text-ink-faint"><tr><th className="px-4 py-2">Session</th><th className="px-4 py-2">When</th><th className="px-4 py-2">For</th><th className="px-4 py-2 text-right">Present</th></tr></thead>
            <tbody>{data.map(({ session: s, present, expected, state }) => (
              <tr key={s.id} className="cursor-pointer border-t border-line hover:bg-paper" onClick={() => nav(`/staff/training/${s.id}`)}>
                <td className="px-4 py-2.5"><Link to={`/staff/training/${s.id}`} className="font-semibold hover:underline" onClick={(e) => e.stopPropagation()}>{s.title}</Link>
                  <div className="mt-0.5 flex flex-wrap gap-1"><Pill tone={STATE[state][0]}>{STATE[state][1]}</Pill><Pill tone="grey">{CATEGORY[s.category]}</Pill>{!s.mandatory && <Pill tone="grey">Optional</Pill>}</div></td>
                <td className="whitespace-nowrap px-4 py-2.5">{when(s)}<div className="text-xs text-ink-faint">{s.venue}</div></td>
                <td className="px-4 py-2.5 text-ink-soft">{s.departments.length ? s.departments.map(shortDept).join(', ') : 'All branches'}{s.passoutYear ? ` · ${s.passoutYear}` : ''}</td>
                <td className="num whitespace-nowrap px-4 py-2.5 text-right">{state === 'UPCOMING' || state === 'CANCELLED' ? <span className="text-ink-faint">{expected} invited</span> : <><b>{present}</b> / {expected}</>}</td>
              </tr>
            ))}</tbody>
          </table>
        </div>
      )}
      {form && <SessionForm open onClose={() => setForm(false)} onSaved={(s) => { setForm(false); nav(`/staff/training/${s.id}`) }} />}
    </div>
  )
}

function Report() {
  const year = new Date().getFullYear()
  const [batch, setBatch] = useState(String(year + 1))
  const [dept, setDept] = useState('')
  const [onlyLow, setOnlyLow] = useState(true)
  const { data, loading, error, reload } = useData(() => api.get(`/api/staff/training/report?passoutYear=${batch}${dept ? `&department=${encodeURIComponent(dept)}` : ''}`), [batch, dept])
  const need = data?.requiredPercent || 0
  const rows = data ? data.students.filter((r) => !onlyLow || !need || r.percent < need) : []
  const cols = [['prn', 'PRN'], ['name', 'Name'], ['department', 'Branch'], ['attended', 'Attended'], ['held', 'Held'], ['percent', 'Attendance %']].map(([key, label]) => ({ key, label }))
  return (
    <div className="space-y-3">
      <div className="flex flex-wrap items-end gap-3">
        <Field label="Batch"><select className="input" value={batch} onChange={(e) => setBatch(e.target.value)}>{[year - 1, year, year + 1, year + 2, year + 3].map((y) => <option key={y}>{y}</option>)}</select></Field>
        <Field label="Branch"><select className="input" value={dept} onChange={(e) => setDept(e.target.value)}><option value="">All</option>{DEPARTMENTS.map((d) => <option key={d}>{d}</option>)}</select></Field>
        {need > 0 && <label className="mb-2 flex items-center gap-2 text-sm"><input type="checkbox" className="accent-indigo-600" checked={onlyLow} onChange={(e) => setOnlyLow(e.target.checked)} />Only below {need}%</label>}
        <button className="btn-outline mb-0.5 ml-auto" disabled={!rows.length} onClick={() => exportXlsx(`training-attendance-${batch}`, rows, cols)}><Download className="h-4 w-4" />Excel</button>
      </div>
      {loading ? <PageLoader /> : error ? <ErrorBox error={error} onRetry={reload} /> : rows.length === 0
        ? <Empty icon={Users} title={need && onlyLow ? `Everyone is at ${need}% or above` : 'No attendance yet'}>{need ? '' : 'Set a minimum under Settings → Placement policy to block registration below it.'}</Empty>
        : (
          <div className="card overflow-x-auto">
            <table className="w-full text-sm">
              <thead className="text-left text-xs text-ink-faint"><tr><th className="px-4 py-2">Student</th><th className="px-4 py-2">Branch</th><th className="px-4 py-2 text-right">Sessions</th><th className="px-4 py-2 text-right">Attendance</th></tr></thead>
              <tbody>{rows.map((r) => (
                <tr key={r.prn} className="border-t border-line">
                  <td className="px-4 py-2"><b>{r.name}</b> <span className="text-ink-faint">{r.prn}</span></td>
                  <td className="px-4 py-2">{shortDept(r.department)}</td>
                  <td className="num px-4 py-2 text-right">{r.attended} / {r.held}</td>
                  <td className={`num px-4 py-2 text-right font-semibold ${need && r.percent < need ? 'text-red-700' : ''}`}>{r.percent}%</td>
                </tr>
              ))}</tbody>
            </table>
          </div>
        )}
    </div>
  )
}

export default function StaffTraining() {
  const [params, setParams] = useSearchParams()
  const tab = params.get('tab') || 'sessions'
  return (
    <div>
      <PageHeader title="Training" subtitle="Sessions, QR attendance and who is falling behind." />
      <Tabs value={tab} onChange={(t) => setParams({ tab: t })} tabs={[{ value: 'sessions', label: 'Sessions' }, { value: 'report', label: 'Attendance report' }]} />
      {tab === 'report' ? <Report /> : <Sessions />}
    </div>
  )
}
