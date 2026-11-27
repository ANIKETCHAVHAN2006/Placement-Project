import { useEffect, useState } from 'react'
import { useParams } from 'react-router-dom'
import QRCode from 'qrcode'
import { Maximize2, Users } from 'lucide-react'
import { api } from '../../lib/api'

/**
 * Full-screen page for the projector: the attendance QR code and 6-digit code, which change every 30 seconds,
 * and a live count. Opened in a new tab from the session page.
 */
export default function ProjectorScreen() {
  const { id } = useParams()
  const [session, setSession] = useState(null)
  const [live, setLive] = useState(null)
  const [qr, setQr] = useState(null)
  const [left, setLeft] = useState(30)
  const [err, setErr] = useState(null)

  useEffect(() => { api.get(`/api/staff/training/${id}`).then((d) => setSession(d.session)).catch(setErr) }, [id])
  useEffect(() => {
    let stop = false
    const tick = async () => {
      try {
        const l = await api.get(`/api/staff/training/${id}/live`)
        if (stop) return
        setLive(l); setErr(null)
        if (l.url) { setQr(await QRCode.toDataURL(l.url, { margin: 1, width: 640, errorCorrectionLevel: 'M' })); setLeft(l.secondsLeft) }
      } catch (e) { if (!stop) setErr(e) }
    }
    tick()
    const poll = setInterval(tick, 3000)   // picks up the new code within 3 s and keeps the count live
    const sec = setInterval(() => setLeft((s) => Math.max(0, s - 1)), 1000)
    return () => { stop = true; clearInterval(poll); clearInterval(sec) }
  }, [id])

  const full = () => document.documentElement.requestFullscreen?.()
  return (
    <div className="flex min-h-screen flex-col items-center justify-center gap-6 bg-white p-8 text-center">
      <button onClick={full} className="fixed right-4 top-4 flex items-center gap-1 rounded-lg border border-line px-3 py-1.5 text-sm text-ink-soft hover:bg-paper"><Maximize2 className="h-4 w-4" />Full screen</button>
      <div>
        <h1 className="font-display text-4xl font-bold">{session?.title || 'Training'}</h1>
        <p className="mt-2 text-xl text-ink-soft">Scan with your phone camera to mark your attendance</p>
      </div>
      {err && <p className="text-lg text-red-600">{err.message}</p>}
      {live && !live.url && <p className="text-2xl text-ink-soft">{live.state === 'ENDED' ? 'Attendance for this session has closed.' : live.state === 'CANCELLED' ? 'This session was cancelled.' : 'Attendance opens 15 minutes before the start.'}</p>}
      {live?.url && qr && (
        <div className="flex flex-col items-center gap-5 lg:flex-row lg:gap-16">
          <img src={qr} alt="Attendance QR code" className="h-[min(60vh,560px)] w-[min(60vh,560px)]" />
          <div className="space-y-6">
            <div>
              <div className="text-lg text-ink-soft">Or open PlaceHub → Training and type</div>
              <div className="num font-display text-7xl font-bold tracking-[0.15em]">{live.code}</div>
            </div>
            <div className="mx-auto h-2 w-64 overflow-hidden rounded-full bg-line" aria-label={`New code in ${left} seconds`}>
              <div className="h-full bg-indigo-600 transition-all duration-1000 ease-linear" style={{ width: `${(left / 30) * 100}%` }} />
            </div>
            <div className="flex items-center justify-center gap-2 text-3xl"><Users className="h-8 w-8 text-emerald-600" /><b className="num">{live.present}</b><span className="text-ink-soft">present</span></div>
          </div>
        </div>
      )}
    </div>
  )
}
