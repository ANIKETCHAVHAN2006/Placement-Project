import { useEffect, useState } from 'react'
import { useNavigate, useParams, Link } from 'react-router-dom'
import { ArrowLeft, Eye, Save, Send, Clock, Plus } from 'lucide-react'
import { api } from '../../lib/api'
import { QuestionBuilder } from '../../components/RegistrationForm'
import { useAuth } from '../../lib/auth'
import { PageLoader, ErrorBox, Field, Modal, useToast } from '../../components/ui'
import OpportunityCard from '../../components/OpportunityCard'
import { split, shortDept, TIER_LABEL, tierOf } from '../../lib/format'
import { CompanyForm } from './AdminCompanies'
import { TIMELINE } from '../student/OpportunityDetail'

const BLANK = {
  company: null, role: '', description: '', jobType: 'FULL_TIME', internshipSeason: '', workMode: 'ON_SITE', packageLpa: '', packageMaxLpa: '', ppoPackageLpa: '', stipendPerMonth: '',
  unplacedOnly: false, bondDetails: '', companyRegistrationLink: '', driveDate: '',
  duration: '', durationMonths: '', ppoAvailable: false, location: '', vacancies: '',
  eligibleColleges: '', eligibleDepartments: '', eligibleCourses: 'B.E./B.Tech', eligiblePassoutYears: String(new Date().getFullYear() + 1),
  eligibleCurrentYears: '', minCgpa: '', minPercentage: '', maxBacklogs: '', activeBacklogsAllowed: false, diplomaAllowed: true, genderRestriction: '', otherRequirements: '',
  registrationStart: '', registrationDeadline: '', shortlistDate: '', aptitudeTestDate: '', technicalTestDate: '', groupDiscussionDate: '', technicalInterviewDate: '',
  hrInterviewDate: '', presentationDate: '', resultDate: '', joiningDate: '', noticeDate: '',
  applicationLink: '', contactPerson: '', contactEmail: '', instructions: '', registrationQuestions: [], tierOverride: '',
}
const DATE_FIELDS = TIMELINE.map(([k]) => k)
const NUM_FIELDS = ['packageLpa', 'packageMaxLpa', 'ppoPackageLpa', 'stipendPerMonth', 'durationMonths', 'vacancies', 'minCgpa', 'minPercentage', 'maxBacklogs']

function Section({ title, children, hint }) {
  return (
    <section className="card p-5 sm:p-6">
      <h2 className="h-section">{title}</h2>
      {hint && <p className="mb-1 text-sm text-ink-soft">{hint}</p>}
      <div className="mt-4">{children}</div>
    </section>
  )
}

function MultiCheck({ options, value, onChange, format = (x) => x }) {
  const sel = split(value)
  const toggle = (o) => onChange((sel.includes(o) ? sel.filter((x) => x !== o) : [...sel, o]).join(','))
  return (
    <div className="flex flex-wrap gap-2">
      {options.map((o) => (
        <button type="button" key={o} onClick={() => toggle(o)} aria-pressed={sel.includes(o)}
          className={`rounded-full border px-3 py-1 text-[13px] font-medium ${sel.includes(o) ? 'border-indigo-600 bg-indigo-600 text-white' : 'border-line bg-white text-ink-soft hover:border-indigo-200'}`}>{format(o)}</button>
      ))}
    </div>
  )
}

export default function OpportunityForm() {
  const { id } = useParams()
  const nav = useNavigate()
  const toast = useToast()
  const { meta } = useAuth()
  const [o, setO] = useState(id ? null : BLANK)
  const [companies, setCompanies] = useState([])
  const [err, setErr] = useState(null)
  const [busy, setBusy] = useState(false)
  const [preview, setPreview] = useState(null)
  const [schedOpen, setSchedOpen] = useState(false)
  const [publishAt, setPublishAt] = useState('')
  const [newCo, setNewCo] = useState(null)

  useEffect(() => {
    api.get('/api/companies').then((l) => setCompanies(l.map((x) => x.company)))
    if (id) api.get(`/api/admin/opportunities/${id}`).then(({ opportunity }) => {
      const x = { ...BLANK }
      Object.keys(BLANK).forEach((k) => { if (opportunity[k] != null) x[k] = opportunity[k] })
      DATE_FIELDS.forEach((k) => { x[k] = opportunity[k] ? opportunity[k].slice(0, 16) : '' })
      x.company = opportunity.company
      x.status = opportunity.status
      setO(x)
    }).catch(setErr)
  }, [id])

  if (!o) return err ? <ErrorBox error={err} /> : <PageLoader />
  const set = (k) => (e) => setO({ ...o, [k]: e.target.type === 'checkbox' ? e.target.checked : e.target.value })
  const setV = (k) => (v) => setO({ ...o, [k]: v })

  const payload = () => {
    const p = { ...o, company: o.company ? { id: o.company.id } : null }
    NUM_FIELDS.forEach((k) => { p[k] = p[k] === '' || p[k] == null ? null : Number(p[k]) })
    DATE_FIELDS.forEach((k) => { p[k] = p[k] ? (p[k].length === 16 ? `${p[k]}:00` : p[k]) : null })
    if (!p.internshipSeason) p.internshipSeason = null
    if (!p.genderRestriction) p.genderRestriction = null
    if (!p.tierOverride) p.tierOverride = null
    delete p.status
    p.registrationQuestions = (o.registrationQuestions || []).map((q) => ({ ...q, options: q.type === 'CHOICE' ? (q.options || []).map((x) => x.trim()).filter(Boolean) : null }))
    return p
  }

  const save = async (then) => {
    if (!o.company) return setErr(new Error('Choose a company'))
    if (!o.role.trim()) return setErr(new Error('Enter the role'))
    setBusy(true); setErr(null)
    try {
      const saved = id ? await api.put(`/api/admin/opportunities/${id}`, payload()) : await api.post('/api/admin/opportunities', { ...payload(), status: 'DRAFT' })
      if (then === 'publish') { await api.post(`/api/admin/opportunities/${saved.id}/publish`); toast('Published. Eligible students have been notified.') }
      else if (then === 'schedule') { await api.post(`/api/admin/opportunities/${saved.id}/schedule`, { publishAt: `${publishAt}:00` }); toast('Publication scheduled') }
      else toast('Draft saved')
      nav(`/admin/opportunities/${saved.id}`)
    } catch (e) { setErr(e); window.scrollTo({ top: 0, behavior: 'smooth' }) } finally { setBusy(false) }
  }

  const openPreview = async () => {
    const p = payload()
    const elig = await api.post('/api/admin/opportunities/eligibility-preview', p).catch(() => null)
    setPreview({ view: { opportunity: { ...p, company: o.company || { name: 'Company' }, id: 0 }, displayStatus: 'OPEN', eligible: true }, elig })
  }

  const addCompany = async () => {
    try { const c = await api.post('/api/admin/companies', newCo); setCompanies([...companies, c]); setO({ ...o, company: c }); setNewCo(null) } catch (e) { toast(e.message, 'error') }
  }

  const intern = o.jobType.startsWith('INTERN')
  const published = o.status === 'PUBLISHED'
  return (
    <div>
      <Link to={id ? `/admin/opportunities/${id}` : '/admin/opportunities'} className="mb-4 inline-flex items-center gap-1.5 text-sm font-semibold text-ink-soft hover:text-ink"><ArrowLeft className="h-4 w-4" />Back</Link>
      <h1 className="h-page mb-1">{id ? 'Edit placement notice' : 'New placement notice'}</h1>
      <p className="mb-6 text-ink-soft">Save as a draft to review it, then publish. Publishing notifies every eligible student in the app and by email.</p>
      <div className="mb-4"><ErrorBox error={err} /></div>

      <div className="space-y-6">
        <Section title="Company">
          <div className="flex flex-col gap-2 sm:flex-row">
            <select className="input" value={o.company?.id || ''} onChange={(e) => setO({ ...o, company: companies.find((c) => String(c.id) === e.target.value) || null })}>
              <option value="">Choose a company…</option>
              {companies.sort((a, b) => a.name.localeCompare(b.name)).map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
            </select>
            <button type="button" className="btn-outline whitespace-nowrap" onClick={() => setNewCo({ name: '' })}><Plus className="h-4 w-4" />New company</button>
          </div>
          {o.company && <p className="mt-2 text-sm text-ink-soft">{[o.company.industry, o.company.whatTheyDo].filter(Boolean).join('. ')}</p>}
        </Section>

        <Section title="Opportunity">
          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
            <Field label="Role" className="sm:col-span-2"><input className="input" value={o.role} onChange={set('role')} placeholder="Mechanical Design Engineer" /></Field>
            <Field label="Type"><select className="input" value={o.jobType} onChange={set('jobType')}><option value="FULL_TIME">Full-time</option><option value="INTERNSHIP">Internship</option><option value="INTERNSHIP_PPO">Internship + PPO</option><option value="APPRENTICESHIP">Apprenticeship</option></select></Field>
            <Field label="Work mode"><select className="input" value={o.workMode} onChange={set('workMode')}><option value="ON_SITE">On-site</option><option value="HYBRID">Hybrid</option><option value="REMOTE">Remote</option></select></Field>
            <Field label="Package (LPA)" hint="Lowest, if a range"><input className="input" type="number" step="0.01" min="0" value={o.packageLpa} onChange={set('packageLpa')} /></Field>
            <Field label="Package up to (LPA)" hint="Only for a range like 3.5–5.5"><input className="input" type="number" step="0.01" min="0" value={o.packageMaxLpa} onChange={set('packageMaxLpa')} /></Field>
            <Field label="Stipend (₹/month)" hint="Enter 0 for unpaid"><input className="input" type="number" min="0" value={o.stipendPerMonth} onChange={set('stipendPerMonth')} /></Field>
            <Field label="Location"><input className="input" value={o.location} onChange={set('location')} placeholder="Pune" /></Field>
            <Field label="Vacancies"><input className="input" type="number" min="0" value={o.vacancies} onChange={set('vacancies')} /></Field>
            <Field label="Policy tier" hint={`From the package: ${TIER_LABEL[tierOf({ packageLpa: o.packageLpa === '' ? null : Number(o.packageLpa) }, meta.policy)]}`}>
              <select className="input" value={o.tierOverride || ''} onChange={set('tierOverride')}>
                <option value="">Automatic</option><option value="REGULAR">Regular</option><option value="DREAM">Dream</option><option value="SUPER_DREAM">Super Dream</option>
              </select>
            </Field>
            {intern && <>
              <Field label="Duration"><input className="input" value={o.duration} onChange={set('duration')} placeholder="6 months" /></Field>
              <Field label="Duration in months"><input className="input" type="number" min="0" value={o.durationMonths} onChange={set('durationMonths')} /></Field>
              <Field label="Season"><select className="input" value={o.internshipSeason || ''} onChange={set('internshipSeason')}><option value="">Not specified</option><option value="SUMMER">Summer</option><option value="WINTER">Winter</option><option value="OTHER">Other</option></select></Field>
              <label className="flex items-center gap-2 self-end pb-2 text-sm"><input type="checkbox" className="accent-indigo-600" checked={o.ppoAvailable} onChange={set('ppoAvailable')} />PPO possible</label>
              <Field label="PPO package (LPA)"><input className="input" type="number" step="0.01" min="0" value={o.ppoPackageLpa} onChange={set('ppoPackageLpa')} /></Field>
            </>}
            <Field label="Job description" className="sm:col-span-2 lg:col-span-4"><textarea className="input min-h-[110px]" value={o.description} onChange={set('description')} /></Field>
          </div>
        </Section>

        <Section title="Eligibility" hint="Leave a list empty to allow everyone.">
          <div className="space-y-4">
            <Field label="Colleges"><MultiCheck options={meta.colleges} value={o.eligibleColleges} onChange={setV('eligibleColleges')} /></Field>
            <Field label="Departments"><MultiCheck options={meta.departments} value={o.eligibleDepartments} onChange={setV('eligibleDepartments')} format={shortDept} /></Field>
            <Field label="Courses"><MultiCheck options={meta.courses} value={o.eligibleCourses} onChange={setV('eligibleCourses')} /></Field>
            <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
              <Field label="Pass-out years" hint="Comma separated, e.g. 2027,2028"><input className="input" value={o.eligiblePassoutYears} onChange={set('eligiblePassoutYears')} /></Field>
              <Field label="Current year of study" hint="e.g. 3,4"><input className="input" value={o.eligibleCurrentYears} onChange={set('eligibleCurrentYears')} /></Field>
              <Field label="Minimum CGPA"><input className="input" type="number" step="0.01" min="0" max="10" value={o.minCgpa} onChange={set('minCgpa')} /></Field>
              <Field label="Minimum percentage"><input className="input" type="number" step="0.1" min="0" max="100" value={o.minPercentage} onChange={set('minPercentage')} /></Field>
              <Field label="Maximum total backlogs"><input className="input" type="number" min="0" value={o.maxBacklogs} onChange={set('maxBacklogs')} /></Field>
              <Field label="Gender (only if officially specified)"><select className="input" value={o.genderRestriction || ''} onChange={set('genderRestriction')}><option value="">No restriction</option><option value="Female">Female</option><option value="Male">Male</option></select></Field>
              <label className="flex items-center gap-2 self-end pb-2 text-sm"><input type="checkbox" className="accent-indigo-600" checked={o.activeBacklogsAllowed} onChange={set('activeBacklogsAllowed')} />Active backlogs allowed</label>
              <label className="flex items-center gap-2 self-end pb-2 text-sm"><input type="checkbox" className="accent-indigo-600" checked={o.diplomaAllowed} onChange={set('diplomaAllowed')} />Diploma students eligible</label>
              <label className="flex items-center gap-2 self-end pb-2 text-sm"><input type="checkbox" className="accent-indigo-600" checked={o.unplacedOnly} onChange={set('unplacedOnly')} />Only unplaced students</label>
            </div>
            <Field label="Other requirements"><textarea className="input" value={o.otherRequirements} onChange={set('otherRequirements')} /></Field>
            <Field label="Service bond" hint="Leave empty if there is no bond"><input className="input" value={o.bondDetails} onChange={set('bondDetails')} placeholder="Bond period 1.8 years; ₹1,50,000 if leaving within the first year" /></Field>
          </div>
        </Section>

        <Section title="Schedule">
          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
            {TIMELINE.map(([k, label]) => (
              <Field key={k} label={label}><input className={`input ${k === 'registrationDeadline' ? 'border-due/40' : ''}`} type="datetime-local" value={o[k] || ''} onChange={set(k)} /></Field>
            ))}
          </div>
        </Section>

        <Section title="Registration form" hint="Students register inside PlaceHub with one click. You get every answer in the Excel export and the resume book.">
          <QuestionBuilder value={o.registrationQuestions} onChange={setV('registrationQuestions')} />
        </Section>

        <Section title="Application">
          <div className="grid gap-4 sm:grid-cols-3">
            <Field label="Outside registration link (optional)" hint="Only if the college still uses a Google Form"><input className="input" value={o.applicationLink} onChange={set('applicationLink')} placeholder="https://" /></Field>
            <Field label="Company registration link" hint="If students must also register on the company portal"><input className="input" value={o.companyRegistrationLink} onChange={set('companyRegistrationLink')} placeholder="https://" /></Field>
            <Field label="Contact person"><input className="input" value={o.contactPerson} onChange={set('contactPerson')} /></Field>
            <Field label="Contact email"><input className="input" type="email" value={o.contactEmail} onChange={set('contactEmail')} /></Field>
            <Field label="Instructions for students" className="sm:col-span-3"><textarea className="input min-h-[80px]" value={o.instructions} onChange={set('instructions')} /></Field>
          </div>
        </Section>
      </div>

      <div className="sticky bottom-16 z-10 mt-6 flex flex-wrap justify-end gap-2 rounded-xl2 border border-line bg-white/95 p-3 shadow-card backdrop-blur lg:bottom-4">
        <button className="btn-outline" onClick={openPreview} disabled={busy}><Eye className="h-4 w-4" />Preview</button>
        <button className="btn-outline" onClick={() => save()} disabled={busy}><Save className="h-4 w-4" />{published ? 'Save changes' : 'Save draft'}</button>
        {!published && <button className="btn-outline" onClick={() => setSchedOpen(true)} disabled={busy}><Clock className="h-4 w-4" />Schedule publication</button>}
        {!published && <button className="btn-primary" onClick={() => save('publish')} disabled={busy}><Send className="h-4 w-4" />Publish</button>}
      </div>

      <Modal open={!!preview} onClose={() => setPreview(null)} title="Preview">
        {preview && <>
          <p className="mb-3 text-sm text-ink-soft">This is how the card looks to students.</p>
          <div className="pointer-events-none"><OpportunityCard view={preview.view} to="#" /></div>
          {preview.elig && <p className="mt-4 text-sm"><b className="num">{preview.elig.eligible}</b> students currently meet these criteria{Object.keys(preview.elig.byDepartment).length > 0 && `: ${Object.entries(preview.elig.byDepartment).map(([d, n]) => `${shortDept(d)} ${n}`).join(', ')}`}.</p>}
        </>}
      </Modal>
      <Modal open={schedOpen} onClose={() => setSchedOpen(false)} title="Schedule publication"
        footer={<><button className="btn-ghost" onClick={() => setSchedOpen(false)}>Cancel</button><button className="btn-primary" disabled={!publishAt} onClick={() => { setSchedOpen(false); save('schedule') }}>Schedule</button></>}>
        <Field label="Publish at" hint="Students are notified at this time."><input className="input" type="datetime-local" value={publishAt} onChange={(e) => setPublishAt(e.target.value)} /></Field>
      </Modal>
      <Modal wide open={!!newCo} onClose={() => setNewCo(null)} title="New company"
        footer={<><button className="btn-ghost" onClick={() => setNewCo(null)}>Cancel</button><button className="btn-primary" disabled={!newCo?.name} onClick={addCompany}>Add company</button></>}>
        {newCo && <CompanyForm value={newCo} onChange={setNewCo} />}
      </Modal>
    </div>
  )
}
