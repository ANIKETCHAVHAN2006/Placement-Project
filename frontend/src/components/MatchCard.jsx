import { Sparkles } from 'lucide-react'
import { Link } from 'react-router-dom'
import { api } from '../lib/api'
import { useData } from './ui'

export default function MatchCard({ opportunityId }) {
  const { data } = useData(() => api.get(`/api/student/opportunities/${opportunityId}/match`), [opportunityId])
  if (!data) return null
  const tone = data.percent == null ? 'text-ink-soft' : data.percent >= 70 ? 'text-open' : data.percent >= 40 ? 'text-soon' : 'text-due'
  return (
    <section className="card p-5">
      <div className="flex items-center gap-2"><Sparkles className="h-5 w-5 text-indigo-600" /><h2 className="h-section flex-1">Your profile match</h2>{data.percent != null ? <span className={`num font-display text-2xl font-extrabold ${tone}`}>{data.percent}%</span> : <span className="text-sm font-semibold text-ink-soft">{data.eligible ? 'Eligible' : 'Not eligible'}</span>}</div>
      {(data.matched.length > 0 || data.missing.length > 0) && (
        <div className="mt-3 space-y-2 text-sm">
          {data.matched.length > 0 && <div className="flex flex-wrap gap-1.5"><span className="text-ink-soft">You have:</span>{data.matched.map((s) => <span key={s} className="rounded-full bg-open-bg px-2 py-0.5 text-xs font-semibold text-open">{s}</span>)}</div>}
          {data.missing.length > 0 && <div className="flex flex-wrap gap-1.5"><span className="text-ink-soft">Asked for:</span>{data.missing.map((s) => <span key={s} className="rounded-full bg-paper px-2 py-0.5 text-xs font-semibold text-ink-soft">{s}</span>)}</div>}
        </div>
      )}
      <p className="mt-3 text-sm text-ink-soft">{data.advice} {!data.hasProfile && <Link to="/profile" className="font-semibold text-indigo-600">Build your profile</Link>}</p>
      <p className="mt-1 text-xs text-ink-faint">Based on skills found in the notice and in your resume profile. It’s a guide, not a prediction.</p>
    </section>
  )
}
