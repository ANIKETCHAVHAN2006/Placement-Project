import { useEffect, useMemo, useState } from 'react'
import JSZip from 'jszip'
import { Upload, Archive } from 'lucide-react'
import { api } from '../../lib/api'
import { useAuth } from '../../lib/auth'
import { PageHeader, Tabs, Field, useToast, CompanyLogo } from '../../components/ui'
import PosterPreview from '../../poster/PosterPreview'
import { TEMPLATES, renderPoster, packageText } from '../../poster/renderPoster'
import { shortDept } from '../../lib/format'

function parseCsv(text) {
  const rows = []; let row = []; let field = ''; let q = false
  for (let i = 0; i < text.length; i++) {
    const c = text[i]
    if (q) { if (c === '"') { if (text[i + 1] === '"') { field += '"'; i++ } else q = false } else field += c }
    else if (c === '"') q = true
    else if (c === ',') { row.push(field); field = '' }
    else if (c === '\n') { row.push(field); rows.push(row); row = []; field = '' }
    else if (c !== '\r') field += c
  }
  if (field || row.length) { row.push(field); rows.push(row) }
  const head = (rows.shift() || []).map((h) => h.replace(/^﻿/, '').toLowerCase().replace(/[^a-z]/g, ''))
  return rows.filter((r) => r.some((x) => x.trim())).map((r) => Object.fromEntries(head.map((h, i) => [h, (r[i] || '').trim()])))
}

function TemplatePicker({ value, onChange }) {
  return (
    <div className="grid grid-cols-2 gap-2 sm:grid-cols-5">
      {TEMPLATES.map((t) => (
        <button key={t.id} type="button" onClick={() => onChange(t.id)} aria-pressed={value === t.id}
          className={`rounded-xl border px-3 py-2 text-left text-[13px] font-semibold ${value === t.id ? 'border-indigo-600 bg-indigo-50 text-indigo-700' : 'border-line bg-white text-ink-soft hover:border-indigo-200'}`}>{t.name}</button>
      ))}
    </div>
  )
}

async function zipPosters(items, template, filename) {
  const zip = new JSZip()
  const canvas = document.createElement('canvas')
  const used = {}
  for (const it of items) {
    await renderPoster(canvas, it, template)
    const blob = await new Promise((r) => canvas.toBlob(r, 'image/png'))
    let base = `placed-${(it.studentName || 'student').toLowerCase().replace(/[^a-z0-9]+/g, '-')}`
    used[base] = (used[base] || 0) + 1
    if (used[base] > 1) base += `-${used[base]}`
    zip.file(`${base}.png`, blob)
  }
  const out = await zip.generateAsync({ type: 'blob' })
  const a = document.createElement('a'); a.href = URL.createObjectURL(out); a.download = filename; a.click()
  setTimeout(() => URL.revokeObjectURL(a.href), 4000)
}

export default function Posters() {
  const { meta } = useAuth()
  const toast = useToast()
  const [tab, setTab] = useState('single')
  const [template, setTemplate] = useState('minimal')
  const [companies, setCompanies] = useState([])
  const [placements, setPlacements] = useState([])
  const [collegeLogo, setCollegeLogo] = useState('')
  const [form, setForm] = useState({ studentName: 'Tejas Gangane', department: 'Mechanical Engineering', packageLpa: '6', location: 'Pune, Maharashtra', companyName: '', companyLogo: '', role: '', showRole: false })
  const [batch, setBatch] = useState([])
  const [picked, setPicked] = useState([])
  const [working, setWorking] = useState(false)

  useEffect(() => {
    api.get('/api/companies').then((l) => setCompanies(l.map((x) => x.company)))
    api.get('/api/admin/placements').then(setPlacements)
  }, [])
  useEffect(() => { setCollegeLogo(meta.settings.collegeLogoUrl || '') }, [meta.settings.collegeLogoUrl])

  const logoFor = (name) => companies.find((c) => c.name.toLowerCase() === (name || '').toLowerCase())?.logoUrl || ''
  const base = { collegeLogo, collegeName: meta.settings.collegeShortName }
  const single = useMemo(() => ({
    ...base, studentName: form.studentName, department: form.department, location: form.location,
    packageText: packageText({ packageLpa: form.packageLpa }), companyName: form.companyName, companyLogo: form.companyLogo || logoFor(form.companyName),
    extras: form.showRole && form.role ? [form.role] : [],
  // eslint-disable-next-line react-hooks/exhaustive-deps
  }), [form, collegeLogo, companies, meta.settings.collegeShortName])

  const set = (k) => (e) => setForm({ ...form, [k]: e.target.type === 'checkbox' ? e.target.checked : e.target.value })
  const fileUrl = (k) => (e) => { const f = e.target.files[0]; if (f) setForm({ ...form, [k]: URL.createObjectURL(f) }) }

  const fromPlacement = (p) => ({ ...base, studentName: p.studentName, department: p.department, location: p.location, packageText: packageText(p), companyName: p.companyName, companyLogo: p.company?.logoUrl || logoFor(p.companyName) })
  const runZip = async (items, name) => {
    if (!items.length) return
    setWorking(true)
    try { await zipPosters(items, template, name); toast(`${items.length} posters downloaded`) } catch (e) { toast(e.message, 'error') } finally { setWorking(false) }
  }
  const loadCsv = async (e) => {
    const f = e.target.files[0]; if (!f) return
    const rows = parseCsv(await f.text())
    setBatch(rows.map((r) => ({
      ...base, studentName: r.name || r.studentname, department: r.department || r.branch, location: r.location,
      packageText: packageText({ packageLpa: (r.package || r.packagelpa || r.ctc || '').replace(/[^0-9.]/g, ''), stipendPerMonth: (r.stipend || '').replace(/[^0-9]/g, '') || null }),
      companyName: r.company || r.companyname, companyLogo: logoFor(r.company || r.companyname),
    })).filter((x) => x.studentName))
  }
  const recent = placements.filter((p) => p.showInGallery).slice(0, 60)

  return (
    <div>
      <PageHeader title="Placement posters" subtitle="Posters carry only the student’s name, department, package, location, company logo and college logo." />
      <div className="mb-5"><span className="label">Template</span><TemplatePicker value={template} onChange={setTemplate} /></div>
      <Tabs value={tab} onChange={setTab} tabs={[{ value: 'single', label: 'One poster' }, { value: 'placed', label: 'From recorded placements' }, { value: 'batch', label: 'Batch from CSV' }]} />

      {tab === 'single' && (
        <div className="grid gap-6 lg:grid-cols-[1fr_420px]">
          <div className="card grid content-start gap-4 p-5 sm:grid-cols-2">
            <Field label="Student name"><input className="input" value={form.studentName} onChange={set('studentName')} /></Field>
            <Field label="Department"><select className="input" value={form.department} onChange={set('department')}>{meta.departments.map((d) => <option key={d}>{d}</option>)}</select></Field>
            <Field label="Package (LPA)"><input className="input" type="number" step="0.01" value={form.packageLpa} onChange={set('packageLpa')} /></Field>
            <Field label="Location"><input className="input" value={form.location} onChange={set('location')} /></Field>
            <Field label="Company" hint="Uses the logo from the company database"><select className="input" value={form.companyName} onChange={set('companyName')}><option value="">Choose…</option>{companies.map((c) => <option key={c.id}>{c.name}</option>)}</select></Field>
            <Field label="Or upload a company logo"><input type="file" accept="image/*" className="input py-1.5" onChange={fileUrl('companyLogo')} /></Field>
            <Field label="College logo" hint={meta.settings.collegeLogoUrl ? 'Using the logo from Settings' : 'Set a default in Settings'}><input type="file" accept="image/*" className="input py-1.5" onChange={(e) => e.target.files[0] && setCollegeLogo(URL.createObjectURL(e.target.files[0]))} /></Field>
            <div className="sm:col-span-2 border-t border-line pt-3">
              <label className="flex items-center gap-2 text-sm"><input type="checkbox" className="accent-indigo-600" checked={form.showRole} onChange={set('showRole')} />Also show the job role (off by default)</label>
              {form.showRole && <input className="input mt-2" placeholder="Role" value={form.role} onChange={set('role')} />}
            </div>
          </div>
          <PosterPreview data={single} template={template} />
        </div>
      )}

      {tab === 'placed' && (
        <div>
          <div className="mb-3 flex flex-wrap items-center gap-2">
            <button className="btn-outline" onClick={() => setPicked(picked.length === recent.length ? [] : recent.map((p) => p.id))}>{picked.length === recent.length ? 'Clear selection' : 'Select all'}</button>
            <button className="btn-primary" disabled={!picked.length || working} onClick={() => runZip(recent.filter((p) => picked.includes(p.id)).map(fromPlacement), 'placement-posters.zip')}>
              <Archive className="h-4 w-4" />{working ? 'Generating…' : `Download ${picked.length || ''} posters (ZIP)`}
            </button>
          </div>
          <div className="grid gap-2 sm:grid-cols-2 lg:grid-cols-3">
            {recent.map((p) => (
              <label key={p.id} className={`card flex cursor-pointer items-center gap-3 p-3 ${picked.includes(p.id) ? 'border-indigo-500 ring-2 ring-indigo-100' : ''}`}>
                <input type="checkbox" className="accent-indigo-600" checked={picked.includes(p.id)} onChange={(e) => setPicked(e.target.checked ? [...picked, p.id] : picked.filter((x) => x !== p.id))} />
                <CompanyLogo company={p.company || { name: p.companyName }} size={32} />
                <span className="min-w-0 flex-1"><span className="block truncate text-sm font-semibold">{p.studentName}</span><span className="block truncate text-xs text-ink-soft">{shortDept(p.department)}, {p.companyName}, {packageText(p)}</span></span>
              </label>
            ))}
          </div>
        </div>
      )}

      {tab === 'batch' && (
        <div className="space-y-4">
          <div className="card p-5">
            <p className="text-sm text-ink-soft">Upload a CSV with columns <b>Name, Department, Package, Location, Company</b> (optional: Stipend). Company logos are matched by name from the company database.</p>
            <input type="file" accept=".csv,text/csv" className="input mt-3 max-w-md py-1.5" onChange={loadCsv} />
          </div>
          {batch.length > 0 && (
            <>
              <div className="flex items-center gap-3">
                <span className="num text-sm text-ink-soft">{batch.length} students found</span>
                <button className="btn-primary" disabled={working} onClick={() => runZip(batch, 'placement-posters.zip')}><Upload className="h-4 w-4 rotate-180" />{working ? 'Generating…' : 'Generate and download ZIP'}</button>
              </div>
              <div className="grid grid-cols-2 gap-3 md:grid-cols-4">
                {batch.slice(0, 8).map((b, i) => <PosterPreview key={i} data={b} template={template} actions={false} />)}
              </div>
              {batch.length > 8 && <p className="text-xs text-ink-faint">Previewing the first 8. All {batch.length} are included in the ZIP.</p>}
            </>
          )}
        </div>
      )}
    </div>
  )
}
