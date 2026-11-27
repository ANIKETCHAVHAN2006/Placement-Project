import { useEffect, useRef, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { ArrowLeft, Timer, CheckCircle2, XCircle } from 'lucide-react'
import { api } from '../../lib/api'
import { PageLoader, ErrorBox } from '../../components/ui'

export default function MockTestPage() {
  const { id } = useParams()
  const [t, setT] = useState(null)
  const [answers, setAnswers] = useState({})
  const [left, setLeft] = useState(null)
  const [result, setResult] = useState(null)
  const [err, setErr] = useState(null)
  const [busy, setBusy] = useState(false)
  const saveTimer = useRef(null)
  const submitted = useRef(false)
  const latest = useRef({})
  useEffect(() => { latest.current = answers }, [answers])

  useEffect(() => { api.post(`/api/student/prep/tests/${id}/start`).then((r) => { setT(r); setAnswers(r.answers || {}) }).catch(setErr) }, [id])
  const submit = async () => {
    if (submitted.current || !t) return
    submitted.current = true; setBusy(true)
    try { setResult(await api.post(`/api/student/prep/attempts/${t.attemptId}/submit`, { answers: latest.current })) } catch (x) { setErr(x); submitted.current = false } finally { setBusy(false) }
  }
  useEffect(() => {
    if (!t || result) return
    const tick = () => { const s = Math.max(0, Math.round((new Date(t.endsAt) - Date.now()) / 1000)); setLeft(s); if (s === 0) submit() }
    tick(); const iv = setInterval(tick, 1000); return () => clearInterval(iv)
  // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [t, result])
  const choose = (qid, i) => {
    const next = { ...answers, [qid]: String(i) }
    setAnswers(next)
    clearTimeout(saveTimer.current)
    saveTimer.current = setTimeout(() => api.put(`/api/student/prep/attempts/${t.attemptId}`, { answers: next }).catch(() => {}), 600)
  }

  if (err && !t) return <ErrorBox error={err} />
  if (!t) return <PageLoader />
  const review = result ? Object.fromEntries(result.review.map((r) => [r.id, r])) : {}
  const answered = Object.keys(answers).length

  return (
    <div className="mx-auto max-w-3xl">
      <Link to="/prep?tab=tests" className="mb-4 inline-flex items-center gap-1.5 text-sm font-semibold text-ink-soft hover:text-ink"><ArrowLeft className="h-4 w-4" />Mock tests</Link>
      <div className="sticky top-14 z-10 mb-5 flex items-center gap-3 rounded-xl2 border border-line bg-white/95 p-3 shadow-card backdrop-blur lg:top-2">
        <div className="min-w-0 flex-1"><div className="truncate font-display font-semibold">{t.test.title}</div><div className="text-xs text-ink-soft">{answered}/{t.questions.length} answered</div></div>
        {result ? <div className="num font-display text-xl font-bold">{result.score}/{result.total}</div>
          : <><span className={`num inline-flex items-center gap-1 font-display text-lg font-bold ${left < 60 ? 'text-due' : ''}`}><Timer className="h-5 w-5" />{Math.floor((left || 0) / 60)}:{String((left || 0) % 60).padStart(2, '0')}</span>
            <button className="btn-primary" disabled={busy} onClick={() => window.confirm(answered < t.questions.length ? `${t.questions.length - answered} unanswered. Submit anyway?` : 'Submit your answers?') && submit()}>Submit</button></>}
      </div>
      {result?.late && <p className="mb-4 rounded-lg bg-soon-bg px-3 py-2 text-sm text-soon">Time ran out, so only answers saved before the end were counted.</p>}
      <ErrorBox error={err} />
      <ol className="space-y-4">{t.questions.map((q, n) => {
        const r = review[q.id]
        return (
          <li key={q.id} className="card p-4">
            <div className="mb-3 flex gap-2"><span className="num font-semibold text-ink-faint">{n + 1}.</span><p className="whitespace-pre-wrap font-medium">{q.text}</p></div>
            <div className="grid gap-2" role="radiogroup">{q.options.map((o, i) => {
              const picked = answers[q.id] === String(i)
              const correct = r && r.answer === String(i)
              const cls = r ? (correct ? 'border-open bg-open-bg' : picked ? 'border-due bg-due-bg' : 'border-line') : picked ? 'border-indigo-600 bg-indigo-50' : 'border-line hover:border-ink-faint'
              return (
                <button key={i} type="button" role="radio" aria-checked={picked} disabled={!!result} onClick={() => choose(q.id, i)} className={`flex items-center gap-2 rounded-lg border px-3 py-2 text-left text-sm ${cls}`}>
                  <span className="num w-5 font-semibold text-ink-faint">{String.fromCharCode(65 + i)}</span><span className="flex-1">{o}</span>
                  {r && correct && <CheckCircle2 className="h-4 w-4 text-open" />}{r && picked && !correct && <XCircle className="h-4 w-4 text-due" />}
                </button>
              )
            })}</div>
            {r?.explanation && <p className="mt-3 text-sm text-ink-soft"><b>Why:</b> {r.explanation}</p>}
          </li>
        )
      })}</ol>
      {result && <div className="mt-6 flex justify-center"><Link to="/prep?tab=tests" className="btn-outline">Back to tests</Link></div>}
    </div>
  )
}
