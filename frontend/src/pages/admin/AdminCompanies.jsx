import { useState } from 'react'
import { Link } from 'react-router-dom'
import { Plus, Pencil, Trash2, Upload } from 'lucide-react'
import { api } from '../../lib/api'
import { useData, PageLoader, ErrorBox, PageHeader, CompanyLogo, Modal, Field, useToast } from '../../components/ui'
import { exportXlsx, exportCsv, exportPdf } from '../../lib/exporters'

const EMPTY = { name: '', industry: '', sector: '', whatTheyDo: '', description: '', website: '', headquarters: '', location: '', companySize: '' }

export function CompanyForm({ value, onChange }) {
  const set = (k) => (e) => onChange({ ...value, [k]: e.target.value })
  return (
    <div className="grid gap-3 sm:grid-cols-2">
      <Field label="Company name" className="sm:col-span-2"><input className="input" value={value.name} onChange={set('name')} required /></Field>
      <Field label="Industry"><input className="input" value={value.industry || ''} onChange={set('industry')} placeholder="Automotive" /></Field>
      <Field label="Sector"><input className="input" value={value.sector || ''} onChange={set('sector')} /></Field>
      <Field label="What the company does" className="sm:col-span-2"><input className="input" value={value.whatTheyDo || ''} onChange={set('whatTheyDo')} placeholder="Automotive component design and manufacturing" /></Field>
      <Field label="Description" className="sm:col-span-2"><textarea className="input min-h-[80px]" value={value.description || ''} onChange={set('description')} /></Field>
      <Field label="Website"><input className="input" value={value.website || ''} onChange={set('website')} placeholder="https://" /></Field>
      <Field label="Company size"><input className="input" value={value.companySize || ''} onChange={set('companySize')} placeholder="1000-5000" /></Field>
      <Field label="Headquarters"><input className="input" value={value.headquarters || ''} onChange={set('headquarters')} /></Field>
      <Field label="Location (main office for students)"><input className="input" value={value.location || ''} onChange={set('location')} /></Field>
    </div>
  )
}

export default function AdminCompanies() {
  const toast = useToast()
  const { data, loading, error, reload } = useData(() => api.get('/api/companies'))
  const [edit, setEdit] = useState(null)
  const [logo, setLogo] = useState(null)
  const [busy, setBusy] = useState(false)
  const [err, setErr] = useState(null)
  const [q, setQ] = useState('')

  const save = async () => {
    setBusy(true); setErr(null)
    try {
      const saved = edit.id ? await api.put(`/api/admin/companies/${edit.id}`, edit) : await api.post('/api/admin/companies', edit)
      if (logo) { const fd = new FormData(); fd.append('file', logo); await api.post(`/api/admin/companies/${saved.id}/logo`, fd) }
      toast(edit.id ? 'Company updated' : 'Company added'); setEdit(null); setLogo(null); reload()
    } catch (e) { setErr(e) } finally { setBusy(false) }
  }
  const remove = async (c) => {
    if (!window.confirm(`Delete ${c.name}?`)) return
    try { await api.del(`/api/admin/companies/${c.id}`); toast('Company deleted'); reload() } catch (e) { toast(e.message, 'error') }
  }
  const cols = [{ key: 'name', label: 'Company', value: (r) => r.company.name }, { key: 'industry', label: 'Industry', value: (r) => r.company.industry },
    { key: 'location', label: 'Location', value: (r) => r.company.location }, { key: 'website', label: 'Website', value: (r) => r.company.website },
    { key: 'sel', label: 'Students selected', value: (r) => r.studentsSelected }, { key: 'yrs', label: 'Years visited', value: (r) => r.yearsVisited.join(' ') }]

  if (loading) return <PageLoader />
  if (error) return <ErrorBox error={error} onRetry={reload} />
  const list = data.filter((x) => !q || x.company.name.toLowerCase().includes(q.toLowerCase()))
  return (
    <div>
      <PageHeader title="Companies" subtitle="The company database students see. Logos appear on cards and posters."
        actions={<>
          <button className="btn-outline" onClick={() => exportXlsx('companies', data, cols)}>Excel</button>
          <button className="btn-outline" onClick={() => exportCsv('companies', data, cols)}>CSV</button>
          <button className="btn-outline" onClick={() => exportPdf('companies', 'Company list', data, cols)}>PDF</button>
          <button className="btn-primary" onClick={() => { setEdit({ ...EMPTY }); setLogo(null); setErr(null) }}><Plus className="h-4 w-4" />Add company</button>
        </>} />
      <input className="input mb-4 max-w-sm" placeholder="Search companies" value={q} onChange={(e) => setQ(e.target.value)} />
      <div className="card table-wrap">
        <table className="tbl">
          <thead><tr><th>Company</th><th>Industry</th><th>Location</th><th className="text-right">Drives</th><th className="text-right">Selected</th><th>Visited</th><th /></tr></thead>
          <tbody>
            {list.map(({ company: c, opportunities, studentsSelected, yearsVisited }) => (
              <tr key={c.id}>
                <td><Link to={`/companies/${c.id}`} className="flex items-center gap-2 font-semibold hover:text-indigo-700"><CompanyLogo company={c} size={30} />{c.name}</Link></td>
                <td className="text-ink-soft">{c.industry}</td>
                <td className="text-ink-soft">{c.location}</td>
                <td className="num text-right">{opportunities}</td>
                <td className="num text-right">{studentsSelected}</td>
                <td className="num text-ink-soft">{yearsVisited.join(', ')}</td>
                <td className="whitespace-nowrap text-right">
                  <button className="btn-ghost p-1.5" onClick={() => { setEdit({ ...c }); setLogo(null); setErr(null) }} aria-label={`Edit ${c.name}`}><Pencil className="h-4 w-4" /></button>
                  <button className="btn-ghost p-1.5 hover:text-due" onClick={() => remove(c)} aria-label={`Delete ${c.name}`}><Trash2 className="h-4 w-4" /></button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      <Modal wide open={!!edit} onClose={() => setEdit(null)} title={edit?.id ? `Edit ${edit.name}` : 'Add company'}
        footer={<><button className="btn-ghost" onClick={() => setEdit(null)}>Cancel</button><button className="btn-primary" onClick={save} disabled={busy || !edit?.name}>{busy ? 'Saving…' : 'Save company'}</button></>}>
        {edit && <>
          <CompanyForm value={edit} onChange={setEdit} />
          <Field label="Logo (PNG, JPG, SVG)" className="mt-3">
            <div className="flex items-center gap-3"><CompanyLogo company={edit} /><input type="file" accept="image/png,image/jpeg,image/svg+xml,image/webp" className="input py-1.5" onChange={(e) => setLogo(e.target.files[0])} /></div>
          </Field>
          <div className="mt-3"><ErrorBox error={err} /></div>
        </>}
      </Modal>
    </div>
  )
}
