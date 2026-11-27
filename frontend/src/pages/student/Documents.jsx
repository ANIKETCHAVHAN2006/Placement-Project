import { useRef, useState } from 'react'
import { FileText, Upload, Eye, Download, RefreshCw, Trash2, Star, ShieldCheck, Lock } from 'lucide-react'
import { api, fetchBlobUrl, downloadPrivate } from '../../lib/api'
import { useData, PageLoader, ErrorBox, PageHeader, Pill, Modal, Field, useToast } from '../../components/ui'
import { fmtDate, fmtSize } from '../../lib/format'

const ACADEMIC = ['10th Marksheet', '12th Marksheet', 'Diploma Marksheet', 'Semester Marksheet', 'Consolidated Marksheet', 'Degree Certificate', 'College ID', 'Other required document']
const OTHER = ['Internship certificate', 'Experience certificate', 'Project report', 'Other placement document']
const ACCEPT = '.pdf,.png,.jpg,.jpeg,.doc,.docx'
const TYPES = ['application/pdf', 'image/png', 'image/jpeg', 'application/msword', 'application/vnd.openxmlformats-officedocument.wordprocessingml.document']

function Verification({ s }) {
  return s === 'VERIFIED' ? <Pill tone="open"><ShieldCheck className="h-3 w-3" />Verified</Pill> : s === 'REJECTED' ? <Pill tone="due">Rejected</Pill> : <Pill tone="soon">Pending check</Pill>
}

export default function Documents() {
  const toast = useToast()
  const { data, loading, error, reload } = useData(() => api.get('/api/student/documents'))
  const [upload, setUpload] = useState(null) // { category }
  const [file, setFile] = useState(null)
  const [docType, setDocType] = useState('')
  const [label, setLabel] = useState('')
  const [busy, setBusy] = useState(false)
  const [err, setErr] = useState(null)
  const [preview, setPreview] = useState(null)
  const replaceRef = useRef(null)
  const [replacing, setReplacing] = useState(null)

  const check = (f) => {
    if (!f) return 'Choose a file'
    if (!TYPES.includes(f.type)) return 'Only PDF, PNG, JPG and Word files are allowed'
    if (f.size > 10 * 1024 * 1024) return 'Files must be 10 MB or smaller'
    return null
  }

  const startUpload = (category) => { setUpload({ category }); setFile(null); setLabel(''); setErr(null); setDocType(category === 'ACADEMIC' ? ACADEMIC[0] : category === 'OTHER' ? OTHER[0] : 'Resume') }
  const doUpload = async () => {
    const problem = check(file)
    if (problem) return setErr(new Error(problem))
    const fd = new FormData()
    fd.append('file', file); fd.append('category', upload.category); fd.append('docType', docType); if (label) fd.append('label', label)
    setBusy(true); setErr(null)
    try { await api.post('/api/student/documents', fd); toast('Uploaded'); setUpload(null); reload() } catch (e) { setErr(e) } finally { setBusy(false) }
  }
  const doReplace = async (f) => {
    const problem = check(f)
    if (problem) return toast(problem, 'error')
    const fd = new FormData(); fd.append('file', f)
    try { await api.put(`/api/student/documents/${replacing.id}`, fd); toast('Replaced'); reload() } catch (e) { toast(e.message, 'error') }
  }
  const remove = async (d) => {
    if (!window.confirm(`Delete “${d.label}”? This cannot be undone.`)) return
    try { await api.del(`/api/student/documents/${d.id}`); toast('Deleted'); reload() } catch (e) { toast(e.message, 'error') }
  }
  const makeDefault = async (d) => { try { await api.post(`/api/student/documents/${d.id}/default`); reload() } catch (e) { toast(e.message, 'error') } }
  const open = async (d) => {
    try { setPreview({ d, url: await fetchBlobUrl(`/api/student/documents/${d.id}/download?inline=true`) }) } catch (e) { toast(e.message, 'error') }
  }

  if (loading) return <PageLoader />
  if (error) return <ErrorBox error={error} onRetry={reload} />
  const groups = [
    ['RESUME', 'Resumes', 'Keep up to five versions, such as one per role, and choose which one to send each time you register.'],
    ['ACADEMIC', 'Academic documents', 'Marksheets, certificates and your college ID. The placement cell verifies these.'],
    ['OTHER', 'Other documents', 'Internship and experience certificates, project reports.'],
  ]

  return (
    <div>
      <PageHeader title="My documents" subtitle="Only you and the placement cell can open these files. They are encrypted on the server." />
      <p className="mb-6 flex items-center gap-2 text-sm text-ink-soft"><Lock className="h-4 w-4 text-indigo-600" />PDF, PNG, JPG or Word files, up to 10 MB each.</p>
      <input ref={replaceRef} type="file" accept={ACCEPT} className="hidden" onChange={(e) => { const f = e.target.files[0]; e.target.value = ''; if (f) doReplace(f) }} />

      <div className="space-y-8">
        {groups.map(([cat, title, help]) => {
          const docs = data.filter((d) => d.category === cat)
          return (
            <section key={cat}>
              <div className="mb-3 flex flex-wrap items-end justify-between gap-2">
                <div><h2 className="h-section">{title}</h2><p className="text-sm text-ink-soft">{help}</p></div>
                <button className="btn-primary" onClick={() => startUpload(cat)} disabled={cat === 'RESUME' && docs.length >= 5}><Upload className="h-4 w-4" />Upload</button>
              </div>
              {docs.length === 0 ? <div className="rounded-xl2 border border-dashed border-line px-4 py-6 text-center text-sm text-ink-faint">Nothing uploaded yet.</div> : (
                <div className="card divide-y divide-line">
                  {docs.map((d) => (
                    <div key={d.id} className="flex flex-col gap-3 px-4 py-3 sm:flex-row sm:items-center">
                      <div className="flex min-w-0 flex-1 items-center gap-3">
                        <FileText className="h-8 w-8 shrink-0 text-indigo-200" />
                        <div className="min-w-0">
                          <div className="flex flex-wrap items-center gap-2 font-semibold">
                            <span className="truncate">{d.label}</span>
                            {d.defaultResume && <Pill tone="indigo"><Star className="h-3 w-3" />Default</Pill>}
                            {cat !== 'RESUME' && <Verification s={d.verificationStatus} />}
                          </div>
                          <div className="num truncate text-xs text-ink-faint">{d.docType}, {d.fileName}, {fmtSize(d.sizeBytes)}, uploaded {fmtDate(d.uploadedAt)}</div>
                        </div>
                      </div>
                      <div className="flex flex-wrap gap-1">
                        <button className="btn-ghost px-2.5 py-1.5" onClick={() => open(d)}><Eye className="h-4 w-4" />Preview</button>
                        <button className="btn-ghost px-2.5 py-1.5" onClick={() => downloadPrivate(`/api/student/documents/${d.id}/download`, d.fileName)}><Download className="h-4 w-4" />Download</button>
                        <button className="btn-ghost px-2.5 py-1.5" onClick={() => { setReplacing(d); replaceRef.current.click() }}><RefreshCw className="h-4 w-4" />Replace</button>
                        {cat === 'RESUME' && !d.defaultResume && <button className="btn-ghost px-2.5 py-1.5" onClick={() => makeDefault(d)}><Star className="h-4 w-4" />Make default</button>}
                        <button className="btn-ghost px-2.5 py-1.5 hover:bg-due-bg hover:text-due" onClick={() => remove(d)} aria-label={`Delete ${d.label}`}><Trash2 className="h-4 w-4" /></button>
                      </div>
                    </div>
                  ))}
                </div>
              )}
            </section>
          )
        })}
      </div>

      <Modal open={!!upload} onClose={() => setUpload(null)} title={upload?.category === 'RESUME' ? 'Upload a resume' : 'Upload a document'}
        footer={<><button className="btn-ghost" onClick={() => setUpload(null)}>Cancel</button><button className="btn-primary" onClick={doUpload} disabled={busy}>{busy ? 'Uploading…' : 'Upload'}</button></>}>
        <div className="space-y-4">
          {upload?.category !== 'RESUME' && (
            <Field label="Document type">
              <select className="input" value={docType} onChange={(e) => setDocType(e.target.value)}>
                {(upload?.category === 'ACADEMIC' ? ACADEMIC : OTHER).map((t) => <option key={t}>{t}</option>)}
              </select>
            </Field>
          )}
          <Field label="Name" hint={upload?.category === 'RESUME' ? 'For example “Mechanical Design Resume”. This is what you pick when registering.' : 'Optional. Defaults to the file name.'}>
            <input className="input" value={label} onChange={(e) => setLabel(e.target.value)} />
          </Field>
          <Field label="File"><input type="file" accept={ACCEPT} className="input py-1.5" onChange={(e) => setFile(e.target.files[0])} /></Field>
          <ErrorBox error={err} />
        </div>
      </Modal>

      <Modal wide open={!!preview} onClose={() => { URL.revokeObjectURL(preview.url); setPreview(null) }} title={preview?.d.label || ''}>
        {preview && (preview.d.contentType.startsWith('image/')
          ? <img src={preview.url} alt={preview.d.label} className="mx-auto max-h-[70vh]" />
          : preview.d.contentType === 'application/pdf'
            ? <iframe src={preview.url} title={preview.d.label} className="h-[70vh] w-full rounded-lg border border-line" />
            : <p className="text-sm">Word files can’t be previewed in the browser. <button className="font-semibold text-indigo-600" onClick={() => downloadPrivate(`/api/student/documents/${preview.d.id}/download`, preview.d.fileName)}>Download it</button> instead.</p>)}
      </Modal>
    </div>
  )
}
