import { useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { ArrowLeft, Pencil, Send, Archive, XCircle, Trash2, Download, FolderArchive, MessageSquareText, ClipboardList } from 'lucide-react'
import { api, downloadPrivate } from '../../lib/api'
import { useData, PageLoader, ErrorBox, CompanyLogo, Pill, DisplayStatus, AppStatus, Stat, Modal, useToast } from '../../components/ui'
import { useAuth } from '../../lib/auth'
import DriveDayPanel from '../../components/DriveDayAdmin'
import DriveFeedbackCard from '../../components/DriveFeedbackCard'
import { TIER_LABEL, TIER_TONE, tierOf } from '../../lib/format'
import { pay, JOB_TYPES, fmtDate, APP_STATUSES, APP_LABEL } from '../../lib/format'
import { DateTimeline } from '../student/OpportunityDetail'
import { STATUS_TONE } from './AdminOpportunities'
import { exportXlsx, exportCsv, exportPdf } from '../../lib/exporters'

export default function OpportunityManage() {
  const { id } = useParams()
  const toast = useToast()
  const { data, loading, error, reload } = useData(() => api.get(`/api/admin/opportunities/${id}`), [id])
  const [selected, setSelected] = useState([])
  const [bulk, setBulk] = useState('SHORTLISTED')
  const [filter, setFilter] = useState('')
  const [openAnswers, setOpenAnswers] = useState(null)
  const [bookBusy, setBookBusy] = useState(false)
  const { meta } = useAuth()

  if (loading) return <PageLoader />
  if (error) return <ErrorBox error={error} onRetry={reload} />
  const { opportunity: o, applications, eligibleStudents, displayStatus } = data

  const act = async (fn, msg) => { try { await fn(); toast(msg); reload() } catch (e) { toast(e.message, 'error') } }
  const setStatus = (appId, status) => act(() => api.put(`/api/admin/applications/${appId}`, { status }), status === 'SELECTED' ? 'Marked selected. The offer was sent to the student.' : 'Status updated')
  const setAppeared = (appId, appeared) => act(() => api.put(`/api/admin/applications/${appId}`, { appeared }), 'Attendance updated')
  const doBulk = () => act(() => api.post('/api/admin/applications/bulk-status', { ids: selected, status: bulk }), `${selected.length} updated`).then(() => setSelected([]))
  const list = applications.filter((a) => !filter || a.status === filter)
  const count = (s) => applications.filter((a) => a.status === s).length
  const cols = [{ key: 'prn', label: 'PRN', value: (r) => r.student.prn }, { key: 'n', label: 'Name', value: (r) => r.student.name }, { key: 'd', label: 'Department', value: (r) => r.student.department },
    { key: 'c', label: 'College', value: (r) => r.student.college }, { key: 'g', label: 'CGPA', value: (r) => r.student.cgpa }, { key: 'e', label: 'Email', value: (r) => r.student.email },
    { key: 'm', label: 'Mobile', value: (r) => r.student.mobile }, { key: 'pc', label: 'Percentage', value: (r) => r.student.percentage }, { key: 'b', label: 'Active backlogs', value: (r) => r.student.activeBacklogs },
    { key: 'a', label: 'Applied', value: (r) => fmtDate(r.appliedAt) }, { key: 's', label: 'Status', value: (r) => APP_LABEL[r.status] }, { key: 'p', label: 'Appeared', value: (r) => (r.appeared == null ? '' : r.appeared ? 'Yes' : 'No') },
    ...(o.registrationQuestions || []).map((q) => ({ key: `q_${q.id}`, label: q.label, value: (r) => r.answers?.[q.id] || '' }))]
  const questions = o.registrationQuestions || []
  const resumeBook = async () => {
    const params = new URLSearchParams()
    if (selected.length) params.set('ids', selected.join(','))
    else if (filter) params.set('status', filter)
    setBookBusy(true)
    try { await downloadPrivate(`/api/admin/opportunities/${id}/resume-book?${params}`, `${fname}-resume-book.zip`); toast('Resume book downloaded') }
    catch (e) { toast(e.message, 'error') } finally { setBookBusy(false) }
  }
  const fname = `${o.company.name}-${o.role}-registrations`.replace(/[^a-z0-9]+/gi, '-')

  return (
    <div>
      <Link to="/admin/opportunities" className="mb-4 inline-flex items-center gap-1.5 text-sm font-semibold text-ink-soft hover:text-ink"><ArrowLeft className="h-4 w-4" />Opportunities</Link>
      <div className="card mb-6 flex flex-col gap-4 p-5 lg:flex-row lg:items-center">
        <CompanyLogo company={o.company} size={56} />
        <div className="flex-1">
          <div className="text-sm font-semibold text-ink-soft">{o.company.name}</div>
          <h1 className="font-display text-2xl font-bold">{o.role}</h1>
          <div className="mt-1 flex flex-wrap items-center gap-2 text-sm text-ink-soft">
            <Pill tone={STATUS_TONE[o.status]}>{o.status[0] + o.status.slice(1).toLowerCase()}</Pill>
            {o.status === 'PUBLISHED' && <DisplayStatus status={displayStatus} />}
            {meta.policy?.enabled && o.jobType !== 'INTERNSHIP' && <Pill tone={TIER_TONE[tierOf(o, meta.policy)]}>{TIER_LABEL[tierOf(o, meta.policy)]}</Pill>}
            <span>{JOB_TYPES[o.jobType]}, {pay(o)}, {o.location}</span>
          </div>
        </div>
        <div className="flex flex-wrap gap-2">
          <Link to={`/admin/opportunities/${id}/edit`} className="btn-outline"><Pencil className="h-4 w-4" />Edit</Link>
          <Link to={`/admin/opportunities/${id}/plan`} className="btn-outline"><ClipboardList className="h-4 w-4" />Drive plan</Link>
          {['DRAFT', 'SCHEDULED', 'CLOSED'].includes(o.status) && <button className="btn-primary" onClick={() => act(() => api.post(`/api/admin/opportunities/${id}/publish`), 'Published. Eligible students notified.')}><Send className="h-4 w-4" />{o.status === 'CLOSED' ? 'Reopen' : 'Publish'}</button>}
          {o.status === 'PUBLISHED' && <button className="btn-outline" onClick={() => act(() => api.post(`/api/admin/opportunities/${id}/status`, { status: 'CLOSED' }), 'Registration closed')}><XCircle className="h-4 w-4" />Close</button>}
          {o.status !== 'ARCHIVED' && o.status !== 'DRAFT' && <button className="btn-outline" onClick={() => act(() => api.post(`/api/admin/opportunities/${id}/status`, { status: 'ARCHIVED' }), 'Archived')}><Archive className="h-4 w-4" />Archive</button>}
          {applications.length === 0 && <button className="btn-danger" onClick={() => window.confirm('Delete this notice?') && act(() => api.del(`/api/admin/opportunities/${id}`), 'Deleted').then(() => window.history.back())}><Trash2 className="h-4 w-4" /></button>}
        </div>
      </div>

      <div className="mb-6 grid grid-cols-2 gap-3 md:grid-cols-5">
        <Stat label="Eligible students" value={eligibleStudents} />
        <Stat label="Registered" value={applications.length} tone="indigo" />
        <Stat label="Appeared" value={applications.filter((a) => a.appeared).length} />
        <Stat label="Selected" value={count('SELECTED') + count('JOINED')} tone="open" />
        <Stat label="Vacancies" value={o.vacancies ?? '—'} />
      </div>

      <div className="grid gap-6 xl:grid-cols-[1fr_300px]">
        <section>
          <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
            <h2 className="h-section">Registrations</h2>
            <div className="flex flex-wrap gap-2">
              <select className="input w-auto" value={filter} onChange={(e) => setFilter(e.target.value)} aria-label="Filter by status">
                <option value="">All statuses</option>{APP_STATUSES.map((s) => <option key={s} value={s}>{APP_LABEL[s]} ({count(s)})</option>)}
              </select>
              <button className="btn-outline" onClick={() => exportXlsx(fname, list, cols)}>Excel</button>
              <button className="btn-outline" onClick={() => exportCsv(fname, list, cols)}>CSV</button>
              <button className="btn-outline" onClick={() => exportPdf(fname, `${o.company.name}: ${o.role}`, list, cols.slice(0, 12))}>PDF</button>
              <button className="btn-primary" disabled={bookBusy || list.length === 0} onClick={resumeBook} title="ZIP of resumes named PRN_Name, plus a spreadsheet of answers">
                <FolderArchive className="h-4 w-4" />{bookBusy ? 'Preparing…' : `Resume book (${selected.length || list.length})`}
              </button>
            </div>
          </div>
          {selected.length > 0 && (
            <div className="mb-3 flex flex-wrap items-center gap-2 rounded-xl bg-indigo-50 px-3 py-2 text-sm">
              <b className="num">{selected.length}</b> selected. Move to
              <select className="input w-auto py-1" value={bulk} onChange={(e) => setBulk(e.target.value)}>{APP_STATUSES.map((s) => <option key={s} value={s}>{APP_LABEL[s]}</option>)}</select>
              <button className="btn-primary py-1" onClick={doBulk}>Apply</button>
              <button className="btn-ghost py-1" onClick={() => setSelected([])}>Clear</button>
            </div>
          )}
          <div className="card table-wrap">
            <table className="tbl">
              <thead><tr>
                <th><input type="checkbox" className="accent-indigo-600" aria-label="Select all" checked={list.length > 0 && selected.length === list.length} onChange={(e) => setSelected(e.target.checked ? list.map((a) => a.id) : [])} /></th>
                <th>Student</th><th>Department</th><th>CGPA</th><th>Resume</th><th>Appeared</th><th>Status</th>
              </tr></thead>
              <tbody>
                {list.length === 0 && <tr><td colSpan={7} className="py-8 text-center text-ink-soft">No registrations yet.</td></tr>}
                {list.map((a) => (
                  <tr key={a.id}>
                    <td><input type="checkbox" className="accent-indigo-600" aria-label={`Select ${a.student.name}`} checked={selected.includes(a.id)} onChange={(e) => setSelected(e.target.checked ? [...selected, a.id] : selected.filter((x) => x !== a.id))} /></td>
                    <td>
                      <div className="font-semibold">{a.student.name}</div><div className="num text-xs text-ink-faint">{a.student.prn}, {a.student.college}</div>
                      {questions.length > 0 && Object.keys(a.answers || {}).length > 0 && (
                        <button className="mt-1 inline-flex items-center gap-1 text-xs font-semibold text-indigo-600" onClick={() => setOpenAnswers(a)}><MessageSquareText className="h-3.5 w-3.5" />Answers</button>
                      )}
                    </td>
                    <td className="text-ink-soft">{a.student.department}</td>
                    <td className="num">{a.student.cgpa}</td>
                    <td>{a.resume ? <button className="inline-flex items-center gap-1 text-xs font-semibold text-indigo-600" onClick={() => downloadPrivate(`/api/admin/documents/${a.resume.id}/download`, `${a.student.prn}-resume`)}><Download className="h-3.5 w-3.5" />{a.resume.label}</button> : <span className="text-xs text-ink-faint">—</span>}</td>
                    <td>
                      {a.checkedInAt && <div className="mb-1 text-[11px] font-semibold text-open" title={`Checked in ${new Date(a.checkedInAt).toLocaleString('en-IN')}`}>✓ Checked in</div>}
                      <select className="input w-auto py-1 text-xs" value={a.appeared == null ? '' : String(a.appeared)} onChange={(e) => setAppeared(a.id, e.target.value === 'true')} aria-label="Appeared">
                        <option value="" disabled>—</option><option value="true">Yes</option><option value="false">No</option>
                      </select>
                    </td>
                    <td>
                      <div className="flex items-center gap-2">
                        <AppStatus status={a.status} />
                        <select className="input w-auto py-1 text-xs" value={a.status} onChange={(e) => setStatus(a.id, e.target.value)} aria-label="Change status">
                          {APP_STATUSES.map((s) => <option key={s} value={s}>{APP_LABEL[s]}</option>)}
                        </select>
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </section>
        <aside className="space-y-4 self-start">
          {['PUBLISHED', 'CLOSED'].includes(o.status) && <DriveDayPanel o={o} onChange={reload} />}
          {o.status !== 'DRAFT' && <DriveFeedbackCard o={o} />}
          <div className="card p-5"><h2 className="h-section mb-4">Schedule</h2><DateTimeline o={o} /></div>
          <div className="card p-5">
            <h2 className="h-section mb-2">Registration form</h2>
            {questions.length ? <ol className="list-decimal space-y-1 pl-5 text-sm">{questions.map((q) => <li key={q.id}>{q.label}{q.required && <span className="text-due"> *</span>}</li>)}</ol>
              : <p className="text-sm text-ink-soft">No extra questions. Students register with their profile and resume.</p>}
            <Link to={`/admin/opportunities/${id}/edit`} className="mt-3 inline-block text-sm font-semibold text-indigo-600">Edit questions</Link>
          </div>
        </aside>
      </div>
      <Modal open={!!openAnswers} onClose={() => setOpenAnswers(null)} title={openAnswers ? `${openAnswers.student.name} (${openAnswers.student.prn})` : ''}>
        {openAnswers && <dl className="space-y-3 text-sm">{questions.map((q) => <div key={q.id}><dt className="text-ink-soft">{q.label}</dt><dd className="mt-0.5 whitespace-pre-wrap break-words font-medium">{openAnswers.answers?.[q.id] || <span className="text-ink-faint">Not answered</span>}</dd></div>)}</dl>}
      </Modal>
    </div>
  )
}
