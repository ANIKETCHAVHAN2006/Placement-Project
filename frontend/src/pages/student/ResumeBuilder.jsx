import { useEffect, useState } from 'react'
import { Lock, Plus, Trash2, Download, Save, FileUp, X } from 'lucide-react'
import { api } from '../../lib/api'
import { useAuth } from '../../lib/auth'
import { useData, PageLoader, ErrorBox, Field, useToast } from '../../components/ui'
import { buildResume } from '../../lib/resumePdf'

const ITEM_FIELDS = {
  projects: [['title', 'Project title'], ['tech', 'Tools / tech used'], ['period', 'When (e.g. Aug 2025 – Feb 2026)'], ['link', 'Link (https://)'], ['description', 'What you did and the result', true]],
  internships: [['company', 'Company'], ['role', 'Role'], ['period', 'When'], ['description', 'What you did', true]],
  certifications: [['name', 'Certificate'], ['issuer', 'Issued by'], ['year', 'Year'], ['link', 'Credential link (https://)']],
}
const TITLES = { projects: 'Projects', internships: 'Internships and training', certifications: 'Certifications and courses', achievements: 'Achievements', schooling: 'School marks' }

function Meter({ c }) {
  const tone = c.score >= 80 ? 'bg-open' : c.score >= 50 ? 'bg-soon' : 'bg-due'
  return (
    <section className="card p-5">
      <div className="flex items-baseline justify-between"><h2 className="h-section">Profile completeness</h2><span className="num font-display text-2xl font-bold">{c.score}%</span></div>
      <div className="mt-2 h-2.5 overflow-hidden rounded-full bg-paper" role="progressbar" aria-valuenow={c.score} aria-valuemin={0} aria-valuemax={100}><div className={`h-full ${tone}`} style={{ width: `${c.score}%` }} /></div>
      {c.missing.length > 0 && <ul className="mt-3 space-y-1 text-sm text-ink-soft">{c.missing.slice(0, 4).map((m) => <li key={m}>• {m}</li>)}</ul>}
    </section>
  )
}

function Section({ id, title, locked, children, hint }) {
  return (
    <section className="card p-5" id={id}>
      <div className="mb-3 flex flex-wrap items-center gap-2">
        <h2 className="h-section flex-1">{title}</h2>
        {locked && <span className="inline-flex items-center gap-1 rounded-full bg-open-bg px-2.5 py-0.5 text-xs font-semibold text-open" title={locked}><Lock className="h-3.5 w-3.5" />{locked}</span>}
      </div>
      {hint && <p className="-mt-1 mb-3 text-xs text-ink-faint">{hint}</p>}
      <fieldset disabled={!!locked} className={locked ? "[&_input]:bg-paper [&_input]:text-ink-soft [&_textarea]:bg-paper" : ""}>{children}</fieldset>
    </section>
  )
}

function Items({ kind, value, onChange }) {
  const fields = ITEM_FIELDS[kind]
  const set = (i, k, v) => onChange(value.map((x, j) => (j === i ? { ...x, [k]: v } : x)))
  return (
    <div className="space-y-3">
      {value.map((it, i) => (
        <div key={i} className="grid gap-3 rounded-xl border border-line p-3 sm:grid-cols-2">
          {fields.map(([k, label, long]) => (
            <Field key={k} label={label} className={long ? 'sm:col-span-2' : ''}>
              {long ? <textarea className="input min-h-[70px]" maxLength={800} value={it[k] || ''} onChange={(e) => set(i, k, e.target.value)} />
                : <input className="input" maxLength={200} value={it[k] || ''} onChange={(e) => set(i, k, e.target.value)} />}
            </Field>
          ))}
          <button type="button" className="btn-ghost justify-self-start text-sm text-due sm:col-span-2" onClick={() => onChange(value.filter((_, j) => j !== i))}><Trash2 className="h-4 w-4" />Remove</button>
        </div>
      ))}
      <button type="button" className="btn-outline" onClick={() => onChange([...value, {}])}><Plus className="h-4 w-4" />Add</button>
    </div>
  )
}

function Chips({ value, onChange, placeholder, max }) {
  const [t, setT] = useState('')
  const add = () => { const v = t.trim(); if (v && !value.includes(v) && value.length < max) onChange([...value, v]); setT('') }
  return (
    <div>
      <div className="mb-2 flex flex-wrap gap-2">{value.map((s) => (
        <span key={s} className="inline-flex items-center gap-1 rounded-full bg-indigo-50 px-3 py-1 text-sm font-medium text-indigo-700">{s}
          <button type="button" aria-label={`Remove ${s}`} onClick={() => onChange(value.filter((x) => x !== s))}><X className="h-3.5 w-3.5" /></button></span>
      ))}</div>
      <div className="flex gap-2"><input className="input" value={t} placeholder={placeholder} onChange={(e) => setT(e.target.value)} onKeyDown={(e) => { if (e.key === 'Enter') { e.preventDefault(); add() } }} />
        <button type="button" className="btn-outline" onClick={add}>Add</button></div>
    </div>
  )
}

export default function ResumeBuilder() {
  const toast = useToast()
  const { meta } = useAuth()
  const { data, loading, error, reload, setData } = useData(() => api.get('/api/student/resume-profile'), [])
  const [p, setP] = useState(null)
  const [err, setErr] = useState(null)
  const [busy, setBusy] = useState(false)
  const [dirty, setDirty] = useState(false)
  useEffect(() => { if (data) { setP(data.profile); setDirty(false) } }, [data])
  if (loading || (!p && !error)) return <PageLoader />
  if (error) return <ErrorBox error={error} onRetry={reload} />
  const { student, completeness } = data
  const lock = (s) => p.verified?.[s]
  const up = (k, v) => { setP({ ...p, [k]: v }); setDirty(true) }
  const upMap = (k, sub, v) => up(k, { ...(p[k] || {}), [sub]: v })

  const save = async () => {
    setBusy(true); setErr(null)
    try { setData(await api.put('/api/student/resume-profile', p)); toast('Profile saved') } catch (x) { setErr(x) } finally { setBusy(false) }
  }
  const pdf = async () => (await buildResume(student, p, meta.settings))
  const download = async () => (await pdf()).save(`${student.name.replace(/\s+/g, '_')}_Resume.pdf`)
  const saveToDocs = async () => {
    try {
      const doc = await pdf()
      const fd = new FormData()
      fd.append('file', new File([doc.output('blob')], `${student.name.replace(/\s+/g, '_')}_Resume.pdf`, { type: 'application/pdf' }))
      fd.append('category', 'RESUME'); fd.append('docType', 'Resume'); fd.append('label', `College format resume (${new Date().toLocaleDateString('en-IN')})`)
      await api.post('/api/student/documents', fd)
      toast('Saved to My Documents. You can pick it when registering.'); reload()
    } catch (x) { toast(x.message, 'error') }
  }

  return (
    <div className="grid gap-5 lg:grid-cols-[1fr_300px]">
      <div className="space-y-5">
        <Section title="About you" hint="Your name, branch, CGPA and contact details come from the ERP automatically.">
          <div className="grid gap-4">
            <Field label="Headline"><input className="input" maxLength={200} value={p.headline || ''} onChange={(e) => up('headline', e.target.value)} placeholder="Computer engineering student who builds backend systems" /></Field>
            <Field label="Summary" hint="2–3 sentences"><textarea className="input min-h-[80px]" maxLength={1500} value={p.summary || ''} onChange={(e) => up('summary', e.target.value)} /></Field>
          </div>
        </Section>
        <Section title="Skills"><Chips value={p.skills || []} onChange={(v) => up('skills', v)} placeholder="Type a skill and press Enter" max={40} /></Section>
        {['projects', 'internships', 'certifications'].map((k) => (
          <Section key={k} title={TITLES[k]} locked={lock(k)}><Items kind={k} value={p[k] || []} onChange={(v) => up(k, v)} /></Section>
        ))}
        <Section title={TITLES.achievements} locked={lock('achievements')}><Chips value={p.achievements || []} onChange={(v) => up('achievements', v)} placeholder="e.g. Winner, Smart India Hackathon 2025" max={15} /></Section>
        <Section title="School marks" locked={lock('schooling')} hint="The placement cell checks these against your marksheets and then locks them.">
          <div className="grid gap-3 sm:grid-cols-3">
            {[['tenthPercent', '10th %'], ['tenthBoard', '10th board'], ['tenthYear', '10th year'], ['twelfthPercent', '12th %'], ['twelfthBoard', '12th board'], ['twelfthYear', '12th year'], ['diplomaPercent', 'Diploma % (if any)'], ['diplomaYear', 'Diploma year']].map(([k, l]) => (
              <Field key={k} label={l}><input className="input" value={p.schooling?.[k] || ''} onChange={(e) => upMap('schooling', k, e.target.value)} inputMode={k.endsWith('Percent') || k.endsWith('Year') ? 'decimal' : undefined} /></Field>
            ))}
          </div>
        </Section>
        <Section title="Profile links">
          <div className="grid gap-3 sm:grid-cols-2">
            {[['linkedin', 'LinkedIn'], ['github', 'GitHub'], ['portfolio', 'Portfolio'], ['coding', 'LeetCode / CodeChef / HackerRank']].map(([k, l]) => (
              <Field key={k} label={l}><input className="input" placeholder="https://" value={p.links?.[k] || ''} onChange={(e) => upMap('links', k, e.target.value)} /></Field>
            ))}
          </div>
        </Section>
      </div>
      <aside className="space-y-4 lg:sticky lg:top-6 lg:self-start">
        <Meter c={completeness} />
        <div className="card space-y-2 p-5">
          <ErrorBox error={err} />
          <button className="btn-primary w-full" disabled={busy || !dirty} onClick={save}><Save className="h-4 w-4" />{busy ? 'Saving…' : dirty ? 'Save changes' : 'Saved'}</button>
          <button className="btn-outline w-full" onClick={download} disabled={dirty} title={dirty ? 'Save first' : undefined}><Download className="h-4 w-4" />Download college-format resume</button>
          <button className="btn-outline w-full" onClick={saveToDocs} disabled={dirty}><FileUp className="h-4 w-4" />Save resume to My Documents</button>
          <p className="text-xs text-ink-faint">The PDF uses the college format: your ERP details, school marks, skills, projects, internships and certifications.</p>
        </div>
      </aside>
    </div>
  )
}
