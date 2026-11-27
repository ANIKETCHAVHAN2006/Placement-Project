import { useState } from 'react'
import { Plus } from 'lucide-react'
import { api } from '../../lib/api'
import { useAuth } from '../../lib/auth'
import { useData, PageLoader, ErrorBox, Pill, Modal, Field, useToast } from '../../components/ui'
import { fmtDateTime } from '../../lib/format'

export default function StaffAccounts() {
  const toast = useToast()
  const { meta } = useAuth()
  const { data, loading, error, reload } = useData(() => api.get('/api/admin/staff'), [])
  const [open, setOpen] = useState(false)
  const [f, setF] = useState({ username: '', displayName: '', email: '', role: 'COORDINATOR', department: '', college: '', password: '' })
  const [err, setErr] = useState(null)
  if (loading) return <PageLoader />
  if (error) return <ErrorBox error={error} onRetry={reload} />
  const set = (k) => (e) => setF({ ...f, [k]: e.target.value })
  const create = async (e) => {
    e.preventDefault(); setErr(null)
    try { await api.post('/api/admin/staff', f); toast('Account created. They set up two-step login at first login.'); setOpen(false); reload() } catch (x) { setErr(x) }
  }
  const act = async (url, body, msg) => { try { await api.post(url, body); toast(msg); reload() } catch (x) { toast(x.message, 'error') } }
  return (
    <div className="space-y-3">
      <div className="flex flex-wrap items-center gap-2"><p className="flex-1 text-sm text-ink-soft">Placement officers and coordinators. Give an account a college to limit it to that college’s students.</p>
        <button className="btn-primary" onClick={() => setOpen(true)}><Plus className="h-4 w-4" />Add account</button></div>
      <div className="card table-wrap"><table className="tbl">
        <thead><tr><th>Account</th><th>Role</th><th>College</th><th>Two-step</th><th>Last login</th><th /></tr></thead>
        <tbody>{data.map((u) => (
          <tr key={u.id} className={u.active ? '' : 'opacity-60'}>
            <td><div className="font-semibold">{u.displayName}</div><div className="text-xs text-ink-faint">{u.username}{u.email ? ` · ${u.email}` : ''}</div></td>
            <td className="text-sm">{u.role === 'ADMIN' ? 'Placement officer' : `Coordinator, ${u.department}`}</td>
            <td className="text-sm">{u.college || <span className="text-ink-faint">All colleges</span>}</td>
            <td><Pill tone={u.mfaEnabled ? 'open' : 'soon'}>{u.mfaEnabled ? 'On' : 'Not set up'}</Pill></td>
            <td className="text-sm">{u.lastLoginAt ? fmtDateTime(u.lastLoginAt) : '—'}</td>
            <td className="whitespace-nowrap text-right">
              {u.mfaEnabled && <button className="btn-ghost py-1 text-xs" onClick={() => window.confirm(`Reset two-step login for ${u.username}? They will set it up again at next login.`) && act(`/api/admin/staff/${u.id}/reset-mfa`, {}, 'Two-step login reset')}>Reset 2FA</button>}
              <button className={`btn-ghost py-1 text-xs ${u.active ? 'text-due' : ''}`} onClick={() => act(`/api/admin/staff/${u.id}/active`, { active: !u.active }, u.active ? 'Disabled' : 'Enabled')}>{u.active ? 'Disable' : 'Enable'}</button>
            </td>
          </tr>
        ))}</tbody>
      </table></div>
      <Modal open={open} onClose={() => setOpen(false)} title="Add staff account">
        <form onSubmit={create} className="grid gap-3 sm:grid-cols-2">
          <Field label="Username"><input className="input" value={f.username} onChange={set('username')} required /></Field>
          <Field label="Name"><input className="input" value={f.displayName} onChange={set('displayName')} /></Field>
          <Field label="College email (for Google sign-in)" className="sm:col-span-2"><input className="input" type="email" value={f.email} onChange={set('email')} /></Field>
          <Field label="Role"><select className="input" value={f.role} onChange={set('role')}><option value="COORDINATOR">Department coordinator</option><option value="ADMIN">Placement officer</option></select></Field>
          <Field label="College"><select className="input" value={f.college} onChange={set('college')}><option value="">All colleges</option>{meta.colleges.map((c) => <option key={c}>{c}</option>)}</select></Field>
          {f.role === 'COORDINATOR' && <Field label="Department" className="sm:col-span-2"><select className="input" value={f.department} onChange={set('department')} required><option value="">Choose…</option>{meta.departments.map((d) => <option key={d}>{d}</option>)}</select></Field>}
          <Field label="Temporary password" hint="10+ characters with letters and numbers. Ask them to change it." className="sm:col-span-2"><input className="input" value={f.password} onChange={set('password')} required minLength={10} /></Field>
          <div className="sm:col-span-2"><ErrorBox error={err} /><button className="btn-primary w-full">Create</button></div>
        </form>
      </Modal>
    </div>
  )
}
