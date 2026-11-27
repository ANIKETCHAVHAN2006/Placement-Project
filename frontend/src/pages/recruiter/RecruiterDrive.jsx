import { useRef, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { ArrowLeft, Download, FolderArchive, Upload, MessageSquareText } from 'lucide-react'
import { api, downloadPrivate } from '../../lib/api'
import { useData, PageLoader, ErrorBox, Pill, Stat, AppStatus, Modal, useToast } from '../../components/ui'
import { pay, fmtDate, APP_LABEL, JOB_TYPES } from '../../lib/format'
import { exportXlsx } from '../../lib/exporters'
import { STAGE } from './RecruiterDashboard'
import CampusVisit from './CampusVisit'
import RecruiterFeedback from './RecruiterFeedback'

const ROUNDS = ['SHORTLISTED', 'TEST', 'TECHNICAL_INTERVIEW', 'HR_INTERVIEW', 'SELECTED', 'REJECTED', 'WAITLISTED']

export default function RecruiterDrive() {
  const { id } = useParams()
  const toast = useToast()
  const { data, loading, error, reload } = useData(() => api.get(`/api/recruiter/drives/${id}`), [id])
  const [selected, setSelected] = useState([])
  const [bulk, setBulk] = useState('SHORTLISTED')
  const [filter, setFilter] = useState('')
  const [answers, setAnswers] = useState(null)
  const [report, setReport] = useState(null)
  const fileRef = useRef(null)
  if (loading) return <PageLoader />
  if (error) return <ErrorBox error={error} onRetry={reload} />
  const { opportunity: o, stage, applications, eligibleStudents } = data
  const questions = o.registrationQuestions || []
  const list = applications.filter((a) => !filter || a.status === filter)
  const count = (s) => applications.filter((a) => a.status === s).length
  const act = async (fn, msg) => { try { await fn(); toast(msg); reload() } catch (e) { toast(e.message, 'error') } }
  const fname = `${o.role}-applicants`.replace(/[^a-z0-9]+/gi, '-')
  const cols = [{ key: 'p', label: 'PRN', value: (r) => r.student.prn }, { key: 'n', label: 'Name', value: (r) => r.student.name }, { key: 'd', label: 'Branch', value: (r) => r.student.department },
    { key: 'g', label: 'CGPA', value: (r) => r.student.cgpa }, { key: 'pc', label: 'Percentage', value: (r) => r.student.percentage }, { key: 'b', label: 'Active backlogs', value: (r) => r.student.activeBacklogs },
    { key: 'e', label: 'Email', value: (r) => r.student.email }, { key: 'm', label: 'Mobile', value: (r) => r.student.mobile }, { key: 's', label: 'Status', value: (r) => APP_LABEL[r.status] },
    ...questions.map((q) => ({ key: q.id, label: q.label, value: (r) => r.answers?.[q.id] || '' }))]
  const uploadResults = async (e) => {
    const f = e.target.files[0]; e.target.value = ''
    if (!f) return
    const fd = new FormData(); fd.append('file', f)
    try { const r = await api.post(`/api/recruiter/drives/${id}/results`, fd); setReport(r); reload() } catch (x) { toast(x.message, 'error') }
  }
  const book = () => {
    const p = new URLSearchParams(); if (selected.length) p.set('ids', selected.join(',')); else if (filter) p.set('status', filter)
    return downloadPrivate(`/api/recruiter/drives/${id}/resume-book?${p}`, `${fname}-resume-book.zip`).catch((x) => toast(x.message, 'error'))
  }

  return (
    <div>
      <Link to="/recruiter" className="mb-4 inline-flex items-center gap-1.5 text-sm font-semibold text-ink-soft hover:text-ink"><ArrowLeft className="h-4 w-4" />My drives</Link>
      <div className="card mb-6 p-5">
        <h1 className="font-display text-2xl font-bold">{o.role}</h1>
        <div className="mt-1 flex flex-wrap items-center gap-2 text-sm text-ink-soft"><Pill tone={STAGE[stage][0]}>{STAGE[stage][1]}</Pill><span>{JOB_TYPES[o.jobType]}, {pay(o)}, {o.location}</span><span>· Registration till {fmtDate(o.registrationDeadline)}</span></div>
      </div>
      {stage !== 'UNDER_REVIEW' && stage !== 'DRAFT' && <CampusVisit driveId={id} />}
      {stage !== 'UNDER_REVIEW' && stage !== 'DRAFT' && <RecruiterFeedback driveId={id} />}
      {stage === 'UNDER_REVIEW' || stage === 'DRAFT' ? (
        <p className="card p-5 text-sm text-ink-soft">The placement cell is reviewing this drive. Applicants appear here once registration opens.</p>
      ) : <>
        <div className="mb-6 grid grid-cols-2 gap-3 md:grid-cols-4">
          <Stat label="Eligible students" value={eligibleStudents} />
          <Stat label="Registered" value={applications.length} tone="indigo" />
          <Stat label="In process" value={applications.filter((a) => !['REGISTERED', 'REJECTED'].includes(a.status)).length} />
          <Stat label="Selected" value={count('SELECTED') + count('JOINED')} tone="open" />
        </div>
        <div className="mb-3 flex flex-wrap items-center gap-2">
          <select className="input w-auto" value={filter} onChange={(e) => setFilter(e.target.value)} aria-label="Filter by status">
            <option value="">All applicants</option>{['REGISTERED', ...ROUNDS].map((s) => <option key={s} value={s}>{APP_LABEL[s]} ({count(s)})</option>)}
          </select>
          <button className="btn-outline" onClick={() => exportXlsx(fname, list, cols)}>Excel</button>
          <button className="btn-outline" onClick={book}><FolderArchive className="h-4 w-4" />Resume book ({selected.length || list.length})</button>
          <button className="btn-outline" onClick={() => fileRef.current.click()} title="CSV with columns PRN, Status, Remarks"><Upload className="h-4 w-4" />Upload results (CSV)</button>
          <input ref={fileRef} type="file" accept=".csv,text/csv" className="hidden" onChange={uploadResults} />
        </div>
        <p className="mb-3 text-xs text-ink-faint">Results CSV: columns <b>PRN, Status, Remarks</b>. Status can be Shortlisted, Test, Technical, HR, Selected, Rejected or Waitlisted. Selected students get an offer to accept in the portal.</p>
        {selected.length > 0 && (
          <div className="mb-3 flex flex-wrap items-center gap-2 rounded-xl bg-indigo-50 px-3 py-2 text-sm">
            <b className="num">{selected.length}</b> selected. Move to
            <select className="input w-auto py-1" value={bulk} onChange={(e) => setBulk(e.target.value)}>{ROUNDS.map((s) => <option key={s} value={s}>{APP_LABEL[s]}</option>)}</select>
            <button className="btn-primary py-1" onClick={() => act(() => api.post('/api/recruiter/applications/bulk-status', { ids: selected, status: bulk }), `${selected.length} updated`).then(() => setSelected([]))}>Apply</button>
          </div>
        )}
        <div className="card table-wrap">
          <table className="tbl">
            <thead><tr>
              <th><input type="checkbox" className="accent-indigo-600" aria-label="Select all" checked={list.length > 0 && selected.length === list.length} onChange={(e) => setSelected(e.target.checked ? list.map((a) => a.id) : [])} /></th>
              <th>Student</th><th>Branch</th><th>CGPA</th><th>Resume</th><th>Status</th>
            </tr></thead>
            <tbody>
              {list.length === 0 && <tr><td colSpan={6} className="py-8 text-center text-ink-soft">No applicants yet.</td></tr>}
              {list.map((a) => (
                <tr key={a.id}>
                  <td><input type="checkbox" className="accent-indigo-600" aria-label={`Select ${a.student.name}`} checked={selected.includes(a.id)} onChange={(e) => setSelected(e.target.checked ? [...selected, a.id] : selected.filter((x) => x !== a.id))} /></td>
                  <td><div className="font-semibold">{a.student.name}</div><div className="num text-xs text-ink-faint">{a.student.prn}</div>
                    {questions.length > 0 && <button className="mt-1 inline-flex items-center gap-1 text-xs font-semibold text-indigo-600" onClick={() => setAnswers(a)}><MessageSquareText className="h-3.5 w-3.5" />Answers</button>}</td>
                  <td className="text-ink-soft">{a.student.department}</td>
                  <td className="num">{a.student.cgpa}</td>
                  <td>{a.resume ? <button className="inline-flex items-center gap-1 text-xs font-semibold text-indigo-600" onClick={() => downloadPrivate(`/api/recruiter/applications/${a.id}/resume`, `${a.student.prn}-resume.pdf`)}><Download className="h-3.5 w-3.5" />Resume</button> : '—'}</td>
                  <td><div className="flex items-center gap-2"><AppStatus status={a.status} />
                    {a.status !== 'JOINED' && <select className="input w-auto py-1 text-xs" value={ROUNDS.includes(a.status) ? a.status : ''} onChange={(e) => act(() => api.put(`/api/recruiter/applications/${a.id}`, { status: e.target.value }), 'Updated')} aria-label="Change status">
                      <option value="" disabled>Move to…</option>{ROUNDS.map((s) => <option key={s} value={s}>{APP_LABEL[s]}</option>)}
                    </select>}</div></td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </>}
      <Modal open={!!answers} onClose={() => setAnswers(null)} title={answers ? `${answers.student.name} (${answers.student.prn})` : ''}>
        {answers && <dl className="space-y-3 text-sm">{questions.map((q) => <div key={q.id}><dt className="text-ink-soft">{q.label}</dt><dd className="font-medium">{answers.answers?.[q.id] || '—'}</dd></div>)}</dl>}
      </Modal>
      <Modal open={!!report} onClose={() => setReport(null)} title="Results uploaded">
        {report && <div className="space-y-2 text-sm"><p><b>{report.updated}</b> of {report.rows} rows changed a student’s status.</p>
          {report.errors.length > 0 && <ul className="list-disc space-y-1 pl-5 text-due">{report.errors.map((e) => <li key={e}>{e}</li>)}</ul>}</div>}
      </Modal>
    </div>
  )
}
