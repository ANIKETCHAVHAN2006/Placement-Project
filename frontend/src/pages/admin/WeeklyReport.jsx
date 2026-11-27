import { useState } from 'react'
import { Plus, Pencil, Trash2, Send, Eye, Mail } from 'lucide-react'
import { api } from '../../lib/api'
import { useAuth } from '../../lib/auth'
import { useData, PageLoader, ErrorBox, PageHeader, Pill, Modal, Field, Empty, Spinner, useToast } from '../../components/ui'
import { DEPARTMENTS, fmtDateTime, fmtDate, shortDept } from '../../lib/format'

/** The report itself, shown in a sandboxed frame (it's the same HTML the email carries). */
export function ReportFrame({ html }) {
  return <iframe title="Weekly report" sandbox="" srcDoc={html} className="h-[75vh] w-full rounded-xl border border-line bg-white" />
}

/** Settings → Weekly HOD report: who gets it, a preview, send now, and what was sent. */
export default function WeeklyReport() {
  const toast = useToast()
  const { meta, user } = useAuth()
  const { data, loading, error, reload } = useData(() => api.get('/api/admin/weekly-report'), [])
  const [f, setF] = useState(null)
  const [err, setErr] = useState(null)
  const [preview, setPreview] = useState(null)
  const [busy, setBusy] = useState(null)
  if (loading && !data) return <PageLoader />
  if (error) return <ErrorBox error={error} onRetry={reload} />
  const domain = meta.emailDomains?.[0] || 'pccoepune.org'
  const set = (k) => (e) => setF({ ...f, [k]: e.target.type === 'checkbox' ? e.target.checked : e.target.value })
  const save = async (e) => {
    e.preventDefault(); setErr(null)
    try { f.id ? await api.put(`/api/admin/weekly-report/contacts/${f.id}`, f) : await api.post('/api/admin/weekly-report/contacts', f); toast('Saved'); setF(null); reload() } catch (x) { setErr(x) }
  }
  const remove = async (c) => { if (!window.confirm(`Stop sending the report to ${c.email}?`)) return; try { await api.del(`/api/admin/weekly-report/contacts/${c.id}`); reload() } catch (x) { toast(x.message, 'error') } }
  const send = async (c) => {
    setBusy(`send-${c.id}`)
    try { const l = await api.post(`/api/admin/weekly-report/contacts/${c.id}/send`); l.ok ? toast(`Sent to ${c.email}`) : toast(`Not sent: ${l.error}`, 'error'); reload() } catch (x) { toast(x.message, 'error') } finally { setBusy(null) }
  }
  const show = async (department, college) => {
    setBusy(`pv-${department}`)
    try { const r = await api.get(`/api/admin/weekly-report/preview?department=${encodeURIComponent(department)}${college ? `&college=${encodeURIComponent(college)}` : ''}`); setPreview({ department, html: r.html }) }
    catch (x) { toast(x.message, 'error') } finally { setBusy(null) }
  }
  const covered = new Set(data.contacts.filter((c) => c.active).map((c) => c.department))
  return (
    <div className="space-y-5">
      <PageHeader title="Weekly report for heads of department" subtitle="Every Monday at 8 am each contact gets last week’s report for their branch: placements, drives closing soon, students eligible but not registering, low training attendance, and what recruiters said students lacked." />
      <div className="flex flex-wrap items-center gap-2">
        <button className="btn-primary" onClick={() => setF({ department: '', college: '', name: '', email: '', active: true })}><Plus className="h-4 w-4" />Add contact</button>
        <span className="text-sm text-ink-soft">Only college addresses (@{domain}), because the report names students.</span>
      </div>
      {!data.contacts.length ? <Empty icon={Mail} title="Nobody gets the report yet">Add each head of department’s college email. Coordinators can also be added.</Empty> : (
        <div className="card table-wrap"><table className="tbl">
          <thead><tr><th>Branch</th><th>Name</th><th>Email</th><th /></tr></thead>
          <tbody>{data.contacts.map((c) => (
            <tr key={c.id} className={c.active ? '' : 'opacity-50'}>
              <td className="font-semibold">{c.department}{c.college && <div className="text-xs font-normal text-ink-soft">{c.college} only</div>}{!c.active && <Pill className="ml-1">Paused</Pill>}</td>
              <td>{c.name || '—'}</td><td className="text-sm">{c.email}</td>
              <td className="whitespace-nowrap text-right">
                <button className="mr-2 text-sm font-semibold text-indigo-600" disabled={!!busy} onClick={() => show(c.department, c.college)}>{busy === `pv-${c.department}` ? <Spinner /> : <Eye className="inline h-4 w-4" />} Preview</button>
                <button className="mr-2 text-sm font-semibold text-indigo-600" disabled={!!busy} onClick={() => send(c)}>{busy === `send-${c.id}` ? <Spinner /> : <Send className="inline h-4 w-4" />} Send now</button>
                <button className="p-1 text-ink-soft hover:text-indigo-600" aria-label={`Edit ${c.email}`} onClick={() => setF({ ...c, college: c.college || '', name: c.name || '' })}><Pencil className="h-4 w-4" /></button>
                <button className="p-1 text-ink-soft hover:text-due" aria-label={`Remove ${c.email}`} onClick={() => remove(c)}><Trash2 className="h-4 w-4" /></button>
              </td>
            </tr>
          ))}</tbody>
        </table></div>
      )}
      {DEPARTMENTS.some((d) => !covered.has(d)) && <p className="text-sm text-ink-soft">No report goes to: {DEPARTMENTS.filter((d) => !covered.has(d)).map(shortDept).join(', ')}. You can still <button className="font-semibold text-indigo-600" onClick={() => show(DEPARTMENTS.find((d) => !covered.has(d)))}>preview one</button>.</p>}

      <section>
        <h2 className="h-section mb-2">Sent</h2>
        {!data.log.length ? <p className="text-sm text-ink-soft">Nothing sent yet. The first reports go out next Monday at 8 am.</p> : (
          <div className="card table-wrap"><table className="tbl">
            <thead><tr><th>When</th><th>Week of</th><th>Branch</th><th>To</th><th>Result</th></tr></thead>
            <tbody>{data.log.map((l) => (
              <tr key={l.id}><td className="text-sm">{fmtDateTime(l.sentAt)}{l.manual && <div className="text-xs text-ink-soft">sent by hand</div>}</td><td className="text-sm">{fmtDate(l.weekStart)}</td>
                <td className="text-sm">{shortDept(l.department)}</td><td className="text-sm">{l.email}</td>
                <td>{l.ok ? <Pill tone="open">Sent</Pill> : <Pill tone="due" title={l.error}>Failed</Pill>}{!l.ok && <div className="text-xs text-due">{l.error}</div>}</td></tr>
            ))}</tbody>
          </table></div>
        )}
      </section>

      <Modal open={!!f} onClose={() => setF(null)} title={f?.id ? 'Edit contact' : 'Add contact'}>
        {f && <form onSubmit={save} className="grid gap-3 sm:grid-cols-2">
          <Field label="Branch" className="sm:col-span-2"><select className="input" value={f.department} onChange={set('department')} required><option value="">Choose…</option>{DEPARTMENTS.map((d) => <option key={d}>{d}</option>)}</select></Field>
          <Field label="Name"><input className="input" value={f.name} onChange={set('name')} placeholder="Dr. …" /></Field>
          <Field label="College email"><input className="input" type="email" value={f.email} onChange={set('email')} required placeholder={`hod.mech@${domain}`} /></Field>
          {!user.college && <Field label="College" hint="Leave as all to count every college’s students of this branch"><select className="input" value={f.college} onChange={set('college')}><option value="">All colleges</option>{(meta.colleges || []).map((c) => <option key={c}>{c}</option>)}</select></Field>}
          <label className="flex items-center gap-2 self-end text-sm"><input type="checkbox" className="accent-indigo-600" checked={f.active} onChange={set('active')} />Send every Monday</label>
          <div className="sm:col-span-2"><ErrorBox error={err} /><button className="btn-primary mt-1">Save</button></div>
        </form>}
      </Modal>
      <Modal wide open={!!preview} onClose={() => setPreview(null)} title={preview ? `This Monday’s report: ${preview.department}` : ''}>{preview && <ReportFrame html={preview.html} />}</Modal>
    </div>
  )
}
