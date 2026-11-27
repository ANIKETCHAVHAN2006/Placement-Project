import { useEffect, useState } from 'react'
import { Plane, ChevronDown, ChevronUp } from 'lucide-react'
import { api } from '../../lib/api'
import { Field, Spinner, ErrorBox, useToast } from '../../components/ui'
import { APP_LABEL, fmtDate, fmtTime } from '../../lib/format'

const toInput = (d) => { if (!d) return ''; const x = new Date(d); x.setMinutes(x.getMinutes() - x.getTimezoneOffset()); return x.toISOString().slice(0, 16) }
const TRAVEL = { CAR: 'Car', TRAIN: 'Train', FLIGHT: 'Flight', BUS: 'Bus', OTHER: 'Other' }

/** The company tells the placement cell who is coming and how; it sees the room schedule and its panels for the day. */
export default function CampusVisit({ driveId }) {
  const toast = useToast()
  const [data, setData] = useState(null)
  const [f, setF] = useState(null)
  const [open, setOpen] = useState(false)
  const [err, setErr] = useState(null)
  const [busy, setBusy] = useState(false)
  const take = (r) => { setData(r); setF({ ...r.visit, arrivalAt: toInput(r.visit.arrivalAt), departureAt: toInput(r.visit.departureAt) }) }
  useEffect(() => { api.get(`/api/recruiter/drives/${driveId}/visit`).then(take).catch(setErr) }, [driveId])
  if (!data) return err ? <ErrorBox error={err} /> : null
  const set = (k) => (e) => setF({ ...f, [k]: e.target.type === 'checkbox' ? e.target.checked : e.target.value })
  const num = (v) => (v === '' || v == null ? null : Number(v))
  const save = async (e) => {
    e.preventDefault(); setErr(null); setBusy(true)
    try {
      take(await api.put(`/api/recruiter/drives/${driveId}/visit`, { ...f, teamSize: num(f.teamSize), stayNights: num(f.stayNights), meals: num(f.meals), arrivalAt: f.arrivalAt || null, departureAt: f.departureAt || null, travelMode: f.travelMode || null }))
      toast('Thanks. The placement cell can see your details.')
    } catch (x) { setErr(x) } finally { setBusy(false) }
  }
  const c = data.college
  return (
    <section className="card mb-6 p-5">
      <button className="flex w-full items-center gap-2 text-left" onClick={() => setOpen(!open)} aria-expanded={open}>
        <Plane className="h-5 w-5 text-indigo-600" /><h2 className="h-section flex-1">Campus visit</h2>
        <span className="text-sm text-ink-soft">{data.visit.teamSize ? `${data.visit.teamSize} people` : 'Tell us who is coming'}{data.schedule.length ? ` · ${data.schedule.length} rooms booked` : ''}</span>
        {open ? <ChevronUp className="h-4 w-4" /> : <ChevronDown className="h-4 w-4" />}
      </button>
      {open && <div className="mt-4 grid gap-6 lg:grid-cols-[1fr_320px]">
        <form onSubmit={save} className="grid gap-3 sm:grid-cols-2">
          <Field label="People coming"><input className="input" type="number" min={0} value={f.teamSize ?? ''} onChange={set('teamSize')} /></Field>
          <Field label="Lunch needed for"><input className="input" type="number" min={0} value={f.meals ?? ''} onChange={set('meals')} /></Field>
          <Field label="Names" hint="One per line: name, role, phone" className="sm:col-span-2"><textarea className="input" rows={3} value={f.teamMembers || ''} onChange={set('teamMembers')} /></Field>
          <Field label="Arriving"><input className="input" type="datetime-local" value={f.arrivalAt} onChange={set('arrivalAt')} /></Field>
          <Field label="Leaving"><input className="input" type="datetime-local" value={f.departureAt} onChange={set('departureAt')} /></Field>
          <Field label="Travelling by"><select className="input" value={f.travelMode || ''} onChange={set('travelMode')}><option value="">—</option>{Object.entries(TRAVEL).map(([k, l]) => <option key={k} value={k}>{l}</option>)}</select></Field>
          <Field label="Train / flight / from where"><input className="input" value={f.travelDetails || ''} onChange={set('travelDetails')} /></Field>
          <label className="flex items-center gap-2 text-sm"><input type="checkbox" className="accent-indigo-600" checked={!!f.pickupNeeded} onChange={set('pickupNeeded')} />We need a pickup</label>
          <label className="flex items-center gap-2 text-sm"><input type="checkbox" className="accent-indigo-600" checked={!!f.stayNeeded} onChange={set('stayNeeded')} />We need a place to stay</label>
          {f.stayNeeded && <Field label="Nights"><input className="input" type="number" min={0} value={f.stayNights ?? ''} onChange={set('stayNights')} /></Field>}
          <Field label="Food preferences" className="sm:col-span-2"><input className="input" value={f.dietaryNotes || ''} onChange={set('dietaryNotes')} /></Field>
          <Field label="What you need in the rooms" className="sm:col-span-2"><input className="input" value={f.equipment || ''} onChange={set('equipment')} placeholder="Projector, internet for an online test, printer…" /></Field>
          <div className="sm:col-span-2"><ErrorBox error={err} /><button className="btn-primary mt-1" disabled={busy}>{busy && <Spinner />}Save visit details</button></div>
        </form>
        <aside className="space-y-3 text-sm">
          <div className="rounded-xl bg-paper p-3">
            <div className="mb-1 font-semibold">From the placement cell</div>
            <div>Host: {c.facultyHost || 'to be confirmed'}{c.hostPhone ? `, ${c.hostPhone}` : ''}</div>
            {f.pickupNeeded && <div>Pickup: {c.pickupPoint || 'to be confirmed'}</div>}
            {f.stayNeeded && <div>Stay: {c.stayAt || 'to be confirmed'}</div>}
          </div>
          {data.schedule.length > 0 && <div><div className="mb-1 font-semibold">Rooms for the day</div>
            <ul className="space-y-1">{data.schedule.map((b, i) => <li key={i}><span className="num">{fmtDate(b.startsAt)} {fmtTime(b.startsAt)}–{fmtTime(b.endsAt)}</span> · {b.purpose}<div className="text-xs text-ink-soft">{b.venue}</div></li>)}</ul></div>}
          {data.panels.length > 0 && <div><div className="mb-1 font-semibold">Interview panels</div>
            <ul className="space-y-1">{data.panels.map((p) => <li key={p.name}>{p.name} · {APP_LABEL[p.round]}{p.venue ? ` · ${p.venue}` : ''}{p.interviewers && <div className="whitespace-pre-line text-xs text-ink-soft">{p.interviewers}</div>}</li>)}</ul></div>}
        </aside>
      </div>}
    </section>
  )
}
