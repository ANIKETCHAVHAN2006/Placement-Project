import { useState } from 'react'
import { HeartHandshake, Plus, ExternalLink, Download } from 'lucide-react'
import { api, downloadPrivate } from '../../lib/api'
import { useData, PageLoader, ErrorBox, PageHeader, Pill, Empty, Modal, Field, useToast } from '../../components/ui'
import { fmtDate } from '../../lib/format'

const ST = { PENDING: ['soon', 'Waiting for review'], APPROVED: ['open', 'Live'], REJECTED: ['due', 'Not approved'], CLOSED: ['grey', 'Closed'] }

export default function Referrals() {
  const toast = useToast()
  const { data, loading, error, reload } = useData(() => api.get('/api/student/referrals'), [])
  const [ask, setAsk] = useState(null)
  const [askForm, setAskForm] = useState({ note: '', shareResume: true })
  const [post, setPost] = useState(false)
  const [f, setF] = useState({ companyName: '', role: '', location: '', description: '', link: '', deadline: '', showEmail: false })
  const [err, setErr] = useState(null)
  if (loading) return <PageLoader />
  if (error) return <ErrorBox error={error} onRetry={reload} />
  const send = async () => {
    setErr(null)
    try { await api.post(`/api/student/referrals/${ask.id}/request`, askForm); toast('Sent. The alumnus has been notified.'); setAsk(null); reload() } catch (x) { setErr(x) }
  }
  const create = async (e) => {
    e.preventDefault(); setErr(null)
    try { await api.post('/api/student/referrals', { ...f, deadline: f.deadline || null }); toast('Thanks! The placement cell will review it.'); setPost(false); reload() } catch (x) { setErr(x) }
  }
  const set = (k) => (e) => setF({ ...f, [k]: e.target.type === 'checkbox' ? e.target.checked : e.target.value })
  return (
    <div className="space-y-6">
      <PageHeader title="Alumni referrals" subtitle="Openings shared by PCCOE alumni at their companies. Ask for a referral and choose what to share."
        actions={data.isAlumnus && <button className="btn-primary" onClick={() => { setPost(true); setErr(null) }}><Plus className="h-4 w-4" />Post a referral</button>} />
      {data.isAlumnus && data.posted?.length > 0 && (
        <section className="space-y-3"><h2 className="h-section">Your posts</h2>
          {data.posted.map(({ referral: r, interested }) => (
            <article key={r.id} className="card p-4">
              <div className="flex flex-wrap items-start gap-2"><div className="flex-1"><div className="font-semibold">{r.role}, {r.companyName}</div><div className="text-xs text-ink-soft">Posted {fmtDate(r.createdAt)}{r.deadline ? ` · until ${fmtDate(r.deadline)}` : ''}</div></div>
                <Pill tone={ST[r.status][0]}>{ST[r.status][1]}</Pill>{r.status === 'APPROVED' && <button className="btn-ghost py-1 text-xs" onClick={async () => { await api.post(`/api/student/referrals/${r.id}/close`); reload() }}>Close</button>}</div>
              {r.reviewNote && <p className="mt-1 text-xs text-ink-soft">Placement cell: {r.reviewNote}</p>}
              {interested.length > 0 && <ul className="mt-3 divide-y divide-line border-t border-line text-sm">{interested.map((i) => (
                <li key={i.id} className="flex flex-wrap items-center gap-2 py-2"><div className="flex-1"><b>{i.studentName}</b> <span className="text-ink-soft">{i.department}, batch {i.batch}</span>
                  <div className="text-xs text-ink-soft">{i.collegeEmail}{i.note && ` · “${i.note}”`}</div></div>
                  {i.resumeShared && <button className="btn-outline py-1 text-xs" onClick={() => downloadPrivate(`/api/student/referrals/interests/${i.id}/resume`, `${i.studentName}-resume.pdf`)}><Download className="h-3.5 w-3.5" />Resume</button>}</li>
              ))}</ul>}
            </article>
          ))}
        </section>
      )}
      <section className="space-y-3">
        <h2 className="h-section">Open referrals</h2>
        {data.open.length === 0 ? <Empty icon={HeartHandshake} title="No open referrals right now" /> : (
          <div className="grid gap-3 md:grid-cols-2">{data.open.map(({ referral: r, requested }) => (
            <article key={r.id} className="card flex flex-col p-4">
              <div className="font-display text-lg font-semibold">{r.role}</div>
              <div className="text-sm text-ink-soft">{r.companyName}{r.location ? `, ${r.location}` : ''}{r.deadline ? ` · until ${fmtDate(r.deadline)}` : ''}</div>
              <p className="mt-2 flex-1 whitespace-pre-wrap text-sm">{r.description}</p>
              <div className="mt-2 text-xs text-ink-faint">Posted by {r.alumnusName} ({r.alumnusDepartment}, batch {r.alumnusBatch}){r.alumnusEmail ? ` · ${r.alumnusEmail}` : ''}</div>
              <div className="mt-3 flex flex-wrap gap-2">
                {requested ? <Pill tone="open">Referral requested</Pill> : <button className="btn-primary py-1.5 text-sm" onClick={() => { setAsk(r); setAskForm({ note: '', shareResume: true }); setErr(null) }}>Ask for a referral</button>}
                {r.link && <a href={r.link} target="_blank" rel="noopener noreferrer" className="btn-outline py-1.5 text-sm">Job page <ExternalLink className="h-3.5 w-3.5" /></a>}
              </div>
            </article>
          ))}</div>
        )}
      </section>
      <Modal open={!!ask} onClose={() => setAsk(null)} title={ask ? `Ask ${ask.alumnusName} for a referral` : ''}
        footer={<><button className="btn-ghost" onClick={() => setAsk(null)}>Cancel</button><button className="btn-primary" onClick={send}>Send</button></>}>
        <div className="space-y-3 text-sm">
          <p className="text-ink-soft">{ask?.alumnusName} will see your name, branch, batch and college email.</p>
          <Field label="Short note (optional)"><textarea className="input" maxLength={500} value={askForm.note} onChange={(e) => setAskForm({ ...askForm, note: e.target.value })} placeholder="Why you’re a good fit" /></Field>
          <label className="flex items-center gap-2"><input type="checkbox" className="accent-indigo-600" checked={askForm.shareResume} onChange={(e) => setAskForm({ ...askForm, shareResume: e.target.checked })} />Share my default resume with them</label>
          <ErrorBox error={err} />
        </div>
      </Modal>
      <Modal open={post} onClose={() => setPost(false)} title="Post a referral">
        <form onSubmit={create} className="grid gap-3 sm:grid-cols-2">
          <Field label="Company"><input className="input" value={f.companyName} onChange={set('companyName')} required /></Field>
          <Field label="Role"><input className="input" value={f.role} onChange={set('role')} required /></Field>
          <Field label="Location"><input className="input" value={f.location} onChange={set('location')} /></Field>
          <Field label="Apply by"><input className="input" type="date" value={f.deadline} onChange={set('deadline')} /></Field>
          <Field label="About the opening" className="sm:col-span-2"><textarea className="input min-h-[100px]" value={f.description} onChange={set('description')} required /></Field>
          <Field label="Job page link (optional)" className="sm:col-span-2"><input className="input" value={f.link} onChange={set('link')} placeholder="https://" /></Field>
          <label className="flex items-center gap-2 text-sm sm:col-span-2"><input type="checkbox" className="accent-indigo-600" checked={f.showEmail} onChange={set('showEmail')} />Show my email to students</label>
          <div className="sm:col-span-2"><ErrorBox error={err} /><button className="btn-primary w-full">Submit for review</button></div>
        </form>
      </Modal>
    </div>
  )
}
