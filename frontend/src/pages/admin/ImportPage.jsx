import { useEffect, useMemo, useState } from 'react'
import { Link } from 'react-router-dom'
import { Inbox, Wand2, CheckCircle2, XCircle, AlertTriangle, ExternalLink, Upload, Send, Users, Megaphone, RefreshCw } from 'lucide-react'
import { api, qs } from '../../lib/api'
import { useAuth } from '../../lib/auth'
import { useData, PageLoader, ErrorBox, PageHeader, Pill, Field, Tabs, useToast, Empty } from '../../components/ui'
import { fmtDateTime, shortDept, APP_LABEL, JOB_TYPES } from '../../lib/format'

export const CATEGORY = {
  NEW_DRIVE: ['indigo', 'New drive'], DRIVE_UPDATE: ['soon', 'Update'], SHORTLIST: ['open', 'Shortlist'], SELECTION: ['open', 'Selection'],
  EVENT: ['grey', 'Event'], SCHOLARSHIP: ['grey', 'Scholarship'], VOLUNTEER: ['grey', 'Volunteers'], NOTICE: ['grey', 'Notice'],
}
const STATUS = { AI_EXTRACTED: ['indigo', 'Extracted'], PENDING_VERIFICATION: ['soon', 'Waiting for review'], VERIFIED: ['indigo', 'Draft created'], PUBLISHED: ['open', 'Done'], REJECTED: ['grey', 'Ignored'] }
const pending = (s) => s === 'PENDING_VERIFICATION' || s === 'AI_EXTRACTED'
const toLocal = (s) => (s ? s.slice(0, 16) : '')
const fromLocal = (s) => (s ? `${s}:00` : null)
const num = (v) => (v === '' ? null : Number(v))

function Chips({ options, value, onChange, format = (x) => x, highlight }) {
  const toggle = (o) => onChange(value.includes(o) ? value.filter((y) => y !== o) : [...value, o])
  return (
    <div className={`flex flex-wrap gap-1.5 rounded-xl ${highlight ? 'bg-soon-bg/50 p-1' : ''}`}>
      {options.map((o) => (
        <button type="button" key={o} onClick={() => toggle(o)} aria-pressed={value.includes(o)}
          className={`rounded-full border px-2.5 py-0.5 text-xs font-medium ${value.includes(o) ? 'border-indigo-600 bg-indigo-600 text-white' : 'border-line bg-white text-ink-soft'}`}>{format(o)}</button>
      ))}
    </div>
  )
}

/* ---------------------------------------------------------------- new drive */
function DriveForm({ x, setX, editable }) {
  const { meta } = useAuth()
  const low = new Set(x.lowConfidenceFields || [])
  const set = (k, conv = (v) => v) => (e) => setX({ ...x, [k]: conv(e.target.type === 'checkbox' ? e.target.checked : e.target.value) })
  const flag = (k) => (low.has(k) ? 'border-soon bg-soon-bg/40' : '')
  return (
    <fieldset disabled={!editable} className="grid gap-3 sm:grid-cols-2">
      <Field label="Company"><input className={`input ${flag('companyName')}`} value={x.companyName || ''} onChange={set('companyName')} /></Field>
      <Field label="Role"><input className={`input ${flag('role')}`} value={x.role || ''} onChange={set('role')} /></Field>
      <Field label="Type"><select className="input" value={x.jobType || 'FULL_TIME'} onChange={set('jobType')}>{Object.entries(JOB_TYPES).map(([k, v]) => <option key={k} value={k}>{v}</option>)}</select></Field>
      <Field label="Location"><input className={`input ${flag('location')}`} value={x.location || ''} onChange={set('location')} /></Field>
      <Field label="Package (LPA)" hint="Lowest, if a range"><input className={`input ${flag('package')}`} type="number" step="0.01" value={x.packageLpa ?? ''} onChange={set('packageLpa', num)} /></Field>
      <Field label="Package up to (LPA)"><input className="input" type="number" step="0.01" value={x.packageMaxLpa ?? ''} onChange={set('packageMaxLpa', num)} /></Field>
      <Field label="Stipend (₹/month)"><input className={`input ${flag('package')}`} type="number" value={x.stipendPerMonth ?? ''} onChange={set('stipendPerMonth', num)} /></Field>
      <Field label="PPO package (LPA)"><input className="input" type="number" step="0.01" value={x.ppoPackageLpa ?? ''} onChange={set('ppoPackageLpa', num)} /></Field>
      <Field label="Duration"><input className="input" value={x.duration || ''} onChange={set('duration')} /></Field>
      <Field label="Vacancies"><input className="input" type="number" value={x.vacancies ?? ''} onChange={set('vacancies', num)} /></Field>
      <Field label="Pass-out years" hint="Comma separated"><input className={`input ${flag('passoutYears')}`} value={(x.passoutYears || []).join(',')} onChange={(e) => setX({ ...x, passoutYears: e.target.value.split(',').map((s) => parseInt(s, 10)).filter(Boolean) })} /></Field>
      <Field label="Minimum CGPA"><input className="input" type="number" step="0.01" value={x.minCgpa ?? ''} onChange={set('minCgpa', num)} /></Field>
      <Field label="Minimum percentage"><input className="input" type="number" step="0.1" value={x.minPercentage ?? ''} onChange={set('minPercentage', num)} /></Field>
      <Field label="Gender (only if officially specified)"><select className="input" value={x.genderRestriction || ''} onChange={set('genderRestriction', (v) => v || null)}><option value="">No restriction</option><option>Female</option><option>Male</option></select></Field>
      <Field label="Drive date"><input className="input" type="datetime-local" value={toLocal(x.driveDate)} onChange={set('driveDate', fromLocal)} /></Field>
      <Field label="Registration deadline"><input className={`input ${flag('registrationDeadline')}`} type="datetime-local" value={toLocal(x.registrationDeadline)} onChange={set('registrationDeadline', fromLocal)} /></Field>
      <Field label="Test date"><input className="input" type="datetime-local" value={toLocal(x.testDate)} onChange={set('testDate', fromLocal)} /></Field>
      <Field label="Interview date"><input className="input" type="datetime-local" value={toLocal(x.interviewDate)} onChange={set('interviewDate', fromLocal)} /></Field>
      <Field label="College registration link"><input className="input" value={x.applicationLink || ''} onChange={set('applicationLink')} /></Field>
      <Field label="Company registration link"><input className="input" value={x.companyRegistrationLink || ''} onChange={set('companyRegistrationLink')} /></Field>
      <label className="flex items-center gap-2 text-sm"><input type="checkbox" className="accent-indigo-600" checked={!!x.unplacedOnly} onChange={set('unplacedOnly')} />Only unplaced students</label>
      <Field label="Contact"><input className="input" value={x.contactPerson || ''} onChange={set('contactPerson')} /></Field>
      <div className="sm:col-span-2">
        <span className="label">Departments (none selected = all)</span>
        <Chips options={meta.departments} value={x.departments || []} onChange={(v) => setX({ ...x, departments: v })} format={shortDept} highlight={low.has('departments')} />
      </div>
      <div className="sm:col-span-2">
        <span className="label">Colleges (none selected = all)</span>
        <Chips options={meta.colleges} value={x.colleges || []} onChange={(v) => setX({ ...x, colleges: v })} />
      </div>
      <Field label="Service bond" className="sm:col-span-2"><input className="input" value={x.bondDetails || ''} onChange={set('bondDetails')} /></Field>
      <Field label="Other requirements" className="sm:col-span-2"><textarea className="input" value={x.otherRequirements || ''} onChange={set('otherRequirements')} /></Field>
      <Field label="Instructions for students" className="sm:col-span-2"><textarea className="input" value={x.instructions || ''} onChange={set('instructions')} /></Field>
    </fieldset>
  )
}

/* ---------------------------------------------------------------- update */
function UpdatePanel({ item, ctx, x, setX, run, busy }) {
  const opps = ctx?.opportunities || []
  const [oppId, setOppId] = useState('')
  const [title, setTitle] = useState(x.headline || '')
  const [message, setMessage] = useState((x.cleanedText || '').slice(0, 900))
  const [notifyEligible, setNotifyEligible] = useState(false)
  useEffect(() => { const m = opps.find((o) => o.match); setOppId(m ? String(m.id) : '') }, [ctx]) // eslint-disable-line react-hooks/exhaustive-deps
  const set = (k) => (e) => setX({ ...x, [k]: fromLocal(e.target.value) })
  return (
    <div className="space-y-3">
      <Field label="Drive this update belongs to" hint={opps.some((o) => o.match) ? 'Matched by company name' : 'No drive matched the company. Pick one, or verify the original drive first.'}>
        <select className="input" value={oppId} onChange={(e) => setOppId(e.target.value)}>
          <option value="">Choose a drive…</option>
          {opps.map((o) => <option key={o.id} value={o.id}>{o.match ? '★ ' : ''}{o.company}, {o.role} ({o.status.toLowerCase()}, {o.registered} registered)</option>)}
        </select>
      </Field>
      <div className="grid gap-3 sm:grid-cols-2">
        <Field label="Drive date"><input className="input" type="datetime-local" value={toLocal(x.driveDate)} onChange={set('driveDate')} /></Field>
        <Field label="Registration deadline"><input className="input" type="datetime-local" value={toLocal(x.registrationDeadline)} onChange={set('registrationDeadline')} /></Field>
        <Field label="Test date"><input className="input" type="datetime-local" value={toLocal(x.testDate)} onChange={set('testDate')} /></Field>
        <Field label="Interview date"><input className="input" type="datetime-local" value={toLocal(x.interviewDate)} onChange={set('interviewDate')} /></Field>
      </div>
      <p className="text-xs text-ink-soft">Dates you fill in here replace the drive’s dates. Leave a date empty to keep the current one.</p>
      <Field label="Notification title"><input className="input" value={title} onChange={(e) => setTitle(e.target.value)} /></Field>
      <Field label="Notification message"><textarea className="input min-h-[110px]" value={message} onChange={(e) => setMessage(e.target.value)} /></Field>
      <label className="flex items-center gap-2 text-sm"><input type="checkbox" className="accent-indigo-600" checked={notifyEligible} onChange={(e) => setNotifyEligible(e.target.checked)} />Also notify eligible students who haven’t registered (for reminders)</label>
      <button className="btn-primary" disabled={busy || !oppId} onClick={() => run(() => api.post(`/api/admin/imports/${item.notice.id}/apply-update`, { opportunityId: Number(oppId), fields: x, title, message, notifyEligible }),
        (r) => `Update applied${r.changed.length ? ` (${r.changed.join(', ')})` : ''}. ${r.notified} students notified.`)}>
        <Send className="h-4 w-4" />Apply update and notify
      </button>
    </div>
  )
}

/* ---------------------------------------------------------------- shortlist / selection */
function ListPanel({ item, ctx, x, run, busy }) {
  const selection = item.notice.category === 'SELECTION'
  const opps = ctx?.opportunities || []
  const people = ctx?.people || []
  const [oppId, setOppId] = useState('')
  const [status, setStatus] = useState(selection ? 'SELECTED' : 'SHORTLISTED')
  const [chosen, setChosen] = useState({}) // index -> studentId
  const [direct, setDirect] = useState({ companyName: x.companyName || '', role: x.role || '', jobType: x.jobType || (x.stipendPerMonth ? 'INTERNSHIP' : 'FULL_TIME'), packageLpa: x.packageLpa ?? '', stipendPerMonth: x.stipendPerMonth ?? '', location: x.location || '' })
  useEffect(() => {
    const m = opps.find((o) => o.match); setOppId(m ? String(m.id) : '')
    const c = {}; people.forEach((p, i) => { if (p.match === 'email' || p.match === 'name') c[i] = p.students[0].id }); setChosen(c)
  }, [ctx]) // eslint-disable-line react-hooks/exhaustive-deps
  const ids = Object.values(chosen).filter(Boolean)
  const matched = people.filter((p) => p.match === 'email' || p.match === 'name').length
  const submit = () => run(() => api.post(`/api/admin/imports/${item.notice.id}/apply-list`, oppId
    ? { opportunityId: Number(oppId), studentIds: ids, status }
    : { studentIds: ids, status, ...direct, packageLpa: num(direct.packageLpa), stipendPerMonth: num(direct.stipendPerMonth) }),
  (r) => `${r.updated} students updated${r.placements ? `, ${r.placements} placements recorded` : ''}.`)
  return (
    <div className="space-y-3">
      <div className="grid gap-3 sm:grid-cols-2">
        <Field label="Drive">
          <select className="input" value={oppId} onChange={(e) => setOppId(e.target.value)}>
            <option value="">{selection ? 'Not in the system: record placements directly' : 'Choose a drive…'}</option>
            {opps.map((o) => <option key={o.id} value={o.id}>{o.match ? '★ ' : ''}{o.company}, {o.role}</option>)}
          </select>
        </Field>
        <Field label="Set status to">
          <select className="input" value={status} onChange={(e) => setStatus(e.target.value)}>
            {['SHORTLISTED', 'TEST', 'TECHNICAL_INTERVIEW', 'HR_INTERVIEW', 'SELECTED', 'REJECTED', 'WAITLISTED'].map((s) => <option key={s} value={s}>{APP_LABEL[s]}</option>)}
          </select>
        </Field>
      </div>
      {!oppId && selection && (
        <div className="grid gap-3 rounded-xl bg-paper p-3 sm:grid-cols-3">
          <Field label="Company"><input className="input" value={direct.companyName} onChange={(e) => setDirect({ ...direct, companyName: e.target.value })} /></Field>
          <Field label="Role"><input className="input" value={direct.role} onChange={(e) => setDirect({ ...direct, role: e.target.value })} /></Field>
          <Field label="Type"><select className="input" value={direct.jobType} onChange={(e) => setDirect({ ...direct, jobType: e.target.value })}>{Object.entries(JOB_TYPES).map(([k, v]) => <option key={k} value={k}>{v}</option>)}</select></Field>
          <Field label="Package (LPA)"><input className="input" type="number" step="0.01" value={direct.packageLpa} onChange={(e) => setDirect({ ...direct, packageLpa: e.target.value })} /></Field>
          <Field label="Stipend (₹/month)"><input className="input" type="number" value={direct.stipendPerMonth} onChange={(e) => setDirect({ ...direct, stipendPerMonth: e.target.value })} /></Field>
          <Field label="Location"><input className="input" value={direct.location} onChange={(e) => setDirect({ ...direct, location: e.target.value })} /></Field>
        </div>
      )}
      <p className="text-sm text-ink-soft"><b className="num text-ink">{matched}</b> of <span className="num">{people.length}</span> names matched to student accounts. Unmatched names are students who haven’t logged in to the portal yet, or spelled differently in the ERP.</p>
      <div className="table-wrap max-h-[420px] overflow-y-auto rounded-xl border border-line">
        <table className="tbl">
          <thead className="sticky top-0 bg-white"><tr><th /><th>Name in message</th><th>Student account</th></tr></thead>
          <tbody>
            {people.map((p, i) => (
              <tr key={i}>
                <td><input type="checkbox" className="accent-indigo-600" aria-label={`Include ${p.name}`} disabled={!p.students.length} checked={!!chosen[i]}
                  onChange={(e) => setChosen({ ...chosen, [i]: e.target.checked ? p.students[0].id : null })} /></td>
                <td><div className="font-medium">{p.name}</div>{(p.email || p.note) && <div className="text-xs text-ink-faint">{[p.email, p.note].filter(Boolean).join(', ')}</div>}</td>
                <td>
                  {p.students.length === 0 ? <span className="text-xs text-ink-faint">No match</span>
                    : p.students.length === 1 ? <span className="text-sm">{p.students[0].name} <span className="num text-xs text-ink-faint">{p.students[0].prn}, {shortDept(p.students[0].department)}</span>{p.match === 'email' && <Pill tone="open" className="ml-1">email</Pill>}</span>
                    : <select className="input py-1 text-xs" value={chosen[i] || ''} onChange={(e) => setChosen({ ...chosen, [i]: Number(e.target.value) || null })}>
                        <option value="">{p.students.length} possible students…</option>
                        {p.students.map((s) => <option key={s.id} value={s.id}>{s.name} ({s.prn}, {shortDept(s.department)})</option>)}
                      </select>}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      <button className="btn-primary" disabled={busy || !ids.length || (!oppId && !(selection && direct.companyName))} onClick={submit}>
        <Users className="h-4 w-4" />Update {ids.length} {ids.length === 1 ? 'student' : 'students'}
      </button>
    </div>
  )
}

/* ---------------------------------------------------------------- announcement */
function AnnouncePanel({ item, x, run, busy }) {
  const { meta } = useAuth()
  const [title, setTitle] = useState(x.headline || '')
  const [message, setMessage] = useState((x.cleanedText || '').slice(0, 1800))
  const [departments, setDepartments] = useState(x.departments || [])
  const [years, setYears] = useState(x.passoutYears || [])
  const [colleges, setColleges] = useState(x.colleges || [])
  const allYears = [...new Set([2026, 2027, 2028, 2029, ...(x.passoutYears || [])])].sort()
  return (
    <div className="space-y-3">
      <Field label="Title"><input className="input" value={title} onChange={(e) => setTitle(e.target.value)} /></Field>
      <Field label="Message"><textarea className="input min-h-[150px]" value={message} onChange={(e) => setMessage(e.target.value)} /></Field>
      <div><span className="label">Departments (none = all)</span><Chips options={meta.departments} value={departments} onChange={setDepartments} format={shortDept} /></div>
      <div><span className="label">Batches (none = all)</span><Chips options={allYears} value={years} onChange={setYears} /></div>
      <div><span className="label">Colleges (none = all)</span><Chips options={meta.colleges} value={colleges} onChange={setColleges} /></div>
      <button className="btn-primary" disabled={busy || !title} onClick={() => run(() => api.post(`/api/admin/imports/${item.notice.id}/announce`, { title, message, departments, passoutYears: years, colleges }), (r) => `Sent to ${r.sent} students.`)}>
        <Megaphone className="h-4 w-4" />Send announcement
      </button>
    </div>
  )
}

/* ---------------------------------------------------------------- review shell */
function Review({ item, onDone }) {
  const toast = useToast()
  const [x, setX] = useState(item.extracted)
  const [ctx, setCtx] = useState(null)
  const [busy, setBusy] = useState(false)
  const [err, setErr] = useState(null)
  const n = item.notice
  const editable = pending(n.status)
  const cat = n.category || x.category || 'NEW_DRIVE'
  useEffect(() => { setX(item.extracted); setErr(null); setCtx(null) }, [item])
  useEffect(() => {
    if (editable && ['DRIVE_UPDATE', 'SHORTLIST', 'SELECTION'].includes(cat)) api.get(`/api/admin/imports/${n.id}/context`).then(setCtx).catch(setErr)
  }, [n.id, cat, editable])

  const run = async (fn, msg) => {
    setBusy(true); setErr(null)
    try { const r = await fn(); toast(typeof msg === 'function' ? msg(r) : msg); onDone(); return r } catch (e) { setErr(e) } finally { setBusy(false) }
  }
  const changeType = (category) => run(() => api.post(`/api/admin/imports/${n.id}/category`, { category }), 'Type changed')

  return (
    <div className="space-y-4">
      <div className="card p-4">
        <div className="mb-2 flex flex-wrap items-start justify-between gap-2">
          <div className="min-w-0 flex-1 text-sm font-semibold">{n.headline || n.subject || 'Message'}</div>
          <span className="num text-xs text-ink-faint">{fmtDateTime(n.receivedAt)}</span>
        </div>
        <div className="flex flex-wrap items-center gap-2 text-xs text-ink-soft">
          <Pill tone={STATUS[n.status][0]}>{STATUS[n.status][1]}</Pill>
          {n.sender && <span>From {n.sender}</span>}
          {n.duplicateCount > 0 && <span>Received {n.duplicateCount + 1} times; duplicates were skipped</span>}
          <span>Confidence <b className="num">{Math.round((n.confidence || 0) * 100)}%</b></span>
        </div>
        <div className="mt-3 flex flex-wrap items-center gap-2">
          <label className="text-sm text-ink-soft" htmlFor="cat">Type</label>
          <select id="cat" className="input w-auto py-1.5" value={cat} disabled={!editable || busy} onChange={(e) => changeType(e.target.value)}>
            {Object.entries(CATEGORY).map(([k, [, l]]) => <option key={k} value={k}>{l}</option>)}
          </select>
        </div>
        {(x.warnings || []).length > 0 && editable && (
          <ul className="mt-3 space-y-1 rounded-lg bg-soon-bg px-3 py-2 text-[13px] text-soon">
            {x.warnings.map((w) => <li key={w} className="flex gap-2"><AlertTriangle className="mt-0.5 h-3.5 w-3.5 shrink-0" />{w}</li>)}
          </ul>
        )}
        <details className="mt-3">
          <summary className="cursor-pointer text-sm font-semibold text-ink-soft">Original message (kept for reference)</summary>
          <pre className="mt-2 max-h-72 overflow-auto whitespace-pre-wrap rounded-lg bg-paper p-3 font-sans text-[13px] text-ink-soft">{n.rawText}</pre>
        </details>
      </div>

      <div className="card p-4">
        {!editable ? (
          <div className="flex flex-wrap items-center gap-2 text-sm">
            <span className="text-ink-soft">{n.reviewedBy ? `Reviewed by ${n.reviewedBy}, ${fmtDateTime(n.reviewedAt)}.` : ''} {n.reviewNotes}</span>
            {n.opportunityId && <Link className="btn-outline" to={`/admin/opportunities/${n.opportunityId}`}><ExternalLink className="h-4 w-4" />Open drive</Link>}
            {n.status === 'VERIFIED' && <button className="btn-primary" onClick={() => run(() => api.post(`/api/admin/opportunities/${n.opportunityId}/publish`), 'Published. Eligible students notified.')}>Publish to students</button>}
          </div>
        ) : (
          <>
            <h3 className="mb-3 font-display font-semibold">
              {{ NEW_DRIVE: 'Check the drive details', DRIVE_UPDATE: 'Attach this update to its drive', SHORTLIST: 'Update the shortlisted students', SELECTION: 'Record the selected students' }[cat] || 'Send as an announcement'}
            </h3>
            {cat === 'NEW_DRIVE' && <>
              {(x.lowConfidenceFields || []).length > 0 && <p className="mb-3 text-[13px] text-soon">Highlighted fields were not found in the message.</p>}
              <DriveForm x={x} setX={setX} editable={editable} />
              <div className="mt-4 flex flex-wrap gap-2">
                <button className="btn-primary" disabled={busy} onClick={() => run(() => api.post(`/api/admin/imports/${n.id}/verify`, x), 'Verified. A draft opportunity was created.')}><CheckCircle2 className="h-4 w-4" />Verify and create draft</button>
                <button className="btn-outline" disabled={busy} onClick={() => run(() => api.put(`/api/admin/imports/${n.id}`, x), 'Changes saved')}>Save changes</button>
              </div>
            </>}
            {cat === 'DRIVE_UPDATE' && <UpdatePanel item={item} ctx={ctx} x={x} setX={setX} run={run} busy={busy} />}
            {(cat === 'SHORTLIST' || cat === 'SELECTION') && (ctx ? <ListPanel item={item} ctx={ctx} x={x} run={run} busy={busy} /> : <PageLoader />)}
            {['EVENT', 'SCHOLARSHIP', 'VOLUNTEER', 'NOTICE'].includes(cat) && <AnnouncePanel item={item} x={x} run={run} busy={busy} />}
            <div className="mt-4 flex flex-wrap gap-2 border-t border-line pt-3">
              <button className="btn-ghost" disabled={busy} onClick={() => run(() => api.post(`/api/admin/imports/${n.id}/re-extract`), 'Re-extracted')}><Wand2 className="h-4 w-4" />Re-extract</button>
              <button className="btn-danger" disabled={busy} onClick={() => { const notes = window.prompt('Reason for ignoring (optional)'); if (notes !== null) run(() => api.post(`/api/admin/imports/${n.id}/reject`, { notes }), 'Ignored') }}><XCircle className="h-4 w-4" />Ignore</button>
            </div>
          </>
        )}
        <div className="mt-3"><ErrorBox error={err} /></div>
      </div>
    </div>
  )
}

/* ---------------------------------------------------------------- page */
export default function ImportPage({ source }) {
  const toast = useToast()
  const [tab, setTab] = useState('PENDING')
  const [type, setType] = useState('')
  const { data, loading, error, reload } = useData(() => api.get(`/api/admin/imports${qs({ source })}`), [source])
  const [sel, setSel] = useState(null)
  const [text, setText] = useState('')
  const [busy, setBusy] = useState(false)
  const [result, setResult] = useState(null)
  const email = source === 'EMAIL'

  const submit = async (body) => {
    setBusy(true); setResult(null)
    try {
      const r = await api.post('/api/admin/imports/bulk', { source, text: body })
      setResult(r); setText(''); setTab('PENDING'); setType('')
      toast(`${r.created} new ${r.created === 1 ? 'message' : 'messages'} to review`)
      await reload(); if (r.ids.length) setSel(r.ids[0])
    } catch (x) { toast(x.message, 'error') } finally { setBusy(false) }
  }
  const loadFile = async (e) => {
    const f = e.target.files[0]; e.target.value = ''
    if (!f) return
    if (f.size > 5 * 1024 * 1024) return toast('Files must be 5 MB or smaller', 'error')
    submit(await f.text())
  }

  // Waiting: oldest first, so a drive is reviewed before its later updates. Reviewed: newest first.
  const inTab = (data || []).filter((i) => (tab === 'PENDING' ? pending(i.notice.status) : !pending(i.notice.status)))
    .sort((a, b) => (tab === 'PENDING' ? a.notice.id - b.notice.id : (b.notice.reviewedAt || '').localeCompare(a.notice.reviewedAt || '')))
  const counts = useMemo(() => inTab.reduce((m, i) => ({ ...m, [i.notice.category]: (m[i.notice.category] || 0) + 1 }), {}), [inTab])
  const list = inTab.filter((i) => !type || i.notice.category === type)
  const current = list.find((i) => i.notice.id === sel) || list[0]
  const pendingCount = (data || []).filter((i) => pending(i.notice.status)).length
  const [box, setBox] = useState(null)
  useEffect(() => { if (email) api.get('/api/admin/mailbox').then(setBox).catch(() => {}) }, [email])
  const checkNow = async () => {
    setBusy(true)
    try { const r = await api.post('/api/admin/mailbox/sync'); r.error ? toast(r.error, 'error') : toast(`${r.imported} new placement emails`); setBox(await api.get('/api/admin/mailbox')); reload() }
    catch (x) { toast(x.message, 'error') } finally { setBusy(false) }
  }

  return (
    <div>
      <PageHeader title={email ? 'Email import' : 'WhatsApp import'}
        subtitle={email ? 'Paste placement emails, one or many at a time. Each one waits for your review before anything reaches students.'
          : 'Paste messages from the placement WhatsApp group, or upload a chat export (.txt). Each one waits for your review before anything reaches students.'} />
      {email && box && (
        <div className={`mb-4 flex flex-wrap items-center gap-3 rounded-xl2 border px-4 py-3 text-sm ${box.enabled ? 'border-open/30 bg-open-bg/60' : 'border-line bg-white'}`}>
          {box.enabled
            ? <span><b>Connected to {box.username}.</b> New placement emails arrive here automatically every {box.intervalMinutes} minutes.{box.lastRunAt && <span className="text-ink-soft"> Last check {fmtDateTime(box.lastRunAt)}.</span>}{box.lastError && <span className="text-due"> {box.lastError}</span>}</span>
            : <span className="text-ink-soft">Connect the college inbox so placement emails arrive here on their own.</span>}
          <span className="ml-auto flex gap-2">
            {box.passwordSet && <button className="btn-outline py-1.5" onClick={checkNow} disabled={busy}>Check now</button>}
            <Link to="/admin/settings?tab=inbox" className="btn-outline py-1.5">{box.enabled ? 'Inbox settings' : 'Connect inbox'}</Link>
          </span>
        </div>
      )}
      <div className="card mb-6 space-y-3 p-5">
        <Field label={email ? 'Email text' : 'Messages'} hint="Paste one message or a whole batch. Messages are split automatically, and identical forwards are stored only once.">
          <textarea className="input min-h-[130px] font-mono text-[13px]" value={text} onChange={(e) => setText(e.target.value)}
            placeholder={'*Company X Recruitment Drive for BE/BTech (E&TC, Mechanical) 2027 Batch || CTC: 4.5 LPA || Last date to register: 10-09-2026 till 11:00 AM*\n\nGreetings from CENTRAL PLACEMENT CELL …'} />
        </Field>
        <div className="flex flex-wrap items-center gap-2">
          <button className="btn-primary" disabled={busy || !text.trim()} onClick={() => submit(text)}><Wand2 className="h-4 w-4" />{busy ? 'Reading messages…' : 'Read messages'}</button>
          <label className="btn-outline cursor-pointer"><Upload className="h-4 w-4" />{email ? 'Upload .txt / .eml' : 'Upload WhatsApp export (.txt)'}
            <input type="file" accept=".txt,.eml,text/plain" className="sr-only" onChange={loadFile} disabled={busy} /></label>
        </div>
        {result && (
          <div className="rounded-xl bg-paper px-4 py-3 text-sm">
            Read <b className="num">{result.total}</b> messages: <b className="num">{result.created}</b> new, <b className="num">{result.duplicates}</b> duplicates skipped.
            {Object.keys(result.byCategory).length > 0 && <span className="text-ink-soft"> New: {Object.entries(result.byCategory).map(([k, v]) => `${v} ${CATEGORY[k]?.[1].toLowerCase() || k}`).join(', ')}.</span>}
          </div>
        )}
      </div>

      <Tabs value={tab} onChange={(t) => { setTab(t); setSel(null); setType('') }} tabs={[{ value: 'PENDING', label: 'Waiting for review', count: pendingCount }, { value: 'DONE', label: 'Reviewed' }]} />
      {Object.keys(counts).length > 1 && (
        <div className="mb-4 flex flex-wrap gap-1.5">
          <button onClick={() => setType('')} className={`rounded-full border px-3 py-1 text-xs font-semibold ${!type ? 'border-indigo-600 bg-indigo-600 text-white' : 'border-line bg-white text-ink-soft'}`}>All <span className="num">{inTab.length}</span></button>
          {Object.entries(CATEGORY).filter(([k]) => counts[k]).map(([k, [, l]]) => (
            <button key={k} onClick={() => { setType(k); setSel(null) }} className={`rounded-full border px-3 py-1 text-xs font-semibold ${type === k ? 'border-indigo-600 bg-indigo-600 text-white' : 'border-line bg-white text-ink-soft'}`}>{l} <span className="num">{counts[k]}</span></button>
          ))}
        </div>
      )}
      {loading ? <PageLoader /> : error ? <ErrorBox error={error} onRetry={reload} /> : list.length === 0 ? (
        <Empty icon={Inbox} title={tab === 'PENDING' ? 'Nothing to review' : 'No reviewed messages yet'}>{tab === 'PENDING' ? 'Messages you paste above appear here.' : ''}</Empty>
      ) : (
        <div className="grid gap-5 lg:grid-cols-[320px_1fr]">
          <ul className="card max-h-[75vh] divide-y divide-line self-start overflow-y-auto">
            {list.map((i) => (
              <li key={i.notice.id}>
                <button onClick={() => setSel(i.notice.id)} className={`w-full px-4 py-3 text-left ${current?.notice.id === i.notice.id ? 'bg-indigo-50' : 'hover:bg-paper'}`}>
                  <div className="flex items-center gap-2"><Pill tone={CATEGORY[i.notice.category]?.[0] || 'grey'}>{CATEGORY[i.notice.category]?.[1] || 'Message'}</Pill>
                    {i.extracted.warnings?.length > 0 && pending(i.notice.status) && <AlertTriangle className="h-3.5 w-3.5 text-soon" aria-label="Needs a check" />}
                    {i.notice.duplicateCount > 0 && <span className="text-[11px] text-ink-faint">×{i.notice.duplicateCount + 1}</span>}</div>
                  {i.extracted.companyName
                    ? <><div className="mt-1 truncate text-sm font-semibold">{i.extracted.companyName}</div>
                        <div className="line-clamp-2 text-xs text-ink-soft">{i.notice.headline || i.notice.rawText.slice(0, 120)}</div></>
                    : <div className="mt-1 line-clamp-3 text-sm font-semibold">{i.notice.headline || i.notice.rawText.slice(0, 140)}</div>}
                </button>
              </li>
            ))}
          </ul>
          {current && <Review key={current.notice.id} item={current} onDone={reload} />}
        </div>
      )}
      {tab === 'PENDING' && pendingCount > 0 && <p className="mt-4 flex items-center gap-1.5 text-xs text-ink-faint"><RefreshCw className="h-3 w-3" />Tip: verify new drives first. Updates, shortlists and selections then match to them automatically.</p>}
    </div>
  )
}
