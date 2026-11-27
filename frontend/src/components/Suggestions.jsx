import { Link } from 'react-router-dom'
import { Sparkles } from 'lucide-react'
import { api } from '../lib/api'
import { useData, CompanyLogo } from './ui'
import { pay, countdown } from '../lib/format'
import { useT } from '../lib/i18n'

export default function Suggestions() {
  const { t } = useT()
  const { data } = useData(() => api.get('/api/student/suggestions'), [])
  if (!data?.length) return null
  return (
    <section>
      <h2 className="h-section mb-3 flex items-center gap-2"><Sparkles className="h-5 w-5 text-indigo-600" />{t('Recommended for you')}</h2>
      <div className="grid gap-3 md:grid-cols-2 xl:grid-cols-3">{data.map(({ opportunity: o, match }) => {
        const cd = countdown(o.registrationDeadline)
        return (
          <Link key={o.id} to={`/opportunities/${o.id}`} className="card flex gap-3 p-4 hover:border-indigo-200">
            <CompanyLogo company={o.company} size={40} />
            <div className="min-w-0 flex-1"><div className="truncate font-semibold">{o.company.name}</div><div className="truncate text-sm text-ink-soft">{o.role}, {pay(o)}</div>
              <div className="mt-1 text-xs text-ink-faint">{match.matched.length ? t('Matches {skills}', { skills: match.matched.slice(0, 3).join(', ') }) : match.missing.length ? t('Asks for {skills}', { skills: match.missing.slice(0, 3).join(', ') }) : t('You are eligible')}{cd ? ` · ${cd.value} ${cd.unit}` : ''}</div></div>
            {match.percent != null ? <span className="num font-display text-lg font-bold text-indigo-700">{match.percent}%</span> : <span className="text-xs font-semibold text-open">{t('Eligible')}</span>}
          </Link>
        )
      })}</div>
    </section>
  )
}
