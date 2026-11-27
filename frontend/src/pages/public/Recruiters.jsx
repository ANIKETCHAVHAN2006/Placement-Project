import { Link } from 'react-router-dom'
import { api } from '../../lib/api'
import { useData, PageLoader, ErrorBox, CompanyLogo } from '../../components/ui'
import PublicLayout from '../../components/PublicLayout'

export default function Recruiters() {
  const { data, loading, error, reload } = useData(() => api.get('/api/public/site/recruiters'), [])
  return (
    <PublicLayout>
      <section className="mx-auto max-w-6xl px-4 py-10 sm:px-6">
        <h1 className="font-display text-[34px] font-extrabold tracking-tight">Our recruiters</h1>
        <p className="mb-6 text-ink-soft">Companies that have hired from or run drives at PCCOE.</p>
        {loading ? <PageLoader /> : error ? <ErrorBox error={error} onRetry={reload} /> : (
          <div className="grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-4">{data.map((c) => (
            <div key={c.name} className="card flex items-center gap-3 p-4">
              <CompanyLogo company={c} size={44} />
              <div className="min-w-0"><div className="truncate font-semibold">{c.name}</div><div className="truncate text-xs text-ink-soft">{c.industry || 'Recruiter'}{c.hires ? ` · ${c.hires} hire${c.hires === 1 ? '' : 's'}` : ''}</div></div>
            </div>
          ))}</div>
        )}
        <div className="mt-8 rounded-xl2 bg-indigo-600 p-6 text-white sm:flex sm:items-center sm:justify-between">
          <div><div className="font-display text-xl font-bold">Hiring freshers?</div><div className="text-indigo-100">Run a drive at PCCOE. We handle registrations, shortlists and scheduling.</div></div>
          <Link to="/recruit" className="btn mt-3 bg-white text-indigo-700 hover:bg-indigo-50 sm:mt-0">Recruit from PCCOE</Link>
        </div>
      </section>
    </PublicLayout>
  )
}
