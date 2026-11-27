import { useCallback, useEffect, useRef, useState, useSyncExternalStore } from 'react'
import jsQR from 'jsqr'
import { Camera, CameraOff, CheckCircle2, AlertTriangle, XCircle, Wifi, WifiOff, CloudUpload, Download, Trash2, RefreshCw } from 'lucide-react'
import { api } from '../lib/api'
import { useAuth } from '../lib/auth'
import { PageLoader, ErrorBox, PageHeader, Field, Pill, Spinner } from '../components/ui'
import { fmtTime, fmtShort } from '../lib/format'
import * as off from '../lib/checkinOffline'

function Result({ r, error }) {
  if (error) return (
    <div className="flex gap-3 rounded-xl2 border border-due/30 bg-due-bg p-4 text-due" role="alert"><XCircle className="h-8 w-8 shrink-0" />
      <div><div className="font-display text-lg font-bold">Not checked in</div><div className="text-sm">{error.message}</div></div></div>
  )
  if (!r) return null
  const warn = r.alreadyCheckedIn || r.rejected
  return (
    <div className={`flex gap-3 rounded-xl2 border p-4 ${warn ? 'border-soon/40 bg-soon-bg text-soon' : 'border-open/30 bg-open-bg text-open'}`} role="status">
      {warn ? <AlertTriangle className="h-8 w-8 shrink-0" /> : <CheckCircle2 className="h-8 w-8 shrink-0" />}
      <div className="text-ink">
        <div className={`font-display text-lg font-bold ${warn ? 'text-soon' : 'text-open'}`}>{r.alreadyCheckedIn ? `Already checked in at ${fmtTime(r.checkedInAt)}` : r.rejected ? 'Checked in, but not in this round' : 'Checked in'}</div>
        <div className="text-xl font-bold">{r.student.name}</div>
        <div className="num text-sm text-ink-soft">{r.student.prn} · {r.student.department}</div>
        <div className="mt-1 text-sm">{r.drive.company}, {r.drive.role}{r.status ? ` · status ${r.status.replace(/_/g, ' ').toLowerCase()}` : ''}</div>
        {r.slot && <div className="text-sm">Slot {fmtShort(r.slot.startsAt)} {fmtTime(r.slot.startsAt)}{r.slot.venue ? `, ${r.slot.venue}` : ''}</div>}
        {r.offline && !r.alreadyCheckedIn && <div className="mt-1 inline-flex items-center gap-1 text-xs font-semibold text-indigo-700"><CloudUpload className="h-3.5 w-3.5" />Saved on this phone. It will upload when the internet is back.</div>}
      </div>
    </div>
  )
}

const useOnline = () => {
  const [on, setOn] = useState(navigator.onLine)
  useEffect(() => {
    const up = () => setOn(true), down = () => setOn(false)
    window.addEventListener('online', up); window.addEventListener('offline', down)
    return () => { window.removeEventListener('online', up); window.removeEventListener('offline', down) }
  }, [])
  return on
}

let snap = off.state()
const store = { sub: (fn) => off.subscribe(() => { snap = off.state(); fn() }), get: () => snap }

/** Drive check-in. Works without internet for drives whose student list was downloaded to this phone. */
export default function CheckIn({ offlineOnly = false }) {
  const { user } = useAuth() || {}
  const online = useOnline()
  const local = useSyncExternalStore(store.sub, store.get)
  const [drives, setDrives] = useState(null)
  const [reachable, setReachable] = useState(!offlineOnly)
  const [loadErr, setLoadErr] = useState(null)
  const [driveId, setDriveId] = useState('')
  const [prn, setPrn] = useState('')
  const [result, setResult] = useState(null)
  const [err, setErr] = useState(null)
  const [scanning, setScanning] = useState(false)
  const [camErr, setCamErr] = useState(null)
  const [syncMsg, setSyncMsg] = useState(null)
  const [busy, setBusy] = useState(null)
  const video = useRef(null)
  const canvas = useRef(null)
  const last = useRef({ text: '', at: 0 })

  useEffect(() => { if (user?.username) off.claim(user.username) }, [user?.username])

  const loadDrives = useCallback(async () => {
    if (offlineOnly) return
    try { setDrives(await api.get('/api/driveday/drives')); setReachable(true); setLoadErr(null) }
    catch (e) { if (off.unreachable(e)) setReachable(false); else setLoadErr(e) }
  }, [offlineOnly])
  useEffect(() => { loadDrives() }, [loadDrives])

  const upload = useCallback(async (manual) => {
    if (!off.state().queue.length) { if (manual) setSyncMsg({ ok: true, text: 'Nothing waiting to upload.' }); return }
    setBusy('sync')
    try {
      const r = await off.sync()
      setReachable(true)
      setSyncMsg({ ok: !r.refused, text: `Uploaded ${r.uploaded} check-in${r.uploaded === 1 ? '' : 's'}${r.refused ? `; ${r.refused} refused (see below)` : ''}${r.more ? `; ${r.more} still waiting` : ''}.` })
      loadDrives()
    } catch (e) {
      if (off.unreachable(e)) { setReachable(false); if (manual) setSyncMsg({ ok: false, text: 'Still offline. The check-ins stay on this phone.' }) }
      else setSyncMsg({ ok: false, text: e.message })
    } finally { setBusy(null) }
  }, [loadDrives])

  // Upload whenever the connection comes back, and every 30 seconds while anything is waiting.
  useEffect(() => { if (online) { upload(false); if (!offlineOnly) loadDrives() } }, [online, upload, loadDrives, offlineOnly])
  useEffect(() => { const iv = setInterval(() => { if (navigator.onLine && off.state().queue.length) upload(false) }, 30000); return () => clearInterval(iv) }, [upload])

  const useOffline = !online || !reachable
  const submit = async (body) => {
    setErr(null)
    const feedback = (r) => { setResult(r); if (navigator.vibrate) navigator.vibrate(r.alreadyCheckedIn ? [80, 60, 80] : 120) }
    const fail = (x) => { setResult(null); setErr(x); if (navigator.vibrate) navigator.vibrate([200, 100, 200]) }
    const offlineTry = () => { try { feedback(off.checkInOffline(body)) } catch (x) { fail(x) } }
    if (useOffline) return offlineTry()
    try {
      const r = body.token ? await api.post('/api/driveday/checkin', { token: body.token }) : await api.post('/api/driveday/checkin/manual', { opportunityId: Number(body.driveId), prn: body.prn })
      feedback(r); off.noteOnline(r); loadDrives()
    } catch (x) {
      if (off.unreachable(x)) { setReachable(false); if (off.hasKits()) return offlineTry(); fail(new Error('No connection, and no student list is downloaded on this phone. Use “Keep on this phone” below next time.')); return }
      fail(x)
    }
  }

  useEffect(() => {
    if (!scanning) return
    let stream, raf, stopped = false
    navigator.mediaDevices?.getUserMedia({ video: { facingMode: 'environment' } }).then((s) => {
      stream = s
      video.current.srcObject = s
      video.current.play()
      const tick = () => {
        if (stopped) return
        const v = video.current, c = canvas.current
        if (v && v.readyState === v.HAVE_ENOUGH_DATA) {
          c.width = v.videoWidth; c.height = v.videoHeight
          const ctx = c.getContext('2d', { willReadFrequently: true })
          ctx.drawImage(v, 0, 0, c.width, c.height)
          const code = jsQR(ctx.getImageData(0, 0, c.width, c.height).data, c.width, c.height, { inversionAttempts: 'dontInvert' })
          if (code?.data && (code.data !== last.current.text || Date.now() - last.current.at > 4000)) {
            last.current = { text: code.data, at: Date.now() }
            submitRef.current({ token: code.data })
          }
        }
        raf = requestAnimationFrame(tick)
      }
      tick()
    }).catch(() => { setCamErr('Camera not available. Allow camera access, or use PRN check-in below.'); setScanning(false) })
    return () => { stopped = true; cancelAnimationFrame(raf); stream?.getTracks().forEach((t) => t.stop()) }
  }, [scanning])
  const submitRef = useRef(submit)
  submitRef.current = submit

  const keep = async (id) => {
    setBusy(`kit-${id}`)
    try { await off.download(id, user?.username) } catch (e) { setSyncMsg({ ok: false, text: e.message }) } finally { setBusy(null) }
  }

  if (!offlineOnly && !drives && !loadErr && reachable) return <PageLoader />
  if (loadErr) return <ErrorBox error={loadErr} onRetry={loadDrives} />

  const kits = local.kits
  // Without the server, the drive list and counts come from the downloaded lists.
  const list = !useOffline && drives ? drives : Object.values(kits).map((k) => ({
    id: k.drive.id, company: k.drive.company, role: k.drive.role,
    registered: k.students.filter((x) => !x.rejected).length, checkedIn: k.students.filter((x) => x.checkedInAt).length,
  }))
  const queued = local.queue.length

  return (
    <div className="grid gap-6 lg:grid-cols-[1fr_360px]">
      <div className="space-y-4">
        <PageHeader title="Drive check-in" subtitle="Scan each student’s drive pass at the venue. Attendance is marked as Appeared automatically." />

        <div className={`card flex flex-wrap items-center gap-3 p-3 text-sm ${useOffline ? 'border-soon/40 bg-soon-bg' : ''}`}>
          {useOffline ? <Pill tone="soon"><WifiOff className="mr-1 inline h-3.5 w-3.5" />Offline</Pill> : <Pill tone="open"><Wifi className="mr-1 inline h-3.5 w-3.5" />Online</Pill>}
          <span className="text-ink-soft">{useOffline
            ? (Object.keys(kits).length ? 'Checking in from the lists saved on this phone.' : 'No student lists saved on this phone, so check-in can’t work until the connection is back.')
            : 'Check-ins go straight to the server.'}</span>
          {queued > 0 && <span className="font-semibold">{queued} waiting to upload</span>}
          {queued > 0 && <button className="btn-outline ml-auto py-1 text-sm" disabled={busy === 'sync'} onClick={() => upload(true)}>{busy === 'sync' ? <Spinner /> : <CloudUpload className="h-4 w-4" />}Upload now</button>}
          {syncMsg && <div className={`w-full text-xs ${syncMsg.ok ? 'text-open' : 'text-due'}`} role="status">{syncMsg.text}</div>}
        </div>

        <div className="card overflow-hidden">
          <div className="relative aspect-[4/3] bg-ink">
            <video ref={video} className={`h-full w-full object-cover ${scanning ? '' : 'hidden'}`} playsInline muted />
            <canvas ref={canvas} className="hidden" />
            {!scanning && <div className="absolute inset-0 flex flex-col items-center justify-center gap-3 text-white/80"><Camera className="h-10 w-10" /><span className="text-sm">Camera is off</span></div>}
            {scanning && <div className="pointer-events-none absolute inset-[18%] rounded-2xl border-4 border-white/70" />}
          </div>
          <div className="flex items-center gap-2 p-3">
            <button className={scanning ? 'btn-outline' : 'btn-primary'} onClick={() => { setCamErr(null); setScanning(!scanning) }}>
              {scanning ? <><CameraOff className="h-4 w-4" />Stop camera</> : <><Camera className="h-4 w-4" />Start scanning</>}
            </button>
            {camErr && <span className="text-sm text-due">{camErr}</span>}
          </div>
        </div>
        <Result r={result} error={err} />
        <form onSubmit={async (e) => { e.preventDefault(); await submit({ driveId, prn }); setPrn('') }} className="card grid gap-3 p-4 sm:grid-cols-[1fr_180px_auto] sm:items-end">
          <Field label="Drive"><select className="input" value={driveId} onChange={(e) => setDriveId(e.target.value)} required>
            <option value="">Choose…</option>{list.map((d) => <option key={d.id} value={d.id}>{d.company}, {d.role}</option>)}</select></Field>
          <Field label="No phone? Enter PRN"><input className="input num uppercase" value={prn} onChange={(e) => setPrn(e.target.value)} required placeholder="23ME1001" /></Field>
          <button className="btn-outline" disabled={!driveId || !prn}>Check in</button>
        </form>

        {local.problems.length > 0 && (
          <div className="card border-due/30 p-4">
            <div className="mb-2 flex items-center gap-2"><AlertTriangle className="h-4 w-4 text-due" /><h2 className="font-semibold">Check-ins the server refused</h2>
              <button className="ml-auto text-xs font-semibold text-indigo-600" onClick={off.dismissProblems}>Clear list</button></div>
            <p className="mb-2 text-xs text-ink-soft">These were accepted on this phone while offline but not by the server, so the student is <b>not</b> marked present. Check them by hand.</p>
            <ul className="divide-y divide-line text-sm">{local.problems.map((p) => (
              <li key={p.clientId} className="py-1.5"><span className="font-semibold">{p.name}</span> · {p.company} · scanned {fmtTime(p.scannedAt)}<div className="text-xs text-due">{p.error}</div></li>
            ))}</ul>
          </div>
        )}
      </div>

      <aside className="space-y-4 self-start">
        <div className="card p-5">
          <h2 className="h-section mb-3">Attendance</h2>
          {list.length === 0 ? <p className="text-sm text-ink-soft">No drives with registrations.</p> : (
            <ul className="space-y-3">{list.map((d) => (
              <li key={d.id} className="text-sm">
                <div className="flex justify-between gap-2"><span className="font-semibold">{d.company}</span><span className="num font-semibold">{d.checkedIn}/{d.registered}</span></div>
                <div className="text-xs text-ink-soft">{d.role}</div>
                <div className="mt-1 h-1.5 overflow-hidden rounded-full bg-paper"><div className="h-full bg-open" style={{ width: `${d.registered ? Math.min(100, (100 * d.checkedIn) / d.registered) : 0}%` }} /></div>
              </li>
            ))}</ul>
          )}
        </div>

        <div className="card p-5">
          <h2 className="h-section mb-1">Keep on this phone</h2>
          <p className="mb-3 text-xs text-ink-soft">Before the drive, save the student list so check-in keeps working if the Wi-Fi drops. Lists are deleted after {off.KIT_HOURS} hours and when you log out.</p>
          <ul className="space-y-2 text-sm">
            {(useOffline ? Object.values(kits).map((k) => k.drive) : list).map((d) => {
              const k = kits[d.id]
              return (
                <li key={d.id} className="flex items-center gap-2">
                  <div className="min-w-0 flex-1"><div className="truncate font-semibold">{d.company}</div>
                    <div className="text-xs text-ink-soft">{k ? `Saved ${fmtTime(k.savedAt)} · ${k.students.length} students` : 'Not saved'}</div></div>
                  {!useOffline && <button className="btn-outline px-2 py-1 text-xs" disabled={busy === `kit-${d.id}`} onClick={() => keep(d.id)} aria-label={k ? `Refresh ${d.company} list` : `Keep ${d.company} list on this phone`}>
                    {busy === `kit-${d.id}` ? <Spinner /> : k ? <RefreshCw className="h-3.5 w-3.5" /> : <Download className="h-3.5 w-3.5" />}{k ? 'Refresh' : 'Keep'}</button>}
                  {k && <button className="p-1 text-ink-soft hover:text-due" onClick={() => off.removeKit(d.id)} aria-label={`Remove ${d.company} list`}><Trash2 className="h-4 w-4" /></button>}
                </li>
              )
            })}
          </ul>
        </div>
      </aside>
    </div>
  )
}
