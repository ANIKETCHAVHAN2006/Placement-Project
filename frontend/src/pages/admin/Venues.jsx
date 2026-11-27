import { useState } from 'react'
import { Link } from 'react-router-dom'
import { Plus, Pencil, DoorOpen } from 'lucide-react'
import { api } from '../../lib/api'
import { useData, PageLoader, ErrorBox, PageHeader, Tabs, Pill, Modal, Field, Empty, useToast } from '../../components/ui'
import { fmtTime } from '../../lib/format'

const KINDS = { LAB: 'Computer lab', HALL: 'Hall / auditorium', CLASSROOM: 'Classroom', CABIN: 'Interview cabin', OTHER: 'Other' }
const FROM = 8, TO = 19
const today = () => { const d = new Date(); d.setMinutes(d.getMinutes() - d.getTimezoneOffset()); return d.toISOString().slice(0, 10) }
const hours = (d) => { const x = new Date(d); return x.getHours() + x.getMinutes() / 60 }

function Board() {
  const [day, setDay] = useState(today())
  const { data, loading, error, reload } = useData(() => api.get(`/api/admin/venues/board?day=${day}`), [day])
  if (loading && !data) return <PageLoader />
  if (error) return <ErrorBox error={error} onRetry={reload} />
  const pct = (h) => `${(100 * (Math.min(TO, Math.max(FROM, h)) - FROM)) / (TO - FROM)}%`
  const colors = ['bg-indigo-500', 'bg-emerald-600', 'bg-amber-500', 'bg-rose-500', 'bg-sky-600', 'bg-violet-600']
  const driveColor = {}
  data.bookings.forEach((b) => { if (!(b.opportunityId in driveColor)) driveColor[b.opportunityId] = colors[Object.keys(driveColor).length % colors.length] })
  return (
    <div className="space-y-3">
      <div className="flex flex-wrap items-center gap-3">
        <input type="date" className="input w-auto" value={day} onChange={(e) => setDay(e.target.value)} aria-label="Day" />
        <span className="text-sm text-ink-soft">{data.bookings.length} bookings</span>
        <div className="ml-auto flex flex-wrap gap-2 text-xs">{Object.entries(driveColor).map(([id, c]) => {
          const b = data.bookings.find((x) => String(x.opportunityId) === id)
          return <Link key={id} to={`/admin/opportunities/${id}/plan`} className="inline-flex items-center gap-1"><span className={`h-3 w-3 rounded ${c}`} />{b.drive}</Link>
        })}</div>
      </div>
      <div className="card overflow-x-auto p-3">
        <div className="min-w-[760px]">
          <div className="ml-44 flex text-[11px] text-ink-soft">{Array.from({ length: TO - FROM }, (_, i) => <div key={i} className="flex-1 border-l border-line pl-1">{((FROM + i - 1) % 12) + 1}{FROM + i < 12 ? 'am' : 'pm'}</div>)}</div>
          {data.venues.map((v) => (
            <div key={v.id} className="flex items-center border-t border-line py-1">
              <div className="w-44 shrink-0 pr-2 text-sm"><div className="truncate font-semibold">{v.name}</div><div className="truncate text-[11px] text-ink-soft">{v.capacity} seats{v.computers ? ` · ${v.computers} PCs` : ''}</div></div>
              <div className="relative h-9 flex-1 rounded bg-paper">
                {data.bookings.filter((b) => b.venueId === v.id).map((b) => (
                  <Link key={b.id} to={`/admin/opportunities/${b.opportunityId}/plan`} title={`${b.drive}: ${b.purpose}, ${fmtTime(b.startsAt)}–${fmtTime(b.endsAt)}`}
                    className={`absolute inset-y-0.5 overflow-hidden rounded px-1 text-[11px] leading-4 text-white ${driveColor[b.opportunityId]}`}
                    style={{ left: pct(hours(b.startsAt)), width: `calc(${pct(hours(b.endsAt))} - ${pct(hours(b.startsAt))})` }}>
                    <div className="truncate font-semibold">{b.purpose}</div><div className="truncate">{fmtTime(b.startsAt)}–{fmtTime(b.endsAt)}</div>
                  </Link>
                ))}
              </div>
            </div>
          ))}
          {!data.venues.length && <p className="p-4 text-sm text-ink-soft">No rooms yet. Add them in the Rooms tab.</p>}
        </div>
      </div>
    </div>
  )
}

function Rooms() {
  const toast = useToast()
  const { data, loading, error, reload } = useData(() => api.get('/api/admin/venues'), [])
  const [f, setF] = useState(null)
  const [err, setErr] = useState(null)
  if (loading && !data) return <PageLoader />
  if (error) return <ErrorBox error={error} onRetry={reload} />
  const set = (k) => (e) => setF({ ...f, [k]: e.target.type === 'checkbox' ? e.target.checked : e.target.value })
  const save = async (e) => {
    e.preventDefault(); setErr(null)
    const body = { ...f, capacity: Number(f.capacity), computers: Number(f.computers || 0) }
    try { f.id ? await api.put(`/api/admin/venues/${f.id}`, body) : await api.post('/api/admin/venues', body); toast('Saved'); setF(null); reload() } catch (x) { setErr(x) }
  }
  return (
    <div className="space-y-3">
      <button className="btn-primary" onClick={() => setF({ name: '', building: '', kind: 'CLASSROOM', capacity: 60, computers: 0, notes: '', active: true })}><Plus className="h-4 w-4" />Add room</button>
      {!data.length ? <Empty icon={DoorOpen} title="No rooms yet">Add the halls, labs, classrooms and interview cabins the placement cell uses for drives.</Empty> : (
        <div className="card table-wrap"><table className="tbl">
          <thead><tr><th>Room</th><th>Type</th><th>Seats</th><th>Computers</th><th>Notes</th><th /></tr></thead>
          <tbody>{data.map((v) => (
            <tr key={v.id} className={v.active ? '' : 'opacity-50'}>
              <td><div className="font-semibold">{v.name}</div><div className="text-xs text-ink-soft">{v.building}{v.college ? ` · ${v.college}` : ''}</div></td>
              <td>{KINDS[v.kind]}{!v.active && <Pill className="ml-1">Not in use</Pill>}</td>
              <td className="num">{v.capacity}</td><td className="num">{v.computers || '—'}</td>
              <td className="text-sm text-ink-soft">{v.notes}</td>
              <td><button className="p-1 text-ink-soft hover:text-indigo-600" aria-label={`Edit ${v.name}`} onClick={() => setF({ ...v, building: v.building || '', notes: v.notes || '' })}><Pencil className="h-4 w-4" /></button></td>
            </tr>
          ))}</tbody>
        </table></div>
      )}
      <Modal open={!!f} onClose={() => setF(null)} title={f?.id ? `Edit ${f.name}` : 'Add room'}>
        {f && <form onSubmit={save} className="grid gap-3 sm:grid-cols-2">
          <Field label="Name"><input className="input" value={f.name} onChange={set('name')} required maxLength={100} placeholder="Lab A-204" /></Field>
          <Field label="Building / wing"><input className="input" value={f.building} onChange={set('building')} maxLength={100} /></Field>
          <Field label="Type"><select className="input" value={f.kind} onChange={set('kind')}>{Object.entries(KINDS).map(([k, l]) => <option key={k} value={k}>{l}</option>)}</select></Field>
          <div className="grid grid-cols-2 gap-3">
            <Field label="Seats"><input className="input" type="number" min={1} value={f.capacity} onChange={set('capacity')} required /></Field>
            <Field label="Computers"><input className="input" type="number" min={0} value={f.computers} onChange={set('computers')} /></Field>
          </div>
          <Field label="Notes" className="sm:col-span-2"><input className="input" value={f.notes} onChange={set('notes')} maxLength={500} placeholder="Projector, LAN, AC…" /></Field>
          <label className="flex items-center gap-2 text-sm sm:col-span-2"><input type="checkbox" className="accent-indigo-600" checked={f.active} onChange={set('active')} />In use (untick to stop it being booked)</label>
          <div className="sm:col-span-2"><ErrorBox error={err} /><button className="btn-primary mt-1">Save</button></div>
        </form>}
      </Modal>
    </div>
  )
}

export default function Venues() {
  const [tab, setTab] = useState('board')
  return (
    <div>
      <PageHeader title="Rooms & labs" subtitle="The college’s rooms and who has booked them. Each drive books its rooms from its Drive plan; a room can’t be booked twice at the same time." />
      <Tabs value={tab} onChange={setTab} tabs={[{ value: 'board', label: 'Room board' }, { value: 'rooms', label: 'Rooms' }]} />
      <div className="mt-5">{tab === 'board' ? <Board /> : <Rooms />}</div>
    </div>
  )
}
