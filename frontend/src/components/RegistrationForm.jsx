import { Plus, Trash2, ArrowUp, ArrowDown } from 'lucide-react'

export const Q_TYPES = {
  TEXT: 'Short answer', LONG_TEXT: 'Paragraph', NUMBER: 'Number', YES_NO: 'Yes / No', CHOICE: 'Pick one', LINK: 'Link (https://)', DATE: 'Date',
}

/** Common questions placement cells add to a drive form. */
export const PRESETS = [
  { label: 'Are you willing to relocate anywhere in India?', type: 'YES_NO', required: true },
  { label: 'Do you agree to the service bond mentioned in the notice?', type: 'YES_NO', required: true },
  { label: 'Preferred job location', type: 'CHOICE', options: ['Pune', 'Mumbai', 'Bengaluru', 'Hyderabad', 'Any'], required: true },
  { label: 'GitHub / portfolio link', type: 'LINK', required: false },
  { label: 'LinkedIn profile link', type: 'LINK', required: false },
  { label: 'Any gap in education (years)', type: 'NUMBER', required: true },
  { label: 'Why do you want to join this company?', type: 'LONG_TEXT', required: false },
  { label: 'Earliest date you can join', type: 'DATE', required: false },
]

/** One input for a registration question (student side). */
export function QuestionInput({ q, value = '', onChange }) {
  const id = `q-${q.id}`
  const label = (
    <label htmlFor={id} className="label">
      {q.label}{q.required ? <span className="text-due"> *</span> : <span className="font-normal text-ink-faint"> (optional)</span>}
    </label>
  )
  let input
  if (q.type === 'LONG_TEXT') input = <textarea id={id} className="input min-h-[90px]" maxLength={3000} value={value} onChange={(e) => onChange(e.target.value)} required={q.required} />
  else if (q.type === 'YES_NO' || q.type === 'CHOICE') {
    const opts = q.type === 'YES_NO' ? ['Yes', 'No'] : q.options || []
    input = (
      <div id={id} role="radiogroup" className="flex flex-wrap gap-2">
        {opts.map((o) => (
          <button type="button" role="radio" aria-checked={value === o} key={o} onClick={() => onChange(o)}
            className={`rounded-lg border px-3 py-1.5 text-sm font-semibold ${value === o ? 'border-indigo-600 bg-indigo-50 text-indigo-700' : 'border-line text-ink-soft hover:border-ink-faint'}`}>{o}</button>
        ))}
      </div>
    )
  } else {
    const type = { NUMBER: 'number', LINK: 'url', DATE: 'date' }[q.type] || 'text'
    input = <input id={id} className="input" type={type} step={q.type === 'NUMBER' ? 'any' : undefined} maxLength={500} value={value}
      placeholder={q.type === 'LINK' ? 'https://' : undefined} onChange={(e) => onChange(e.target.value)} required={q.required} />
  }
  return <div>{label}{input}{q.help && <p className="mt-1 text-xs text-ink-faint">{q.help}</p>}</div>
}

/** Returns the first problem with the answers, or null (mirrors the server's checks). */
export function checkAnswers(questions = [], answers = {}) {
  for (const q of questions) {
    const v = (answers[q.id] || '').trim()
    if (!v) { if (q.required) return `Please answer: ${q.label}`; continue }
    if (q.type === 'NUMBER' && Number.isNaN(Number(v))) return `Enter a number for: ${q.label}`
    if (q.type === 'LINK' && !/^https:\/\/\S+$/i.test(v)) return `Enter a full link starting with https:// for: ${q.label}`
  }
  return null
}

/** Admin form builder for a drive's registration questions. */
export function QuestionBuilder({ value = [], onChange }) {
  const set = (i, patch) => onChange(value.map((q, j) => (j === i ? { ...q, ...patch } : q)))
  const move = (i, d) => { const a = [...value]; [a[i], a[i + d]] = [a[i + d], a[i]]; onChange(a) }
  const add = (q) => onChange([...value, { label: '', type: 'TEXT', required: true, ...q, id: undefined }])
  const unused = PRESETS.filter((p) => !value.some((q) => q.label === p.label))

  return (
    <div className="space-y-3">
      <p className="text-sm text-ink-soft">Students’ name, PRN, branch, CGPA, backlogs, email, phone and resume are sent automatically. Add only what the company asks for beyond that.</p>
      {value.map((q, i) => (
        <div key={q.id || i} className="rounded-xl border border-line p-3">
          <div className="flex flex-wrap items-start gap-2">
            <span className="num mt-2 w-5 text-sm font-semibold text-ink-faint">{i + 1}.</span>
            <input className="input min-w-[200px] flex-1" placeholder="Question" value={q.label} onChange={(e) => set(i, { label: e.target.value })} aria-label={`Question ${i + 1}`} />
            <select className="input w-auto" value={q.type} onChange={(e) => set(i, { type: e.target.value, options: e.target.value === 'CHOICE' ? q.options || ['', ''] : undefined })} aria-label="Answer type">
              {Object.entries(Q_TYPES).map(([k, l]) => <option key={k} value={k}>{l}</option>)}
            </select>
            <label className="mt-2 flex items-center gap-1.5 text-sm"><input type="checkbox" className="accent-indigo-600" checked={!!q.required} onChange={(e) => set(i, { required: e.target.checked })} />Required</label>
            <div className="flex">
              <button type="button" className="btn-ghost p-2" disabled={i === 0} onClick={() => move(i, -1)} aria-label="Move up"><ArrowUp className="h-4 w-4" /></button>
              <button type="button" className="btn-ghost p-2" disabled={i === value.length - 1} onClick={() => move(i, 1)} aria-label="Move down"><ArrowDown className="h-4 w-4" /></button>
              <button type="button" className="btn-ghost p-2 text-due" onClick={() => onChange(value.filter((_, j) => j !== i))} aria-label="Remove question"><Trash2 className="h-4 w-4" /></button>
            </div>
          </div>
          {q.type === 'CHOICE' && (
            <div className="ml-7 mt-2">
              <span className="label">Options (one per line)</span>
              <textarea className="input min-h-[70px]" value={(q.options || []).join('\n')} onChange={(e) => set(i, { options: e.target.value.split('\n') })} />
            </div>
          )}
        </div>
      ))}
      <div className="flex flex-wrap items-center gap-2">
        <button type="button" className="btn-outline" onClick={() => add({})}><Plus className="h-4 w-4" />Add question</button>
        {unused.length > 0 && (
          <select className="input w-auto" value="" onChange={(e) => e.target.value !== '' && add(unused[Number(e.target.value)])} aria-label="Add a common question">
            <option value="">Add a common question…</option>
            {unused.map((p, i) => <option key={p.label} value={i}>{p.label}</option>)}
          </select>
        )}
      </div>
    </div>
  )
}
