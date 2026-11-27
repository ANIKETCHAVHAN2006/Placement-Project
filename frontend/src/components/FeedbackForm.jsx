import { useState } from 'react'
import { Star } from 'lucide-react'
import { Field, Spinner, ErrorBox } from './ui'

export const CRITERIA = {
  technical: 'Technical knowledge', communication: 'Communication', aptitude: 'Aptitude / test performance', attitude: 'Attitude and professionalism',
  arrangements: 'Rooms, labs and internet', coordination: 'Coordination by the placement cell', hospitality: 'Hospitality', overall: 'Overall',
}
const WORDS = ['', 'Poor', 'Fair', 'Good', 'Very good', 'Excellent']

export function Stars({ value, onChange, label }) {
  return (
    <div className="flex items-center gap-1" role="radiogroup" aria-label={label}>
      {[1, 2, 3, 4, 5].map((n) => (
        <button key={n} type="button" role="radio" aria-checked={value === n} aria-label={`${n}: ${WORDS[n]}`} onClick={() => onChange(value === n ? null : n)}
          className="rounded p-0.5 focus:outline-none focus-visible:ring-2 focus-visible:ring-indigo-500">
          <Star className={`h-6 w-6 ${value >= n ? 'fill-amber-400 text-amber-400' : 'text-slate-300'}`} />
        </button>
      ))}
      <span className="ml-1 w-20 text-xs text-ink-soft">{WORDS[value || 0]}</span>
    </div>
  )
}

/** The company's feedback form (public link and recruiter portal). */
export default function FeedbackForm({ onSubmit, defaults = {} }) {
  const [f, setF] = useState({ wouldReturn: '', hiresNextYear: '', strengths: '', skillsGap: '', arrangementComments: '', suggestions: '', respondentName: defaults.respondentName || '', respondentRole: '', quote: '', allowQuote: false })
  const [err, setErr] = useState(null)
  const [busy, setBusy] = useState(false)
  const set = (k) => (e) => setF({ ...f, [k]: e.target.type === 'checkbox' ? e.target.checked : e.target.value })
  const rate = (k) => (v) => { setF({ ...f, [k]: v }); if (k === 'overall') setErr(null) }
  const submit = async (e) => {
    e.preventDefault(); setErr(null)
    if (!f.overall) { setErr(new Error('Please give an overall rating')); return }
    setBusy(true)
    try { await onSubmit({ ...f, wouldReturn: f.wouldReturn || null, hiresNextYear: f.hiresNextYear === '' ? null : Number(f.hiresNextYear) }) } catch (x) { setErr(x) } finally { setBusy(false) }
  }
  const row = (k) => <div key={k} className="flex flex-wrap items-center justify-between gap-2 py-1.5"><span className="text-sm">{CRITERIA[k]}</span><Stars value={f[k]} onChange={rate(k)} label={CRITERIA[k]} /></div>
  return (
    <form onSubmit={submit} className="space-y-5">
      <fieldset><legend className="mb-1 font-semibold">Our students</legend><div className="divide-y divide-line">{['technical', 'communication', 'aptitude', 'attitude'].map(row)}</div></fieldset>
      <Field label="What were they good at?"><textarea className="input" value={f.strengths} onChange={set('strengths')} maxLength={2000} /></Field>
      <Field label="What skills were missing?" hint="Helps us add training and suggest changes to the syllabus (shared with departments, not with students)"><textarea className="input" value={f.skillsGap} onChange={set('skillsGap')} maxLength={2000} /></Field>
      <fieldset><legend className="mb-1 font-semibold">The arrangements</legend><div className="divide-y divide-line">{['arrangements', 'coordination', 'hospitality'].map(row)}</div></fieldset>
      <Field label="Anything that went wrong or could be better on the day?"><textarea className="input" value={f.arrangementComments} onChange={set('arrangementComments')} maxLength={2000} /></Field>
      <div className="rounded-xl bg-paper p-3">{row('overall')}</div>
      <div className="grid gap-3 sm:grid-cols-2">
        <Field label="Would you recruit here again?"><select className="input" value={f.wouldReturn} onChange={set('wouldReturn')}><option value="">—</option><option value="YES">Yes</option><option value="MAYBE">Maybe</option><option value="NO">No</option></select></Field>
        <Field label="Roughly how many hires next year?"><input className="input" type="number" min={0} value={f.hiresNextYear} onChange={set('hiresNextYear')} /></Field>
      </div>
      <Field label="Other suggestions"><textarea className="input" value={f.suggestions} onChange={set('suggestions')} maxLength={2000} /></Field>
      <div className="grid gap-3 sm:grid-cols-2">
        <Field label="Your name"><input className="input" value={f.respondentName} onChange={set('respondentName')} maxLength={150} /></Field>
        <Field label="Your role"><input className="input" value={f.respondentRole} onChange={set('respondentRole')} maxLength={150} placeholder="e.g. Talent Acquisition Lead" /></Field>
      </div>
      <Field label="A line we may quote (optional)" hint="Shown on the college’s “Recruit from PCCOE” page with your company name and role, never your name, and only after the placement cell approves it."><textarea className="input" rows={2} value={f.quote} onChange={set('quote')} maxLength={500} /></Field>
      {f.quote.trim() && <label className="flex items-center gap-2 text-sm"><input type="checkbox" className="accent-indigo-600" checked={f.allowQuote} onChange={set('allowQuote')} />You may quote this on the college website</label>}
      <ErrorBox error={err} />
      <button className="btn-primary" disabled={busy}>{busy && <Spinner />}Send feedback</button>
    </form>
  )
}
