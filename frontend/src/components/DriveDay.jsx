import { useEffect, useState } from 'react'
import QRCode from 'qrcode'
import { Radio } from 'lucide-react'
import { api } from '../lib/api'
import { Modal, ErrorBox, useToast } from './ui'
import { fmtDateTime, fmtTime, fmtShort } from '../lib/format'

export function LiveStatus({ o }) {
  if (!o?.liveStatus) return null
  return (
    <div className="flex items-start gap-2 rounded-lg bg-indigo-50 px-3 py-2 text-sm text-indigo-800">
      <Radio className="mt-0.5 h-4 w-4 shrink-0 animate-pulse" />
      <span><b>Live:</b> {o.liveStatus} <span className="text-xs text-indigo-600/80">({fmtTime(o.liveStatusAt)}, {fmtShort(o.liveStatusAt)})</span></span>
    </div>
  )
}

/** The student's signed drive-day pass as a QR code. */
export function DrivePass({ app, onClose }) {
  const [pass, setPass] = useState(null)
  const [qr, setQr] = useState(null)
  const [err, setErr] = useState(null)
  useEffect(() => {
    if (!app) return
    setPass(null); setQr(null); setErr(null)
    api.get(`/api/student/applications/${app.id}/pass`).then(async (p) => { setPass(p); setQr(await QRCode.toDataURL(p.token, { margin: 1, width: 300, errorCorrectionLevel: 'L' })) }).catch(setErr)
  }, [app])
  return (
    <Modal open={!!app} onClose={onClose} title="Drive-day pass">
      {app && (
        <div className="space-y-3 text-center">
          <div className="font-display text-lg font-bold">{app.opportunity.company.name}</div>
          <div className="text-sm text-ink-soft">{app.opportunity.role}</div>
          <ErrorBox error={err} />
          {qr ? <img src={qr} alt="Drive pass QR code" className="mx-auto h-[260px] w-[260px] rounded-xl border border-line p-2" /> : !err && <div className="mx-auto h-[260px] w-[260px] animate-pulse rounded-xl bg-paper" />}
          {pass?.checkedInAt ? <p className="font-semibold text-open">Checked in at {fmtDateTime(pass.checkedInAt)}</p>
            : <p className="text-sm text-ink-soft">Show this at the venue entrance. Staff scan it to mark your attendance. Turn your screen brightness up.</p>}
          {pass && <p className="text-xs text-ink-faint">Valid until {fmtDateTime(pass.validUntil)}. Don’t share a screenshot: it is tied to your registration.</p>}
        </div>
      )}
    </Modal>
  )
}

/** Book or change an interview / GD slot. */
export function SlotPicker({ app, onClose, onBooked }) {
  const toast = useToast()
  const [data, setData] = useState(null)
  const [err, setErr] = useState(null)
  const [busy, setBusy] = useState(null)
  useEffect(() => { if (app) { setData(null); setErr(null); api.get(`/api/student/applications/${app.id}/slots`).then(setData).catch(setErr) } }, [app])
  const book = async (id) => {
    setBusy(id); setErr(null)
    try { setData(await api.post(`/api/student/applications/${app.id}/slot`, { slotId: id })); toast('Slot booked'); onBooked?.() } catch (x) { setErr(x) } finally { setBusy(null) }
  }
  const soon = (s) => new Date(s.startsAt).getTime() - Date.now() < 3600000
  return (
    <Modal open={!!app} onClose={onClose} title={app ? `Pick a slot: ${app.opportunity.company.name}` : ''}>
      {data && (
        <div className="space-y-2">
          {data.slots.length === 0 && <p className="text-sm text-ink-soft">No slots are open for your round yet.</p>}
          {data.slots.map((s) => {
            const mine = s.id === data.bookedSlotId
            return (
              <div key={s.id} className={`flex items-center gap-3 rounded-xl border p-3 ${mine ? 'border-indigo-600 bg-indigo-50' : 'border-line'}`}>
                <div className="flex-1 text-sm">
                  <div className="font-semibold">{fmtShort(s.startsAt)}, {fmtTime(s.startsAt)} – {fmtTime(s.endsAt)}</div>
                  <div className="text-ink-soft">{s.venue || 'Venue to be announced'} · {Math.max(0, s.capacity - s.booked)} of {s.capacity} seats left</div>
                </div>
                {mine ? <span className="text-sm font-semibold text-indigo-700">Your slot</span>
                  : <button className="btn-outline py-1 text-sm" disabled={s.booked >= s.capacity || soon(s) || busy} onClick={() => book(s.id)}>{busy === s.id ? 'Booking…' : s.booked >= s.capacity ? 'Full' : soon(s) ? 'Closed' : data.bookedSlotId ? 'Switch here' : 'Book'}</button>}
              </div>
            )
          })}
          <p className="pt-1 text-xs text-ink-faint">You can change your slot until an hour before it starts.</p>
        </div>
      )}
      <ErrorBox error={err} />
    </Modal>
  )
}
