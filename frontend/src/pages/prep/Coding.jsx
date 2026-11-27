import { Link, useNavigate } from 'react-router-dom'
import { Code2, CheckCircle2, Timer, PlayCircle, Trophy } from 'lucide-react'
import { api } from '../../lib/api'
import { useData, PageLoader, ErrorBox, Empty, Pill, useToast } from '../../components/ui'
import { fmtDate, fmtTime } from '../../lib/format'
import { useT } from '../../lib/i18n'
import { Difficulty } from './coding-common'

/** "Coding" tab of the preparation hub: practice problems and timed coding tests. */
export default function Coding() {
  const { t } = useT()
  const toast = useToast()
  const nav = useNavigate()
  const { data, loading, error, reload } = useData(() => api.get('/api/student/coding'), [])
  if (loading) return <PageLoader />
  if (error) return <ErrorBox error={error} onRetry={reload} />
  const start = async (id) => {
    try { const a = await api.post(`/api/student/coding/tests/${id}/start`); nav(`/prep/coding/attempts/${a.attemptId}`) } catch (x) { toast(x.message, 'error') }
  }
  const solved = data.problems.filter((p) => p.solved).length
  return (
    <div className="space-y-6">
      {!data.runner && <div className="card border-soon/40 bg-amber-50 p-3 text-sm">{t('Running code isn’t set up on this server yet. You can read the problems, but Run and Submit won’t work until the placement cell turns it on.')}</div>}

      {data.tests.length > 0 && (
        <section>
          <h2 className="mb-2 font-display text-lg font-semibold">{t('Coding tests')}</h2>
          <div className="grid gap-3 md:grid-cols-2">{data.tests.map(({ test: x, state, attemptId, score, maxScore }) => (
            <article key={x.id} className="card p-4">
              <div className="flex items-start justify-between gap-2">
                <div className="font-display text-lg font-semibold">{x.title}</div>
                {state === 'IN_PROGRESS' && <Pill tone="soon">{t('In progress')}</Pill>}
                {state === 'DONE' && <Pill tone="open">{t('Finished')}</Pill>}
                {state === 'UPCOMING' && <Pill tone="indigo">{t('Upcoming')}</Pill>}
              </div>
              <div className="text-sm text-ink-soft">{t('{n} problems · {m} minutes', { n: x.problemIds.length, m: x.durationMinutes })}</div>
              <div className="text-sm text-ink-soft">{t('Open {from} to {to}', { from: `${fmtDate(x.opensAt)} ${fmtTime(x.opensAt)}`, to: `${fmtDate(x.closesAt)} ${fmtTime(x.closesAt)}` })}</div>
              {x.instructions && <p className="mt-2 text-sm text-ink-soft">{x.instructions}</p>}
              <div className="mt-3 flex items-center gap-3">
                {state === 'OPEN' && <button className="btn-primary py-1.5 text-sm" onClick={() => { if (window.confirm(t('The timer starts as soon as you begin and keeps running even if you close the page. Start now?'))) start(x.id) }}><Timer className="h-4 w-4" />{t('Start test')}</button>}
                {state === 'IN_PROGRESS' && <Link className="btn-primary py-1.5 text-sm" to={`/prep/coding/attempts/${attemptId}`}><PlayCircle className="h-4 w-4" />{t('Continue')}</Link>}
                {state === 'DONE' && <Link className="btn-outline py-1.5 text-sm" to={`/prep/coding/attempts/${attemptId}`}>{t('See result')}</Link>}
                {score != null && <span className="inline-flex items-center gap-1 text-sm font-semibold"><Trophy className="h-4 w-4 text-soon" />{score}/{maxScore}</span>}
              </div>
            </article>
          ))}</div>
        </section>
      )}

      <section>
        <div className="mb-2 flex items-baseline justify-between">
          <h2 className="font-display text-lg font-semibold">{t('Practice problems')}</h2>
          {data.problems.length > 0 && <span className="text-sm text-ink-soft">{t('{a} of {b} solved', { a: solved, b: data.problems.length })}</span>}
        </div>
        {!data.problems.length ? <Empty icon={Code2} title={t('No problems yet')}>{t('The placement cell will add coding problems here.')}</Empty> : (
          <div className="card divide-y divide-line">{data.problems.map((p) => (
            <Link key={p.id} to={`/prep/coding/${p.id}`} className="flex items-center gap-3 p-3 hover:bg-slate-50">
              {p.solved ? <CheckCircle2 className="h-5 w-5 shrink-0 text-open" aria-label={t('Solved')} /> : <Code2 className={`h-5 w-5 shrink-0 ${p.tried ? 'text-soon' : 'text-ink-soft'}`} />}
              <div className="min-w-0 flex-1">
                <div className="font-semibold">{p.title}</div>
                {p.tags && <div className="truncate text-xs text-ink-soft">{p.tags}</div>}
              </div>
              <Difficulty d={p.difficulty} />
            </Link>
          ))}</div>
        )}
        <p className="mt-2 text-xs text-ink-soft">{t('Programs read from standard input and print to standard output. C, C++, Java (class Main) and Python 3 are supported.')}</p>
      </section>
    </div>
  )
}
