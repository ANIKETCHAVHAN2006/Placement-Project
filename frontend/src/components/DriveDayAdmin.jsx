import { useState } from 'react'
import { Trash2, Radio } from 'lucide-react'
import { api } from '../lib/api'
import { useData, Modal, Field, ErrorBox, useToast } from './ui'
import { fmtShort, fmtTime, APP_LABEL } from '../lib/format'

const ROUNDS = ['SHORTLISTED', 'TEST', 'TECHNICAL_INTERVIEW', 'HR_INTERVIEW']

/** Live status line + interview slots for one drive (placement cell). */
export default function DriveDayPanel({ o, onChange }) {
  const toast = useToast()
  const [live, setLive] = useState(o.liveStatus || '')
  const [notify, setNotify] = useState(true)
  const [open, setOpen] = useState(false)
  const slots = useData(() => api.get(`/api/driveday/drives/${o.id}/slots`), [o.id])
  const [b, setB] = useState({ round: 'TECHNICAL_INTERVIEW', start: '', minutes: 30, count: 6, capacity: 1, venue: '' })
  const [err, setErr] = useState(null)

  const saveLive = async (text) => {
    try { await api.put(`/api/driveday/drives/${o.id}/live`, { status: text, notifyStudents: notify && !!text }); toast(text ? (notify ? 'Posted and students notified' : 'Posted') : 'Cleared'); onChange?.() } catch (e) { toast(e.message, 'error') }
  }
  const create = async (e) => {
    e.preventDefault(); setErr(null)
    try { await api.post(`/api/driveday/drives/${o.id}/slots`, { ...b, start: `${b.start}:00`, minutes: Number(b.minutes), count: Number(b.count), capacity: Number(b.capacity) }); toast('Slots created'); slots.reload() } catch (x) { setErr(x) }
  }
  const del = async (id, booked) => {
    if (booked && !window.confirm('Students booked this slot. They will be asked to pick another. Delete it?')) return
    try { await api.del(`/api/driveday/slots/${id}`); slots.reload() } catch (e) { toast(e.message, 'error') }
  }
  const list = slots.data || []
  const booked = list.reduce((n, s) => n + s.slot.booked, 0)

  return (
    <div className="card space-y-4 p-5">
      <h2 className="h-section">Drive day</h2>
      <div className="space-y-2">
        <Field label="Live status for registered students"><input className="input" maxLength={300} value={live} onChange={(e) => setLive(e.target.value)} placeholder="Round 2 in progress, Lab 3" /></Field>
        <label className="flex items-center gap-2 text-sm"><input type="checkbox" className="accent-indigo-600" checked={notify} onChange={(e) => setNotify(e.target.checked)} />Also send a notification</label>
        <div className="flex gap-2"><button className="btn-primary py-1.5 text-sm" onClick={() => saveLive(live)} disabled={!live.trim()}><Radio className="h-4 w-4" />Post</button>
          {o.liveStatus && <button className="btn-ghost py-1.5 text-sm" onClick={() => { setLive(''); saveLive('') }}>Clear</button>}</div>
      </div>
      <div className="border-t border-line pt-3 text-sm">
        <div className="flex items-center justify-between"><span><b className="num">{list.length}</b> slots, <b className="num">{booked}</b> booked</span><button className="btn-outline py-1 text-sm" onClick={() => setOpen(true)}>Manage slots</button></div>
      </div>
      <Modal wide open={open} onClose={() => setOpen(false)} title={`Interview slots: ${o.company.name}`}>
        <form onSubmit={create} className="mb-5 grid gap-3 rounded-xl bg-paper p-3 sm:grid-cols-3">
          <Field label="For students in"><select className="input" value={b.round} onChange={(e) => setB({ ...b, round: e.target.value })}>{ROUNDS.map((r) => <option key={r} value={r}>{APP_LABEL[r]}</option>)}</select></Field>
          <Field label="First slot starts"><input className="input" type="datetime-local" value={b.start} onChange={(e) => setB({ ...b, start: e.target.value })} required /></Field>
          <Field label="Venue"><input className="input" value={b.venue} onChange={(e) => setB({ ...b, venue: e.target.value })} placeholder="Placement cell, Room 2" /></Field>
          <Field label="Minutes each"><input className="input" type="number" min="5" max="240" value={b.minutes} onChange={(e) => setB({ ...b, minutes: e.target.value })} /></Field>
          <Field label="Number of slots"><input className="input" type="number" min="1" max="60" value={b.count} onChange={(e) => setB({ ...b, count: e.target.value })} /></Field>
          <Field label="Students per slot"><input className="input" type="number" min="1" max="100" value={b.capacity} onChange={(e) => setB({ ...b, capacity: e.target.value })} /></Field>
          <div className="sm:col-span-3"><ErrorBox error={err} /><button className="btn-primary">Create slots</button></div>
        </form>
        {list.length === 0 ? <p className="text-sm text-ink-soft">No slots yet. Students in the chosen round can book once you create them.</p> : (
          <ul className="divide-y divide-line text-sm">{list.map(({ slot: s, students }) => (
            <li key={s.id} className="flex flex-wrap items-start gap-3 py-2">
              <div className="w-44 shrink-0"><div className="font-semibold">{fmtShort(s.startsAt)}, {fmtTime(s.startsAt)}–{fmtTime(s.endsAt)}</div><div className="text-xs text-ink-soft">{APP_LABEL[s.round]} · {s.venue || 'No venue'}</div></div>
              <div className="min-w-0 flex-1"><span className="num font-semibold">{s.booked}/{s.capacity}</span>{students.length > 0 && <span className="text-ink-soft"> · {students.map((x) => `${x.name}${x.checkedIn ? ' ✓' : ''}`).join(', ')}</span>}</div>
              <button className="btn-ghost p-1.5 text-due" aria-label="Delete slot" onClick={() => del(s.id, s.booked)}><Trash2 className="h-4 w-4" /></button>
            </li>
          ))}</ul>
        )}
      </Modal>
    </div>
  )
}
