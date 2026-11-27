import { useState } from 'react'
import { Link } from 'react-router-dom'
import { MessageSquareHeart, Download, Send, Quote, Copy } from 'lucide-react'
import { api } from '../../lib/api'
import { useData, PageLoader, ErrorBox, PageHeader, Tabs, Pill, Modal, Field, Empty, Stat, useToast } from '../../components/ui'
import { fmtDate } from '../../lib/format'
import { exportXlsx } from '../../lib/exporters'
import { CRITERIA } from '../../components/FeedbackForm'

const RETURN = { YES: ['open', 'Will return'], MAYBE: ['soon', 'Maybe'], NO: ['due', 'Won’t return'] }
const n1 = (v) => (v == null ? '—' : v.toFixed(1))

export function AskFeedback({ opportunityId, company, email: initial, onDone, onClose }) {
  const toast = useToast()
  const [email, setEmail] = useState(initial || '')
  const [r, setR] = useState(null)
  const [err, setErr] = useState(null)
  const send = async (e) => {
    e.preventDefault(); setErr(null)
    try { const x = await api.post(`/api/admin/opportunities/${opportunityId}/feedback/request`, { email: email || null }); setR(x); onDone?.() } catch (x) { setErr(x) }
  }
  const copy = async () => { try { await navigator.clipboard.writeText(r.link); toast('Link copied') } catch { toast('Select the link and copy it', 'error') } }
  return (
    <Modal open onClose={onClose} title={`Ask ${company} for feedback`}>
      {r ? <div className="space-y-3 text-sm">
        <p>{r.emailed ? `Emailed to ${email}.` : email ? 'The email could not be sent (no mail server, or today’s email allowance is used up).' : 'No email sent.'} You can also share this private link yourself, e.g. on WhatsApp. It works for 30 days; asking again makes a new link and the old one stops working.</p>
        <div className="flex gap-2"><input className="input font-mono text-xs" readOnly value={r.link} onFocus={(e) => e.target.select()} aria-label="Feedback link" /><button className="btn-outline" onClick={copy}><Copy className="h-4 w-4" />Copy</button></div>
        <p className="text-xs text-ink-soft">If there’s no answer in 5 days, one reminder is emailed automatically.</p>
      </div> : <form onSubmit={send} className="space-y-3">
        <Field label="Company contact’s email" hint="Leave empty to only get a link to share yourself"><input className="input" type="email" value={email} onChange={(e) => setEmail(e.target.value)} placeholder="hr@company.com" /></Field>
        <ErrorBox error={err} />
        <button className="btn-primary"><Send className="h-4 w-4" />{email ? 'Send the form' : 'Make a link'}</button>
      </form>}
    </Modal>
  )
}

function Answer({ a, onQuote }) {
  const f = a.feedback
  const [tone, label] = RETURN[f.wouldReturn] || ['grey', 'No answer']
  return (
    <article className="card p-4">
      <div className="flex flex-wrap items-start gap-2">
        <div className="flex-1"><Link to={`/admin/opportunities/${a.opportunityId}`} className="font-semibold hover:underline">{a.company}</Link>
          <div className="text-sm text-ink-soft">{a.role}{a.driveDate ? ` · drive ${fmtDate(a.driveDate)}` : ''} · {f.respondentName || 'Unnamed'}{f.respondentRole ? `, ${f.respondentRole}` : ''} · {f.submittedVia === 'PORTAL' ? 'portal' : 'link'}, {fmtDate(f.submittedAt)}</div></div>
        <Pill tone={tone}>{label}</Pill>
        <span className="font-display text-xl font-bold">{f.overall}<span className="text-sm text-ink-soft">/5</span></span>
      </div>
      <div className="mt-2 flex flex-wrap gap-x-4 gap-y-1 text-xs text-ink-soft">{Object.keys(CRITERIA).filter((k) => k !== 'overall' && f[k]).map((k) => <span key={k}>{CRITERIA[k]}: <b className="text-ink">{f[k]}</b></span>)}{f.hiresNextYear != null && <span>Hires next year: <b className="text-ink">{f.hiresNextYear}</b></span>}</div>
      <dl className="mt-2 space-y-1 text-sm">
        {f.strengths && <div><dt className="inline font-semibold">Good at: </dt><dd className="inline">{f.strengths}</dd></div>}
        {f.skillsGap && <div><dt className="inline font-semibold">Missing skills: </dt><dd className="inline">{f.skillsGap}</dd></div>}
        {f.arrangementComments && <div><dt className="inline font-semibold">On the day: </dt><dd className="inline">{f.arrangementComments}</dd></div>}
        {f.suggestions && <div><dt className="inline font-semibold">Suggestions: </dt><dd className="inline">{f.suggestions}</dd></div>}
      </dl>
      {f.quote && <div className="mt-3 flex flex-wrap items-start gap-2 rounded-lg bg-paper p-2 text-sm"><Quote className="h-4 w-4 shrink-0 text-indigo-600" /><span className="flex-1 italic">{f.quote}</span>
        {!f.allowQuote ? <span className="text-xs text-ink-soft">Not for the website</span>
          : f.quoteApproved ? <button className="btn-outline py-1 text-xs" onClick={() => onQuote(f.id, false)}>Remove from website</button>
            : <button className="btn-primary py-1 text-xs" onClick={() => onQuote(f.id, true)}>Show on website</button>}</div>}
    </article>
  )
}

export default function CompanyFeedback() {
  const toast = useToast()
  const [tab, setTab] = useState('answers')
  const [ask, setAsk] = useState(null)
  const { data, loading, error, reload } = useData(() => api.get('/api/admin/feedback'), [])
  if (loading && !data) return <PageLoader />
  if (error) return <ErrorBox error={error} onRetry={reload} />
  const quote = async (id, approve) => { try { await api.post(`/api/admin/feedback/${id}/quote`, { approve }); toast(approve ? 'Shown on the Recruit page' : 'Removed from the website'); reload() } catch (x) { toast(x.message, 'error') } }
  const exportNaac = () => exportXlsx('employer-feedback', data.answers, [
    { key: 'c', label: 'Employer', value: (r) => r.company }, { key: 'r', label: 'Role', value: (r) => r.role }, { key: 'd', label: 'Drive date', value: (r) => (r.driveDate ? fmtDate(r.driveDate) : '') },
    { key: 'p', label: 'Respondent', value: (r) => [r.feedback.respondentName, r.feedback.respondentRole].filter(Boolean).join(', ') },
    ...Object.entries(CRITERIA).map(([k, l]) => ({ key: k, label: `${l} (1-5)`, value: (r) => r.feedback[k] })),
    { key: 'w', label: 'Would return', value: (r) => r.feedback.wouldReturn }, { key: 'h', label: 'Hires next year', value: (r) => r.feedback.hiresNextYear },
    { key: 's', label: 'Strengths', value: (r) => r.feedback.strengths }, { key: 'g', label: 'Skills missing / curriculum suggestions', value: (r) => r.feedback.skillsGap },
    { key: 'a', label: 'Arrangements', value: (r) => r.feedback.arrangementComments }, { key: 'o', label: 'Other suggestions', value: (r) => r.feedback.suggestions },
    { key: 'sub', label: 'Received', value: (r) => fmtDate(r.feedback.submittedAt) }])
  const pending = data.waiting.length + data.notAsked.length
  return (
    <div>
      <PageHeader title="Company feedback" subtitle="What companies said after their drives: about our students, the arrangements, and what skills to build. Useful for training plans, next year’s visits and NAAC (employer feedback)."
        actions={data.answers.length > 0 && <button className="btn-outline" onClick={exportNaac}><Download className="h-4 w-4" />Excel (NAAC)</button>} />
      <div className="mb-6 grid grid-cols-2 gap-3 md:grid-cols-4">
        <Stat label="Responses" value={data.responses} />
        <Stat label="Overall rating" value={data.averages.overall == null ? '—' : `${n1(data.averages.overall)} / 5`} tone="indigo" />
        <Stat label="Will come back" value={`${data.wouldReturn.YES} of ${data.responses}`} tone="open" />
        <Stat label="Hires planned next year" value={data.hiresNextYear} />
      </div>
      {data.responses > 0 && <div className="card mb-6 grid gap-x-8 gap-y-2 p-4 sm:grid-cols-2">{Object.entries(CRITERIA).filter(([k]) => k !== 'overall').map(([k, l]) => (
        <div key={k} className="flex items-center gap-3 text-sm"><span className="w-56 shrink-0">{l}</span>
          <div className="h-2 flex-1 overflow-hidden rounded-full bg-paper"><div className={`h-full ${data.averages[k] >= 4 ? 'bg-open' : data.averages[k] >= 3 ? 'bg-amber-400' : 'bg-due'}`} style={{ width: `${((data.averages[k] || 0) / 5) * 100}%` }} /></div>
          <span className="num w-8 text-right font-semibold">{n1(data.averages[k])}</span></div>
      ))}</div>}
      <Tabs value={tab} onChange={setTab} tabs={[{ value: 'answers', label: `Answers (${data.answers.length})` }, { value: 'companies', label: 'By company' }, { value: 'pending', label: `To ask (${pending})` }]} />
      <div className="mt-5">
        {tab === 'answers' && (data.answers.length ? <div className="space-y-3">{data.answers.map((a) => <Answer key={a.feedback.id} a={a} onQuote={quote} />)}</div>
          : <Empty icon={MessageSquareHeart} title="No feedback yet">Ask companies after their drives (see “To ask”).</Empty>)}
        {tab === 'companies' && <div className="card table-wrap"><table className="tbl">
          <thead><tr><th>Company</th><th>Answers</th>{['technical', 'communication', 'aptitude', 'arrangements', 'overall'].map((k) => <th key={k}>{CRITERIA[k].split(' ')[0]}</th>)}<th>Return?</th></tr></thead>
          <tbody>{data.companies.map((c) => <tr key={c.companyId}><td className="font-semibold">{c.company}</td><td>{c.responses}</td>{['technical', 'communication', 'aptitude', 'arrangements', 'overall'].map((k) => <td key={k} className="num">{n1(c[k])}</td>)}<td>{c.wouldReturn ? <Pill tone={RETURN[c.wouldReturn][0]}>{RETURN[c.wouldReturn][1]}</Pill> : '—'}</td></tr>)}</tbody>
        </table></div>}
        {tab === 'pending' && <div className="space-y-6">
          <section><h2 className="h-section mb-2">Asked, no answer yet</h2>
            {data.waiting.length ? <div className="card table-wrap"><table className="tbl"><thead><tr><th>Drive</th><th>Asked</th><th>Sent to</th><th /></tr></thead>
              <tbody>{data.waiting.map((w) => <tr key={w.feedback.id}><td><div className="font-semibold">{w.company}</div><div className="text-xs text-ink-soft">{w.role}</div></td>
                <td className="text-sm">{fmtDate(w.feedback.requestedAt)}{w.feedback.reminderSentAt && <div className="text-xs text-ink-soft">reminded {fmtDate(w.feedback.reminderSentAt)}</div>}{w.expired && <Pill tone="due" className="ml-1">Link expired</Pill>}</td>
                <td className="text-sm">{w.feedback.sentTo || 'Link only'}</td>
                <td><button className="text-sm font-semibold text-indigo-600" onClick={() => setAsk({ opportunityId: w.opportunityId, company: w.company, email: w.feedback.sentTo })}>New link</button></td></tr>)}</tbody></table></div>
              : <p className="text-sm text-ink-soft">Nothing waiting.</p>}</section>
          <section><h2 className="h-section mb-2">Finished drives not asked yet</h2>
            {data.notAsked.length ? <div className="card table-wrap"><table className="tbl"><thead><tr><th>Drive</th><th>Last event</th><th /></tr></thead>
              <tbody>{data.notAsked.map((d) => <tr key={d.opportunityId}><td><div className="font-semibold">{d.company}</div><div className="text-xs text-ink-soft">{d.role}</div></td><td className="text-sm">{fmtDate(d.driveDate)}</td>
                <td><button className="btn-outline py-1 text-sm" onClick={() => setAsk({ opportunityId: d.opportunityId, company: d.company, email: d.contactEmail })}><Send className="h-4 w-4" />Ask for feedback</button></td></tr>)}</tbody></table></div>
              : <p className="text-sm text-ink-soft">Every finished drive of the last 4 months has been asked.</p>}</section>
        </div>}
      </div>
      {ask && <AskFeedback {...ask} onDone={reload} onClose={() => setAsk(null)} />}
    </div>
  )
}
