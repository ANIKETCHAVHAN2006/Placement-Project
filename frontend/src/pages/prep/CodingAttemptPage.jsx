import { useEffect, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { ArrowLeft, Code2, Flag, Trophy } from 'lucide-react'
import { api } from '../../lib/api'
import { PageLoader, ErrorBox, useToast } from '../../components/ui'
import { useT } from '../../lib/i18n'
import { Difficulty } from './coding-common'
import { Countdown } from './CodingProblemPage'

/** A running (or finished) timed coding test: timer, problems with points, finish button. */
export default function CodingAttemptPage() {
  const { t } = useT()
  const toast = useToast()
  const { id } = useParams()
  const [a, setA] = useState(null)
  const [err, setErr] = useState(null)
  const load = () => api.get(`/api/student/coding/attempts/${id}`).then(setA).catch(setErr)
  useEffect(() => { load() // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [id])
  const finish = async () => {
    if (!window.confirm(t('Finish the test now? You won’t be able to submit again.'))) return
    try { setA(await api.post(`/api/student/coding/attempts/${id}/finish`)) } catch (x) { toast(x.message, 'error') }
  }
  if (err) return <ErrorBox error={err} />
  if (!a) return <PageLoader />
  return (
    <div className="mx-auto max-w-3xl space-y-4">
      <Link to="/prep?tab=coding" className="inline-flex items-center gap-1 text-sm font-semibold text-indigo-600"><ArrowLeft className="h-4 w-4" />{t('Preparation hub')}</Link>
      <div className="card p-5">
        <div className="flex flex-wrap items-center gap-3">
          <h1 className="font-display text-2xl font-semibold">{a.test.title}</h1>
          {a.open && <span className="ml-auto text-lg"><Countdown seconds={a.secondsLeft} onEnd={load} /></span>}
        </div>
        {a.test.instructions && <p className="mt-2 text-sm text-ink-soft">{a.test.instructions}</p>}
        <div className="mt-3 flex items-center gap-2 text-lg font-semibold"><Trophy className="h-5 w-5 text-soon" />{t('Score: {a}/{b}', { a: a.score, b: a.maxScore })}</div>
        {!a.open && <p className="mt-1 text-sm text-ink-soft">{t('This test is over. Your best submission for each problem counts.')}</p>}
      </div>
      <div className="card divide-y divide-line">{a.problems.map((p, i) => (
        <Link key={p.id} to={`/prep/coding/${p.id}?attempt=${a.attemptId}`} className="flex items-center gap-3 p-4 hover:bg-slate-50">
          <Code2 className="h-5 w-5 text-indigo-600" />
          <div className="flex-1"><div className="font-semibold">{i + 1}. {p.title}</div></div>
          <Difficulty d={p.difficulty} />
          <span className={`w-16 text-right font-semibold ${p.points === 100 ? 'text-open' : ''}`}>{p.points}/100</span>
        </Link>
      ))}</div>
      {a.open && <button className="btn-outline" onClick={finish}><Flag className="h-4 w-4" />{t('Finish test')}</button>}
    </div>
  )
}
