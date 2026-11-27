import { useState } from 'react'
import { Plus, Trash2, FlaskConical, Download, Eye, Code2 } from 'lucide-react'
import { api } from '../../lib/api'
import { useData, PageLoader, ErrorBox, Pill, Modal, Field, Empty, Spinner, useToast } from '../../components/ui'
import { DEPARTMENTS, shortDept, fmtDateTime } from '../../lib/format'
import { exportXlsx } from '../../lib/exporters'
import { CodeEditor, Difficulty, LANG_LABEL, OutputBlock, STARTER, Verdict } from './coding-common'

const toLocalInput = (d) => { if (!d) return ''; const x = new Date(d); x.setMinutes(x.getMinutes() - x.getTimezoneOffset()); return x.toISOString().slice(0, 16) }
const blankProblem = () => ({ title: '', difficulty: 'EASY', statement: '', inputFormat: '', outputFormat: '', constraints: '', tags: '', timeLimitMs: 2000, samples: [{ input: '', output: '', explanation: '' }], hidden: [{ input: '', output: '' }], published: false, testOnly: false })

function TestCases({ label, list, onChange, explanation }) {
  const upd = (i, k, v) => onChange(list.map((x, j) => (j === i ? { ...x, [k]: v } : x)))
  return (
    <div className="space-y-2">
      <div className="flex items-center justify-between"><span className="text-sm font-semibold">{label} ({list.length})</span>
        <button type="button" className="text-sm font-semibold text-indigo-600" onClick={() => onChange([...list, { input: '', output: '' }])}><Plus className="inline h-4 w-4" /> Add</button></div>
      {list.map((x, i) => (
        <div key={i} className="grid gap-2 rounded-xl border border-line p-2 sm:grid-cols-[1fr_1fr_auto]">
          <textarea className="input font-mono text-xs" rows={3} placeholder="Input" aria-label={`${label} ${i + 1} input`} value={x.input} onChange={(e) => upd(i, 'input', e.target.value)} />
          <textarea className="input font-mono text-xs" rows={3} placeholder="Expected output" aria-label={`${label} ${i + 1} output`} value={x.output} onChange={(e) => upd(i, 'output', e.target.value)} />
          <button type="button" className="self-start p-1 text-ink-soft hover:text-due" aria-label="Remove test" onClick={() => onChange(list.filter((_, j) => j !== i))}><Trash2 className="h-4 w-4" /></button>
          {explanation && <input className="input text-xs sm:col-span-3" placeholder="Explanation shown to students (optional)" value={x.explanation || ''} onChange={(e) => upd(i, 'explanation', e.target.value)} />}
        </div>
      ))}
    </div>
  )
}

function ProblemEditor({ initial, onClose, onSaved, runner }) {
  const toast = useToast()
  const [f, setF] = useState(initial)
  const [err, setErr] = useState(null)
  const [busy, setBusy] = useState(false)
  const [check, setCheck] = useState(null)
  const [lang, setLang] = useState('python')
  const [ref, setRef] = useState(STARTER.python)
  const [checking, setChecking] = useState(false)
  const set = (k) => (e) => setF({ ...f, [k]: e.target.type === 'checkbox' ? e.target.checked : e.target.value })
  const save = async () => {
    setBusy(true); setErr(null)
    try {
      const body = { ...f, timeLimitMs: Number(f.timeLimitMs) || 2000 }
      const r = f.id ? await api.put(`/api/admin/coding/problems/${f.id}`, body) : await api.post('/api/admin/coding/problems', body)
      setF({ ...r, samples: r.samples, hidden: r.hidden }); toast('Saved'); onSaved(); return r
    } catch (x) { setErr(x); return null } finally { setBusy(false) }
  }
  const runCheck = async () => {
    const saved = await save()
    if (!saved) return
    setChecking(true); setCheck(null)
    try { setCheck(await api.post(`/api/admin/coding/problems/${saved.id}/check`, { language: lang, code: ref })) } catch (x) { setErr(x) } finally { setChecking(false) }
  }
  const all = [...f.samples.map((_, i) => `Sample ${i + 1}`), ...f.hidden.map((_, i) => `Hidden ${i + 1}`)]
  return (
    <Modal wide open onClose={onClose} title={f.id ? `Edit: ${f.title}` : 'New coding problem'}
      footer={<><ErrorBox error={err} /><div className="flex flex-wrap items-center gap-3"><button className="btn-primary" disabled={busy} onClick={save}>{busy && <Spinner />}Save</button>
        <label className="flex items-center gap-2 text-sm"><input type="checkbox" className="accent-indigo-600" checked={f.published} onChange={set('published')} />Published</label>
        <label className="flex items-center gap-2 text-sm" title="Only used inside coding tests, not listed for practice"><input type="checkbox" className="accent-indigo-600" checked={f.testOnly} onChange={set('testOnly')} />Only for tests</label></div></>}>
      <div className="space-y-4">
        <div className="grid gap-3 sm:grid-cols-[1fr_auto_auto]">
          <Field label="Title"><input className="input" value={f.title} onChange={set('title')} /></Field>
          <Field label="Difficulty"><select className="input" value={f.difficulty} onChange={set('difficulty')}><option>EASY</option><option>MEDIUM</option><option>HARD</option></select></Field>
          <Field label="Time limit (ms)"><input className="input w-28" type="number" min={500} max={10000} step={100} value={f.timeLimitMs} onChange={set('timeLimitMs')} /></Field>
        </div>
        <Field label="Problem statement"><textarea className="input min-h-[120px]" value={f.statement} onChange={set('statement')} /></Field>
        <div className="grid gap-3 sm:grid-cols-2">
          <Field label="Input format"><textarea className="input" value={f.inputFormat || ''} onChange={set('inputFormat')} /></Field>
          <Field label="Output format"><textarea className="input" value={f.outputFormat || ''} onChange={set('outputFormat')} /></Field>
          <Field label="Constraints"><textarea className="input font-mono text-xs" value={f.constraints || ''} onChange={set('constraints')} /></Field>
          <Field label="Tags" hint="Comma separated, e.g. arrays, strings"><input className="input" value={f.tags || ''} onChange={set('tags')} /></Field>
        </div>
        <TestCases label="Sample tests (shown to students)" list={f.samples} explanation onChange={(samples) => setF({ ...f, samples })} />
        <TestCases label="Hidden tests (only pass/fail is shown)" list={f.hidden} onChange={(hidden) => setF({ ...f, hidden })} />
        <p className="text-xs text-ink-soft">Output is compared ignoring trailing spaces and blank lines at the end. At most 50 tests.</p>

        <div className="space-y-2 rounded-xl border border-dashed border-line p-3">
          <div className="flex flex-wrap items-center gap-2"><FlaskConical className="h-4 w-4 text-indigo-600" /><span className="text-sm font-semibold">Check the tests with a reference solution</span>
            <select className="input ml-auto w-auto" value={lang} onChange={(e) => { setLang(e.target.value); setRef(STARTER[e.target.value]) }} aria-label="Reference language">{Object.entries(LANG_LABEL).map(([k, v]) => <option key={k} value={k}>{v}</option>)}</select></div>
          <CodeEditor value={ref} onChange={setRef} label="Reference solution" minRows={10} />
          <button className="btn-outline" disabled={checking || !runner} onClick={runCheck}>{checking ? <Spinner /> : <FlaskConical className="h-4 w-4" />}Save and check</button>
          {!runner && <p className="text-xs text-due">The code runner isn’t configured on this server (APP_CODE_RUNNER_URL).</p>}
          {check && (!check.compile?.ok ? <OutputBlock label="Compiler output" text={check.compile?.output} /> : (
            <div className="space-y-1 text-sm">
              <div className="font-semibold">{check.results.filter((r) => r.passed).length} of {check.results.length} tests pass</div>
              {check.results.map((r, i) => (
                <details key={i} className="rounded-lg border border-line px-2 py-1"><summary className="flex cursor-pointer items-center gap-2"><Verdict v={r.passed ? 'PASSED' : r.status} />{all[i]}<span className="ml-auto text-xs text-ink-soft">{r.timeMs} ms</span></summary>
                  <div className="mt-1 space-y-1"><OutputBlock label="Output" text={r.stdout} /><OutputBlock label="Errors" text={r.stderr} /></div></details>
              ))}
            </div>
          ))}
        </div>
      </div>
    </Modal>
  )
}

export function AdminCodingProblems() {
  const { data, loading, error, reload } = useData(() => api.get('/api/admin/coding/problems'), [])
  const [editing, setEditing] = useState(null)
  if (loading && !data) return <PageLoader />   // a reload keeps open editors mounted
  if (error) return <ErrorBox error={error} onRetry={reload} />
  const open = async (p) => setEditing(p ? await api.get(`/api/admin/coding/problems/${p.id}`) : blankProblem())
  return (
    <div className="space-y-3">
      {!data.runner && <div className="card border-soon/40 bg-amber-50 p-3 text-sm">The code runner isn’t configured, so students can read problems but can’t run code. See DEPLOY.md, “Coding practice”.</div>}
      <button className="btn-primary" onClick={() => open(null)}><Plus className="h-4 w-4" />New problem</button>
      {!data.problems.length ? <Empty icon={Code2} title="No coding problems yet" /> : (
        <div className="card table-wrap"><table className="tbl">
          <thead><tr><th>Problem</th><th>Difficulty</th><th>Tests</th><th>Submissions</th><th>Status</th><th /></tr></thead>
          <tbody>{data.problems.map((p) => (
            <tr key={p.id}>
              <td><div className="font-semibold">{p.title}</div><div className="text-xs text-ink-soft">{p.tags}</div></td>
              <td><Difficulty d={p.difficulty} /></td>
              <td className="text-sm">{p.samples} sample · {p.hidden} hidden</td>
              <td>{p.submissions}</td>
              <td>{p.published ? <Pill tone="open">{p.testOnly ? 'Tests only' : 'Published'}</Pill> : <Pill>Draft</Pill>}</td>
              <td><button className="text-sm font-semibold text-indigo-600" onClick={() => open(p)}>Edit</button></td>
            </tr>
          ))}</tbody>
        </table></div>
      )}
      {editing && <ProblemEditor initial={editing} runner={data.runner} onClose={() => setEditing(null)} onSaved={reload} />}
    </div>
  )
}

function TestEditor({ initial, problems, onClose, onSaved }) {
  const toast = useToast()
  const [f, setF] = useState(initial)
  const [err, setErr] = useState(null)
  const set = (k) => (e) => setF({ ...f, [k]: e.target.type === 'checkbox' ? e.target.checked : e.target.value })
  const toggle = (k, v) => setF({ ...f, [k]: f[k].includes(v) ? f[k].filter((x) => x !== v) : [...f[k], v] })
  const save = async () => {
    setErr(null)
    const body = { ...f, durationMinutes: Number(f.durationMinutes), passoutYear: f.passoutYear ? Number(f.passoutYear) : null, problemIds: f.problemIds.map(Number) }
    try { f.id ? await api.put(`/api/admin/coding/tests/${f.id}`, body) : await api.post('/api/admin/coding/tests', body); toast('Saved'); onSaved(); onClose() } catch (x) { setErr(x) }
  }
  return (
    <Modal wide open onClose={onClose} title={f.id ? 'Edit coding test' : 'New coding test'} footer={<><ErrorBox error={err} /><div className="flex items-center gap-3"><button className="btn-primary" onClick={save}>Save</button><label className="flex items-center gap-2 text-sm"><input type="checkbox" className="accent-indigo-600" checked={f.published} onChange={set('published')} />Published</label></div></>}>
      <div className="space-y-3">
        <Field label="Title"><input className="input" value={f.title} onChange={set('title')} /></Field>
        <Field label="Instructions"><textarea className="input" value={f.instructions || ''} onChange={set('instructions')} /></Field>
        <div className="grid gap-3 sm:grid-cols-4">
          <Field label="Opens"><input className="input" type="datetime-local" value={f.opensAt} onChange={set('opensAt')} /></Field>
          <Field label="Closes"><input className="input" type="datetime-local" value={f.closesAt} onChange={set('closesAt')} /></Field>
          <Field label="Duration (minutes)" hint="From when each student starts"><input className="input" type="number" min={5} max={300} value={f.durationMinutes} onChange={set('durationMinutes')} /></Field>
          <Field label="Batch (passout year)"><input className="input" type="number" placeholder="All" value={f.passoutYear || ''} onChange={set('passoutYear')} /></Field>
        </div>
        <div><div className="mb-1 text-sm font-semibold">Branches <span className="font-normal text-ink-soft">(none = all)</span></div>
          <div className="flex flex-wrap gap-2">{DEPARTMENTS.map((d) => <button type="button" key={d} onClick={() => toggle('departments', d)} className={`rounded-full border px-3 py-1 text-sm ${f.departments.includes(d) ? 'border-indigo-600 bg-indigo-50 text-indigo-700' : 'border-line text-ink-soft'}`}>{shortDept(d)}</button>)}</div></div>
        <div><div className="mb-1 text-sm font-semibold">Problems ({f.problemIds.length})</div>
          <div className="grid gap-1 sm:grid-cols-2">{problems.map((p) => (
            <label key={p.id} className="flex items-center gap-2 rounded-lg border border-line px-2 py-1.5 text-sm"><input type="checkbox" className="accent-indigo-600" checked={f.problemIds.includes(String(p.id))} onChange={() => toggle('problemIds', String(p.id))} />{p.title}<span className="ml-auto"><Difficulty d={p.difficulty} /></span></label>
          ))}</div></div>
      </div>
    </Modal>
  )
}

function Results({ id, onClose }) {
  const { data, loading, error } = useData(() => api.get(`/api/admin/coding/tests/${id}/results`), [id])
  const [codeOf, setCodeOf] = useState(null)
  const cols = data ? [{ key: 'prn', label: 'PRN' }, { key: 'name', label: 'Name' }, { key: 'department', label: 'Branch' },
    ...data.problems.map((p, i) => ({ key: `p${i}`, label: p, value: (r) => r.points[i] })), { key: 'score', label: 'Score' }, { key: 'submissions', label: 'Submissions' },
    { key: 'startedAt', label: 'Started', value: (r) => fmtDateTime(r.startedAt) }] : []
  return (
    <Modal wide open onClose={onClose} title={data ? `Results: ${data.test.title}` : 'Results'}>
      {loading ? <PageLoader /> : error ? <ErrorBox error={error} /> : (
        <div className="space-y-3">
          <div className="flex items-center gap-3"><span className="text-sm text-ink-soft">{data.rows.length} students started · max {100 * data.problems.length}</span>
            {data.rows.length > 0 && <button className="btn-outline ml-auto py-1.5 text-sm" onClick={() => exportXlsx(`coding-test-${id}`, data.rows, cols)}><Download className="h-4 w-4" />Excel</button>}</div>
          {data.rows.length > 0 && <div className="table-wrap"><table className="tbl">
            <thead><tr><th>#</th><th>Student</th>{data.problems.map((p) => <th key={p}>{p}</th>)}<th>Score</th><th>Started</th></tr></thead>
            <tbody>{data.rows.map((r, i) => (
              <tr key={r.prn}><td>{i + 1}</td><td><div className="font-semibold">{r.name}</div><div className="text-xs text-ink-soft">{r.prn} · {shortDept(r.department)}</div></td>
                {r.points.map((p, j) => <td key={j}>{r.submissionIds[j] ? <button className="font-semibold text-indigo-600 underline-offset-2 hover:underline" title="View the code" onClick={() => setCodeOf(r.submissionIds[j])}>{p}</button> : <span className="text-ink-soft">—</span>}</td>)}<td className="font-semibold">{r.score}</td><td className="text-xs">{fmtDateTime(r.startedAt)}</td></tr>
            ))}</tbody>
          </table></div>}
          {data.rows.length > 0 && <p className="text-xs text-ink-soft">Click a score to see the code behind it.</p>}
        </div>
      )}
      {codeOf && <Modal wide open onClose={() => setCodeOf(null)} title="Submitted code"><CodeView id={codeOf} /></Modal>}
    </Modal>
  )
}

function CodeView({ id }) {
  const { data, loading, error } = useData(() => api.get(`/api/admin/coding/submissions/${id}`), [id])
  if (loading) return <PageLoader />
  if (error) return <ErrorBox error={error} />
  return <div className="space-y-2"><div className="flex gap-2"><Verdict v={data.submission.verdict} /><span>{LANG_LABEL[data.submission.language]}</span></div><pre className="max-h-[60vh] overflow-auto rounded-lg bg-slate-950 p-3 font-mono text-xs text-slate-100">{data.code}</pre></div>
}

export function AdminCodingTests() {
  const { data, loading, error, reload } = useData(() => Promise.all([api.get('/api/admin/coding/tests'), api.get('/api/admin/coding/problems')]), [])
  const [editing, setEditing] = useState(null)
  const [results, setResults] = useState(null)
  if (loading && !data) return <PageLoader />   // a reload keeps open editors mounted
  if (error) return <ErrorBox error={error} onRetry={reload} />
  const [tests, { problems }] = data
  const blank = () => { const o = new Date(); o.setHours(o.getHours() + 1, 0, 0, 0); const c = new Date(o.getTime() + 3 * 3600000); return { title: '', instructions: '', durationMinutes: 60, opensAt: toLocalInput(o), closesAt: toLocalInput(c), departments: [], passoutYear: '', problemIds: [], published: false } }
  return (
    <div className="space-y-3">
      <button className="btn-primary" onClick={() => setEditing(blank())} disabled={!problems.length}><Plus className="h-4 w-4" />New coding test</button>
      {!tests.length ? <Empty icon={Code2} title="No coding tests yet">Add problems first, then put a few of them into a timed test.</Empty> : (
        <div className="card table-wrap"><table className="tbl">
          <thead><tr><th>Test</th><th>Window</th><th>For</th><th>Started</th><th>Status</th><th /></tr></thead>
          <tbody>{tests.map(({ test: t, attempts }) => (
            <tr key={t.id}>
              <td><div className="font-semibold">{t.title}</div><div className="text-xs text-ink-soft">{t.problemIds.length} problems · {t.durationMinutes} min</div></td>
              <td className="text-xs">{fmtDateTime(t.opensAt)}<br />to {fmtDateTime(t.closesAt)}</td>
              <td className="text-sm">{t.departments.length ? t.departments.map(shortDept).join(', ') : 'All branches'}{t.passoutYear ? ` · ${t.passoutYear}` : ''}</td>
              <td>{attempts}</td>
              <td>{t.published ? <Pill tone="open">Published</Pill> : <Pill>Draft</Pill>}</td>
              <td className="whitespace-nowrap"><button className="mr-3 text-sm font-semibold text-indigo-600" onClick={() => setResults(t.id)}><Eye className="inline h-4 w-4" /> Results</button>
                <button className="text-sm font-semibold text-indigo-600" onClick={() => setEditing({ ...t, opensAt: toLocalInput(t.opensAt), closesAt: toLocalInput(t.closesAt), passoutYear: t.passoutYear || '' })}>Edit</button></td>
            </tr>
          ))}</tbody>
        </table></div>
      )}
      {editing && <TestEditor initial={editing} problems={problems} onClose={() => setEditing(null)} onSaved={reload} />}
      {results && <Results id={results} onClose={() => setResults(null)} />}
    </div>
  )
}
