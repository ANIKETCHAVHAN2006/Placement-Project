import { useState } from 'react'
import { Link, useParams, useSearchParams } from 'react-router-dom'
import { ArrowLeft, Plus, Trash2, Pencil, Users, Printer, DoorOpen, Shuffle, CheckSquare, Square } from 'lucide-react'
import { api } from '../../lib/api'
import { useData, PageLoader, ErrorBox, PageHeader, Tabs, Pill, Modal, Field, Empty, Spinner, useToast } from '../../components/ui'
import { APP_LABEL, fmtDate, fmtTime, fmtDateTime, shortDept } from '../../lib/format'

export const ROUNDS = ['SHORTLISTED', 'TEST', 'TECHNICAL_INTERVIEW', 'HR_INTERVIEW']
const TRAVEL = { CAR: 'Car', TRAIN: 'Train', FLIGHT: 'Flight', BUS: 'Bus', OTHER: 'Other' }
const toInput = (d) => { if (!d) return ''; const x = new Date(d); x.setMinutes(x.getMinutes() - x.getTimezoneOffset()); return x.toISOString().slice(0, 16) }
const dayKey = (d) => new Date(d).toDateString()
const venueLabel = (v) => `${v.name}${v.building ? `, ${v.building}` : ''} · ${v.capacity} seats${v.computers ? ` · ${v.computers} PCs` : ''}`

function Bookings({ plan, id, reload }) {
  const toast = useToast()
  const [f, setF] = useState(null)
  const [err, setErr] = useState(null)
  const [busy, setBusy] = useState(false)
  const base = plan.drive.driveDate ? new Date(plan.drive.driveDate) : new Date(Date.now() + 86400000)
  const start = new Date(base); start.setHours(10, 0, 0, 0)
  const blank = () => ({ venueId: '', purpose: '', startsAt: toInput(start), endsAt: toInput(new Date(start.getTime() + 2 * 3600000)), notes: '' })
  const set = (k) => (e) => setF({ ...f, [k]: e.target.value })
  const save = async (e) => {
    e.preventDefault(); setErr(null); setBusy(true)
    try {
      const body = { ...f, venueId: Number(f.venueId) }
      f.id ? await api.put(`/api/admin/opportunities/${id}/plan/bookings/${f.id}`, body) : await api.post(`/api/admin/opportunities/${id}/plan/bookings`, body)
      toast('Room booked'); setF(null); reload()
    } catch (x) { setErr(x) } finally { setBusy(false) }
  }
  const release = async (b) => { if (!window.confirm(`Release ${b.venue}?`)) return; try { await api.del(`/api/admin/opportunities/${id}/plan/bookings/${b.id}`); toast('Released'); reload() } catch (x) { toast(x.message, 'error') } }
  const days = [...new Set(plan.bookings.map((b) => dayKey(b.startsAt)))]
  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center gap-2">
        <button className="btn-primary" onClick={() => setF(blank())} disabled={!plan.venues.length}><Plus className="h-4 w-4" />Book a room</button>
        {!plan.venues.length && <span className="text-sm text-ink-soft">Add the college’s rooms first in <Link className="font-semibold text-indigo-600" to="/admin/venues">Rooms &amp; labs</Link>.</span>}
        <Link to="/admin/venues" className="ml-auto text-sm font-semibold text-indigo-600">Room board for all drives</Link>
      </div>
      {!plan.bookings.length ? <Empty icon={DoorOpen} title="No rooms booked yet">Book halls for the pre-placement talk, labs for online tests and cabins for interviews.</Empty> : days.map((d) => (
        <div key={d} className="card table-wrap">
          <div className="border-b border-line px-4 py-2 text-sm font-semibold">{fmtDate(plan.bookings.find((b) => dayKey(b.startsAt) === d).startsAt)}</div>
          <table className="tbl">
            <thead><tr><th>Time</th><th>Room</th><th>For</th><th>Seats</th><th /></tr></thead>
            <tbody>{plan.bookings.filter((b) => dayKey(b.startsAt) === d).map((b) => (
              <tr key={b.id}>
                <td className="num whitespace-nowrap">{fmtTime(b.startsAt)}–{fmtTime(b.endsAt)}</td>
                <td className="font-semibold">{b.venue}</td>
                <td>{b.purpose}{b.notes && <div className="text-xs text-ink-soft">{b.notes}</div>}</td>
                <td className="num text-sm">{b.capacity}{b.computers ? ` · ${b.computers} PCs` : ''}</td>
                <td className="whitespace-nowrap text-right">
                  <button className="p-1 text-ink-soft hover:text-indigo-600" aria-label={`Change ${b.venue} booking`} onClick={() => setF({ id: b.id, venueId: String(b.venueId), purpose: b.purpose, startsAt: toInput(b.startsAt), endsAt: toInput(b.endsAt), notes: b.notes || '' })}><Pencil className="h-4 w-4" /></button>
                  <button className="p-1 text-ink-soft hover:text-due" aria-label={`Release ${b.venue}`} onClick={() => release(b)}><Trash2 className="h-4 w-4" /></button>
                </td>
              </tr>
            ))}</tbody>
          </table>
        </div>
      ))}
      <Modal open={!!f} onClose={() => setF(null)} title={f?.id ? 'Change booking' : 'Book a room'}>
        {f && <form onSubmit={save} className="space-y-3">
          <Field label="Room"><select className="input" value={f.venueId} onChange={set('venueId')} required><option value="">Choose…</option>{plan.venues.map((v) => <option key={v.id} value={v.id}>{venueLabel(v)}</option>)}</select></Field>
          <Field label="What for" hint="e.g. Pre-placement talk, Online aptitude test, Technical interviews (Panel 1)"><input className="input" value={f.purpose} onChange={set('purpose')} required maxLength={150} /></Field>
          <div className="grid grid-cols-2 gap-3">
            <Field label="From"><input className="input" type="datetime-local" value={f.startsAt} onChange={set('startsAt')} required /></Field>
            <Field label="To"><input className="input" type="datetime-local" value={f.endsAt} onChange={set('endsAt')} required /></Field>
          </div>
          <Field label="Notes"><input className="input" value={f.notes} onChange={set('notes')} maxLength={500} placeholder="e.g. keys from the lab assistant" /></Field>
          <ErrorBox error={err} />
          <button className="btn-primary" disabled={busy}>{busy && <Spinner />}Save</button>
        </form>}
      </Modal>
    </div>
  )
}

function Panels({ plan, id, reload }) {
  const toast = useToast()
  const [f, setF] = useState(null)
  const [err, setErr] = useState(null)
  const [assign, setAssign] = useState(null)
  const set = (k) => (e) => setF({ ...f, [k]: e.target.value })
  const save = async (e) => {
    e.preventDefault(); setErr(null)
    try {
      const body = { ...f, venueId: f.venueId ? Number(f.venueId) : null, startsAt: f.startsAt || null }
      f.id ? await api.put(`/api/admin/opportunities/${id}/plan/panels/${f.id}`, body) : await api.post(`/api/admin/opportunities/${id}/plan/panels`, body)
      toast('Panel saved'); setF(null); reload()
    } catch (x) { setErr(x) }
  }
  const remove = async (p) => { if (!window.confirm(`Delete ${p.name}? Its students go back to “not assigned”.`)) return; try { await api.del(`/api/admin/opportunities/${id}/plan/panels/${p.id}`); reload() } catch (x) { toast(x.message, 'error') } }
  const move = async (applicationId, panelId) => { try { await api.post(`/api/admin/opportunities/${id}/plan/move`, { applicationId, panelId: panelId ? Number(panelId) : null }); reload() } catch (x) { toast(x.message, 'error') } }
  const runAssign = async () => {
    try { const r = await api.post(`/api/admin/opportunities/${id}/plan/assign`, assign); toast(`${r.assigned} student${r.assigned === 1 ? '' : 's'} placed${assign.notifyStudents && r.assigned ? ' and told their room' : ''}`); setAssign(null); reload() } catch (x) { toast(x.message, 'error') }
  }
  const byRound = ROUNDS.map((r) => [r, plan.panels.filter((x) => x.panel.round === r)]).filter(([, ps]) => ps.length)
  const nextName = `Panel ${plan.panels.length + 1}`
  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center gap-2">
        <button className="btn-primary" onClick={() => setF({ name: nextName, round: 'TECHNICAL_INTERVIEW', venueId: '', startsAt: '', interviewers: '', facultyCoordinator: '', volunteers: '', notes: '' })}><Plus className="h-4 w-4" />Add panel</button>
        <span className="text-sm text-ink-soft">Students in each round: {ROUNDS.map((r) => `${APP_LABEL[r]} ${plan.rounds[r] || 0}`).join(' · ')}</span>
      </div>
      {Object.keys(plan.unassigned).length > 0 && plan.panels.length > 0 && (
        <div className="card border-soon/40 bg-soon-bg p-3 text-sm">Not on a panel yet: {Object.entries(plan.unassigned).map(([r, n]) => `${n} in ${APP_LABEL[r]}`).join(', ')}.</div>
      )}
      {!plan.panels.length ? <Empty icon={Users} title="No interview panels yet">Add a panel for each group of interviewers, with its room. Then share the round’s students between the panels and tell each student where to go.</Empty> : byRound.map(([round, ps]) => (
        <section key={round} className="space-y-2">
          <div className="flex flex-wrap items-center gap-2">
            <h3 className="font-display text-lg font-semibold">{APP_LABEL[round]}</h3>
            <button className="btn-outline py-1 text-sm" onClick={() => setAssign({ round, keepExisting: true, notifyStudents: true })}><Shuffle className="h-4 w-4" />Share students between panels</button>
          </div>
          <div className="grid gap-3 md:grid-cols-2">{ps.map(({ panel: p, venue, students }) => (
            <article key={p.id} className="card p-4">
              <div className="flex items-start gap-2">
                <div className="flex-1"><div className="font-semibold">{p.name}</div>
                  <div className="text-sm text-ink-soft">{venue || 'No room yet'}{p.startsAt ? ` · from ${fmtDateTime(p.startsAt)}` : ''}</div></div>
                <Pill tone="indigo">{students.length} students</Pill>
                <button className="p-1 text-ink-soft hover:text-indigo-600" aria-label={`Edit ${p.name}`} onClick={() => setF({ ...p, venueId: p.venueId ? String(p.venueId) : '', startsAt: toInput(p.startsAt), interviewers: p.interviewers || '', facultyCoordinator: p.facultyCoordinator || '', volunteers: p.volunteers || '', notes: p.notes || '' })}><Pencil className="h-4 w-4" /></button>
                <button className="p-1 text-ink-soft hover:text-due" aria-label={`Delete ${p.name}`} onClick={() => remove(p)}><Trash2 className="h-4 w-4" /></button>
              </div>
              <dl className="mt-2 grid grid-cols-[auto_1fr] gap-x-3 gap-y-0.5 text-sm">
                {p.interviewers && <><dt className="text-ink-soft">Interviewers</dt><dd className="whitespace-pre-line">{p.interviewers}</dd></>}
                {p.facultyCoordinator && <><dt className="text-ink-soft">Faculty</dt><dd>{p.facultyCoordinator}</dd></>}
                {p.volunteers && <><dt className="text-ink-soft">Volunteers</dt><dd>{p.volunteers}</dd></>}
              </dl>
              {students.length > 0 && (
                <details className="mt-2 text-sm"><summary className="cursor-pointer font-semibold text-indigo-600">Students</summary>
                  <ul className="mt-1 divide-y divide-line">{students.map((s) => (
                    <li key={s.applicationId} className="flex items-center gap-2 py-1">
                      <span className="flex-1">{s.name} <span className="num text-xs text-ink-soft">{s.prn} · {shortDept(s.department)}</span>{s.checkedIn && <span className="ml-1 text-xs text-open">✓</span>}</span>
                      <select className="input w-auto py-0.5 text-xs" value={p.id} aria-label={`Move ${s.name}`} onChange={(e) => move(s.applicationId, e.target.value)}>
                        {ps.map((x) => <option key={x.panel.id} value={x.panel.id}>{x.panel.name}</option>)}<option value="">No panel</option>
                      </select>
                    </li>
                  ))}</ul>
                </details>
              )}
            </article>
          ))}</div>
        </section>
      ))}
      <Modal open={!!f} onClose={() => setF(null)} title={f?.id ? `Edit ${f.name}` : 'Add interview panel'}>
        {f && <form onSubmit={save} className="grid gap-3 sm:grid-cols-2">
          <Field label="Name"><input className="input" value={f.name} onChange={set('name')} required maxLength={60} /></Field>
          <Field label="Round"><select className="input" value={f.round} onChange={set('round')}>{ROUNDS.map((r) => <option key={r} value={r}>{APP_LABEL[r]}</option>)}</select></Field>
          <Field label="Room"><select className="input" value={f.venueId} onChange={set('venueId')}><option value="">Not decided</option>{plan.venues.map((v) => <option key={v.id} value={v.id}>{venueLabel(v)}</option>)}</select></Field>
          <Field label="Starts"><input className="input" type="datetime-local" value={f.startsAt} onChange={set('startsAt')} /></Field>
          <Field label="Interviewers (company)" hint="One per line. The company can fill this in from its portal too." className="sm:col-span-2"><textarea className="input" value={f.interviewers} onChange={set('interviewers')} /></Field>
          <Field label="Faculty coordinator"><input className="input" value={f.facultyCoordinator} onChange={set('facultyCoordinator')} /></Field>
          <Field label="Student volunteers"><input className="input" value={f.volunteers} onChange={set('volunteers')} /></Field>
          <div className="sm:col-span-2"><ErrorBox error={err} /><button className="btn-primary mt-1">Save</button></div>
        </form>}
      </Modal>
      <Modal open={!!assign} onClose={() => setAssign(null)} title={assign ? `Share ${APP_LABEL[assign.round]} students between panels` : ''}>
        {assign && <div className="space-y-3 text-sm">
          <p>Students in this round are spread evenly over its {plan.panels.filter((x) => x.panel.round === assign.round).length} panels, in order of their booked slot, then PRN.</p>
          <label className="flex items-center gap-2"><input type="checkbox" className="accent-indigo-600" checked={assign.keepExisting} onChange={(e) => setAssign({ ...assign, keepExisting: e.target.checked })} />Keep students who already have a panel where they are</label>
          <label className="flex items-center gap-2"><input type="checkbox" className="accent-indigo-600" checked={assign.notifyStudents} onChange={(e) => setAssign({ ...assign, notifyStudents: e.target.checked })} />Tell each student their panel, room and time</label>
          <button className="btn-primary" onClick={runAssign}><Shuffle className="h-4 w-4" />Share now</button>
        </div>}
      </Modal>
    </div>
  )
}

function Visit({ plan, id, reload }) {
  const toast = useToast()
  const v0 = plan.visit
  const [f, setF] = useState(() => ({ ...v0, arrivalAt: toInput(v0.arrivalAt), departureAt: toInput(v0.departureAt), checklist: v0.checklist || [] }))
  const [item, setItem] = useState('')
  const [err, setErr] = useState(null)
  const [busy, setBusy] = useState(false)
  const set = (k) => (e) => setF({ ...f, [k]: e.target.type === 'checkbox' ? e.target.checked : e.target.value })
  const num = (v) => (v === '' || v == null ? null : Number(v))
  const save = async (e) => {
    e?.preventDefault(); setErr(null); setBusy(true)
    try {
      await api.put(`/api/admin/opportunities/${id}/plan/visit`, { ...f, teamSize: num(f.teamSize), stayNights: num(f.stayNights), meals: num(f.meals), arrivalAt: f.arrivalAt || null, departureAt: f.departureAt || null, travelMode: f.travelMode || null })
      toast('Saved'); reload()
    } catch (x) { setErr(x) } finally { setBusy(false) }
  }
  const tick = (i) => setF({ ...f, checklist: f.checklist.map((c, j) => (j === i ? { ...c, done: c.done === 'true' ? 'false' : 'true' } : c)) })
  const done = f.checklist.filter((c) => c.done === 'true').length
  return (
    <form onSubmit={save} className="grid gap-4 lg:grid-cols-[1fr_340px]">
      <div className="space-y-4">
        {v0.recruiterUpdatedAt && <div className="card bg-indigo-50 p-3 text-sm">The company last updated its travel details on {fmtDateTime(v0.recruiterUpdatedAt)}.</div>}
        <div className="card grid gap-3 p-4 sm:grid-cols-2">
          <h3 className="font-semibold sm:col-span-2">Who is coming</h3>
          <Field label="Team size"><input className="input" type="number" min={0} value={f.teamSize ?? ''} onChange={set('teamSize')} /></Field>
          <Field label="Meals to order"><input className="input" type="number" min={0} value={f.meals ?? ''} onChange={set('meals')} /></Field>
          <Field label="Team members" hint="One per line: name, role, phone" className="sm:col-span-2"><textarea className="input" rows={4} value={f.teamMembers || ''} onChange={set('teamMembers')} /></Field>
          <Field label="Food preferences" className="sm:col-span-2"><input className="input" value={f.dietaryNotes || ''} onChange={set('dietaryNotes')} placeholder="e.g. 2 vegetarian, 1 Jain" /></Field>
          <Field label="Equipment they need" className="sm:col-span-2"><input className="input" value={f.equipment || ''} onChange={set('equipment')} placeholder="Projector, printer, internet for an online test…" /></Field>
        </div>
        <div className="card grid gap-3 p-4 sm:grid-cols-2">
          <h3 className="font-semibold sm:col-span-2">Travel and stay</h3>
          <Field label="Arrives"><input className="input" type="datetime-local" value={f.arrivalAt} onChange={set('arrivalAt')} /></Field>
          <Field label="Leaves"><input className="input" type="datetime-local" value={f.departureAt} onChange={set('departureAt')} /></Field>
          <Field label="Travelling by"><select className="input" value={f.travelMode || ''} onChange={set('travelMode')}><option value="">—</option>{Object.entries(TRAVEL).map(([k, l]) => <option key={k} value={k}>{l}</option>)}</select></Field>
          <Field label="Travel details"><input className="input" value={f.travelDetails || ''} onChange={set('travelDetails')} placeholder="Train / flight number, from where" /></Field>
          <label className="flex items-center gap-2 text-sm sm:col-span-2"><input type="checkbox" className="accent-indigo-600" checked={!!f.pickupNeeded} onChange={set('pickupNeeded')} />Needs pickup</label>
          {f.pickupNeeded && <>
            <Field label="Pickup point"><input className="input" value={f.pickupPoint || ''} onChange={set('pickupPoint')} placeholder="e.g. Pune station, Akurdi station" /></Field>
            <Field label="Picked up by"><input className="input" value={f.pickupBy || ''} onChange={set('pickupBy')} placeholder="Driver / vehicle / faculty" /></Field>
          </>}
          <label className="flex items-center gap-2 text-sm sm:col-span-2"><input type="checkbox" className="accent-indigo-600" checked={!!f.stayNeeded} onChange={set('stayNeeded')} />Needs a place to stay</label>
          {f.stayNeeded && <>
            <Field label="Staying at"><input className="input" value={f.stayAt || ''} onChange={set('stayAt')} placeholder="College guest house / hotel" /></Field>
            <Field label="Nights"><input className="input" type="number" min={0} value={f.stayNights ?? ''} onChange={set('stayNights')} /></Field>
          </>}
          <Field label="Faculty host"><input className="input" value={f.facultyHost || ''} onChange={set('facultyHost')} /></Field>
          <Field label="Host’s phone" hint="Shared with the company"><input className="input" value={f.hostPhone || ''} onChange={set('hostPhone')} /></Field>
          <Field label="Notes" className="sm:col-span-2"><textarea className="input" value={f.notes || ''} onChange={set('notes')} /></Field>
        </div>
        <ErrorBox error={err} />
        <button className="btn-primary" disabled={busy}>{busy && <Spinner />}Save visit plan</button>
      </div>
      <aside className="card self-start p-4">
        <div className="mb-2 flex items-baseline justify-between"><h3 className="font-semibold">Checklist</h3><span className="text-sm text-ink-soft">{done}/{f.checklist.length} done</span></div>
        <ul className="space-y-1">{f.checklist.map((c, i) => (
          <li key={i} className="flex items-start gap-2 text-sm">
            <button type="button" onClick={() => tick(i)} aria-label={`${c.done === 'true' ? 'Untick' : 'Tick'} ${c.item}`} className="mt-0.5 text-indigo-600">{c.done === 'true' ? <CheckSquare className="h-4 w-4" /> : <Square className="h-4 w-4" />}</button>
            <span className={`flex-1 ${c.done === 'true' ? 'text-ink-soft line-through' : ''}`}>{c.item}</span>
            <button type="button" className="text-ink-faint hover:text-due" aria-label={`Remove ${c.item}`} onClick={() => setF({ ...f, checklist: f.checklist.filter((_, j) => j !== i) })}><Trash2 className="h-3.5 w-3.5" /></button>
          </li>
        ))}</ul>
        <div className="mt-2 flex gap-2"><input className="input py-1 text-sm" value={item} onChange={(e) => setItem(e.target.value)} placeholder="Add an item" aria-label="New checklist item" />
          <button type="button" className="btn-outline py-1 text-sm" disabled={!item.trim()} onClick={() => { setF({ ...f, checklist: [...f.checklist, { item: item.trim(), done: 'false' }] }); setItem('') }}>Add</button></div>
        <p className="mt-2 text-xs text-ink-soft">Ticks are saved with “Save visit plan”.</p>
      </aside>
    </form>
  )
}

export default function DrivePlan() {
  const { id } = useParams()
  const [params, setParams] = useSearchParams()
  const tab = params.get('tab') || 'rooms'
  const { data, loading, error, reload } = useData(() => api.get(`/api/admin/opportunities/${id}/plan`), [id])
  if (loading && !data) return <PageLoader />
  if (error) return <ErrorBox error={error} onRetry={reload} />
  return (
    <div>
      <Link to={`/admin/opportunities/${id}`} className="mb-3 inline-flex items-center gap-1 text-sm font-semibold text-indigo-600"><ArrowLeft className="h-4 w-4" />Back to the drive</Link>
      <PageHeader title={`Drive plan: ${data.drive.company}`} subtitle={`${data.drive.role}. Rooms, interview panels and the visiting team.`}
        actions={<Link to={`/admin/opportunities/${id}/plan/print`} target="_blank" className="btn-outline"><Printer className="h-4 w-4" />Day sheet</Link>} />
      <Tabs value={tab} onChange={(t) => setParams({ tab: t })} tabs={[{ value: 'rooms', label: `Rooms (${data.bookings.length})` }, { value: 'panels', label: `Interview panels (${data.panels.length})` }, { value: 'visit', label: 'Visiting team' }]} />
      <div className="mt-5">
        {tab === 'rooms' && <Bookings plan={data} id={id} reload={reload} />}
        {tab === 'panels' && <Panels plan={data} id={id} reload={reload} />}
        {tab === 'visit' && <Visit key={data.visit.updatedAt || 'new'} plan={data} id={id} reload={reload} />}
      </div>
    </div>
  )
}
