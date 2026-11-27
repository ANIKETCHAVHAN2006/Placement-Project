import { useMemo, useState } from 'react'
import { Trophy } from 'lucide-react'
import { api } from '../lib/api'
import { useAuth } from '../lib/auth'
import { useData, PageLoader, ErrorBox, PageHeader, CompanyLogo, Empty } from '../components/ui'
import { fmtLpa, fmtStipend, shortDept } from '../lib/format'

export default function Gallery() {
  const { meta } = useAuth()
  const { data, loading, error, reload } = useData(() => api.get('/api/gallery'))
  const [f, setF] = useState({ dept: '', batch: '', company: '', minPkg: '', ay: '' })
  const options = useMemo(() => {
    const d = data || []
    return {
      batches: [...new Set(d.map((x) => x.passoutYear).filter(Boolean))].sort().reverse(),
      companies: [...new Set(d.map((x) => x.companyName))].sort(),
      ays: [...new Set(d.map((x) => x.academicYear).filter(Boolean))].sort().reverse(),
    }
  }, [data])
  if (loading) return <PageLoader />
  if (error) return <ErrorBox error={error} onRetry={reload} />
  const list = data.filter((x) => (!f.dept || x.department === f.dept) && (!f.batch || String(x.passoutYear) === f.batch)
    && (!f.company || x.companyName === f.company) && (!f.minPkg || (x.packageLpa ?? 0) >= Number(f.minPkg)) && (!f.ay || x.academicYear === f.ay))
  const set = (k) => (e) => setF({ ...f, [k]: e.target.value })
  return (
    <div>
      <PageHeader title="Our placed students" subtitle="Congratulations to everyone who received an offer." />
      <div className="mb-5 grid gap-3 sm:grid-cols-3 lg:grid-cols-5">
        <select className="input" value={f.dept} onChange={set('dept')} aria-label="Department"><option value="">All departments</option>{meta.departments.map((d) => <option key={d} value={d}>{shortDept(d)}</option>)}</select>
        <select className="input" value={f.batch} onChange={set('batch')} aria-label="Batch"><option value="">All batches</option>{options.batches.map((b) => <option key={b}>{b}</option>)}</select>
        <select className="input" value={f.company} onChange={set('company')} aria-label="Company"><option value="">All companies</option>{options.companies.map((c) => <option key={c}>{c}</option>)}</select>
        <select className="input" value={f.minPkg} onChange={set('minPkg')} aria-label="Package"><option value="">Any package</option>{[4, 6, 8, 10].map((n) => <option key={n} value={n}>₹{n} LPA and above</option>)}</select>
        <select className="input" value={f.ay} onChange={set('ay')} aria-label="Academic year"><option value="">All academic years</option>{options.ays.map((a) => <option key={a}>{a}</option>)}</select>
      </div>
      {list.length === 0 ? <Empty icon={Trophy} title="No placements match these filters" /> : (
        <div className="grid grid-cols-2 gap-3 md:grid-cols-3 xl:grid-cols-4">
          {list.map((p) => (
            <div key={p.id} className="card flex flex-col items-center p-4 text-center">
              <CompanyLogo company={{ name: p.companyName, logoUrl: p.companyLogo }} size={52} />
              <div className="mt-3 font-display text-[17px] font-bold leading-tight">{p.studentName}</div>
              <div className="text-[13px] text-ink-soft">{shortDept(p.department)}</div>
              <div className="num mt-2 font-display text-lg font-bold text-open">{p.packageLpa != null ? fmtLpa(p.packageLpa) : fmtStipend(p.stipendPerMonth)}</div>
              <div className="text-[13px] text-ink-soft">{p.companyName}</div>
              <div className="text-xs text-ink-faint">{p.location}</div>
            </div>
          ))}
        </div>
      )}
    </div>
  )
}
