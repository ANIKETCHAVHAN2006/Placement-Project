import { useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { ArrowLeft, Check, X, ExternalLink, Globe, Building2, MapPin, Users, AlarmClock, CheckCircle2 } from 'lucide-react'
import { api } from '../../lib/api'
import { useData, PageLoader, ErrorBox, CompanyLogo, DisplayStatus, AppStatus, Modal, Pill, useToast } from '../../components/ui'
import { QuestionInput, checkAnswers } from '../../components/RegistrationForm'
import { useAuth } from '../../lib/auth'
import { LiveStatus } from '../../components/DriveDay'
import MatchCard from '../../components/MatchCard'
import { TIER_LABEL, TIER_TONE, tierOf } from '../../lib/format'
import { pay, ppoText, JOB_TYPES, WORK_MODES, fmtDate, fmtDateTime, countdown, split, fmtLpaRange, fmtStipend } from '../../lib/format'
import { useT } from '../../lib/i18n'

export const TIMELINE = [
  ['noticeDate', 'Notice released'], ['registrationStart', 'Registration opens'], ['registrationDeadline', 'Registration deadline'],
  ['presentationDate', 'Pre-placement talk'], ['driveDate', 'Recruitment drive'], ['shortlistDate', 'Shortlist announced'], ['aptitudeTestDate', 'Aptitude test'],
  ['technicalTestDate', 'Technical test'], ['groupDiscussionDate', 'Group discussion'], ['technicalInterviewDate', 'Technical interview'],
  ['hrInterviewDate', 'HR interview'], ['resultDate', 'Final result'], ['joiningDate', 'Joining date'],
]

export function DateTimeline({ o }) {
  const { t } = useT()
  const now = Date.now()
  const items = TIMELINE.filter(([k]) => o[k])
  if (!items.length) return <p className="text-sm text-ink-soft">{t('Dates will be announced by the placement cell.')}</p>
  return (
    <ol className="relative ml-2 border-l-2 border-line">
      {items.map(([k, label]) => {
        const past = new Date(o[k]).getTime() < now
        const deadline = k === 'registrationDeadline'
        return (
          <li key={k} className="relative mb-4 pl-5 last:mb-0">
            <span className={`absolute -left-[7px] top-1.5 h-3 w-3 rounded-full border-2 ${deadline && !past ? 'border-due bg-due' : past ? 'border-ink-faint bg-ink-faint' : 'border-indigo-600 bg-white'}`} />
            <div className={`text-sm font-semibold ${deadline && !past ? 'text-due' : past ? 'text-ink-faint' : ''}`}>{t(label)}</div>
            <div className={`num text-[13px] ${past ? 'text-ink-faint' : 'text-ink-soft'}`}>{k === 'joiningDate' || k === 'noticeDate' ? fmtDate(o[k]) : fmtDateTime(o[k])}</div>
          </li>
        )
      })}
    </ol>
  )
}

function Row({ label, children }) {
  if (children == null || children === '' || children === false) return null
  return (
    <div className="grid grid-cols-[150px_1fr] gap-3 py-2 text-sm">
      <dt className="text-ink-soft">{label}</dt><dd className="font-medium">{children}</dd>
    </div>
  )
}

export default function OpportunityDetail() {
  const { id } = useParams()
  const toast = useToast()
  const { data, loading, error, reload, setData } = useData(() => api.get(`/api/student/opportunities/${id}`), [id])
  const [applyOpen, setApplyOpen] = useState(false)
  const [resumes, setResumes] = useState([])
  const [resumeId, setResumeId] = useState('')
  const [busy, setBusy] = useState(false)
  const [applyErr, setApplyErr] = useState(null)
  const [answers, setAnswers] = useState({})
  const { meta } = useAuth()
  const { t } = useT()

  if (loading) return <PageLoader />
  if (error) return <ErrorBox error={error} onRetry={reload} />
  const { opportunity: o, eligibility, eligible, application, registrationOpen, displayStatus } = data
  const c = o.company
  const cd = countdown(o.registrationDeadline)

  const openApply = async () => {
    setApplyErr(null); setApplyOpen(true)
    const docs = await api.get('/api/student/documents').catch(() => [])
    const r = docs.filter((d) => d.category === 'RESUME')
    setResumes(r)
    setResumeId(String((r.find((d) => d.defaultResume) || r[0] || {}).id || ''))
  }
  const questions = o.registrationQuestions || []
  const apply = async () => {
    const problem = checkAnswers(questions, answers)
    if (problem) return setApplyErr(new Error(problem))
    setBusy(true); setApplyErr(null)
    try {
      const r = await api.post(`/api/student/opportunities/${id}/apply`, { resumeId: resumeId ? Number(resumeId) : null, answers })
      setData(r); setApplyOpen(false); toast(t('Registered for {company}', { company: c.name }))
      window.dispatchEvent(new Event('placehub:notifications'))
    } catch (e) { setApplyErr(e) } finally { setBusy(false) }
  }

  return (
    <div>
      <Link to={o.jobType.startsWith('INTERN') ? '/internships' : '/opportunities'} className="mb-4 inline-flex items-center gap-1.5 text-sm font-semibold text-ink-soft hover:text-ink"><ArrowLeft className="h-4 w-4" />{t('Back')}</Link>

      <div className="grid gap-6 lg:grid-cols-[1fr_340px]">
        <div className="space-y-6">
          <section className="card p-5 sm:p-6">
            <div className="flex items-start gap-4">
              <CompanyLogo company={c} size={60} />
              <div className="min-w-0 flex-1">
                <Link to={`/companies/${c.id}`} className="text-sm font-semibold text-ink-soft hover:text-indigo-700">{c.name}</Link>
                <h1 className="font-display text-[26px] font-bold leading-tight sm:text-[30px]">{o.role}</h1>
                <div className="mt-2 flex flex-wrap gap-2"><DisplayStatus status={displayStatus} />{meta.policy?.enabled && o.jobType !== 'INTERNSHIP' && <Pill tone={TIER_TONE[tierOf(o, meta.policy)]}>{TIER_LABEL[tierOf(o, meta.policy)]}</Pill>}<span className="text-sm text-ink-soft">{t(JOB_TYPES[o.jobType])}, {t(WORK_MODES[o.workMode] || 'On-site')}</span></div>
              </div>
            </div>
            <div className="mt-5 grid grid-cols-2 gap-4 border-t border-line pt-5 sm:grid-cols-4">
              <div><div className="text-xs text-ink-soft">{t(o.packageLpa != null ? 'Package' : 'Stipend')}</div><div className="num font-display text-xl font-bold">{pay(o)}</div></div>
              <div><div className="text-xs text-ink-soft">{t('Location')}</div><div className="font-semibold">{o.location || '—'}</div></div>
              <div><div className="text-xs text-ink-soft">{t('Vacancies')}</div><div className="num font-semibold">{o.vacancies ?? t('Not specified')}</div></div>
              <div><div className="text-xs text-ink-soft">{t(o.duration ? 'Duration' : 'Joining')}</div><div className="font-semibold">{o.duration || (o.joiningDate ? fmtDate(o.joiningDate) : t('TBA'))}</div></div>
            </div>
          </section>

          <section className="card p-5 sm:p-6">
            <h2 className="h-section mb-2">{t('About the role')}</h2>
            <p className="whitespace-pre-line text-[15px] text-ink-soft">{o.description || t('The placement cell will share the job description soon.')}</p>
            <dl className="mt-3 divide-y divide-line border-t border-line">
              <Row label={t('Job type')}>{t(JOB_TYPES[o.jobType])}{o.internshipSeason ? ` (${o.internshipSeason.toLowerCase()})` : ''}</Row>
              <Row label={t('Work mode')}>{WORK_MODES[o.workMode] && t(WORK_MODES[o.workMode])}</Row>
              <Row label={t('Package')}>{fmtLpaRange(o.packageLpa, o.packageMaxLpa)}</Row>
              <Row label={t('Stipend')}>{fmtStipend(o.stipendPerMonth)}</Row>
              <Row label="PPO">{ppoText(o)}</Row>
              <Row label={t('Who can apply')}>{o.unplacedOnly ? t('Only students who are not yet placed') : null}</Row>
              <Row label={t('Service bond')}>{o.bondDetails}</Row>
              <Row label={t('Disciplines')}>{split(o.eligibleDepartments).join(', ') || t('All departments')}</Row>
              <Row label={t('Expected joining')}>{o.joiningDate ? fmtDate(o.joiningDate) : null}</Row>
            </dl>
          </section>

          <section className="card p-5 sm:p-6">
            <h2 className="h-section mb-3">{t('Eligibility')}</h2>
            <div className={`mb-4 flex items-center gap-2 rounded-xl px-3 py-2.5 text-sm font-semibold ${eligible ? 'bg-open-bg text-open' : 'bg-due-bg text-due'}`}>
              {eligible ? <><CheckCircle2 className="h-4 w-4" />{t('You are eligible to apply.')}</> : <><X className="h-4 w-4" />{t('You are not eligible for this opportunity.')}</>}
            </div>
            <div className="table-wrap">
              <table className="tbl">
                <thead><tr><th>{t('Criterion')}</th><th>{t('Required')}</th><th>{t('Yours')}</th><th className="w-10"><span className="sr-only">{t('Result')}</span></th></tr></thead>
                <tbody>
                  {eligibility.checks.length === 0 && <tr><td colSpan={4} className="text-ink-soft">{t('Open to all students.')}</td></tr>}
                  {eligibility.checks.map((ch) => (
                    <tr key={ch.criterion}>
                      <td className="font-medium">{t(ch.criterion)}</td>
                      <td className="text-ink-soft">{t(ch.required).replace(/,(?! )/g, ', ')}</td>
                      <td>{ch.yours != null ? t(ch.yours) : '—'}</td>
                      <td>{ch.passed ? <Check className="h-4 w-4 text-open" aria-label={t('Meets')} /> : <X className="h-4 w-4 text-due" aria-label={t('Does not meet')} />}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            {o.otherRequirements && <p className="mt-3 text-sm text-ink-soft"><b className="text-ink">{t('Other requirements:')}</b> {o.otherRequirements}</p>}
          </section>

          <section className="card p-5 sm:p-6">
            <h2 className="h-section mb-3">{t('About {company}', { company: c.name })}</h2>
            {c.whatTheyDo && <p className="mb-2 font-medium">{c.whatTheyDo}</p>}
            <p className="text-[15px] text-ink-soft">{c.description}</p>
            <div className="mt-4 flex flex-wrap gap-x-6 gap-y-2 text-sm text-ink-soft">
              {c.industry && <span className="flex items-center gap-1.5"><Building2 className="h-4 w-4" />{c.industry}{c.sector ? `, ${c.sector}` : ''}</span>}
              {c.headquarters && <span className="flex items-center gap-1.5"><MapPin className="h-4 w-4" />{t('HQ {place}', { place: c.headquarters })}</span>}
              {c.companySize && <span className="flex items-center gap-1.5"><Users className="h-4 w-4" />{t('{n} employees', { n: c.companySize })}</span>}
              {c.website && <a href={c.website} target="_blank" rel="noreferrer" className="flex items-center gap-1.5 font-semibold text-indigo-600"><Globe className="h-4 w-4" />{t('Website')}</a>}
            </div>
          </section>
        </div>

        <aside className="space-y-6 lg:sticky lg:top-6 lg:self-start">
          {!application && registrationOpen && <MatchCard opportunityId={id} />}
          <section className="card p-5">
            {cd && !cd.past && (
              <div className={`mb-4 flex items-center gap-2 font-display font-semibold ${cd.urgent ? 'text-due' : 'text-indigo-700'}`}>
                <AlarmClock className="h-5 w-5" />{t('Registration closes: {n} {unit}', { n: cd.value, unit: cd.unit })}
              </div>
            )}
            {application ? (
              <>
                <button className="btn w-full cursor-default bg-open-bg py-3 text-open" disabled><Check className="h-4 w-4" />{t('Registered')}</button>
                {o.liveStatus && <div className="mt-3"><LiveStatus o={o} /></div>}
                <div className="mt-3 flex items-center justify-between text-sm"><span className="text-ink-soft">{t('Status')}</span><AppStatus status={application.status} /></div>
                <div className="mt-1 flex items-center justify-between text-sm"><span className="text-ink-soft">{t('Registered on')}</span><span className="num">{fmtDate(application.appliedAt)}</span></div>
                {questions.some((q) => application.answers?.[q.id]) && (
                  <details className="mt-3 text-sm">
                    <summary className="cursor-pointer font-semibold text-ink-soft">{t('Your answers')}</summary>
                    <dl className="mt-2 space-y-2">{questions.filter((q) => application.answers?.[q.id]).map((q) => <div key={q.id}><dt className="text-xs text-ink-faint">{q.label}</dt><dd className="break-words">{application.answers[q.id]}</dd></div>)}</dl>
                  </details>
                )}
                <Link to="/applications" className="btn-ghost mt-3 w-full">{t('Track application')}</Link>
              </>
            ) : registrationOpen ? (
              <>
                <button className="btn-primary w-full py-3" onClick={openApply}>{t('Register for this opportunity')}</button>
                {!eligible && <p className="mt-2 text-xs text-due">{t('Your profile does not meet the criteria. Details are under Eligibility.')}</p>}
              </>
            ) : (
              <button className="btn w-full bg-[#EEF0F5] py-3 text-ink-soft" disabled>{t('Registration closed')}</button>
            )}
            {o.applicationLink && (
              <a href={o.applicationLink} target="_blank" rel="noreferrer" className="btn-outline mt-3 w-full"><ExternalLink className="h-4 w-4" />{t('College registration form')}</a>
            )}
            {o.companyRegistrationLink && (
              <>
                <a href={o.companyRegistrationLink} target="_blank" rel="noreferrer" className="btn-outline mt-2 w-full"><ExternalLink className="h-4 w-4" />{t('Company registration')}</a>
                <p className="mt-2 text-xs text-ink-soft">{t('This drive needs registration on both links.')}</p>
              </>
            )}
          </section>

          <section className="card p-5">
            <h2 className="h-section mb-4">{t('Important dates')}</h2>
            <DateTimeline o={o} />
          </section>

          {(o.instructions || o.contactPerson || o.contactEmail) && (
            <section className="card p-5 text-sm">
              <h2 className="h-section mb-2">{t('Instructions')}</h2>
              {o.instructions && <p className="whitespace-pre-line text-ink-soft">{o.instructions}</p>}
              {(o.contactPerson || o.contactEmail) && <p className="mt-3">{t('Contact:')} {o.contactPerson}{o.contactEmail && <> (<a className="text-indigo-600" href={`mailto:${o.contactEmail}`}>{o.contactEmail}</a>)</>}</p>}
            </section>
          )}
        </aside>
      </div>

      <Modal open={applyOpen} onClose={() => setApplyOpen(false)} title={t('Register for {company}', { company: c.name })}
        footer={<>
          <button className="btn-ghost" onClick={() => setApplyOpen(false)}>{t('Cancel')}</button>
          <button className="btn-primary" onClick={apply} disabled={busy || !eligible || !resumes.length}>{t(busy ? 'Registering…' : 'Submit registration')}</button>
        </>}>
        <div className={`mb-4 rounded-xl px-3 py-2.5 text-sm font-semibold ${eligible ? 'bg-open-bg text-open' : 'bg-due-bg text-due'}`}>
          {t(eligible ? 'You are eligible to apply.' : 'You are not eligible for this opportunity.')}
        </div>
        {!eligible && <ul className="mb-4 list-disc space-y-1 pl-5 text-sm text-due">{eligibility.reasons.map((r) => <li key={r}>{r}</li>)}</ul>}
        {eligible && (resumes.length ? (
          <label className="block"><span className="label">{t('Resume to send')}</span>
            <select className="input" value={resumeId} onChange={(e) => setResumeId(e.target.value)}>
              {resumes.map((r) => <option key={r.id} value={r.id}>{r.label}{r.defaultResume ? ` (${t('default')})` : ''}</option>)}
            </select>
          </label>
        ) : (
          <p className="text-sm">{t('You need a resume first.')} <Link to="/documents" className="font-semibold text-indigo-600">{t('Upload one in My Documents')}</Link>.</p>
        ))}
        {eligible && resumes.length > 0 && (
          <>
            <p className="mt-3 text-xs text-ink-faint">{t('Your name, PRN, branch, CGPA, backlogs, college email and phone number go to the placement cell from your profile.')}</p>
            {questions.length > 0 && (
              <div className="mt-4 space-y-4 border-t border-line pt-4">
                <div className="text-sm font-semibold">{t('{company} also asks', { company: c.name })}</div>
                {questions.map((q) => <QuestionInput key={q.id} q={q} value={answers[q.id] || ''} onChange={(v) => { setAnswers({ ...answers, [q.id]: v }); setApplyErr(null) }} />)}
              </div>
            )}
          </>
        )}
        <div className="mt-3"><ErrorBox error={applyErr} /></div>
      </Modal>
    </div>
  )
}
