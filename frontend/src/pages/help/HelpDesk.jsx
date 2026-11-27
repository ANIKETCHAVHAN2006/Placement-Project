import { useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { ArrowLeft, LifeBuoy, Plus, Send } from 'lucide-react'
import { api } from '../../lib/api'
import { useData, PageLoader, ErrorBox, PageHeader, Pill, Empty, Field, Modal, useToast } from '../../components/ui'
import { fmtDateTime } from '../../lib/format'

export const CATS = { DRIVE: 'A drive or registration', ELIGIBILITY: 'Eligibility', DOCUMENTS: 'Documents / resume', OFFER: 'Offer or placement policy', ACCOUNT: 'Login or account', OTHER: 'Something else' }
export const TSTATUS = { OPEN: ['soon', 'Open'], ANSWERED: ['open', 'Answered'], CLOSED: ['grey', 'Closed'] }

export function Thread({ data, staff, onSend, onStatus }) {
  const [body, setBody] = useState('')
  const [close, setClose] = useState(false)
  const [busy, setBusy] = useState(false)
  const [err, setErr] = useState(null)
  const { ticket: t, messages } = data
  const send = async (e) => {
    e.preventDefault(); setBusy(true); setErr(null)
    try { await onSend(body, close); setBody(''); setClose(false) } catch (x) { setErr(x) } finally { setBusy(false) }
  }
  return (
    <div className="space-y-4">
      <div className="card p-5">
        <div className="flex flex-wrap items-start gap-2"><h1 className="flex-1 font-display text-xl font-bold">{t.subject}</h1><Pill tone={TSTATUS[t.status][0]}>{TSTATUS[t.status][1]}</Pill></div>
        <div className="text-sm text-ink-soft">{CATS[t.category]}{staff && ` · ${t.studentName} (${t.studentPrn}), ${t.department}`} · opened {fmtDateTime(t.createdAt)}</div>
      </div>
      <ol className="space-y-3">{messages.map((m) => (
        <li key={m.id} className={`max-w-[85%] rounded-xl2 p-4 text-sm ${m.fromStaff === staff ? 'ml-auto bg-indigo-50' : 'bg-white shadow-card'}`}>
          <div className="mb-1 text-xs font-semibold text-ink-soft">{m.fromStaff ? `${m.authorName} · Placement cell` : m.authorName} · {fmtDateTime(m.createdAt)}</div>
          <p className="whitespace-pre-wrap">{m.body}</p>
        </li>
      ))}</ol>
      <form onSubmit={send} className="card space-y-3 p-4">
        <textarea className="input min-h-[90px]" value={body} onChange={(e) => setBody(e.target.value)} placeholder={staff ? 'Write a reply to the student' : t.status === 'CLOSED' ? 'Write to reopen this query' : 'Add a message'} required maxLength={4000} />
        <ErrorBox error={err} />
        <div className="flex flex-wrap items-center gap-3">
          <button className="btn-primary" disabled={busy || !body.trim()}><Send className="h-4 w-4" />Send</button>
          {staff && <label className="flex items-center gap-2 text-sm"><input type="checkbox" className="accent-indigo-600" checked={close} onChange={(e) => setClose(e.target.checked)} />Close after replying</label>}
          {t.status !== 'CLOSED' && onStatus && <button type="button" className="btn-ghost ml-auto text-sm" onClick={() => onStatus('CLOSED')}>{staff ? 'Close query' : 'Mark resolved'}</button>}
        </div>
      </form>
    </div>
  )
}

function TicketView({ id }) {
  const { data, loading, error, reload, setData } = useData(() => api.get(`/api/student/tickets/${id}`), [id])
  if (loading) return <PageLoader />
  if (error) return <ErrorBox error={error} onRetry={reload} />
  return (
    <div className="mx-auto max-w-3xl">
      <Link to="/help" className="mb-4 inline-flex items-center gap-1.5 text-sm font-semibold text-ink-soft hover:text-ink"><ArrowLeft className="h-4 w-4" />Help desk</Link>
      <Thread data={data} staff={false} onSend={async (body) => setData(await api.post(`/api/student/tickets/${id}/messages`, { body }))}
        onStatus={async () => { await api.post(`/api/student/tickets/${id}/close`); reload() }} />
    </div>
  )
}

export default function HelpDesk() {
  const { id } = useParams()
  const nav = useNavigate()
  const toast = useToast()
  const { data, loading, error, reload } = useData(() => api.get('/api/student/tickets'), [])
  const [open, setOpen] = useState(false)
  const [f, setF] = useState({ subject: '', category: 'DRIVE', body: '' })
  const [err, setErr] = useState(null)
  if (id) return <TicketView id={id} />
  if (loading) return <PageLoader />
  if (error) return <ErrorBox error={error} onRetry={reload} />
  const create = async (e) => {
    e.preventDefault(); setErr(null)
    try { const r = await api.post('/api/student/tickets', f); toast('Sent to the placement cell'); nav(`/help/${r.ticket.id}`) } catch (x) { setErr(x) }
  }
  return (
    <div>
      <PageHeader title="Help desk" subtitle="Ask the placement cell anything. You’ll get a notification when they reply, and the whole conversation stays here."
        actions={<button className="btn-primary" onClick={() => setOpen(true)}><Plus className="h-4 w-4" />New query</button>} />
      {data.length === 0 ? <Empty icon={LifeBuoy} title="No queries yet">Questions about a drive, eligibility, documents or an offer? Ask here instead of calling.</Empty> : (
        <ul className="card divide-y divide-line">{data.map((t) => (
          <li key={t.id}><Link to={`/help/${t.id}`} className="flex flex-wrap items-center gap-3 p-4 hover:bg-paper">
            <div className="min-w-0 flex-1"><div className="truncate font-semibold">{t.subject}</div><div className="text-xs text-ink-soft">{CATS[t.category]} · updated {fmtDateTime(t.updatedAt)}</div></div>
            <Pill tone={TSTATUS[t.status][0]}>{TSTATUS[t.status][1]}</Pill>
          </Link></li>
        ))}</ul>
      )}
      <Modal open={open} onClose={() => setOpen(false)} title="New query">
        <form onSubmit={create} className="space-y-3">
          <Field label="About"><select className="input" value={f.category} onChange={(e) => setF({ ...f, category: e.target.value })}>{Object.entries(CATS).map(([k, l]) => <option key={k} value={k}>{l}</option>)}</select></Field>
          <Field label="Subject"><input className="input" maxLength={200} value={f.subject} onChange={(e) => setF({ ...f, subject: e.target.value })} required /></Field>
          <Field label="Your question" hint="Mention the company or drive if it’s about one."><textarea className="input min-h-[120px]" maxLength={4000} value={f.body} onChange={(e) => setF({ ...f, body: e.target.value })} required /></Field>
          <ErrorBox error={err} />
          <button className="btn-primary w-full">Send</button>
        </form>
      </Modal>
    </div>
  )
}
