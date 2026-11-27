import { AdminCodingProblems, AdminCodingTests } from './AdminCoding'
import { useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import { Plus, Trash2, Pencil } from 'lucide-react'
import { api } from '../../lib/api'
import { useData, PageLoader, ErrorBox, PageHeader, Tabs, Pill, Modal, Field, useToast } from '../../components/ui'
import { fmtDate } from '../../lib/format'

const blankQ = () => ({ text: '', o0: '', o1: '', o2: '', o3: '', answer: '0', explanation: '' })

function TestEditor({ initial, onClose, onSaved }) {
  const toast = useToast()
  const [t, setT] = useState(initial)
  const [err, setErr] = useState(null)
  const setQ = (i, k, v) => setT({ ...t, questions: t.questions.map((q, j) => (j === i ? { ...q, [k]: v } : q)) })
  const save = async () => {
    setErr(null)
    try {
      const body = { ...t, durationMinutes: Number(t.durationMinutes) }
      if (t.id) await api.put(`/api/admin/prep/tests/${t.id}`, body); else await api.post('/api/admin/prep/tests', body)
      toast('Test saved'); onSaved()
    } catch (x) { setErr(x) }
  }
  return (
    <Modal wide open onClose={onClose} title={t.id ? 'Edit mock test' : 'New mock test'}
      footer={<><button className="btn-ghost" onClick={onClose}>Cancel</button><button className="btn-primary" onClick={save}>Save</button></>}>
      <div className="space-y-4">
        <div className="grid gap-3 sm:grid-cols-3">
          <Field label="Title" className="sm:col-span-2"><input className="input" value={t.title} onChange={(e) => setT({ ...t, title: e.target.value })} /></Field>
          <Field label="Minutes"><input className="input" type="number" min="1" max="180" value={t.durationMinutes} onChange={(e) => setT({ ...t, durationMinutes: e.target.value })} /></Field>
          <Field label="Company (optional)"><input className="input" value={t.companyName || ''} onChange={(e) => setT({ ...t, companyName: e.target.value })} /></Field>
          <Field label="Instructions" className="sm:col-span-2"><input className="input" value={t.instructions || ''} onChange={(e) => setT({ ...t, instructions: e.target.value })} /></Field>
        </div>
        <label className="flex items-center gap-2 text-sm"><input type="checkbox" className="accent-indigo-600" checked={t.published} onChange={(e) => setT({ ...t, published: e.target.checked })} />Published (students can take it)</label>
        {t.questions.map((q, i) => (
          <div key={i} className="space-y-2 rounded-xl border border-line p-3">
            <div className="flex gap-2"><span className="num mt-2 text-sm font-semibold text-ink-faint">{i + 1}.</span>
              <textarea className="input" placeholder="Question" value={q.text} onChange={(e) => setQ(i, 'text', e.target.value)} />
              <button className="btn-ghost p-2 text-due" aria-label="Remove question" onClick={() => setT({ ...t, questions: t.questions.filter((_, j) => j !== i) })}><Trash2 className="h-4 w-4" /></button></div>
            <div className="grid gap-2 sm:grid-cols-2">{[0, 1, 2, 3].map((n) => (
              <label key={n} className="flex items-center gap-2"><input type="radio" className="accent-indigo-600" name={`ans-${i}`} checked={q.answer === String(n)} onChange={() => setQ(i, 'answer', String(n))} aria-label={`Option ${n + 1} is correct`} />
                <input className="input" placeholder={`Option ${String.fromCharCode(65 + n)}`} value={q[`o${n}`] || ''} onChange={(e) => setQ(i, `o${n}`, e.target.value)} /></label>
            ))}</div>
            <input className="input" placeholder="Explanation shown after submitting (optional)" value={q.explanation || ''} onChange={(e) => setQ(i, 'explanation', e.target.value)} />
          </div>
        ))}
        <button className="btn-outline" onClick={() => setT({ ...t, questions: [...t.questions, blankQ()] })}><Plus className="h-4 w-4" />Add question</button>
        <p className="text-xs text-ink-faint">Pick the correct option with the round button next to it.</p>
        <ErrorBox error={err} />
      </div>
    </Modal>
  )
}

function ReferralReview() {
  const toast = useToast()
  const { data, loading, error, reload } = useData(() => api.get('/api/admin/referrals'), [])
  if (loading) return <PageLoader />
  if (error) return <ErrorBox error={error} onRetry={reload} />
  const review = async (r, approve) => {
    const note = approve ? null : window.prompt('Why isn’t it approved? The alumnus sees this.')
    if (!approve && !note) return
    try { await api.post(`/api/admin/referrals/${r.id}/review`, { approve, note }); toast(approve ? 'Published' : 'Sent back'); reload() } catch (x) { toast(x.message, 'error') }
  }
  return (
    <div className="space-y-3">
      <p className="text-sm text-ink-soft">Openings posted by alumni. Check the company and role look genuine before publishing.</p>
      {data.map((r) => (
        <article key={r.id} className="card p-4 text-sm">
          <div className="flex flex-wrap items-start gap-2"><div className="flex-1"><div className="font-semibold">{r.role}, {r.companyName}{r.location ? ` (${r.location})` : ''}</div>
            <div className="text-xs text-ink-soft">By {r.alumnusName}, {r.alumnusDepartment} batch {r.alumnusBatch} · {fmtDate(r.createdAt)}{r.link ? ` · ${r.link}` : ''}</div></div>
            <Pill tone={{ PENDING: 'soon', APPROVED: 'open', REJECTED: 'due', CLOSED: 'grey' }[r.status]}>{{ PENDING: 'Waiting', APPROVED: 'Live', REJECTED: 'Sent back', CLOSED: 'Closed' }[r.status]}</Pill></div>
          <p className="mt-2 whitespace-pre-wrap text-ink-soft">{r.description}</p>
          {r.status === 'PENDING' && <div className="mt-3 flex gap-2"><button className="btn-primary py-1 text-xs" onClick={() => review(r, true)}>Publish</button><button className="btn-ghost py-1 text-xs" onClick={() => review(r, false)}>Send back</button></div>}
        </article>
      ))}
    </div>
  )
}

export default function AdminPrep() {
  const toast = useToast()
  const [params, setParams] = useSearchParams()
  const tab = params.get('tab') || 'experiences'
  const { data, loading, error, reload } = useData(() => api.get('/api/admin/prep'), [])
  const [addRes, setAddRes] = useState(false)
  const [res, setRes] = useState({ title: '', kind: 'PAPER', companyName: '', description: '', link: '', year: '' })
  const [file, setFile] = useState(null)
  const [editing, setEditing] = useState(null)
  const [reviewing, setReviewing] = useState(null)
  const [note, setNote] = useState('')
  const [err, setErr] = useState(null)
  if (loading) return <PageLoader />
  if (error) return <ErrorBox error={error} onRetry={reload} />
  const pending = data.experiences.filter((e) => e.status === 'PENDING')

  const saveRes = async (e) => {
    e.preventDefault(); setErr(null)
    const fd = new FormData(); Object.entries(res).forEach(([k, v]) => v && fd.append(k, v)); if (file) fd.append('file', file)
    try { await api.post('/api/admin/prep/resources', fd); toast('Added'); setAddRes(false); setFile(null); reload() } catch (x) { setErr(x) }
  }
  const editTest = async (t) => {
    if (!t) return setEditing({ title: '', companyName: '', instructions: '', durationMinutes: 30, published: false, questions: [blankQ()] })
    const full = await api.get(`/api/admin/prep/tests/${t.id}`)
    setEditing({ ...full.test, questions: full.questions })
  }
  const review = async (approve) => {
    try { await api.post(`/api/admin/prep/experiences/${reviewing.id}/review`, { approve, note }); toast(approve ? 'Published' : 'Sent back to the student'); setReviewing(null); reload() } catch (x) { toast(x.message, 'error') }
  }

  return (
    <div>
      <PageHeader title="Preparation hub" subtitle="Material, mock tests and interview experiences students see under Prep hub." />
      <Tabs value={tab} onChange={(t) => setParams({ tab: t })} tabs={[{ value: 'experiences', label: `Experiences to review (${pending.length})` }, { value: 'resources', label: 'Papers & notes' }, { value: 'tests', label: 'Mock tests' }, { value: 'coding', label: 'Coding problems' }, { value: 'coding-tests', label: 'Coding tests' }, { value: 'referrals', label: 'Alumni referrals' }]} />
      <div className="mt-5">
        {tab === 'referrals' && <ReferralReview />}
        {tab === 'coding' && <AdminCodingProblems />}
        {tab === 'coding-tests' && <AdminCodingTests />}
        {tab === 'experiences' && (
          <div className="card table-wrap"><table className="tbl">
            <thead><tr><th>Company</th><th>By</th><th>Submitted</th><th>Status</th><th /></tr></thead>
            <tbody>{data.experiences.map((e) => (
              <tr key={e.id}>
                <td><div className="font-semibold">{e.companyName}</div><div className="text-xs text-ink-soft">{e.role} · {e.year}</div></td>
                <td className="text-sm">{e.authorName}{e.anonymous && <span className="text-ink-faint"> (posts anonymously)</span>}</td>
                <td className="text-sm">{fmtDate(e.createdAt)}</td>
                <td><Pill tone={{ PENDING: 'soon', APPROVED: 'open', REJECTED: 'due' }[e.status]}>{{ PENDING: 'Waiting', APPROVED: 'Published', REJECTED: 'Sent back' }[e.status]}</Pill></td>
                <td className="text-right"><button className={e.status === 'PENDING' ? 'btn-primary py-1 text-sm' : 'btn-ghost py-1 text-sm'} onClick={() => { setReviewing(e); setNote('') }}>{e.status === 'PENDING' ? 'Review' : 'View'}</button></td>
              </tr>
            ))}</tbody>
          </table></div>
        )}
        {tab === 'resources' && (
          <div className="space-y-3">
            <button className="btn-primary" onClick={() => { setAddRes(true); setErr(null) }}><Plus className="h-4 w-4" />Add material</button>
            <div className="card table-wrap"><table className="tbl">
              <thead><tr><th>Title</th><th>Type</th><th>Company</th><th>Added</th><th /></tr></thead>
              <tbody>{data.resources.map((r) => (
                <tr key={r.id}><td className="font-semibold">{r.title}</td><td className="text-sm">{r.kind}{r.hasFile ? ' (file)' : ''}</td><td className="text-sm">{r.companyName || '—'}</td><td className="text-sm">{fmtDate(r.createdAt)}</td>
                  <td className="text-right"><button className="btn-ghost p-2 text-due" aria-label="Delete" onClick={async () => { if (window.confirm('Delete this material?')) { await api.del(`/api/admin/prep/resources/${r.id}`); reload() } }}><Trash2 className="h-4 w-4" /></button></td></tr>
              ))}</tbody>
            </table></div>
          </div>
        )}
        {tab === 'tests' && (
          <div className="space-y-3">
            <button className="btn-primary" onClick={() => editTest(null)}><Plus className="h-4 w-4" />New mock test</button>
            <div className="card table-wrap"><table className="tbl">
              <thead><tr><th>Test</th><th>Questions</th><th>Minutes</th><th>Status</th><th /></tr></thead>
              <tbody>{data.tests.map((t) => (
                <tr key={t.id}><td className="font-semibold">{t.title}</td><td className="num">{t.questionCount}</td><td className="num">{t.durationMinutes}</td>
                  <td><Pill tone={t.published ? 'open' : 'grey'}>{t.published ? 'Published' : 'Draft'}</Pill></td>
                  <td className="whitespace-nowrap text-right"><button className="btn-ghost p-2" aria-label="Edit" onClick={() => editTest(t)}><Pencil className="h-4 w-4" /></button>
                    <button className="btn-ghost p-2 text-due" aria-label="Delete" onClick={async () => { if (window.confirm('Delete this test and its attempts?')) { await api.del(`/api/admin/prep/tests/${t.id}`); reload() } }}><Trash2 className="h-4 w-4" /></button></td></tr>
              ))}</tbody>
            </table></div>
          </div>
        )}
      </div>
      {editing && <TestEditor initial={editing} onClose={() => setEditing(null)} onSaved={() => { setEditing(null); reload() }} />}
      <Modal open={addRes} onClose={() => setAddRes(false)} title="Add material">
        <form onSubmit={saveRes} className="space-y-3">
          <Field label="Title"><input className="input" value={res.title} onChange={(e) => setRes({ ...res, title: e.target.value })} required /></Field>
          <div className="grid grid-cols-2 gap-3">
            <Field label="Type"><select className="input" value={res.kind} onChange={(e) => setRes({ ...res, kind: e.target.value })}><option value="PAPER">Previous paper</option><option value="NOTES">Notes</option><option value="LINK">Link</option><option value="VIDEO">Video</option></select></Field>
            <Field label="Year"><input className="input" value={res.year} onChange={(e) => setRes({ ...res, year: e.target.value })} /></Field>
          </div>
          <Field label="Company (optional)"><input className="input" value={res.companyName} onChange={(e) => setRes({ ...res, companyName: e.target.value })} /></Field>
          <Field label="Description"><textarea className="input" value={res.description} onChange={(e) => setRes({ ...res, description: e.target.value })} /></Field>
          <Field label="Link (https://)"><input className="input" value={res.link} onChange={(e) => setRes({ ...res, link: e.target.value })} /></Field>
          <Field label="Or upload a file" hint="PDF, Word or image, up to 10 MB. Stored privately; only logged-in students can download."><input type="file" accept=".pdf,.doc,.docx,image/*" onChange={(e) => setFile(e.target.files[0])} /></Field>
          <ErrorBox error={err} />
          <button className="btn-primary w-full">Add</button>
        </form>
      </Modal>
      <Modal wide open={!!reviewing} onClose={() => setReviewing(null)} title={reviewing ? `${reviewing.companyName}: ${reviewing.role}` : ''}
        footer={reviewing?.status === 'PENDING' && <><button className="btn-ghost" onClick={() => review(false)} disabled={!note.trim()}>Send back</button><button className="btn-primary" onClick={() => review(true)}>Publish</button></>}>
        {reviewing && <div className="space-y-3 text-sm">
          <p className="text-ink-soft">By {reviewing.authorName}{reviewing.anonymous ? ' (will show as “A PCCOE senior”)' : ''} · {reviewing.difficulty.toLowerCase()} · {reviewing.outcome.replace('_', ' ').toLowerCase()}</p>
          {reviewing.rounds && <div><b>Rounds</b><p className="whitespace-pre-wrap">{reviewing.rounds}</p></div>}
          <div><b>Experience</b><p className="whitespace-pre-wrap">{reviewing.experience}</p></div>
          {reviewing.tips && <div><b>Tips</b><p className="whitespace-pre-wrap">{reviewing.tips}</p></div>}
          {reviewing.status === 'PENDING' && <Field label="Note to the student (needed to send back)" hint="Check it doesn’t reveal confidential test questions or name interviewers."><textarea className="input" value={note} onChange={(e) => setNote(e.target.value)} /></Field>}
        </div>}
      </Modal>
    </div>
  )
}
