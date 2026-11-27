import { useState } from 'react'
import { Download, Search } from 'lucide-react'
import { api, qs, downloadPrivate } from '../../lib/api'
import { useAuth } from '../../lib/auth'
import { useData, PageLoader, ErrorBox, PageHeader, Pill, Modal, AppStatus, useToast } from '../../components/ui'
import { shortDept, fmtDate, pay } from '../../lib/format'
import { exportXlsx, exportCsv, exportPdf } from '../../lib/exporters'

export const PSTATUS = { PLACED: ['open', 'Placed'], INTERNSHIP: ['indigo', 'Internship'], NOT_PLACED: ['grey', 'Not placed'], HIGHER_STUDIES: ['grey', 'Higher studies'], OPTED_OUT: ['grey', 'Opted out'] }

const SECTION_LABEL = { schooling: 'School marks', projects: 'Projects', internships: 'Internships', certifications: 'Certifications', achievements: 'Achievements' }

function ResumeProfile({ studentId }) {
  const toast = useToast()
  const { data, loading, error, setData } = useData(() => api.get(`/api/admin/students/${studentId}/resume-profile`), [studentId])
  if (loading) return <p className="text-sm text-ink-faint">Loading…</p>
  if (error) return <ErrorBox error={error} />
  const { profile: p, completeness } = data
  const toggle = async (section, verified) => {
    try { setData(await api.post(`/api/admin/students/${studentId}/resume-profile/verify`, { section, verified })); toast(verified ? 'Verified and locked' : 'Reopened for editing') } catch (e) { toast(e.message, 'error') }
  }
  const sc = p.schooling || {}
  const show = {
    schooling: [sc.tenthPercent && `10th: ${sc.tenthPercent}% (${sc.tenthBoard || ''} ${sc.tenthYear || ''})`, sc.twelfthPercent && `12th: ${sc.twelfthPercent}% (${sc.twelfthBoard || ''} ${sc.twelfthYear || ''})`, sc.diplomaPercent && `Diploma: ${sc.diplomaPercent}%`].filter(Boolean),
    projects: (p.projects || []).map((x) => x.title), internships: (p.internships || []).map((x) => `${x.company}${x.role ? `, ${x.role}` : ''} ${x.period || ''}`),
    certifications: (p.certifications || []).map((x) => `${x.name}${x.issuer ? ` (${x.issuer})` : ''}`), achievements: p.achievements || [],
  }
  return (
    <div className="space-y-3 text-sm">
      <p className="text-ink-soft">Profile {completeness.score}% complete.{p.skills?.length ? ` Skills: ${p.skills.join(', ')}.` : ''}</p>
      {Object.keys(SECTION_LABEL).map((k) => (
        <div key={k} className="flex flex-wrap items-start gap-3 border-b border-line pb-2">
          <div className="min-w-0 flex-1"><div className="font-semibold">{SECTION_LABEL[k]}</div>
            {show[k].length ? <ul className="text-ink-soft">{show[k].map((t, i) => <li key={i}>{t}</li>)}</ul> : <span className="text-ink-faint">Not filled</span>}</div>
          {p.verified?.[k]
            ? <><Pill tone="open">{p.verified[k]}</Pill><button className="btn-ghost py-1 text-xs" onClick={() => toggle(k, false)}>Reopen</button></>
            : <button className="btn-outline py-1 text-xs" disabled={!show[k].length} onClick={() => toggle(k, true)}>Mark verified (locks it)</button>}
        </div>
      ))}
    </div>
  )
}

export default function AdminStudents() {
  const { meta } = useAuth()
  const toast = useToast()
  const [f, setF] = useState({ q: '', department: '', passoutYear: '', status: '' })
  const [search, setSearch] = useState(f)
  const { data, loading, error, reload } = useData(() => api.get(`/api/admin/students${qs(search)}`), [JSON.stringify(search)])
  const [open, setOpen] = useState(null)
  const set = (k) => (e) => { const n = { ...f, [k]: e.target.value }; setF(n); if (k !== 'q') setSearch(n) }

  const view = async (s) => { try { setOpen(await api.get(`/api/admin/students/${s.id}`)) } catch (e) { toast(e.message, 'error') } }
  const changeStatus = async (placementStatus) => {
    try { await api.put(`/api/admin/students/${open.student.id}/placement-status`, { placementStatus }); toast('Status updated'); setOpen({ ...open, student: { ...open.student, placementStatus } }); reload() } catch (e) { toast(e.message, 'error') }
  }
  const cols = [{ key: 'prn', label: 'PRN', value: (r) => r.student.prn }, { key: 'n', label: 'Name', value: (r) => r.student.name },
    { key: 'd', label: 'Department', value: (r) => r.student.department }, { key: 'c', label: 'College', value: (r) => r.student.college },
    { key: 'y', label: 'Pass-out', value: (r) => r.student.passoutYear }, { key: 'g', label: 'CGPA', value: (r) => r.student.cgpa },
    { key: 'b', label: 'Backlogs', value: (r) => r.student.totalBacklogs }, { key: 'a', label: 'Applications', value: (r) => r.applications },
    { key: 's', label: 'Placement status', value: (r) => PSTATUS[r.student.placementStatus][1] }, { key: 'e', label: 'Email', value: (r) => r.student.email }]

  return (
    <div>
      <PageHeader title="Students" subtitle="Profiles sync from the ERP when students log in."
        actions={data && <>
          <button className="btn-outline" onClick={() => exportXlsx('students', data, cols)}>Excel</button>
          <button className="btn-outline" onClick={() => exportCsv('students', data, cols)}>CSV</button>
          <button className="btn-outline" onClick={() => exportPdf('students', 'Student placement list', data, cols)}>PDF</button>
        </>} />
      <div className="card mb-4 grid gap-3 p-3 sm:grid-cols-2 lg:grid-cols-[2fr_1fr_1fr_1fr]">
        <form onSubmit={(e) => { e.preventDefault(); setSearch(f) }} className="relative">
          <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-ink-faint" />
          <input className="input pl-9" placeholder="Name, PRN or email, then press Enter" value={f.q} onChange={set('q')} />
        </form>
        <select className="input" value={f.department} onChange={set('department')} aria-label="Department"><option value="">All departments</option>{meta.departments.map((d) => <option key={d} value={d}>{shortDept(d)}</option>)}</select>
        <select className="input" value={f.passoutYear} onChange={set('passoutYear')} aria-label="Batch"><option value="">All batches</option>{[2025, 2026, 2027, 2028].map((y) => <option key={y}>{y}</option>)}</select>
        <select className="input" value={f.status} onChange={set('status')} aria-label="Placement status"><option value="">Any status</option>{Object.entries(PSTATUS).map(([k, [, l]]) => <option key={k} value={k}>{l}</option>)}</select>
      </div>
      {loading ? <PageLoader /> : error ? <ErrorBox error={error} onRetry={reload} /> : (
        <>
          <p className="num mb-2 text-sm text-ink-faint">{data.length} students</p>
          <div className="card table-wrap">
            <table className="tbl">
              <thead><tr><th>Student</th><th>Department</th><th>Batch</th><th>CGPA</th><th>Backlogs</th><th className="text-right">Applications</th><th>Status</th></tr></thead>
              <tbody>
                {data.map(({ student: s, applications }) => (
                  <tr key={s.id} className="cursor-pointer hover:bg-paper" onClick={() => view(s)}>
                    <td><div className="font-semibold">{s.name}</div><div className="num text-xs text-ink-faint">{s.prn}, {s.college}</div></td>
                    <td className="text-ink-soft">{shortDept(s.department)}</td>
                    <td className="num">{s.passoutYear}</td>
                    <td className="num">{s.cgpa}</td>
                    <td className="num">{s.totalBacklogs}{s.activeBacklogs ? ` (${s.activeBacklogs} active)` : ''}</td>
                    <td className="num text-right">{applications}</td>
                    <td><Pill tone={PSTATUS[s.placementStatus][0]}>{PSTATUS[s.placementStatus][1]}</Pill></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </>
      )}
      <Modal wide open={!!open} onClose={() => setOpen(null)} title={open?.student.name || ''}>
        {open && (
          <div className="space-y-5">
            <div className="grid gap-x-6 gap-y-1 text-sm sm:grid-cols-2">
              {[['PRN', open.student.prn], ['Department', open.student.department], ['College', open.student.college], ['Pass-out', open.student.passoutYear],
                ['CGPA', open.student.cgpa], ['Backlogs', `${open.student.totalBacklogs} total, ${open.student.activeBacklogs} active`], ['Email', open.student.email], ['Mobile', open.student.mobile]]
                .map(([k, v]) => <div key={k} className="flex justify-between border-b border-line py-1.5"><span className="text-ink-soft">{k}</span><span className="num font-medium">{v}</span></div>)}
            </div>
            <label className="flex items-center gap-3 text-sm"><span className="text-ink-soft">Placement status</span>
              <select className="input w-auto" value={open.student.placementStatus} onChange={(e) => changeStatus(e.target.value)}>{Object.entries(PSTATUS).map(([k, [, l]]) => <option key={k} value={k}>{l}</option>)}</select>
            </label>
            <div>
              <h3 className="mb-2 font-display font-semibold">Applications</h3>
              {open.applications.length === 0 ? <p className="text-sm text-ink-faint">None.</p> : (
                <ul className="divide-y divide-line text-sm">{open.applications.map((a) => (
                  <li key={a.id} className="flex items-center justify-between gap-2 py-2"><span>{a.opportunity.company.name}, {a.opportunity.role} <span className="text-ink-faint">({pay(a.opportunity)}, {fmtDate(a.appliedAt)})</span></span><AppStatus status={a.status} /></li>
                ))}</ul>
              )}
            </div>
            <div>
              <h3 className="mb-2 font-display font-semibold">Resume profile</h3>
              <ResumeProfile studentId={open.student.id} />
            </div>
            <div>
              <h3 className="mb-2 font-display font-semibold">Documents</h3>
              {open.documents.length === 0 ? <p className="text-sm text-ink-faint">None uploaded.</p> : (
                <ul className="divide-y divide-line text-sm">{open.documents.map((d) => (
                  <li key={d.id} className="flex items-center justify-between gap-2 py-2"><span>{d.label} <span className="text-ink-faint">({d.docType}, {d.verificationStatus.toLowerCase()})</span></span>
                    <button className="btn-ghost py-1" onClick={() => downloadPrivate(`/api/admin/documents/${d.id}/download`, d.fileName)}><Download className="h-4 w-4" />Download</button></li>
                ))}</ul>
              )}
            </div>
          </div>
        )}
      </Modal>
    </div>
  )
}
