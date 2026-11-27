import { useParams } from 'react-router-dom'
import { Printer } from 'lucide-react'
import { api } from '../../lib/api'
import { useData, PageLoader, ErrorBox } from '../../components/ui'
import { APP_LABEL, fmtDate, fmtTime, fmtDateTime } from '../../lib/format'

const TRAVEL = { CAR: 'car', TRAIN: 'train', FLIGHT: 'flight', BUS: 'bus', OTHER: 'other' }

/** One printable page for the day: schedule, rooms, panels with their students, the visiting team and the checklist. */
export default function DaySheet() {
  const { id } = useParams()
  const { data: p, loading, error } = useData(() => api.get(`/api/admin/opportunities/${id}/plan`), [id])
  if (loading) return <PageLoader />
  if (error) return <ErrorBox error={error} />
  const v = p.visit
  return (
    <div className="mx-auto max-w-4xl bg-white p-8 text-sm text-ink print:p-0">
      <div className="mb-4 flex items-start justify-between gap-4">
        <div><img src="/college-logo.png" alt="" className="mb-2 h-12" />
          <h1 className="font-display text-2xl font-bold">{p.drive.company}: drive day plan</h1>
          <div className="text-ink-soft">{p.drive.role}{p.drive.driveDate ? ` · ${fmtDate(p.drive.driveDate)}` : ''} · printed {fmtDateTime(new Date().toISOString())}</div></div>
        <button className="btn-primary print:hidden" onClick={() => window.print()}><Printer className="h-4 w-4" />Print</button>
      </div>

      <h2 className="mb-1 mt-4 border-b border-ink pb-1 font-bold uppercase tracking-wide">Schedule and rooms</h2>
      {p.bookings.length ? <table className="w-full border-collapse"><tbody>{p.bookings.map((b) => (
        <tr key={b.id} className="border-b border-line"><td className="w-56 whitespace-nowrap py-1 pr-3 align-top">{fmtDate(b.startsAt)} {fmtTime(b.startsAt)}–{fmtTime(b.endsAt)}</td><td className="py-1 font-semibold align-top">{b.purpose}</td><td className="py-1 align-top">{b.venue}</td></tr>
      ))}</tbody></table> : <p>No rooms booked.</p>}

      <h2 className="mb-1 mt-5 border-b border-ink pb-1 font-bold uppercase tracking-wide">Visiting team</h2>
      <div className="grid grid-cols-2 gap-x-6 gap-y-1">
        <div><b>Team:</b> {v.teamSize ?? '—'}{v.meals ? ` · meals ${v.meals}` : ''}{v.dietaryNotes ? ` (${v.dietaryNotes})` : ''}</div>
        <div><b>Host:</b> {v.facultyHost || '—'}{v.hostPhone ? `, ${v.hostPhone}` : ''}</div>
        <div><b>Arrives:</b> {v.arrivalAt ? fmtDateTime(v.arrivalAt) : '—'}{v.travelMode ? ` by ${TRAVEL[v.travelMode]}` : ''}{v.travelDetails ? ` (${v.travelDetails})` : ''}</div>
        <div><b>Leaves:</b> {v.departureAt ? fmtDateTime(v.departureAt) : '—'}</div>
        {v.pickupNeeded && <div><b>Pickup:</b> {v.pickupPoint || '?'}{v.pickupBy ? `, by ${v.pickupBy}` : ''}</div>}
        {v.stayNeeded && <div><b>Stay:</b> {v.stayAt || '?'}{v.stayNights ? `, ${v.stayNights} night(s)` : ''}</div>}
        {v.equipment && <div className="col-span-2"><b>Equipment:</b> {v.equipment}</div>}
        {v.teamMembers && <div className="col-span-2 whitespace-pre-line"><b>Members:</b>{'\n'}{v.teamMembers}</div>}
      </div>

      {p.panels.length > 0 && <>
        <h2 className="mb-1 mt-5 border-b border-ink pb-1 font-bold uppercase tracking-wide">Interview panels</h2>
        <div className="grid grid-cols-2 gap-4">{p.panels.map(({ panel, venue, students }) => (
          <div key={panel.id} className="break-inside-avoid">
            <div className="font-bold">{panel.name} · {APP_LABEL[panel.round]}</div>
            <div>{venue || 'Room not decided'}{panel.startsAt ? `, from ${fmtTime(panel.startsAt)}` : ''}</div>
            {panel.interviewers && <div className="whitespace-pre-line text-ink-soft">{panel.interviewers}</div>}
            {panel.facultyCoordinator && <div>Faculty: {panel.facultyCoordinator}{panel.volunteers ? `; volunteers: ${panel.volunteers}` : ''}</div>}
            <ol className="mt-1 list-decimal pl-5">{students.map((s) => <li key={s.applicationId}>{s.name} <span className="text-ink-soft">({s.prn})</span> ☐</li>)}</ol>
          </div>
        ))}</div>
      </>}

      <h2 className="mb-1 mt-5 border-b border-ink pb-1 font-bold uppercase tracking-wide">Checklist</h2>
      <ul className="columns-2">{(v.checklist || []).map((c, i) => <li key={i}>{c.done === 'true' ? '☑' : '☐'} {c.item}</li>)}</ul>
    </div>
  )
}
