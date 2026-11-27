import { useMemo, useState } from 'react'
import { Search, SlidersHorizontal, Sparkles, X } from 'lucide-react'
import { api, qs } from '../../lib/api'
import { useAuth } from '../../lib/auth'
import { useData, PageLoader, ErrorBox, PageHeader, Empty } from '../../components/ui'
import OpportunityCard from '../../components/OpportunityCard'
import { split, shortDept } from '../../lib/format'
import { useT } from '../../lib/i18n'

const isNatural = (q) => q.trim().split(/\s+/).length >= 3

export default function Opportunities({ internships = false }) {
  const { meta } = useAuth()
  const { t } = useT()
  const [query, setQuery] = useState('')
  const [submitted, setSubmitted] = useState('')
  const [showFilters, setShowFilters] = useState(false)
  const [f, setF] = useState({ eligibleOnly: false, openOnly: true, dept: '', type: '', location: '', minPay: '', season: '', paid: '', maxMonths: '' })

  const nl = isNatural(submitted)
  const { data, loading, error, reload } = useData(
    () => api.get(`/api/student/opportunities${qs({ internships, q: nl ? submitted : undefined })}`), [internships, submitted])

  const list = useMemo(() => {
    if (!data) return []
    const q = nl ? '' : submitted.toLowerCase()
    return data.filter((v) => {
      const o = v.opportunity
      if (q && ![o.company.name, o.role, o.location, o.eligibleDepartments, o.company.industry, o.eligiblePassoutYears].join(' ').toLowerCase().includes(q)) return false
      if (f.eligibleOnly && !v.eligible) return false
      if (f.openOnly && v.displayStatus === 'CLOSED') return false
      if (f.dept && split(o.eligibleDepartments).length && !split(o.eligibleDepartments).includes(f.dept)) return false
      if (f.type && o.jobType !== f.type) return false
      if (f.location && !(o.location || '').toLowerCase().includes(f.location.toLowerCase())) return false
      if (f.minPay) {
        const n = Number(f.minPay)
        if (internships ? (o.stipendPerMonth ?? -1) < n : (o.packageLpa ?? -1) < n) return false
      }
      if (f.season && o.internshipSeason !== f.season) return false
      if (f.paid === 'paid' && !(o.stipendPerMonth > 0)) return false
      if (f.paid === 'unpaid' && o.stipendPerMonth !== 0) return false
      if (f.maxMonths && (o.durationMonths ?? 99) > Number(f.maxMonths)) return false
      return true
    })
  }, [data, f, submitted, nl, internships])

  const set = (k) => (e) => setF({ ...f, [k]: e.target.type === 'checkbox' ? e.target.checked : e.target.value })
  const activeCount = ['dept', 'type', 'location', 'minPay', 'season', 'paid', 'maxMonths'].filter((k) => f[k]).length

  return (
    <div>
      <PageHeader title={t(internships ? 'Internships' : 'Placement opportunities')}
        subtitle={t(internships ? 'Summer, winter and PPO internships open to your batch.' : 'Every drive announced by the placement cell, sorted by deadline.')} />

      <form onSubmit={(e) => { e.preventDefault(); setSubmitted(query) }} className="mb-3 flex gap-2">
        <div className="relative flex-1">
          <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-ink-faint" />
          <input className="input pl-9" value={query} onChange={(e) => setQuery(e.target.value)}
            placeholder={t(internships ? 'Try “mechanical internships in Pune with stipend above 15000”' : 'Company, role or a sentence like “software jobs in Pune above 6 LPA”')} />
          {query && <button type="button" onClick={() => { setQuery(''); setSubmitted('') }} className="absolute right-2 top-1/2 -translate-y-1/2 p-1 text-ink-faint" aria-label={t('Clear search')}><X className="h-4 w-4" /></button>}
        </div>
        <button className="btn-primary">{t('Search')}</button>
        <button type="button" className="btn-outline" onClick={() => setShowFilters((s) => !s)} aria-expanded={showFilters}>
          <SlidersHorizontal className="h-4 w-4" /><span className="hidden sm:inline">{t('Filters')}</span>{activeCount > 0 && <span className="num">({activeCount})</span>}
        </button>
      </form>

      {nl && <p className="mb-3 flex items-center gap-1.5 text-[13px] text-indigo-700"><Sparkles className="h-3.5 w-3.5" />{t('Showing matches for “{q}”', { q: submitted })}</p>}

      <div className="mb-4 flex flex-wrap items-center gap-4 text-sm">
        <label className="flex items-center gap-2"><input type="checkbox" checked={f.eligibleOnly} onChange={set('eligibleOnly')} className="accent-indigo-600" />{t('Only ones I’m eligible for')}</label>
        <label className="flex items-center gap-2"><input type="checkbox" checked={f.openOnly} onChange={set('openOnly')} className="accent-indigo-600" />{t('Hide closed')}</label>
      </div>

      {showFilters && (
        <div className="card mb-5 grid gap-3 p-4 sm:grid-cols-2 lg:grid-cols-4">
          <label><span className="label">{t('Department')}</span>
            <select className="input" value={f.dept} onChange={set('dept')}><option value="">{t('Any')}</option>{meta.departments.map((d) => <option key={d} value={d}>{shortDept(d)}</option>)}</select></label>
          <label><span className="label">{t('Type')}</span>
            <select className="input" value={f.type} onChange={set('type')}>
              <option value="">{t('Any')}</option>
              {(internships ? [['INTERNSHIP', 'Internship'], ['INTERNSHIP_PPO', 'Internship + PPO']] : [['FULL_TIME', 'Full-time'], ['INTERNSHIP', 'Internship'], ['INTERNSHIP_PPO', 'Internship + PPO'], ['APPRENTICESHIP', 'Apprenticeship']]).map(([v, l]) => <option key={v} value={v}>{t(l)}</option>)}
            </select></label>
          <label><span className="label">{t('Location')}</span><input className="input" value={f.location} onChange={set('location')} placeholder={t('e.g. Pune')} /></label>
          <label><span className="label">{t(internships ? 'Minimum stipend (₹/month)' : 'Minimum package (LPA)')}</span><input className="input" type="number" min="0" value={f.minPay} onChange={set('minPay')} /></label>
          {internships && <>
            <label><span className="label">{t('Season')}</span><select className="input" value={f.season} onChange={set('season')}><option value="">{t('Any')}</option><option value="SUMMER">{t('Summer')}</option><option value="WINTER">{t('Winter')}</option></select></label>
            <label><span className="label">{t('Paid')}</span><select className="input" value={f.paid} onChange={set('paid')}><option value="">{t('Any')}</option><option value="paid">{t('Paid')}</option><option value="unpaid">{t('Unpaid')}</option></select></label>
            <label><span className="label">{t('Max duration (months)')}</span><input className="input" type="number" min="1" value={f.maxMonths} onChange={set('maxMonths')} /></label>
          </>}
          <div className="flex items-end"><button type="button" className="btn-ghost" onClick={() => setF({ ...f, dept: '', type: '', location: '', minPay: '', season: '', paid: '', maxMonths: '' })}>{t('Clear filters')}</button></div>
        </div>
      )}

      {loading ? <PageLoader /> : error ? <ErrorBox error={error} onRetry={reload} /> : list.length === 0 ? (
        <Empty icon={Search} title={t('No opportunities match')}>{t('Clear a filter or search for something broader.')}</Empty>
      ) : (
        <>
          <p className="num mb-3 text-sm text-ink-faint">{t(list.length === 1 ? '{n} opportunity' : '{n} opportunities', { n: list.length })}</p>
          <div className="grid gap-4 md:grid-cols-2 2xl:grid-cols-3">
            {list.map((v) => <OpportunityCard key={v.opportunity.id} view={v} to={`/opportunities/${v.opportunity.id}`} />)}
          </div>
        </>
      )}
    </div>
  )
}
