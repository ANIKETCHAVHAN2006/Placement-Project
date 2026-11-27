import { useState } from 'react'
import { Monitor, Smartphone, ShieldCheck, ShieldAlert, KeyRound, LogOut } from 'lucide-react'
import { api } from '../lib/api'
import { useAuth } from '../lib/auth'
import { ErrorBox, Field, PageHeader, PageLoader, Pill, useData, useToast } from '../components/ui'
import GoogleButton from '../components/GoogleButton'
import { AuthenticatorSetup, BackupCodes } from './Login'

const when = (d) => (d ? new Date(d).toLocaleString('en-IN', { dateStyle: 'medium', timeStyle: 'short' }) : '')
const METHOD = { PASSWORD: 'Password', ERP: 'ERP login', GOOGLE: 'Google', EMAIL_CODE: 'Email code', EMAIL: 'Email code', TOTP: 'Authenticator app', BACKUP_CODE: 'Backup code', MFA_SETUP: 'Authenticator app' }
const method = (m = '') => m.split('+').map((p) => METHOD[p] || p.replace(/_/g, ' ').toLowerCase()).join(' + ')
function device(ua = '') {
  const b = /Edg\//.test(ua) ? 'Edge' : /Chrome\//.test(ua) ? 'Chrome' : /Firefox\//.test(ua) ? 'Firefox' : /Safari\//.test(ua) ? 'Safari' : 'Browser'
  const os = /Android/.test(ua) ? 'Android' : /iPhone|iPad/.test(ua) ? 'iOS' : /Windows/.test(ua) ? 'Windows' : /Mac OS/.test(ua) ? 'macOS' : /Linux/.test(ua) ? 'Linux' : ''
  return { label: os ? `${b} on ${os}` : b, mobile: /Android|iPhone|iPad|Mobile/.test(ua) }
}

function Section({ icon: Icon, title, children, aside }) {
  return (
    <section className="card p-5">
      <div className="mb-4 flex items-start gap-3">
        <Icon className="mt-0.5 h-5 w-5 text-indigo-600" />
        <h2 className="flex-1 font-display text-lg font-bold">{title}</h2>
        {aside}
      </div>
      {children}
    </section>
  )
}

function Sessions() {
  const toast = useToast()
  const { data, loading, error, reload } = useData(() => api.get('/api/auth/sessions'), [])
  if (loading) return <PageLoader />
  if (error) return <ErrorBox error={error} onRetry={reload} />
  const others = data.filter((s) => !s.current).length
  const revoke = async (id) => { await api.del(`/api/auth/sessions/${id}`); toast('Logged out of that device'); reload() }
  const revokeOthers = async () => { const r = await api.post('/api/auth/sessions/revoke-others'); toast(`Logged out of ${r.revoked} other device${r.revoked === 1 ? '' : 's'}`); reload() }
  return (
    <Section icon={Monitor} title="Where you’re logged in"
      aside={others > 0 && <button className="btn-outline text-sm" onClick={revokeOthers}><LogOut className="h-4 w-4" />Log out everywhere else</button>}>
      <ul className="divide-y divide-line">
        {data.map((s) => {
          const d = device(s.userAgent)
          const Icon = d.mobile ? Smartphone : Monitor
          return (
            <li key={s.id} className="flex items-center gap-3 py-3">
              <Icon className="h-5 w-5 shrink-0 text-ink-faint" />
              <div className="min-w-0 flex-1 text-sm">
                <div className="font-semibold">{d.label} {s.current && <Pill tone="open" className="ml-1">This device</Pill>}</div>
                <div className="text-ink-soft">{method(s.method)} · IP {s.ip} · signed in {when(s.createdAt)} · last active {when(s.lastSeenAt)}</div>
              </div>
              {!s.current && <button className="btn-ghost text-sm" onClick={() => revoke(s.id)}>Log out</button>}
            </li>
          )
        })}
      </ul>
      <p className="mt-2 text-xs text-ink-faint">Don’t recognise a device? Log it out and change your password.</p>
    </Section>
  )
}

function TwoStep({ info, reload }) {
  const toast = useToast()
  const [setup, setSetup] = useState(null)
  const [codes, setCodes] = useState(null)
  const [regen, setRegen] = useState(false)
  const [code, setCode] = useState('')
  const [busy, setBusy] = useState(false)
  const [err, setErr] = useState(null)

  const start = async () => { setErr(null); try { setSetup(await api.post('/api/auth/mfa/setup')) } catch (x) { setErr(x) } }
  const confirm = async (c) => {
    setBusy(true); setErr(null)
    try { const r = await api.post('/api/auth/mfa/setup/confirm', { code: c }); setSetup(null); setCodes(r.recoveryCodes); toast('Two-step login is on') }
    catch (x) { setErr(x) } finally { setBusy(false) }
  }
  const newCodes = async (e) => {
    e.preventDefault(); setBusy(true); setErr(null)
    try { const r = await api.post('/api/auth/mfa/recovery-codes', { code }); setCodes(r.recoveryCodes); setRegen(false); setCode('') }
    catch (x) { setErr(x) } finally { setBusy(false) }
  }

  return (
    <Section icon={info.mfaEnabled ? ShieldCheck : ShieldAlert} title="Two-step login"
      aside={info.mfaEnabled ? <Pill tone="open">On</Pill> : <Pill tone="soon">Off</Pill>}>
      {codes ? <BackupCodes codes={codes} continueLabel="Done" onContinue={() => { setCodes(null); reload() }} />
        : setup ? <AuthenticatorSetup secret={setup.secret} uri={setup.otpauthUri} onConfirm={confirm} busy={busy} err={err} />
        : info.mfaEnabled ? (
          <div className="space-y-3 text-sm">
            <p className="text-ink-soft">Each login needs a code from your authenticator app. Turned on {when(info.mfaEnabledAt)}.</p>
            <p><b className={info.recoveryCodesLeft <= 3 ? 'text-due' : ''}>{info.recoveryCodesLeft}</b> unused backup codes left.</p>
            {regen ? (
              <form onSubmit={newCodes} className="max-w-xs space-y-3">
                <Field label="Code from your authenticator app" hint="Your old backup codes stop working.">
                  <input className="input num tracking-[0.4em]" inputMode="numeric" maxLength={6} value={code} onChange={(e) => setCode(e.target.value.replace(/\D/g, ''))} autoFocus />
                </Field>
                <ErrorBox error={err} />
                <div className="flex gap-2"><button className="btn-primary" disabled={busy || code.length !== 6}>Make new codes</button><button type="button" className="btn-ghost" onClick={() => setRegen(false)}>Cancel</button></div>
              </form>
            ) : <button className="btn-outline" onClick={() => setRegen(true)}><KeyRound className="h-4 w-4" />Make new backup codes</button>}
          </div>
        ) : (
          <div className="space-y-3 text-sm">
            <p className="text-ink-soft">Protect your account with a code from your phone at each login.</p>
            <ErrorBox error={err} />
            <button className="btn-primary" onClick={start}>Set up two-step login</button>
          </div>
        )}
    </Section>
  )
}

function GoogleLink({ info, reload }) {
  const toast = useToast()
  const [err, setErr] = useState(null)
  const link = async (credential) => {
    setErr(null)
    try { await api.post('/api/auth/google/link', { credential }); toast('Google account linked'); reload() } catch (x) { setErr(x) }
  }
  return (
    <Section icon={ShieldCheck} title="Sign in with Google" aside={info.googleLinked ? <Pill tone="open">Linked</Pill> : null}>
      {info.googleLinked
        ? <p className="text-sm text-ink-soft">You can log in with your college Google account{info.googleEmail ? <> (<b className="text-ink">{info.googleEmail}</b>)</> : null}.{info.staff && ' You’ll still be asked for your authenticator code.'}</p>
        : (
          <div className="space-y-3 text-sm">
            <p className="text-ink-soft">Link your @{info.allowedDomains?.join(', @')} Google account to log in with one click. Personal Gmail accounts are not accepted.</p>
            <div className="max-w-xs"><GoogleButton onCredential={link} text="continue_with" /></div>
            <ErrorBox error={err} />
          </div>
        )}
    </Section>
  )
}

function Password() {
  const toast = useToast()
  const [p, setP] = useState({ currentPassword: '', newPassword: '', confirm: '' })
  const [err, setErr] = useState(null)
  const submit = async (e) => {
    e.preventDefault(); setErr(null)
    if (p.newPassword !== p.confirm) return setErr(new Error('The new passwords don’t match'))
    try {
      const r = await api.post('/api/auth/change-password', { currentPassword: p.currentPassword, newPassword: p.newPassword })
      toast(r.otherSessionsEnded ? `Password changed. Logged out of ${r.otherSessionsEnded} other device(s).` : 'Password changed')
      setP({ currentPassword: '', newPassword: '', confirm: '' })
    } catch (x) { setErr(x) }
  }
  return (
    <Section icon={KeyRound} title="Password">
      <form onSubmit={submit} className="max-w-sm space-y-4">
        <Field label="Current password"><input className="input" type="password" autoComplete="current-password" value={p.currentPassword} onChange={(e) => setP({ ...p, currentPassword: e.target.value })} required /></Field>
        <Field label="New password" hint="At least 10 characters, with letters and numbers"><input className="input" type="password" autoComplete="new-password" value={p.newPassword} onChange={(e) => setP({ ...p, newPassword: e.target.value })} required minLength={10} /></Field>
        <Field label="Confirm new password"><input className="input" type="password" autoComplete="new-password" value={p.confirm} onChange={(e) => setP({ ...p, confirm: e.target.value })} required /></Field>
        <ErrorBox error={err} />
        <button className="btn-primary">Change password</button>
      </form>
    </Section>
  )
}

export default function Security() {
  const { user } = useAuth()
  const { data, loading, error, reload } = useData(() => api.get('/api/auth/security'), [])
  return (
    <div className="space-y-5">
      <PageHeader title="Account security" subtitle="Devices you’re logged in on, two-step login and how you sign in." />
      {loading ? <PageLoader /> : error ? <ErrorBox error={error} onRetry={reload} /> : (
        <>
          <Sessions />
          {data.staff && <TwoStep info={data} reload={reload} />}
          {data.googleEnabled && <GoogleLink info={data} reload={reload} />}
          {user.role !== 'STUDENT'
            ? <Password />
            : <p className="text-sm text-ink-soft">Your password is your college ERP password. Change it in the ERP.</p>}
        </>
      )}
    </div>
  )
}
