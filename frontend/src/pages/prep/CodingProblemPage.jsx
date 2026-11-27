import { useEffect, useMemo, useState } from 'react'
import { Link, useParams, useSearchParams } from 'react-router-dom'
import { ArrowLeft, Play, Send, Timer } from 'lucide-react'
import { api } from '../../lib/api'
import { PageLoader, ErrorBox, Spinner } from '../../components/ui'
import { fmtDate, fmtTime } from '../../lib/format'
import { useT } from '../../lib/i18n'
import { CodeEditor, Difficulty, LANG_LABEL, OutputBlock, STARTER, Verdict, store } from './coding-common'

export function Countdown({ seconds, onEnd }) {
  const [left, setLeft] = useState(seconds)
  useEffect(() => {
    const end = Date.now() + seconds * 1000
    const tick = () => { const s = Math.max(0, Math.round((end - Date.now()) / 1000)); setLeft(s); if (s === 0) onEnd?.() }
    tick(); const iv = setInterval(tick, 1000); return () => clearInterval(iv)
  // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [seconds])
  const h = Math.floor(left / 3600), m = Math.floor((left % 3600) / 60), s = left % 60
  return <span className={`inline-flex items-center gap-1 font-mono font-semibold ${left < 300 ? 'text-due' : ''}`} role="timer"><Timer className="h-4 w-4" />{h > 0 ? `${h}:` : ''}{String(m).padStart(2, '0')}:{String(s).padStart(2, '0')}</span>
}

export default function CodingProblemPage() {
  const { t } = useT()
  const { id } = useParams()
  const [params] = useSearchParams()
  const attemptId = params.get('attempt')
  const [p, setP] = useState(null)
  const [err, setErr] = useState(null)
  const [lang, setLang] = useState(() => store.get('ph-code-lang') || 'python')
  const draftKey = `ph-code-${id}-${attemptId || 'p'}-${lang}`
  const [code, setCode] = useState('')
  const [custom, setCustom] = useState(false)
  const [input, setInput] = useState('')
  const [busy, setBusy] = useState(null)
  const [out, setOut] = useState(null)
  const [runErr, setRunErr] = useState(null)
  const [expired, setExpired] = useState(false)

  const load = () => api.get(`/api/student/coding/problems/${id}${attemptId ? `?attemptId=${attemptId}` : ''}`).then(setP).catch(setErr)
  useEffect(() => { load() // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [id, attemptId])
  const [attempt, setAttempt] = useState(null)
  useEffect(() => { if (attemptId) api.get(`/api/student/coding/attempts/${attemptId}`).then(setAttempt).catch(() => {}) }, [attemptId])
  useEffect(() => { setCode(store.get(draftKey) ?? STARTER[lang]); store.set('ph-code-lang', lang) }, [draftKey, lang])
  const edit = (v) => { setCode(v); store.set(draftKey, v) }

  const act = async (kind) => {
    setBusy(kind); setRunErr(null); setOut(null)
    const body = { language: lang, code, attemptId: attemptId ? Number(attemptId) : null }
    if (kind === 'run' && custom) body.input = input
    try {
      const r = await api.post(`/api/student/coding/problems/${id}/${kind}`, body)
      setOut({ kind, ...r })
      if (kind === 'submit') { load(); if (r.attempt) setAttempt(r.attempt) }
    } catch (x) { setRunErr(x) } finally { setBusy(null) }
  }

  const history = useMemo(() => p?.history || [], [p])
  if (err) return <ErrorBox error={err} />
  if (!p) return <PageLoader />
  const back = attemptId ? `/prep/coding/attempts/${attemptId}` : '/prep?tab=coding'
  const locked = attemptId && (expired || (attempt && !attempt.open))
  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center gap-3">
        <Link to={back} className="inline-flex items-center gap-1 text-sm font-semibold text-indigo-600"><ArrowLeft className="h-4 w-4" />{attemptId ? t('Back to test') : t('All problems')}</Link>
        {attempt?.open && <span className="ml-auto"><Countdown seconds={attempt.secondsLeft} onEnd={() => setExpired(true)} /></span>}
      </div>
      <div className="grid gap-4 lg:grid-cols-2">
        <article className="card space-y-3 p-4 lg:max-h-[calc(100vh-9rem)] lg:overflow-auto">
          <div className="flex items-start justify-between gap-2"><h1 className="font-display text-2xl font-semibold">{p.title}</h1><Difficulty d={p.difficulty} /></div>
          <p className="whitespace-pre-wrap text-sm">{p.statement}</p>
          {p.inputFormat && <div><h3 className="text-sm font-semibold">{t('Input')}</h3><p className="whitespace-pre-wrap text-sm text-ink-soft">{p.inputFormat}</p></div>}
          {p.outputFormat && <div><h3 className="text-sm font-semibold">{t('Output')}</h3><p className="whitespace-pre-wrap text-sm text-ink-soft">{p.outputFormat}</p></div>}
          {p.constraints && <div><h3 className="text-sm font-semibold">{t('Constraints')}</h3><p className="whitespace-pre-wrap font-mono text-xs text-ink-soft">{p.constraints}</p></div>}
          {p.samples.map((s, i) => (
            <div key={i} className="grid gap-2 sm:grid-cols-2">
              <OutputBlock label={t('Sample input {n}', { n: i + 1 })} text={s.input || ' '} />
              <OutputBlock label={t('Sample output {n}', { n: i + 1 })} text={s.output || ' '} />
              {s.explanation && <p className="text-xs text-ink-soft sm:col-span-2">{s.explanation}</p>}
            </div>
          ))}
          <p className="text-xs text-ink-soft">{t('Submit checks your code on the samples and {n} hidden tests. Time limit {s} s per test.', { n: p.hiddenCount, s: p.timeLimitMs / 1000 })}</p>
          {history.length > 0 && (
            <div>
              <h3 className="mb-1 text-sm font-semibold">{t('Your submissions')}</h3>
              <ul className="divide-y divide-line text-sm">{history.map((h) => (
                <li key={h.id} className="flex items-center gap-2 py-1.5"><Verdict v={h.verdict} /><span>{h.passed}/{h.total}</span><span className="text-ink-soft">{LANG_LABEL[h.language]}</span><span className="ml-auto text-xs text-ink-soft">{fmtDate(h.createdAt)} {fmtTime(h.createdAt)}</span></li>
              ))}</ul>
            </div>
          )}
        </article>

        <div className="space-y-3">
          <div className="flex flex-wrap items-center gap-2">
            <select className="input w-auto" value={lang} onChange={(e) => setLang(e.target.value)} aria-label={t('Programming language')}>{p.languages.map((l) => <option key={l} value={l}>{LANG_LABEL[l]}</option>)}</select>
            <button type="button" className="text-xs font-semibold text-indigo-600" onClick={() => { if (window.confirm(t('Replace your code with the starting template?'))) edit(STARTER[lang]) }}>{t('Reset code')}</button>
            <label className="ml-auto flex items-center gap-1.5 text-sm"><input type="checkbox" className="accent-indigo-600" checked={custom} onChange={(e) => setCustom(e.target.checked)} />{t('Custom input')}</label>
          </div>
          <CodeEditor value={code} onChange={edit} label={t('Your code')} />
          {custom && <textarea className="input font-mono text-xs" rows={4} value={input} onChange={(e) => setInput(e.target.value)} placeholder={t('Input for your program')} aria-label={t('Custom input')} />}
          {locked ? <div className="card bg-slate-50 p-3 text-sm">{t('Time is up for this test. Your earlier submissions count.')}</div> : (
            <div className="flex gap-2">
              <button className="btn-outline" disabled={!!busy || !p.runner} onClick={() => act('run')}>{busy === 'run' ? <Spinner /> : <Play className="h-4 w-4" />}{t('Run')}</button>
              <button className="btn-primary" disabled={!!busy || !p.runner} onClick={() => act('submit')}>{busy === 'submit' ? <Spinner /> : <Send className="h-4 w-4" />}{t('Submit')}</button>
            </div>
          )}
          <ErrorBox error={runErr} />
          {out && <Result out={out} />}
        </div>
      </div>
    </div>
  )
}

function Result({ out }) {
  const { t } = useT()
  if (out.kind === 'submit') {
    const s = out.submission
    return (
      <div className="card space-y-3 p-4" aria-live="polite">
        <div className="flex items-center gap-2"><Verdict v={s.verdict} /><span className="font-semibold">{t('{a} of {b} tests passed', { a: s.passed, b: s.total })}</span>{out.attempt && <span className="ml-auto text-sm">{t('Test score: {a}/{b}', { a: out.attempt.score, b: out.attempt.maxScore })}</span>}</div>
        {s.verdict === 'COMPILE_ERROR' && <OutputBlock label={t('Compiler output')} text={out.compileOutput} />}
        <ul className="grid gap-1 text-sm sm:grid-cols-2">{out.tests.map((x) => <li key={x.name} className="flex items-center gap-2"><Verdict v={x.status} /><span>{t(x.name.replace(/ \d+$/, ' {n}'), { n: x.name.match(/\d+$/)?.[0] })}</span><span className="ml-auto text-xs text-ink-soft">{x.timeMs} ms</span></li>)}</ul>
        {out.tests.filter((x) => x.stdout != null && x.status !== 'PASSED').slice(0, 1).map((x) => <div key={x.name} className="space-y-2"><OutputBlock label={t('Your output ({name})', { name: x.name })} text={x.stdout} /><OutputBlock label={t('Errors')} text={x.stderr} /></div>)}
      </div>
    )
  }
  if (!out.compile?.ok) return <div className="card p-4"><Verdict v="COMPILE_ERROR" /><div className="mt-2"><OutputBlock label={t('Compiler output')} text={out.compile?.output} /></div></div>
  return (
    <div className="space-y-3" aria-live="polite">{out.results.map((r, i) => (
      <div key={i} className="card space-y-2 p-4">
        <div className="flex items-center gap-2"><Verdict v={r.passed ? 'PASSED' : r.status} /><span className="text-sm font-semibold">{r.passed === undefined ? t('Your input') : t('Sample {n}', { n: i + 1 })}</span><span className="ml-auto text-xs text-ink-soft">{r.timeMs} ms</span></div>
        <OutputBlock label={t('Output')} text={r.stdout} />
        <OutputBlock label={t('Errors')} text={r.stderr} />
      </div>
    ))}</div>
  )
}
