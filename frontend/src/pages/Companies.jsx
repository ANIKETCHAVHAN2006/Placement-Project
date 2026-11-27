import { useState } from 'react'
import { Link } from 'react-router-dom'
import { Search, Building2 } from 'lucide-react'
import { api } from '../lib/api'
import { useData, PageLoader, ErrorBox, PageHeader, CompanyLogo, Empty } from '../components/ui'
import { fmtLpa } from '../lib/format'

export default function Companies() {
  const { data, loading, error, reload } = useData(() => api.get('/api/companies'))
  const [q, setQ] = useState('')
  if (loading) return <PageLoader />
  if (error) return <ErrorBox error={error} onRetry={reload} />
  const list = data.filter((x) => !q || [x.company.name, x.company.industry, x.company.location].join(' ').toLowerCase().includes(q.toLowerCase()))
  return (
    <div>
      <PageHeader title="Companies" subtitle="Every company that has recruited from the college, with its placement history." />
      <div className="relative mb-5 max-w-md">
        <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-ink-faint" />
        <input className="input pl-9" placeholder="Search by name, industry or city" value={q} onChange={(e) => setQ(e.target.value)} />
      </div>
      {list.length === 0 ? <Empty icon={Building2} title="No companies match" /> : (
        <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3">
          {list.map(({ company: c, studentsSelected, highestPackage, yearsVisited, roles }) => (
            <Link key={c.id} to={`/companies/${c.id}`} className="card flex flex-col p-4 hover:border-indigo-200">
              <div className="flex items-center gap-3">
                <CompanyLogo company={c} />
                <div className="min-w-0"><div className="truncate font-display text-[17px] font-semibold">{c.name}</div><div className="truncate text-sm text-ink-soft">{c.industry || 'Industry not set'}{c.location ? `, ${c.location}` : ''}</div></div>
              </div>
              {c.whatTheyDo && <p className="mt-3 line-clamp-2 text-sm text-ink-soft">{c.whatTheyDo}</p>}
              {roles?.length > 0 && <p className="mt-2 truncate text-xs text-ink-faint">Roles: {roles.join(', ')}</p>}
              <div className="mt-auto grid grid-cols-3 gap-2 border-t border-line pt-3 text-center">
                <div><div className="num font-display text-lg font-bold">{studentsSelected}</div><div className="text-[11.5px] text-ink-soft">selected</div></div>
                <div><div className="num font-display text-lg font-bold">{highestPackage ? fmtLpa(highestPackage).replace(' LPA', '') : '—'}</div><div className="text-[11.5px] text-ink-soft">best LPA</div></div>
                <div><div className="num font-display text-lg font-bold">{yearsVisited.length}</div><div className="text-[11.5px] text-ink-soft">{yearsVisited.length === 1 ? 'year' : 'years'} visited</div></div>
              </div>
            </Link>
          ))}
        </div>
      )}
    </div>
  )
}
