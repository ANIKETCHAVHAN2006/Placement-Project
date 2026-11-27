import { useState } from 'react'
import { api } from '../../lib/api'
import { useData, PageLoader, ErrorBox, CompanyLogo, Empty } from '../../components/ui'
import { shortDept, initials } from '../../lib/format'
import PublicLayout from '../../components/PublicLayout'
import { Trophy } from 'lucide-react'

export default function Placed() {
  const { data, loading, error, reload } = useData(() => api.get('/api/public/site/gallery'), [])
  const [dept, setDept] = useState('')
  const depts = [...new Set((data || []).map((p) => p.department).filter(Boolean))].sort()
  const list = (data || []).filter((p) => !dept || p.department === dept)
  return (
    <PublicLayout>
      <section className="mx-auto max-w-6xl px-4 py-10 sm:px-6">
        <div className="mb-6 flex flex-wrap items-end justify-between gap-3">
          <div><h1 className="font-display text-[34px] font-extrabold tracking-tight">Placed students</h1><p className="text-ink-soft">Congratulations to our placed students. Shown only with each student’s permission.</p></div>
          {depts.length > 1 && <select className="input w-auto" value={dept} onChange={(e) => setDept(e.target.value)} aria-label="Branch"><option value="">All branches</option>{depts.map((d) => <option key={d}>{d}</option>)}</select>}
        </div>
        {loading ? <PageLoader /> : error ? <ErrorBox error={error} onRetry={reload} /> : list.length === 0 ? <Empty icon={Trophy} title="Coming soon" /> : (
          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-3">{list.map((p, i) => (
            <div key={i} className="card flex items-center gap-3 p-4">
              <div className="flex h-12 w-12 shrink-0 items-center justify-center rounded-full bg-indigo-50 font-display font-bold text-indigo-700">{initials(p.name)}</div>
              <div className="min-w-0 flex-1"><div className="truncate font-semibold">{p.name}</div><div className="truncate text-xs text-ink-soft">{shortDept(p.department)} · Batch {p.batch}</div>
                <div className="mt-0.5 truncate text-sm">{p.role}</div></div>
              <div className="flex flex-col items-center gap-1"><CompanyLogo company={{ name: p.company, logoUrl: p.logoUrl }} size={36} /><span className="max-w-[90px] truncate text-[11px] text-ink-soft">{p.company}</span></div>
            </div>
          ))}</div>
        )}
      </section>
    </PublicLayout>
  )
}
