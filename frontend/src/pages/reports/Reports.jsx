import { useEffect, useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import { Download } from 'lucide-react'
import { api } from '../../lib/api'
import { useAuth } from '../../lib/auth'
import { useData, PageLoader, ErrorBox, PageHeader, Tabs } from '../../components/ui'
import { exportXlsx } from '../../lib/exporters'

const rupees = (v) => (v == null ? '—' : `₹${Number(v).toLocaleString('en-IN')}`)
const lpa = (v) => (v == null ? '—' : `${v} LPA`)

function Nirf({ batch, college }) {
  const { data, loading, error, reload } = useData(() => api.get(`/api/admin/reports/nirf?batch=${batch}${college ? `&college=${encodeURIComponent(college)}` : ''}`), [batch, college])
  if (loading) return <PageLoader />
  if (error) return <ErrorBox error={error} onRetry={reload} />
  const rows = [...data.rows, data.total]
  const cols = [{ key: 'p', label: 'Programme', value: (r) => r.programme }, { key: 'g', label: 'No. of students graduating in the year', value: (r) => r.graduating },
    { key: 'pl', label: 'No. of students placed', value: (r) => r.placed }, { key: 'm', label: 'Median salary of placed graduates (Rs. per annum)', value: (r) => r.medianSalaryRupees ?? '' },
    { key: 'h', label: 'No. of students selected for higher studies', value: (r) => r.higherStudies }]
  return (
    <div className="space-y-3">
      <div className="flex flex-wrap items-center gap-2"><p className="flex-1 text-sm text-ink-soft">NIRF “Graduation Outcome” format for academic year {data.academicYear}{data.college ? `, ${data.college}` : ', all colleges'}. Check against the university result before submitting.</p>
        <button className="btn-outline" onClick={() => exportXlsx(`NIRF-placement-${data.academicYear}${data.college ? `-${data.college}` : ''}`, rows, cols)}><Download className="h-4 w-4" />Excel</button></div>
      <div className="card table-wrap"><table className="tbl">
        <thead><tr>{cols.map((c) => <th key={c.key}>{c.label}</th>)}</tr></thead>
        <tbody>{rows.map((r) => <tr key={r.programme} className={r.programme === 'Total' ? 'font-semibold' : ''}><td>{r.programme}</td><td className="num">{r.graduating}</td><td className="num">{r.placed}</td><td className="num">{rupees(r.medianSalaryRupees)}</td><td className="num">{r.higherStudies}</td></tr>)}</tbody>
      </table></div>
    </div>
  )
}

function Naac({ batch, college }) {
  const { data, loading, error, reload } = useData(() => api.get(`/api/admin/reports/naac?batch=${batch}${college ? `&college=${encodeURIComponent(college)}` : ''}`), [batch, college])
  if (loading) return <PageLoader />
  if (error) return <ErrorBox error={error} onRetry={reload} />
  const pc = [{ key: 'y', label: 'Year', value: (r) => r.year }, { key: 'n', label: 'Name of student placed', value: (r) => r.studentName }, { key: 'p', label: 'Program graduated from', value: (r) => r.programme },
    { key: 'e', label: 'Name of the employer', value: (r) => r.employer }, { key: 'c', label: 'Employer contact details', value: (r) => r.employerContact }, { key: 'k', label: 'Pay package at appointment (LPA)', value: (r) => r.packageLpa }]
  const hc = [{ key: 'y', label: 'Year', value: (r) => r.year }, { key: 'n', label: 'Name of student', value: (r) => r.studentName }, { key: 'p', label: 'Program graduated from', value: (r) => r.programme },
    { key: 'i', label: 'Name of institution joined', value: (r) => r.institution }, { key: 'a', label: 'Name of programme admitted to', value: (r) => r.programmeAdmitted }]
  return (
    <div className="space-y-6">
      <section className="space-y-2">
        <div className="flex flex-wrap items-center gap-2"><h2 className="h-section flex-1">5.2.1: Students placed ({data.placed.length} offers, {data.distinctStudentsPlaced} students)</h2>
          <button className="btn-outline" onClick={() => exportXlsx(`NAAC-5.2.1-${data.academicYear}`, data.placed, pc)}><Download className="h-4 w-4" />Excel</button></div>
        <div className="card table-wrap max-h-[420px] overflow-y-auto"><table className="tbl"><thead><tr>{pc.map((c) => <th key={c.key}>{c.label}</th>)}</tr></thead>
          <tbody>{data.placed.map((r, i) => <tr key={i}>{pc.map((c) => <td key={c.key} className="text-sm">{c.value(r) ?? ''}</td>)}</tr>)}</tbody></table></div>
      </section>
      <section className="space-y-2">
        <div className="flex flex-wrap items-center gap-2"><h2 className="h-section flex-1">5.2.2: Progression to higher education ({data.higherStudies.length})</h2>
          <button className="btn-outline" onClick={() => exportXlsx(`NAAC-5.2.2-${data.academicYear}`, data.higherStudies, hc)}><Download className="h-4 w-4" />Excel</button></div>
        <p className="text-xs text-ink-faint">Students marked “Higher studies”. Fill in the institution and programme in the Excel file.</p>
        {data.higherStudies.length > 0 && <div className="card table-wrap"><table className="tbl"><thead><tr>{hc.map((c) => <th key={c.key}>{c.label}</th>)}</tr></thead>
          <tbody>{data.higherStudies.map((r, i) => <tr key={i}>{hc.map((c) => <td key={c.key} className="text-sm">{c.value(r) || '—'}</td>)}</tr>)}</tbody></table></div>}
      </section>
    </div>
  )
}

function Colleges({ batch }) {
  const { data, loading, error, reload } = useData(() => api.get(`/api/admin/reports/colleges?batch=${batch}`), [batch])
  if (loading) return <PageLoader />
  if (error) return <ErrorBox error={error} onRetry={reload} />
  const cols = [{ key: 'c', label: 'College', value: (r) => r.college }, { key: 's', label: 'Students', value: (r) => r.stats.students }, { key: 'p', label: 'Placed', value: (r) => r.stats.placed },
    { key: 'pc', label: 'Placed %', value: (r) => r.stats.placementPercent }, { key: 'm', label: 'Median LPA', value: (r) => r.stats.medianLpa }, { key: 'h', label: 'Highest LPA', value: (r) => r.stats.highestLpa }, { key: 'o', label: 'Offers', value: (r) => r.stats.offers }]
  return (
    <div className="space-y-3">
      <div className="flex justify-end"><button className="btn-outline" onClick={() => exportXlsx(`PCET-colleges-${batch}`, data, cols)}><Download className="h-4 w-4" />Excel</button></div>
      <div className="card table-wrap"><table className="tbl"><thead><tr>{cols.map((c) => <th key={c.key}>{c.label}</th>)}</tr></thead>
        <tbody>{data.map((r) => <tr key={r.college}><td className="font-semibold">{r.college}</td><td className="num">{r.stats.students}</td><td className="num">{r.stats.placed}</td>
          <td className="num">{r.stats.placementPercent != null ? `${r.stats.placementPercent}%` : '—'}</td><td className="num">{lpa(r.stats.medianLpa)}</td><td className="num">{lpa(r.stats.highestLpa)}</td><td className="num">{r.stats.offers}</td></tr>)}</tbody></table></div>
    </div>
  )
}

export default function Reports() {
  const { meta } = useAuth()
  const [params, setParams] = useSearchParams()
  const tab = params.get('tab') || 'nirf'
  const { data, loading, error } = useData(() => api.get('/api/admin/reports/batches'), [])
  const [batch, setBatch] = useState(null)
  const [college, setCollege] = useState('')
  useEffect(() => { if (data && !batch) { const y = new Date().getFullYear(); setBatch(data.batches.find((b) => b <= y) || data.batches[0]) } }, [data, batch])
  if (loading || (!batch && !error)) return <PageLoader />
  if (error) return <ErrorBox error={error} />
  const scoped = !!data.collegeScope
  return (
    <div>
      <PageHeader title="Reports" subtitle={scoped ? `NIRF and NAAC data for ${data.collegeScope}.` : 'NIRF and NAAC data, and a college-by-college comparison for the PCET group.'}
        actions={<div className="flex gap-2">
          <select className="input w-auto" value={batch} onChange={(e) => setBatch(Number(e.target.value))} aria-label="Batch">{data.batches.map((b) => <option key={b} value={b}>Batch {b} ({b - 1}-{String(b % 100).padStart(2, '0')})</option>)}</select>
          {!scoped && tab !== 'colleges' && <select className="input w-auto" value={college} onChange={(e) => setCollege(e.target.value)} aria-label="College"><option value="">All colleges</option>{meta.colleges.map((c) => <option key={c}>{c}</option>)}</select>}
        </div>} />
      <Tabs value={tab} onChange={(t) => setParams({ tab: t })} tabs={[{ value: 'nirf', label: 'NIRF' }, { value: 'naac', label: 'NAAC 5.2' }, ...(scoped ? [] : [{ value: 'colleges', label: 'College comparison' }])]} />
      <div className="mt-5">
        {tab === 'nirf' && <Nirf batch={batch} college={college} />}
        {tab === 'naac' && <Naac batch={batch} college={college} />}
        {tab === 'colleges' && !scoped && <Colleges batch={batch} />}
      </div>
    </div>
  )
}
