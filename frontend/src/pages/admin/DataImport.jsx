import { useRef, useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import * as XLSX from 'xlsx'
import { Download, FileUp, CheckCircle2, AlertTriangle, XCircle, Undo2, ArrowRight, FileSpreadsheet } from 'lucide-react'
import { api } from '../../lib/api'
import { useData, PageLoader, ErrorBox, PageHeader, Tabs, Pill, Modal, Empty, useToast } from '../../components/ui'
import { fmtDateTime } from '../../lib/format'

const KINDS = {
  students: {
    label: 'Student list',
    noun: ['student', 'students'],
    endpoint: '/api/admin/data-import/students',
    intro: 'One row per student of a pass-out batch. This gives the placement record its “% placed”: without the list, the website can show who was placed but not out of how many.',
    columns: [
      ['PRN', true, 'ERP / PRN number'], ['Name', true, 'for new students'], ['Branch', true, 'Comp, IT, E&TC, Mech… any usual spelling'],
      ['Pass-out year', true, '2023 or 2019-2023'], ['College', false, 'PCCOE, PCCOE&R…'], ['Email', false], ['Mobile', false], ['CGPA', false, '0–10'],
      ['Active backlogs', false], ['Total backlogs', false], ['Status', false, 'Higher studies or Opted out, to leave them out of the %'],
    ],
    sample: [
      ['PRN', 'Name', 'Branch', 'Pass-out year', 'College', 'Email', 'CGPA', 'Active backlogs', 'Status'],
      ['21CE1001', 'Asha Kale', 'Computer Engineering', 2025, 'PCCOE', 'asha.kale21@pccoepune.org', 8.4, 0, ''],
      ['21ME1002', 'Omkar Pawar', 'Mechanical Engineering', 2025, 'PCCOE', '', 7.1, 0, 'Higher studies'],
    ],
    after: 'Students who sign in through the ERP later are matched by PRN; the ERP then keeps their details up to date.',
  },
  placements: {
    label: 'Past placements',
    noun: ['placement record', 'placement records'],
    endpoint: '/api/admin/data-import/placements',
    intro: 'One row per offer from earlier years. Nobody is notified. The records appear in the placement record, recruiter list and NAAC/NIRF reports; they are not shown on the public placed-students wall.',
    columns: [
      ['PRN', false, 'PRN or Name is needed'], ['Name', false], ['Company', true], ['Role', false], ['Package (LPA)', false, '5.5, 5.5 LPA or ₹5,50,000'],
      ['Pass-out year', true, 'unless the PRN is already in the portal'], ['Branch', false, 'taken from the student when the PRN matches'], ['College', false],
      ['Type', false, 'Full-time (default), Internship, Internship + PPO, Apprenticeship'], ['Stipend', false, 'per month'], ['Location', false], ['Offer year', false, 'default: the year before pass-out'],
    ],
    sample: [
      ['PRN', 'Name', 'Branch', 'Pass-out year', 'Company', 'Role', 'Package (LPA)', 'Type', 'Location'],
      ['21CE1001', 'Asha Kale', 'Computer Engineering', 2025, 'Infosys', 'Systems Engineer', 3.6, 'Full-time', 'Pune'],
      ['21CE1001', 'Asha Kale', 'Computer Engineering', 2025, 'Zentrix Labs', 'SDE', 12, 'Full-time', 'Bengaluru'],
    ],
    after: 'Companies that aren’t in the portal yet are created automatically.',
  },
}

function downloadTemplate(kind) {
  const k = KINDS[kind]
  const wb = XLSX.utils.book_new()
  const ws = XLSX.utils.aoa_to_sheet(k.sample)
  ws['!cols'] = k.sample[0].map((h) => ({ wch: Math.max(12, h.length + 4) }))
  XLSX.utils.book_append_sheet(wb, ws, k.label)
  const help = [['Column', 'Required', 'Notes'], ...k.columns.map(([c, r, n]) => [c, r ? 'Yes' : '', n || '']),
    [], ['Delete the example rows before importing. Extra columns (Sr. No., Remarks…) are ignored.']]
  const hs = XLSX.utils.aoa_to_sheet(help)
  hs['!cols'] = [{ wch: 18 }, { wch: 10 }, { wch: 70 }]
  XLSX.utils.book_append_sheet(wb, hs, 'How to fill')
  XLSX.writeFile(wb, `placehub-${kind}-template.xlsx`)
}

/** Reads every sheet of an Excel/CSV file into rows of {heading: text}. Nothing is uploaded at this point. */
async function readWorkbook(file) {
  const wb = XLSX.read(await file.arrayBuffer(), { type: 'array', cellDates: true })
  return wb.SheetNames.map((name) => {
    const rows = XLSX.utils.sheet_to_json(wb.Sheets[name], { raw: false, defval: '', dateNF: 'yyyy-mm-dd' })
      .map((r) => Object.fromEntries(Object.entries(r).filter(([h]) => !h.startsWith('__EMPTY')).map(([h, v]) => [h.trim(), String(v).trim()])))
      .filter((r) => Object.values(r).some((v) => v !== ''))
    return { name, rows }
  }).filter((s) => s.rows.length)
}

function Issues({ title, items, count, tone }) {
  const [open, setOpen] = useState(tone === 'error')
  if (!count) return null
  const Icon = tone === 'error' ? XCircle : AlertTriangle
  return (
    <div className={`rounded-lg border ${tone === 'error' ? 'border-red-200' : 'border-amber-200'}`}>
      <button type="button" className={`flex w-full items-center gap-2 px-3 py-2 text-left text-sm font-semibold ${tone === 'error' ? 'bg-red-50 text-red-800' : 'bg-amber-50 text-amber-800'}`} onClick={() => setOpen(!open)} aria-expanded={open}>
        <Icon className="h-4 w-4" />{count} {title}<span className="ml-auto text-xs font-normal">{open ? 'Hide' : 'Show'}</span>
      </button>
      {open && (
        <div className="max-h-72 overflow-auto">
          <table className="w-full text-sm">
            <thead className="sticky top-0 bg-white text-left text-xs text-ink-faint"><tr><th className="w-20 px-3 py-1.5">Row</th><th className="px-3 py-1.5">What to fix</th></tr></thead>
            <tbody>{items.map((e, i) => <tr key={i} className="border-t border-line"><td className="num px-3 py-1.5 text-ink-soft">{e.row}</td><td className="px-3 py-1.5">{e.message}</td></tr>)}</tbody>
          </table>
          {count > items.length && <p className="px-3 py-2 text-xs text-ink-faint">Showing the first {items.length}.</p>}
        </div>
      )}
    </div>
  )
}

function Importer({ kind }) {
  const k = KINDS[kind]
  const toast = useToast()
  const input = useRef()
  const [file, setFile] = useState(null)
  const [sheets, setSheets] = useState([])
  const [sheet, setSheet] = useState(0)
  const [check, setCheck] = useState(null)
  const [done, setDone] = useState(null)
  const [busy, setBusy] = useState(false)
  const [err, setErr] = useState(null)

  const run = async (rows, dryRun, name = file?.name) => api.post(k.endpoint, { fileName: name, rows, dryRun })

  const choose = async (f) => {
    if (!f) return
    setErr(null); setCheck(null); setDone(null); setBusy(true)
    try {
      const s = await readWorkbook(f)
      if (!s.length) throw new Error('The file has no rows.')
      setFile(f); setSheets(s); setSheet(0)
      setCheck(await run(s[0].rows, true, f.name))
    } catch (e) { setErr(e); setFile(null) } finally { setBusy(false); if (input.current) input.current.value = '' }
  }
  const pickSheet = async (i) => {
    setSheet(i); setBusy(true); setErr(null)
    try { setCheck(await run(sheets[i].rows, true)) } catch (e) { setErr(e) } finally { setBusy(false) }
  }
  const commit = async () => {
    setBusy(true); setErr(null)
    try { const r = await run(sheets[sheet].rows, false); setDone(r); setCheck(null); toast('Imported') } catch (e) { setErr(e) } finally { setBusy(false) }
  }
  const reset = () => { setFile(null); setSheets([]); setCheck(null); setDone(null); setErr(null) }
  const n = (c) => `${c.toLocaleString('en-IN')} ${c === 1 ? k.noun[0] : k.noun[1]}`
  const adds = check ? check.created + check.updated : 0

  return (
    <div className="max-w-4xl space-y-4">
      <section className="card space-y-3 p-5">
        <div className="flex flex-wrap items-start justify-between gap-3">
          <div className="max-w-2xl"><h2 className="font-semibold">1. Fill in the template</h2><p className="mt-1 text-sm text-ink-soft">{k.intro}</p></div>
          <button className="btn-outline" onClick={() => downloadTemplate(kind)}><Download className="h-4 w-4" />Excel template</button>
        </div>
        <details className="text-sm">
          <summary className="cursor-pointer text-indigo-700">Columns</summary>
          <ul className="mt-2 grid gap-x-6 gap-y-1 sm:grid-cols-2">
            {k.columns.map(([c, req, note]) => <li key={c}><b>{c}</b>{req && <span className="text-red-600"> *</span>}{note && <span className="text-ink-faint"> — {note}</span>}</li>)}
          </ul>
          <p className="mt-2 text-xs text-ink-faint">Your own spreadsheet works too: common headings such as “PRN No.”, “Student Name”, “Year of Passing” or “CTC” are recognised, and other columns are ignored.</p>
        </details>
      </section>

      <section className="card space-y-4 p-5">
        <h2 className="font-semibold">2. Check your file</h2>
        {!file && !done && (
          <label className="flex cursor-pointer flex-col items-center gap-2 rounded-xl border-2 border-dashed border-line p-8 text-center hover:border-indigo-300 hover:bg-indigo-50/40"
            onDragOver={(e) => e.preventDefault()} onDrop={(e) => { e.preventDefault(); choose(e.dataTransfer.files[0]) }}>
            <FileUp className="h-8 w-8 text-indigo-600" />
            <span className="font-semibold">{busy ? 'Reading…' : 'Choose an Excel or CSV file'}</span>
            <span className="text-xs text-ink-faint">.xlsx, .xls or .csv, up to 10,000 rows. Nothing is saved until you press Import.</span>
            <input ref={input} type="file" className="sr-only" accept=".xlsx,.xls,.csv" onChange={(e) => choose(e.target.files[0])} />
          </label>
        )}
        <ErrorBox error={err} />
        {file && check && (
          <div className="space-y-4">
            <div className="flex flex-wrap items-center gap-3 text-sm">
              <FileSpreadsheet className="h-5 w-5 text-emerald-600" /><b className="break-all">{file.name}</b>
              <span className="text-ink-soft">{sheets[sheet].rows.length.toLocaleString('en-IN')} rows</span>
              {sheets.length > 1 && (
                <label className="flex items-center gap-2">Sheet
                  <select className="input py-1" value={sheet} onChange={(e) => pickSheet(Number(e.target.value))}>{sheets.map((s, i) => <option key={s.name} value={i}>{s.name}</option>)}</select>
                </label>
              )}
              <button className="ml-auto text-sm text-indigo-700 hover:underline" onClick={reset}>Choose another file</button>
            </div>
            <div className="rounded-lg bg-paper p-3 text-sm">
              <div className="mb-1 text-xs font-semibold uppercase tracking-wide text-ink-faint">Columns used</div>
              <div className="flex flex-wrap gap-1.5">
                {Object.entries(check.mapping).map(([field, h]) => <Pill key={field} tone="indigo">{h}</Pill>)}
                {check.unknownColumns.map((h) => <Pill key={h} tone="grey" className="line-through decoration-ink-faint">{h}</Pill>)}
              </div>
              {check.unknownColumns.length > 0 && <p className="mt-1.5 text-xs text-ink-faint">Struck-out columns aren’t used.</p>}
            </div>
            <div className="grid gap-3 sm:grid-cols-4">
              <Tile label={kind === 'students' ? 'New students' : 'New records'} value={check.created} tone="emerald" />
              {kind === 'students' && <Tile label="Updated" value={check.updated} tone="indigo" />}
              <Tile label="Already in the portal" value={check.unchanged} />
              <Tile label="Rows with problems" value={check.errorCount} tone={check.errorCount ? 'red' : undefined} />
            </div>
            {Object.keys(check.perBatch || {}).length > 0 && (
              <p className="text-sm text-ink-soft">New by batch: {Object.entries(check.perBatch).map(([b, c]) => <span key={b} className="mr-3"><b className="num">{b}</b>: <span className="num">{c}</span></span>)}</p>
            )}
            {check.notLinked > 0 && <p className="text-sm text-ink-soft"><b className="num">{check.notLinked}</b> of these are for students without a portal account (normal for earlier batches): they are saved by name and PRN, and counted the same way.</p>}
            {check.newCompanies?.length > 0 && <p className="text-sm text-ink-soft"><b>{check.newCompanies.length}</b> new {check.newCompanies.length === 1 ? 'company' : 'companies'} will be added: {check.newCompanies.slice(0, 12).join(', ')}{check.newCompanies.length > 12 ? '…' : ''}</p>}
            <Issues title="rows will be skipped" items={check.errors} count={check.errorCount} tone="error" />
            <Issues title="notes" items={check.warnings} count={check.warningCount} tone="warn" />
            <div className="flex flex-wrap items-center gap-3 border-t border-line pt-4">
              <button className="btn-primary" disabled={busy || adds === 0} onClick={commit}>
                {busy ? 'Importing…' : adds === 0 ? 'Nothing new to import' : <>Import {n(check.created)}{check.updated ? ` and update ${check.updated}` : ''}<ArrowRight className="h-4 w-4" /></>}
              </button>
              {check.errorCount > 0 && adds > 0 && <span className="text-xs text-ink-soft">Rows with problems are skipped. You can fix them and import the same file again; rows already imported aren’t added twice.</span>}
            </div>
          </div>
        )}
        {done && (
          <div className="flex items-start gap-3 rounded-lg bg-emerald-50 p-4 text-sm">
            <CheckCircle2 className="h-5 w-5 shrink-0 text-emerald-600" />
            <div className="space-y-1">
              <b>Imported {n(done.created)}{done.updated ? `, updated ${done.updated}` : ''}.</b>
              <p className="text-ink-soft">{k.after} If this was the wrong file, undo it under <Link className="text-indigo-700 underline" to="?tab=history">Import history</Link>.</p>
              <div className="flex flex-wrap gap-3 pt-1">
                <Link to="/record" target="_blank" className="font-semibold text-indigo-700 hover:underline">See the placement record</Link>
                <button className="font-semibold text-indigo-700 hover:underline" onClick={reset}>Import another file</button>
              </div>
            </div>
          </div>
        )}
      </section>
    </div>
  )
}

function Tile({ label, value, tone }) {
  const c = { emerald: 'text-emerald-700', indigo: 'text-indigo-700', red: 'text-red-700' }[tone] || 'text-ink'
  return <div className="rounded-lg border border-line p-3"><div className="text-xs text-ink-soft">{label}</div><div className={`num text-2xl font-bold ${c}`}>{value.toLocaleString('en-IN')}</div></div>
}

function History() {
  const toast = useToast()
  const { data, loading, error, reload } = useData(() => api.get('/api/admin/data-import/history'))
  const [undo, setUndo] = useState(null)
  const [busy, setBusy] = useState(false)
  if (loading) return <PageLoader />
  if (error) return <ErrorBox error={error} onRetry={reload} />
  if (!data.length) return <Empty icon={FileSpreadsheet} title="No imports yet">Imported student lists and placement records appear here, with an undo button.</Empty>
  const confirm = async () => {
    setBusy(true)
    try {
      const r = await api.post(`/api/admin/data-import/${undo.id}/undo`)
      toast(`Undone: ${r.removed} removed${r.kept ? `, ${r.kept} kept because they already use the portal` : ''}`)
      setUndo(null); reload()
    } catch (e) { toast(e.message, 'error') } finally { setBusy(false) }
  }
  return (
    <div className="card max-w-4xl overflow-x-auto">
      <table className="w-full text-sm">
        <thead className="text-left text-xs text-ink-faint"><tr><th className="px-4 py-2">When</th><th className="px-4 py-2">What</th><th className="px-4 py-2">File</th><th className="px-4 py-2 text-right">Added</th><th className="px-4 py-2" /></tr></thead>
        <tbody>{data.map((d) => (
          <tr key={d.id} className="border-t border-line">
            <td className="whitespace-nowrap px-4 py-2.5">{fmtDateTime(d.createdAt)}<div className="text-xs text-ink-faint">{d.createdBy}{d.college ? ` · ${d.college}` : ''}</div></td>
            <td className="px-4 py-2.5">{d.kind === 'STUDENTS' ? 'Student list' : 'Past placements'}</td>
            <td className="max-w-[16rem] truncate px-4 py-2.5" title={d.fileName}>{d.fileName}</td>
            <td className="num px-4 py-2.5 text-right">{d.created}{d.updated ? <span className="text-ink-faint"> +{d.updated} upd.</span> : ''}</td>
            <td className="px-4 py-2.5 text-right">{d.undoneAt
              ? <Pill tone="grey">Undone {fmtDateTime(d.undoneAt)}</Pill>
              : <button className="btn-outline py-1 text-sm" onClick={() => setUndo(d)}><Undo2 className="h-4 w-4" />Undo</button>}</td>
          </tr>
        ))}</tbody>
      </table>
      <Modal open={!!undo} onClose={() => setUndo(null)} title="Undo this import?"
        footer={<><button className="btn-outline" onClick={() => setUndo(null)}>Cancel</button><button className="btn-primary bg-red-600 hover:bg-red-700" disabled={busy} onClick={confirm}>{busy ? 'Undoing…' : 'Undo import'}</button></>}>
        {undo && (undo.kind === 'PLACEMENTS'
          ? <p className="text-sm">All <b>{undo.created}</b> placement records from <b>{undo.fileName}</b> will be removed, and the placement record updated.</p>
          : <p className="text-sm">The <b>{undo.created}</b> students added by <b>{undo.fileName}</b> will be removed, except any who have already signed in, applied or been placed. Changes this file made to existing students stay.</p>)}
      </Modal>
    </div>
  )
}

export default function DataImport() {
  const [params, setParams] = useSearchParams()
  const tab = params.get('tab') || 'students'
  return (
    <div>
      <PageHeader title="Data import" subtitle="Bring in the student list and earlier years’ placements from Excel, so the placement record and reports are complete." />
      <Tabs value={tab} onChange={(t) => setParams({ tab: t })} tabs={[{ value: 'students', label: 'Student list' }, { value: 'placements', label: 'Past placements' }, { value: 'history', label: 'Import history' }]} />
      {tab === 'history' ? <History /> : <Importer key={tab} kind={tab} />}
    </div>
  )
}
