import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { Send } from 'lucide-react'
import { api } from '../../lib/api'
import { useAuth } from '../../lib/auth'
import { PageHeader, Field, ErrorBox, useToast } from '../../components/ui'
import { QuestionBuilder } from '../../components/RegistrationForm'
import { shortDept } from '../../lib/format'

const BLANK = { role: '', jobType: 'FULL_TIME', workMode: 'ON_SITE', description: '', packageLpa: '', packageMaxLpa: '', stipendPerMonth: '', duration: '', location: '', vacancies: '',
  eligibleDepartments: '', eligiblePassoutYears: '', minCgpa: '', maxBacklogs: '', activeBacklogsAllowed: false, bondDetails: '', otherRequirements: '',
  driveDate: '', registrationDeadline: '', joiningDate: '', companyRegistrationLink: '', recruiterNote: '', registrationQuestions: [] }
const NUM = ['packageLpa', 'packageMaxLpa', 'stipendPerMonth', 'vacancies', 'minCgpa', 'maxBacklogs']
const DATES = ['driveDate', 'registrationDeadline', 'joiningDate']

export default function JnfForm() {
  const { meta } = useAuth()
  const nav = useNavigate()
  const toast = useToast()
  const [o, setO] = useState(BLANK)
  const [err, setErr] = useState(null)
  const [busy, setBusy] = useState(false)
  const set = (k) => (e) => setO({ ...o, [k]: e.target.type === 'checkbox' ? e.target.checked : e.target.value })
  const depts = o.eligibleDepartments ? o.eligibleDepartments.split(',') : []
  const toggle = (d) => setO({ ...o, eligibleDepartments: (depts.includes(d) ? depts.filter((x) => x !== d) : [...depts, d]).join(',') })
  const intern = o.jobType.startsWith('INTERN')

  const submit = async (e) => {
    e.preventDefault(); setErr(null)
    const p = { ...o }
    NUM.forEach((k) => { p[k] = p[k] === '' ? null : Number(p[k]) })
    DATES.forEach((k) => { p[k] = p[k] ? `${p[k]}:00` : null })
    p.registrationQuestions = (o.registrationQuestions || []).map((q) => ({ ...q, options: q.type === 'CHOICE' ? (q.options || []).map((x) => x.trim()).filter(Boolean) : null }))
    setBusy(true)
    try { const r = await api.post('/api/recruiter/jnf', p); toast('Submitted. The placement cell will review it.'); nav(`/recruiter/drives/${r.id}`) }
    catch (x) { setErr(x) } finally { setBusy(false) }
  }

  return (
    <form onSubmit={submit} className="space-y-5">
      <PageHeader title="Job notification form" subtitle="Tell us about the role. The placement cell checks the details, may contact you, and then opens registration to eligible students." />
      <section className="card grid gap-4 p-5 sm:grid-cols-2 lg:grid-cols-4">
        <Field label="Role / designation" className="sm:col-span-2"><input className="input" value={o.role} onChange={set('role')} required /></Field>
        <Field label="Type"><select className="input" value={o.jobType} onChange={set('jobType')}><option value="FULL_TIME">Full-time</option><option value="INTERNSHIP">Internship</option><option value="INTERNSHIP_PPO">Internship + PPO</option><option value="APPRENTICESHIP">Apprenticeship</option></select></Field>
        <Field label="Work mode"><select className="input" value={o.workMode} onChange={set('workMode')}><option value="ON_SITE">On-site</option><option value="HYBRID">Hybrid</option><option value="REMOTE">Remote</option></select></Field>
        {!intern ? <>
          <Field label="CTC (LPA)"><input className="input" type="number" step="0.01" min="0" value={o.packageLpa} onChange={set('packageLpa')} required /></Field>
          <Field label="CTC up to (LPA)" hint="Only for a range"><input className="input" type="number" step="0.01" min="0" value={o.packageMaxLpa} onChange={set('packageMaxLpa')} /></Field>
        </> : <>
          <Field label="Stipend (₹/month)"><input className="input" type="number" min="0" value={o.stipendPerMonth} onChange={set('stipendPerMonth')} required /></Field>
          <Field label="Duration"><input className="input" value={o.duration} onChange={set('duration')} placeholder="6 months" /></Field>
        </>}
        <Field label="Location"><input className="input" value={o.location} onChange={set('location')} required /></Field>
        <Field label="Openings"><input className="input" type="number" min="0" value={o.vacancies} onChange={set('vacancies')} /></Field>
        <Field label="Job description" className="sm:col-span-2 lg:col-span-4"><textarea className="input min-h-[110px]" value={o.description} onChange={set('description')} required /></Field>
      </section>
      <section className="card space-y-4 p-5">
        <h2 className="h-section">Who can apply</h2>
        <Field label="Branches" hint="Leave all unselected for any branch">
          <div className="flex flex-wrap gap-2">{meta.departments.map((d) => (
            <button type="button" key={d} aria-pressed={depts.includes(d)} onClick={() => toggle(d)}
              className={`rounded-full border px-3 py-1 text-[13px] font-medium ${depts.includes(d) ? 'border-indigo-600 bg-indigo-600 text-white' : 'border-line bg-white text-ink-soft'}`}>{shortDept(d)}</button>))}</div>
        </Field>
        <div className="grid gap-4 sm:grid-cols-4">
          <Field label="Pass-out year(s)" hint="e.g. 2027"><input className="input" value={o.eligiblePassoutYears} onChange={set('eligiblePassoutYears')} /></Field>
          <Field label="Minimum CGPA"><input className="input" type="number" step="0.01" min="0" max="10" value={o.minCgpa} onChange={set('minCgpa')} /></Field>
          <Field label="Max total backlogs"><input className="input" type="number" min="0" value={o.maxBacklogs} onChange={set('maxBacklogs')} /></Field>
          <label className="mt-7 flex items-center gap-2 text-sm"><input type="checkbox" className="accent-indigo-600" checked={o.activeBacklogsAllowed} onChange={set('activeBacklogsAllowed')} />Active backlogs allowed</label>
        </div>
        <Field label="Service bond" hint="Leave empty if none"><input className="input" value={o.bondDetails} onChange={set('bondDetails')} /></Field>
        <Field label="Other requirements"><textarea className="input" value={o.otherRequirements} onChange={set('otherRequirements')} /></Field>
      </section>
      <section className="card grid gap-4 p-5 sm:grid-cols-3">
        <h2 className="h-section sm:col-span-3">Dates (proposed)</h2>
        <Field label="Last date to register"><input className="input" type="datetime-local" value={o.registrationDeadline} onChange={set('registrationDeadline')} /></Field>
        <Field label="Drive / test date"><input className="input" type="datetime-local" value={o.driveDate} onChange={set('driveDate')} /></Field>
        <Field label="Joining date"><input className="input" type="datetime-local" value={o.joiningDate} onChange={set('joiningDate')} /></Field>
        <Field label="Your career-site link, if students must also apply there" className="sm:col-span-3"><input className="input" value={o.companyRegistrationLink} onChange={set('companyRegistrationLink')} placeholder="https://" /></Field>
        <Field label="Selection process and notes for the placement cell" className="sm:col-span-3"><textarea className="input" value={o.recruiterNote} onChange={set('recruiterNote')} placeholder="Online test (60 min), technical interview, HR interview. Need a lab with 60 systems." /></Field>
      </section>
      <section className="card p-5"><h2 className="h-section mb-3">Questions for students (optional)</h2><QuestionBuilder value={o.registrationQuestions} onChange={(v) => setO({ ...o, registrationQuestions: v })} /></section>
      <ErrorBox error={err} />
      <div className="flex justify-end"><button className="btn-primary" disabled={busy}><Send className="h-4 w-4" />{busy ? 'Submitting…' : 'Submit to placement cell'}</button></div>
    </form>
  )
}
