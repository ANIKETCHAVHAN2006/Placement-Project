import { useState } from 'react'
import { Link } from 'react-router-dom'
import { Upload, Plus, Pencil, Trash2, Image } from 'lucide-react'
import { api } from '../../lib/api'
import { useAuth } from '../../lib/auth'
import { useData, PageLoader, ErrorBox, PageHeader, Modal, Field, useToast, CompanyLogo } from '../../components/ui'
import { fmtLpa, fmtStipend, JOB_TYPES, shortDept } from '../../lib/format'
import { exportXlsx, exportCsv, exportPdf } from '../../lib/exporters'

const SAMPLE = 'Student ID,Name,Department,Company,Role,Package,Location,Status\n23ME1004,Rohan Patil,Mechanical Engineering,Deccan Design Labs,Mechanical Design Engineer,5.5,Pune,Selected\n'
const BLANK = { studentName: '', prn: '', department: '', college: 'PCCOE', companyName: '', role: '', jobType: 'FULL_TIME', packageLpa: '', stipendPerMonth: '', location: '', showInGallery: true }

export default function AdminPlacements() {
  const toast = useToast()
  const { meta } = useAuth()
  const { data, loading, error, reload } = useData(() => api.get('/api/admin/placements'))
  const [file, setFile] = useState(null)
  const [result, setResult] = useState(null)
  const [busy, setBusy] = useState(false)
  const [edit, setEdit] = useState(null)
  const [q, setQ] = useState('')
  const [yr, setYr] = useState('')

  const upload = async () => {
    if (!file) return
    const fd = new FormData(); fd.append('file', file)
    setBusy(true)
    try { const r = await api.post('/api/admin/placements/import', fd); setResult(r); toast(`${r.created} placements recorded`); reload() } catch (e) { toast(e.message, 'error') } finally { setBusy(false) }
  }
  const save = async () => {
    const p = { ...edit, packageLpa: edit.packageLpa === '' ? null : Number(edit.packageLpa), stipendPerMonth: edit.stipendPerMonth === '' ? null : Number(edit.stipendPerMonth) }
    try { edit.id ? await api.put(`/api/admin/placements/${edit.id}`, p) : await api.post('/api/admin/placements', p); toast('Saved'); setEdit(null); reload() } catch (e) { toast(e.message, 'error') }
  }
  const remove = async (p) => { if (window.confirm(`Remove ${p.studentName}'s placement at ${p.companyName}?`)) { await api.del(`/api/admin/placements/${p.id}`); reload() } }
  const sampleHref = URL.createObjectURL(new Blob([SAMPLE], { type: 'text/csv' }))

  if (loading) return <PageLoader />
  if (error) return <ErrorBox error={error} onRetry={reload} />
  const years = [...new Set(data.map((p) => p.academicYear).filter(Boolean))].sort().reverse()
  const list = data.filter((p) => (!yr || p.academicYear === yr) && (!q || `${p.studentName} ${p.prn} ${p.companyName} ${p.department}`.toLowerCase().includes(q.toLowerCase())))
  const cols = [{ key: 'prn', label: 'Student ID' }, { key: 'studentName', label: 'Name' }, { key: 'department', label: 'Department' }, { key: 'college', label: 'College' },
    { key: 'companyName', label: 'Company' }, { key: 'role', label: 'Role' }, { key: 't', label: 'Type', value: (r) => JOB_TYPES[r.jobType] },
    { key: 'packageLpa', label: 'Package (LPA)' }, { key: 'stipendPerMonth', label: 'Stipend' }, { key: 'location', label: 'Location' }, { key: 'academicYear', label: 'Academic year' }]
  const set = (k) => (e) => setEdit({ ...edit, [k]: e.target.type === 'checkbox' ? e.target.checked : e.target.value })

  return (
    <div>
      <PageHeader title="Placements and results" subtitle="Upload a result sheet to mark students as placed. Their status, analytics, gallery and poster update automatically."
        actions={<>
          <button className="btn-outline" onClick={() => exportXlsx('placements', list, cols)}>Excel</button>
          <button className="btn-outline" onClick={() => exportCsv('placements', list, cols)}>CSV</button>
          <button className="btn-outline" onClick={() => exportPdf('placements', 'Selected students', list, cols)}>PDF</button>
          <button className="btn-primary" onClick={() => setEdit({ ...BLANK })}><Plus className="h-4 w-4" />Add placement</button>
        </>} />

      <section className="card mb-6 p-5">
        <h2 className="h-section">Upload selected students</h2>
        <p className="mt-1 text-sm text-ink-soft">CSV with columns Student ID, Name, Department, Company, Role, Package, Location, Status. Save Excel sheets as CSV first. <a href={sampleHref} download="results-template.csv" className="font-semibold text-indigo-600">Download template</a></p>
        <div className="mt-4 flex flex-col gap-2 sm:flex-row">
          <input type="file" accept=".csv,text/csv" className="input py-1.5" onChange={(e) => { setFile(e.target.files[0]); setResult(null) }} />
          <button className="btn-primary whitespace-nowrap" onClick={upload} disabled={!file || busy}><Upload className="h-4 w-4" />{busy ? 'Uploading…' : 'Upload results'}</button>
        </div>
        {result && (
          <div className="mt-3 rounded-xl bg-paper px-4 py-3 text-sm">
            <b className="num">{result.created}</b> placements recorded, <b className="num">{result.skipped}</b> rows skipped (duplicates or non-selected statuses) out of <span className="num">{result.rows}</span>.
            {result.errors.length > 0 && <ul className="mt-2 list-disc pl-5 text-due">{result.errors.map((e) => <li key={e}>{e}</li>)}</ul>}
          </div>
        )}
      </section>

      <div className="mb-3 flex flex-wrap gap-2">
        <input className="input max-w-xs" placeholder="Search name, PRN, company" value={q} onChange={(e) => setQ(e.target.value)} />
        <select className="input w-auto" value={yr} onChange={(e) => setYr(e.target.value)} aria-label="Academic year"><option value="">All academic years</option>{years.map((y) => <option key={y}>{y}</option>)}</select>
        <Link to="/admin/posters" className="btn-outline"><Image className="h-4 w-4" />Generate posters</Link>
      </div>
      <div className="card table-wrap">
        <table className="tbl">
          <thead><tr><th>Student</th><th>Department</th><th>Company</th><th>Role</th><th>Package</th><th>Location</th><th>Year</th><th /></tr></thead>
          <tbody>
            {list.slice(0, 300).map((p) => (
              <tr key={p.id}>
                <td><div className="font-semibold">{p.studentName}</div><div className="num text-xs text-ink-faint">{p.prn}</div></td>
                <td className="text-ink-soft">{shortDept(p.department)}</td>
                <td><div className="flex items-center gap-2"><CompanyLogo company={p.company || { name: p.companyName }} size={26} />{p.companyName}</div></td>
                <td className="text-ink-soft">{p.role}</td>
                <td className="num whitespace-nowrap font-semibold">{p.packageLpa != null ? fmtLpa(p.packageLpa) : fmtStipend(p.stipendPerMonth)}</td>
                <td className="text-ink-soft">{p.location}</td>
                <td className="num text-ink-soft">{p.academicYear}</td>
                <td className="whitespace-nowrap text-right">
                  <button className="btn-ghost p-1.5" onClick={() => setEdit({ ...BLANK, ...p, packageLpa: p.packageLpa ?? '', stipendPerMonth: p.stipendPerMonth ?? '' })} aria-label="Edit"><Pencil className="h-4 w-4" /></button>
                  <button className="btn-ghost p-1.5 hover:text-due" onClick={() => remove(p)} aria-label="Delete"><Trash2 className="h-4 w-4" /></button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
        {list.length > 300 && <p className="p-3 text-center text-xs text-ink-faint">Showing 300 of {list.length}. Export to see all.</p>}
      </div>

      <Modal wide open={!!edit} onClose={() => setEdit(null)} title={edit?.id ? 'Edit placement' : 'Add placement'}
        footer={<><button className="btn-ghost" onClick={() => setEdit(null)}>Cancel</button><button className="btn-primary" onClick={save}>Save placement</button></>}>
        {edit && (
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Student name"><input className="input" value={edit.studentName} onChange={set('studentName')} /></Field>
            <Field label="Student ID / PRN" hint="Links the placement to the student account"><input className="input" value={edit.prn || ''} onChange={set('prn')} /></Field>
            <Field label="Department"><select className="input" value={edit.department || ''} onChange={set('department')}><option value="">Choose…</option>{meta.departments.map((d) => <option key={d}>{d}</option>)}</select></Field>
            <Field label="College"><select className="input" value={edit.college || ''} onChange={set('college')}>{meta.colleges.map((c) => <option key={c}>{c}</option>)}</select></Field>
            <Field label="Company"><input className="input" value={edit.companyName} onChange={set('companyName')} /></Field>
            <Field label="Role"><input className="input" value={edit.role || ''} onChange={set('role')} /></Field>
            <Field label="Type"><select className="input" value={edit.jobType} onChange={set('jobType')}>{Object.entries(JOB_TYPES).map(([k, v]) => <option key={k} value={k}>{v}</option>)}</select></Field>
            <Field label="Location"><input className="input" value={edit.location || ''} onChange={set('location')} /></Field>
            <Field label="Package (LPA)"><input className="input" type="number" step="0.01" value={edit.packageLpa} onChange={set('packageLpa')} /></Field>
            <Field label="Stipend (₹/month)"><input className="input" type="number" value={edit.stipendPerMonth} onChange={set('stipendPerMonth')} /></Field>
            <label className="flex items-center gap-2 text-sm sm:col-span-2"><input type="checkbox" className="accent-indigo-600" checked={edit.showInGallery} onChange={set('showInGallery')} />Show in the Placed Students gallery</label>
          </div>
        )}
      </Modal>
    </div>
  )
}
