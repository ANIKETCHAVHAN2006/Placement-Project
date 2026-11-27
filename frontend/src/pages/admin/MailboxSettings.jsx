import { useEffect, useState } from 'react'
import { Plug, RefreshCw, CheckCircle2, AlertCircle, Unplug } from 'lucide-react'
import { api } from '../../lib/api'
import { PageLoader, ErrorBox, Field, useToast, Pill } from '../../components/ui'
import { fmtDateTime } from '../../lib/format'

/** Connect the college / placement mailbox over IMAP. Mail is read-only: never marked read, moved or deleted. */
export default function MailboxSettings() {
  const toast = useToast()
  const [m, setM] = useState(null)
  const [password, setPassword] = useState('')
  const [err, setErr] = useState(null)
  const [busy, setBusy] = useState('')
  useEffect(() => { api.get('/api/admin/mailbox').then(setM).catch(setErr) }, [])
  if (!m) return err ? <ErrorBox error={err} /> : <PageLoader />
  const set = (k) => (e) => setM({ ...m, [k]: e.target.type === 'checkbox' ? e.target.checked : e.target.value })

  const save = async (enabled = m.enabled) => {
    setBusy('save'); setErr(null)
    try {
      const r = await api.put('/api/admin/mailbox', { ...m, enabled, port: Number(m.port), intervalMinutes: Number(m.intervalMinutes), password: password || null })
      setM(r); setPassword(''); toast(enabled ? 'Saved. The inbox is checked automatically.' : 'Saved'); return r
    } catch (x) { setErr(x); return null } finally { setBusy('') }
  }
  const test = async () => {
    if (!(await save())) return
    setBusy('test')
    try { const r = await api.post('/api/admin/mailbox/test'); toast(r.message) } catch (x) { setErr(x) } finally { setBusy('') }
  }
  const sync = async () => {
    setBusy('sync'); setErr(null)
    try {
      const r = await api.post('/api/admin/mailbox/sync')
      if (r.error) setErr(new Error(r.error)); else toast(`${r.scanned} emails checked, ${r.imported} placement emails added for review`)
      setM(await api.get('/api/admin/mailbox'))
    } catch (x) { setErr(x) } finally { setBusy('') }
  }
  const disconnect = async () => {
    if (!window.confirm('Disconnect the inbox and delete the stored app password?')) return
    setM(await api.post('/api/admin/mailbox/disconnect')); toast('Inbox disconnected')
  }

  return (
    <div className="grid max-w-5xl gap-6 lg:grid-cols-[1fr_320px]">
      <div className="card space-y-4 p-5">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <h2 className="h-section">College inbox</h2>
          {m.enabled ? <Pill tone="open"><CheckCircle2 className="h-3 w-3" />Checking every {m.intervalMinutes} min</Pill> : <Pill tone="grey">Not syncing</Pill>}
        </div>
        <div className="grid gap-3 sm:grid-cols-2">
          <Field label="Email address" className="sm:col-span-2"><input className="input" type="email" value={m.username} onChange={set('username')} placeholder="placement.cell@pccoepune.org" /></Field>
          <Field label="App password" className="sm:col-span-2" hint={m.passwordSet ? 'Saved (encrypted). Leave empty to keep it.' : 'A 16-character app password, not your normal password. See the steps on the right.'}>
            <input className="input" type="password" value={password} onChange={(e) => setPassword(e.target.value)} autoComplete="new-password" placeholder={m.passwordSet ? '••••••••••••••••' : 'xxxx xxxx xxxx xxxx'} />
          </Field>
          <Field label="IMAP server"><input className="input" value={m.host} onChange={set('host')} /></Field>
          <div className="grid grid-cols-2 gap-3">
            <Field label="Port"><input className="input" type="number" value={m.port} onChange={set('port')} /></Field>
            <label className="flex items-center gap-2 self-end pb-2 text-sm"><input type="checkbox" className="accent-indigo-600" checked={m.ssl} onChange={set('ssl')} />SSL</label>
          </div>
          <Field label="Folder or label" hint="INBOX, or a Gmail label such as Placements"><input className="input" value={m.folder} onChange={set('folder')} /></Field>
          <Field label="Check every (minutes)"><input className="input" type="number" min="2" value={m.intervalMinutes} onChange={set('intervalMinutes')} /></Field>
          <Field label="Only from these senders" className="sm:col-span-2" hint="Addresses or domains, comma separated. Empty = any sender. Example: s.rawandale@gmail.com, pccoepune.org">
            <input className="input" value={m.allowedSenders} onChange={set('allowedSenders')} />
          </Field>
          <Field label="Start from emails received on"><input className="input" type="date" value={m.onlySince} onChange={set('onlySince')} /></Field>
          <label className="flex items-center gap-2 self-end pb-2 text-sm"><input type="checkbox" className="accent-indigo-600" checked={m.keywordFilter} onChange={set('keywordFilter')} />Skip emails that don’t look placement-related</label>
        </div>
        <ErrorBox error={err} />
        <div className="flex flex-wrap gap-2">
          <button className="btn-outline" onClick={test} disabled={!!busy}><Plug className="h-4 w-4" />{busy === 'test' ? 'Connecting…' : 'Test connection'}</button>
          {m.enabled
            ? <button className="btn-outline" onClick={() => save(false)} disabled={!!busy}>Pause sync</button>
            : <button className="btn-primary" onClick={() => save(true)} disabled={!!busy}>Save and start syncing</button>}
          {m.enabled && <button className="btn-primary" onClick={() => save(true)} disabled={!!busy}>Save</button>}
          <button className="btn-outline" onClick={sync} disabled={!!busy || !m.passwordSet}><RefreshCw className={`h-4 w-4 ${busy === 'sync' ? 'animate-spin' : ''}`} />Check now</button>
          {m.passwordSet && <button className="btn-danger" onClick={disconnect} disabled={!!busy}><Unplug className="h-4 w-4" />Disconnect</button>}
        </div>
        <div className="rounded-xl bg-paper px-4 py-3 text-sm">
          <div className="text-ink-soft">Last check: <span className="num text-ink">{m.lastRunAt ? fmtDateTime(m.lastRunAt) : 'never'}</span></div>
          {m.lastResult && <div className="text-ink-soft">{m.lastResult}</div>}
          {m.lastError && <div className="mt-1 flex items-start gap-1.5 text-due"><AlertCircle className="mt-0.5 h-4 w-4 shrink-0" />{m.lastError}</div>}
        </div>
      </div>

      <aside className="card space-y-3 self-start p-5 text-sm text-ink-soft">
        <h3 className="font-display text-base font-semibold text-ink">Connecting a @pccoepune.org (Google) account</h3>
        <ol className="list-decimal space-y-1.5 pl-5">
          <li>Sign in to the account at myaccount.google.com and turn on <b className="text-ink">2-Step Verification</b>.</li>
          <li>Open <b className="text-ink">App passwords</b>, create one named “Placement portal” and copy the 16 characters.</li>
          <li>Paste it here with the email address. Server <code>imap.gmail.com</code>, port 993, SSL on.</li>
          <li>Optional: in Gmail, make a filter that labels placement-cell mail “Placements” and enter that label as the folder.</li>
        </ol>
        <p>If App passwords is missing, the college’s Google Workspace admin has turned it off. Ask them to allow IMAP and app passwords, or auto-forward placement emails to a Gmail account and connect that instead.</p>
        <p>The portal only reads. It never marks emails as read, moves or deletes them, and each email is imported once. Everything still waits in Email Import for your review.</p>
      </aside>
    </div>
  )
}
