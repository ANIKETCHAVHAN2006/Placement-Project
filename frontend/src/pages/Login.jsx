import { useEffect, useRef, useState } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import { MailCheck, ShieldCheck, ArrowLeft, Smartphone, KeyRound, Copy, Download } from 'lucide-react'
import QRCode from 'qrcode'
import { useAuth } from '../lib/auth'
import { ErrorBox, Field, useToast } from '../components/ui'
import GoogleButton from '../components/GoogleButton'
import { safeNext } from '../lib/next'
import { useT, LanguageSwitcher } from '../lib/i18n'

const homeOf = (u) => (u.role === 'ADMIN' ? '/admin' : u.role === 'COORDINATOR' ? '/coordinator' : u.role === 'RECRUITER' ? '/recruiter' : '/')
// After signing in, go back to the page that sent the user here (e.g. a scanned attendance QR), if it's on this site.
const home = (u) => safeNext(new URLSearchParams(window.location.search).get('next')) || homeOf(u)

function Card({ children, onBack }) {
  return (
    <div className="card p-6">
      {onBack && <button className="mb-3 inline-flex items-center gap-1 text-sm font-semibold text-ink-soft hover:text-ink" onClick={onBack}><ArrowLeft className="h-4 w-4" />Back</button>}
      {children}
    </div>
  )
}

function CodeInput({ value, onChange, inputRef, label = '6-digit code' }) {
  return (
    <Field label={label}>
      <input ref={inputRef} className="input num text-center text-xl tracking-[0.5em]" inputMode="numeric" autoComplete="one-time-code" maxLength={6}
        value={value} onChange={(e) => onChange(e.target.value.replace(/\D/g, ''))} required autoFocus />
    </Field>
  )
}

/* ---------------------------------------------------------------- students: college email */
function EmailStep({ step, onBack, onDone }) {
  const { sendEmailCode, verifyEmailCode, verifyEmailWithGoogle } = useAuth()
  const domains = step.allowedDomains || []
  const login = step.mode === 'LOGIN_CODE'
  const [email, setEmail] = useState(step.email || step.suggestedEmail || '')
  const [sentTo, setSentTo] = useState(login && step.codeSent ? step.maskedEmail : null)
  const [devCode, setDevCode] = useState(step.devCode || null)
  const [code, setCode] = useState('')
  const [err, setErr] = useState(step.sendError ? new Error(step.sendError) : null)
  const [busy, setBusy] = useState(false)
  const [wait, setWait] = useState(sentTo ? 60 : 0)
  const codeRef = useRef(null)

  useEffect(() => { if (wait <= 0) return; const t = setTimeout(() => setWait(wait - 1), 1000); return () => clearTimeout(t) }, [wait])
  useEffect(() => { if (sentTo) codeRef.current?.focus() }, [sentTo])

  const domainOk = !domains.length || domains.some((d) => email.trim().toLowerCase().endsWith('@' + d))
  const send = async (e) => {
    e?.preventDefault()
    if (!login && !domainOk) return setErr(new Error(`Use your college email ending in @${domains.join(' or @')}`))
    setBusy(true); setErr(null)
    try {
      const r = await sendEmailCode(step.verificationToken, email.trim())
      setSentTo(r.maskedEmail); setDevCode(r.devCode || null); setCode(''); setWait(60)
    } catch (x) { setErr(x) } finally { setBusy(false) }
  }
  const verify = async (e) => {
    e.preventDefault()
    setBusy(true); setErr(null)
    try { onDone(await verifyEmailCode(step.verificationToken, email.trim(), code.trim())) } catch (x) { setErr(x) } finally { setBusy(false) }
  }
  const viaGoogle = async (credential) => {
    setBusy(true); setErr(null)
    try { onDone(await verifyEmailWithGoogle(step.verificationToken, credential)) } catch (x) { setErr(x) } finally { setBusy(false) }
  }

  return (
    <Card onBack={onBack}>
      <div className="mb-1 text-indigo-600">{login ? <ShieldCheck className="h-6 w-6" /> : <MailCheck className="h-6 w-6" />}</div>
      <h1 className="font-display text-2xl font-bold">{login ? 'Enter your login code' : 'Verify your college email'}</h1>
      <p className="mt-1 text-sm text-ink-soft">
        {login ? <>We emailed a 6-digit code to <b className="text-ink">{step.maskedEmail}</b>.</>
          : <>Hi {step.name?.split(' ')[0]}. The portal is only for {domains.length ? <>@{domains.join(', @')}</> : 'college'} students, so confirm your college email. You only do this once.</>}
      </p>

      {!login && !sentTo && (
        <>
          {step.googleEnabled && (
            <div className="mt-5 space-y-3">
              <GoogleButton onCredential={viaGoogle} text="continue_with" />
              <div className="flex items-center gap-3 text-xs text-ink-faint"><span className="h-px flex-1 bg-line" />or get a code by email<span className="h-px flex-1 bg-line" /></div>
            </div>
          )}
          <form onSubmit={send} className="mt-4 space-y-4">
            <Field label="College email" hint={domains.length ? `Must end in @${domains.join(' or @')}` : undefined}>
              <input className="input" type="email" inputMode="email" autoComplete="email" value={email} onChange={(e) => setEmail(e.target.value)}
                placeholder={`firstname.lastname@${domains[0] || 'college.edu'}`} required />
            </Field>
            <ErrorBox error={err} />
            <button className="btn-primary w-full py-2.5" disabled={busy || !email}>{busy ? 'Sending…' : 'Send code'}</button>
          </form>
        </>
      )}

      {sentTo && (
        <form onSubmit={verify} className="mt-5 space-y-4">
          {!login && <p className="text-sm">Code sent to <b>{sentTo}</b>. It’s valid for 10 minutes; check spam if you don’t see it.</p>}
          {devCode && <p className="rounded-lg border border-dashed border-soon/50 bg-soon-bg px-3 py-2 text-[13px] text-soon">Development mode (no mail server configured): your code is <b className="num tracking-widest">{devCode}</b></p>}
          <CodeInput value={code} onChange={setCode} inputRef={codeRef} />
          <ErrorBox error={err} />
          <button className="btn-primary w-full py-2.5" disabled={busy || code.length !== 6}>{busy ? 'Checking…' : login ? 'Log in' : 'Verify and continue'}</button>
          <div className="flex justify-between text-sm">
            {!login ? <button type="button" className="font-semibold text-ink-soft hover:text-ink" onClick={() => { setSentTo(null); setErr(null) }}>Change email</button> : <span />}
            <button type="button" className="font-semibold text-indigo-600 disabled:text-ink-faint" disabled={wait > 0 || busy} onClick={send}>{wait > 0 ? `Resend in ${wait}s` : 'Resend code'}</button>
          </div>
        </form>
      )}
      {login && !sentTo && (
        <div className="mt-5 space-y-3"><ErrorBox error={err} /><button className="btn-primary w-full" onClick={send} disabled={busy}>Send code</button></div>
      )}
    </Card>
  )
}

/* ---------------------------------------------------------------- staff: authenticator code */
function MfaStep({ step, onBack, onDone }) {
  const { mfaVerify } = useAuth()
  const toast = useToast()
  const [useBackup, setUseBackup] = useState(false)
  const [code, setCode] = useState('')
  const [backup, setBackup] = useState('')
  const [err, setErr] = useState(null)
  const [busy, setBusy] = useState(false)
  const submit = async (e) => {
    e.preventDefault()
    setBusy(true); setErr(null)
    try {
      const r = await mfaVerify(step.mfaToken, useBackup ? null : code, useBackup ? backup : null)
      if (r.recoveryCodesLeft != null && r.recoveryCodesLeft <= 3) toast(`Only ${r.recoveryCodesLeft} backup codes left. Make new ones in Account security.`, 'error')
      onDone(r)
    } catch (x) { setErr(x); setCode('') } finally { setBusy(false) }
  }
  return (
    <Card onBack={onBack}>
      <Smartphone className="mb-1 h-6 w-6 text-indigo-600" />
      <h1 className="font-display text-2xl font-bold">Two-step login</h1>
      <p className="mt-1 text-sm text-ink-soft">{useBackup ? 'Enter one of your saved backup codes. Each code works once.' : 'Open your authenticator app and enter the 6-digit code for PlaceHub.'}</p>
      <form onSubmit={submit} className="mt-5 space-y-4">
        {useBackup
          ? <Field label="Backup code"><input className="input num text-center tracking-widest" value={backup} onChange={(e) => setBackup(e.target.value)} placeholder="abcd-2345" autoComplete="off" required autoFocus /></Field>
          : <CodeInput value={code} onChange={setCode} />}
        <ErrorBox error={err} />
        <button className="btn-primary w-full py-2.5" disabled={busy || (useBackup ? !backup : code.length !== 6)}>{busy ? 'Checking…' : 'Log in'}</button>
        <button type="button" className="w-full text-sm font-semibold text-indigo-600" onClick={() => { setUseBackup(!useBackup); setErr(null) }}>
          {useBackup ? 'Use the authenticator app instead' : 'Lost your phone? Use a backup code'}
        </button>
      </form>
    </Card>
  )
}

/* ---------------------------------------------------------------- shared: authenticator set-up */
export function AuthenticatorSetup({ secret, uri, onConfirm, busy, err }) {
  const [qr, setQr] = useState(null)
  const [code, setCode] = useState('')
  useEffect(() => { QRCode.toDataURL(uri, { margin: 1, width: 220, errorCorrectionLevel: 'M' }).then(setQr).catch(() => setQr(null)) }, [uri])
  return (
    <div className="space-y-4">
      <ol className="list-decimal space-y-1 pl-5 text-sm text-ink-soft">
        <li>Install Google Authenticator or Microsoft Authenticator on your phone.</li>
        <li>In the app, tap <b className="text-ink">+</b> and scan this QR code.</li>
        <li>Enter the 6-digit code the app shows.</li>
      </ol>
      <div className="flex flex-col items-center gap-2 rounded-xl border border-line p-3">
        {qr ? <img src={qr} alt="QR code for your authenticator app" className="h-[200px] w-[200px]" /> : <div className="h-[200px] w-[200px] animate-pulse rounded bg-paper" />}
        <details className="w-full text-center text-xs text-ink-soft">
          <summary className="cursor-pointer">Can’t scan? Enter this key instead</summary>
          <code className="mt-1 block break-all font-mono text-[13px] tracking-wider text-ink">{secret.match(/.{1,4}/g).join(' ')}</code>
        </details>
      </div>
      <form onSubmit={(e) => { e.preventDefault(); onConfirm(code) }} className="space-y-4">
        <CodeInput value={code} onChange={setCode} />
        <ErrorBox error={err} />
        <button className="btn-primary w-full py-2.5" disabled={busy || code.length !== 6}>{busy ? 'Checking…' : 'Turn on two-step login'}</button>
      </form>
    </div>
  )
}

export function BackupCodes({ codes, onContinue, continueLabel = 'I’ve saved them. Continue' }) {
  const toast = useToast()
  const text = `PlaceHub backup codes (each works once)\n\n${codes.join('\n')}\n`
  const download = () => {
    const a = document.createElement('a')
    a.href = URL.createObjectURL(new Blob([text], { type: 'text/plain' }))
    a.download = 'placehub-backup-codes.txt'
    a.click()
  }
  return (
    <div className="space-y-4">
      <p className="text-sm text-ink-soft">If you lose your phone, these codes are the only way into your account. Save them somewhere safe. They won’t be shown again.</p>
      <ul className="grid grid-cols-2 gap-2 rounded-xl bg-paper p-4 font-mono text-[15px]">{codes.map((c) => <li key={c} className="text-center">{c}</li>)}</ul>
      <div className="flex gap-2">
        <button className="btn-outline flex-1" onClick={() => navigator.clipboard.writeText(text).then(() => toast('Copied'))}><Copy className="h-4 w-4" />Copy</button>
        <button className="btn-outline flex-1" onClick={download}><Download className="h-4 w-4" />Download</button>
      </div>
      {onContinue && <button className="btn-primary w-full py-2.5" onClick={onContinue}>{continueLabel}</button>}
    </div>
  )
}

function MfaSetupStep({ step, onBack, onDone }) {
  const { mfaSetupConfirm, enter } = useAuth()
  const [busy, setBusy] = useState(false)
  const [err, setErr] = useState(null)
  const [result, setResult] = useState(null)
  const confirm = async (code) => {
    setBusy(true); setErr(null)
    try { setResult(await mfaSetupConfirm(step.mfaToken, code)) } catch (x) { setErr(x) } finally { setBusy(false) }
  }
  return (
    <Card onBack={result ? null : onBack}>
      <KeyRound className="mb-1 h-6 w-6 text-indigo-600" />
      <h1 className="font-display text-2xl font-bold">{result ? 'Save your backup codes' : 'Set up two-step login'}</h1>
      {!result && <p className="mt-1 mb-4 text-sm text-ink-soft">Placement cell accounts can see every student’s data, so each login needs a code from your phone as well as your password. This takes one minute.</p>}
      {result ? <div className="mt-3"><BackupCodes codes={result.recoveryCodes} onContinue={() => onDone(enter(result))} /></div>
        : <AuthenticatorSetup secret={step.secret} uri={step.otpauthUri} onConfirm={confirm} busy={busy} err={err} />}
    </Card>
  )
}

/* ---------------------------------------------------------------- page */
export default function Login() {
  const [params] = useSearchParams()
  const [mode, setMode] = useState(['staff', 'company'].includes(params.get('as')) ? params.get('as') : 'student')
  const [id, setId] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState(null)
  const [busy, setBusy] = useState(false)
  const [step, setStep] = useState(null)
  const { studentLogin, staffLogin, googleLogin, meta } = useAuth()
  const { t } = useT()
  const nav = useNavigate()

  const handle = (r) => {
    if (r.user) return nav(home(r.user))
    setStep(r); setPassword('')
  }
  const submit = async (e) => {
    e.preventDefault()
    setBusy(true); setError(null)
    try { handle(mode === 'student' ? await studentLogin(id.trim(), password) : await staffLogin(id.trim(), password)) }
    catch (err) { setError(err) } finally { setBusy(false) }
  }
  const withGoogle = async (credential) => {
    setBusy(true); setError(null)
    try { handle(await googleLogin(credential)) } catch (err) { setError(err) } finally { setBusy(false) }
  }
  const back = () => { setStep(null); setError(null) }
  const fill = (a, b) => { setId(a); setPassword(b) }
  const domain = meta.emailDomains?.[0] || 'pccoepune.org'

  let content
  if (step?.verificationRequired) content = <EmailStep step={step} onBack={back} onDone={(r) => nav(home(r.user))} />
  else if (step?.mfaRequired) content = <MfaStep step={step} onBack={back} onDone={(r) => nav(home(r.user))} />
  else if (step?.mfaSetupRequired) content = <MfaSetupStep step={step} onBack={back} onDone={(r) => nav(home(r.user))} />
  else content = (
    <div className="card p-6">
      <div className="mb-5 grid grid-cols-3 rounded-xl bg-paper p-1" role="tablist">
        {[['student', t('Student')], ['staff', t('Placement cell')], ['company', t('Company')]].map(([m, l]) => (
          <button key={m} type="button" role="tab" aria-selected={mode === m}
            onClick={() => { setMode(m); setError(null); setId(''); setPassword('') }}
            className={`rounded-lg py-2 text-sm font-semibold ${mode === m ? 'bg-white text-ink shadow-card' : 'text-ink-soft'}`}>{l}</button>
        ))}
      </div>
      <h1 className="font-display text-2xl font-bold">{mode === 'student' ? t('Log in to the placement portal') : mode === 'company' ? 'Recruiter login' : 'Placement cell login'}</h1>
      <p className="mt-1 text-sm text-ink-soft">
        {mode === 'student' ? t('Use your @{domain} Google account, or your ERP PRN and password. First time? Use the ERP login.', { domain })
          : mode === 'company' ? <>For approved company HR accounts. New here? <Link to="/recruit/signup" className="font-semibold text-indigo-600">Create a company account</Link>.</>
          : `For placement officers and department coordinators.${meta.demo ? '' : ' A code from your authenticator app is also required.'}`}
      </p>
      {meta.googleClientId && mode !== 'company' && (
        <div className="mt-5 space-y-3">
          <GoogleButton onCredential={withGoogle} />
          <div className="flex items-center gap-3 text-xs text-ink-faint"><span className="h-px flex-1 bg-line" />{mode === 'student' ? t('or with your ERP login') : 'or with username and password'}<span className="h-px flex-1 bg-line" /></div>
        </div>
      )}
      <form onSubmit={submit} className="mt-5 space-y-4">
        <Field label={mode === 'student' ? t('Student ID / PRN / ERP ID') : mode === 'company' ? 'Work email' : 'Username'}>
          <input className="input" value={id} onChange={(e) => setId(e.target.value)} autoComplete="username" required autoFocus={!meta.googleClientId} />
        </Field>
        <Field label={t('Password')}>
          <input className="input" type="password" value={password} onChange={(e) => setPassword(e.target.value)} autoComplete="current-password" required />
        </Field>
        <ErrorBox error={error} />
        <button className="btn-primary w-full py-2.5" disabled={busy}>{t(busy ? 'Logging in…' : 'Log in')}</button>
      </form>
    </div>
  )

  return (
    <div className="flex min-h-screen items-center justify-center bg-paper px-4 py-10">
      <div className="w-full max-w-[420px]">
        <Link to="/" className="mb-6 flex items-center gap-2.5">
          <img src="/favicon.svg" alt="" className="h-9 w-9" />
          <span className="font-display text-xl font-bold">PlaceHub</span>
          <img src="/college-logo.png" alt="PCCOE logo" className="ml-auto h-10 w-10 object-contain" />
        </Link>
        {!step && <LanguageSwitcher className="mb-3 bg-white" />}
        {content}
        {!step && (meta.demo || import.meta.env.DEV) && (
          <div className="mt-4 rounded-xl border border-dashed border-line px-4 py-3 text-[13px] text-ink-soft">
            <div className="font-semibold text-ink">Demo accounts</div>
            {mode === 'student' ? (
              <div className="mt-1 space-y-0.5">
                <button className="underline-offset-2 hover:underline" onClick={() => fill('23ME1001', 'student123')}>23ME1001 / student123 (email already verified)</button><br />
                <button className="underline-offset-2 hover:underline" onClick={() => fill('23CE1001', 'student123')}>23CE1001 / student123 (shows email verification)</button>
              </div>
            ) : mode === 'company' ? (
              <div className="mt-1 space-y-0.5">
                <button className="underline-offset-2 hover:underline" onClick={() => fill('hr@cloudpeak.example.com', 'recruit1234')}>hr@cloudpeak.example.com / recruit1234 (CloudPeak HR)</button>
                {!meta.demo && <p className="pt-1 text-ink-faint">First login asks you to set up an authenticator app.</p>}
              </div>
            ) : (
              <div className="mt-1 space-y-0.5">
                <button className="underline-offset-2 hover:underline" onClick={() => fill('admin', 'admin123')}>admin / admin123 (placement cell)</button><br />
                <button className="underline-offset-2 hover:underline" onClick={() => fill('coord.mech', 'coord123')}>coord.mech / coord123 (Mechanical coordinator)</button>
                {!meta.demo && <p className="pt-1 text-ink-faint">First login asks you to set up an authenticator app.</p>}
              </div>
            )}
          </div>
        )}
      </div>
    </div>
  )
}
