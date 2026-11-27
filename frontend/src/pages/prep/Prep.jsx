import { useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { FileText, ExternalLink, PlayCircle, Video, BookOpen, PenLine, Trophy } from 'lucide-react'
import { api, downloadPrivate } from '../../lib/api'
import { useData, PageLoader, ErrorBox, PageHeader, Tabs, Pill, Empty, Modal, Field, useToast } from '../../components/ui'
import { fmtDate } from '../../lib/format'
import Coding from './Coding'

const KIND = { PAPER: ['Previous paper', FileText], NOTES: ['Notes', BookOpen], LINK: ['Link', ExternalLink], VIDEO: ['Video', Video] }
const DIFF = { EASY: ['open', 'Easy'], MEDIUM: ['soon', 'Medium'], HARD: ['due', 'Hard'] }
const OUT = { SELECTED: ['open', 'Selected'], NOT_SELECTED: ['grey', 'Not selected'], WAITING: ['indigo', 'Result awaited'] }
const STATUS = { PENDING: ['soon', 'Waiting for review'], APPROVED: ['open', 'Published'], REJECTED: ['due', 'Needs changes'] }

function Resources({ list }) {
  const [company, setCompany] = useState('')
  const companies = [...new Set(list.map((r) => r.companyName).filter(Boolean))]
  const shown = list.filter((r) => !company || r.companyName === company)
  if (!list.length) return <Empty icon={BookOpen} title="No material yet">The placement cell will add papers and notes here.</Empty>
  return (
    <div className="space-y-3">
      {companies.length > 0 && <select className="input w-auto" value={company} onChange={(e) => setCompany(e.target.value)} aria-label="Filter by company"><option value="">All companies</option>{companies.map((c) => <option key={c}>{c}</option>)}</select>}
      <div className="grid gap-3 md:grid-cols-2">{shown.map((r) => {
        const [label, Icon] = KIND[r.kind] || KIND.NOTES
        return (
          <article key={r.id} className="card flex gap-3 p-4">
            <Icon className="mt-0.5 h-5 w-5 shrink-0 text-indigo-600" />
            <div className="min-w-0 flex-1">
              <div className="font-semibold">{r.title}</div>
              <div className="mt-0.5 flex flex-wrap gap-2 text-xs text-ink-soft"><Pill>{label}</Pill>{r.companyName && <span>{r.companyName}</span>}{r.year && <span>· {r.year}</span>}</div>
              {r.description && <p className="mt-2 text-sm text-ink-soft">{r.description}</p>}
              <div className="mt-2 flex gap-3 text-sm font-semibold">
                {r.link && <a href={r.link} target="_blank" rel="noopener noreferrer" className="inline-flex items-center gap-1 text-indigo-600">Open <ExternalLink className="h-3.5 w-3.5" /></a>}
                {r.hasFile && <button className="inline-flex items-center gap-1 text-indigo-600" onClick={() => downloadPrivate(`/api/student/prep/resources/${r.id}/file`, r.fileName)}>Download <FileText className="h-3.5 w-3.5" /></button>}
              </div>
            </div>
          </article>
        )
      })}</div>
    </div>
  )
}

function Tests({ list }) {
  if (!list.length) return <Empty icon={PlayCircle} title="No mock tests yet" />
  return (
    <div className="grid gap-3 md:grid-cols-2">{list.map(({ test: t, attempts, best }) => (
      <article key={t.id} className="card p-4">
        <div className="font-display text-lg font-semibold">{t.title}</div>
        <div className="text-sm text-ink-soft">{t.questionCount} questions · {t.durationMinutes} minutes{t.companyName ? ` · ${t.companyName}` : ''}</div>
        {t.instructions && <p className="mt-2 text-sm text-ink-soft">{t.instructions}</p>}
        <div className="mt-3 flex items-center gap-3">
          <Link to={`/prep/tests/${t.id}`} className="btn-primary py-1.5 text-sm"><PlayCircle className="h-4 w-4" />{attempts ? 'Take again' : 'Start test'}</Link>
          {best != null && <span className="inline-flex items-center gap-1 text-sm font-semibold"><Trophy className="h-4 w-4 text-soon" />Best {best}/{t.questionCount}</span>}
        </div>
      </article>
    ))}</div>
  )
}

function Experiences({ list, mine, onShared }) {
  const toast = useToast()
  const [company, setCompany] = useState('')
  const [open, setOpen] = useState(null)
  const [share, setShare] = useState(false)
  const [f, setF] = useState({ companyName: '', role: '', year: String(new Date().getFullYear()), difficulty: 'MEDIUM', outcome: 'SELECTED', rounds: '', experience: '', tips: '', anonymous: false })
  const [err, setErr] = useState(null)
  const companies = [...new Set(list.map((e) => e.companyName))]
  const shown = list.filter((e) => !company || e.companyName === company)
  const set = (k) => (e) => setF({ ...f, [k]: e.target.type === 'checkbox' ? e.target.checked : e.target.value })
  const submit = async (e) => {
    e.preventDefault(); setErr(null)
    try { await api.post('/api/student/prep/experiences', f); toast('Thanks! The placement cell will review it before it’s published.'); setShare(false); onShared() } catch (x) { setErr(x) }
  }
  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center gap-2">
        {companies.length > 0 && <select className="input w-auto" value={company} onChange={(e) => setCompany(e.target.value)} aria-label="Filter by company"><option value="">All companies</option>{companies.map((c) => <option key={c}>{c}</option>)}</select>}
        <button className="btn-outline ml-auto" onClick={() => setShare(true)}><PenLine className="h-4 w-4" />Share your experience</button>
      </div>
      {mine.length > 0 && (
        <div className="card p-4 text-sm"><div className="mb-2 font-semibold">Your submissions</div>
          <ul className="space-y-1">{mine.map((e) => <li key={e.id} className="flex flex-wrap items-center gap-2">{e.companyName}, {e.role} <Pill tone={STATUS[e.status][0]}>{STATUS[e.status][1]}</Pill>{e.reviewNote && <span className="text-ink-soft">“{e.reviewNote}”</span>}</li>)}</ul></div>
      )}
      {shown.length === 0 ? <Empty icon={PenLine} title="No experiences yet">Placed seniors share how their interviews went. Be the first.</Empty> : (
        <div className="grid gap-3 md:grid-cols-2">{shown.map((e) => (
          <article key={e.id} className="card cursor-pointer p-4 hover:border-indigo-200" onClick={() => setOpen(e)}>
            <div className="flex items-start justify-between gap-2"><div><div className="font-semibold">{e.companyName}</div><div className="text-sm text-ink-soft">{e.role} · {e.year}</div></div>
              <div className="flex gap-1"><Pill tone={DIFF[e.difficulty][0]}>{DIFF[e.difficulty][1]}</Pill><Pill tone={OUT[e.outcome][0]}>{OUT[e.outcome][1]}</Pill></div></div>
            <p className="mt-2 line-clamp-3 text-sm text-ink-soft">{e.experience}</p>
            <div className="mt-2 text-xs text-ink-faint">{e.author}{e.department ? `, ${e.department}` : ''}</div>
          </article>
        ))}</div>
      )}
      <Modal wide open={!!open} onClose={() => setOpen(null)} title={open ? `${open.companyName}: ${open.role}` : ''}>
        {open && <div className="space-y-4 text-sm">
          <div className="flex flex-wrap gap-2"><Pill tone={DIFF[open.difficulty][0]}>{DIFF[open.difficulty][1]}</Pill><Pill tone={OUT[open.outcome][0]}>{OUT[open.outcome][1]}</Pill><span className="text-ink-soft">{open.author} · {open.year}</span></div>
          {open.rounds && <div><h3 className="font-semibold">Rounds</h3><p className="whitespace-pre-wrap text-ink-soft">{open.rounds}</p></div>}
          <div><h3 className="font-semibold">Experience</h3><p className="whitespace-pre-wrap">{open.experience}</p></div>
          {open.tips && <div className="rounded-xl bg-indigo-50 p-3"><h3 className="font-semibold text-indigo-800">Tips</h3><p className="whitespace-pre-wrap">{open.tips}</p></div>}
        </div>}
      </Modal>
      <Modal wide open={share} onClose={() => setShare(false)} title="Share your interview experience">
        <form onSubmit={submit} className="grid gap-3 sm:grid-cols-2">
          <Field label="Company"><input className="input" value={f.companyName} onChange={set('companyName')} required /></Field>
          <Field label="Role"><input className="input" value={f.role} onChange={set('role')} required /></Field>
          <Field label="Year"><input className="input" value={f.year} onChange={set('year')} /></Field>
          <div className="grid grid-cols-2 gap-3">
            <Field label="Difficulty"><select className="input" value={f.difficulty} onChange={set('difficulty')}><option value="EASY">Easy</option><option value="MEDIUM">Medium</option><option value="HARD">Hard</option></select></Field>
            <Field label="Result"><select className="input" value={f.outcome} onChange={set('outcome')}><option value="SELECTED">Selected</option><option value="NOT_SELECTED">Not selected</option><option value="WAITING">Awaited</option></select></Field>
          </div>
          <Field label="Rounds" className="sm:col-span-2"><textarea className="input" value={f.rounds} onChange={set('rounds')} placeholder={'1. Online test (60 min)\n2. Technical interview\n3. HR'} /></Field>
          <Field label="What happened in each round?" className="sm:col-span-2" hint="Questions asked, topics, how long. Don’t include anything the company asked you to keep confidential."><textarea className="input min-h-[140px]" value={f.experience} onChange={set('experience')} required minLength={80} /></Field>
          <Field label="Tips for juniors" className="sm:col-span-2"><textarea className="input" value={f.tips} onChange={set('tips')} /></Field>
          <label className="flex items-center gap-2 text-sm sm:col-span-2"><input type="checkbox" className="accent-indigo-600" checked={f.anonymous} onChange={set('anonymous')} />Post without my name</label>
          <div className="sm:col-span-2"><ErrorBox error={err} /><button className="btn-primary mt-2">Submit for review</button></div>
        </form>
      </Modal>
    </div>
  )
}

export default function Prep() {
  const [params, setParams] = useSearchParams()
  const tab = params.get('tab') || 'resources'
  const { data, loading, error, reload } = useData(() => api.get('/api/student/prep'), [])
  if (loading) return <PageLoader />
  if (error) return <ErrorBox error={error} onRetry={reload} />
  return (
    <div>
      <PageHeader title="Preparation hub" subtitle="Previous papers, practice tests, coding practice and real interview experiences from PCCOE seniors." />
      <Tabs value={tab} onChange={(t) => setParams({ tab: t })} tabs={[{ value: 'resources', label: 'Papers & notes' }, { value: 'tests', label: 'Mock tests' }, { value: 'coding', label: 'Coding' }, { value: 'experiences', label: 'Interview experiences' }]} />
      <div className="mt-5">
        {tab === 'resources' && <Resources list={data.resources} />}
        {tab === 'tests' && <Tests list={data.tests} />}
        {tab === 'coding' && <Coding />}
        {tab === 'experiences' && <Experiences list={data.experiences} mine={data.myExperiences} onShared={reload} />}
      </div>
    </div>
  )
}
