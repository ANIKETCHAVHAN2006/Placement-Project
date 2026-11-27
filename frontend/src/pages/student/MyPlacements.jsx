import { useState } from 'react'
import { Link } from 'react-router-dom'
import { Award } from 'lucide-react'
import { api } from '../../lib/api'
import { useAuth } from '../../lib/auth'
import { useData, PageLoader, ErrorBox, PageHeader, Empty, CompanyLogo, useToast } from '../../components/ui'
import { fmtDate, JOB_TYPES } from '../../lib/format'
import PosterPreview from '../../poster/PosterPreview'
import { TEMPLATES, packageText } from '../../poster/renderPoster'

function PublicConsent() {
  const toast = useToast()
  const { data, setData } = useData(() => api.get('/api/student/gallery-consent'), [])
  if (!data) return null
  const change = async (consent) => { try { setData(await api.put('/api/student/gallery-consent', { consent })); toast(consent ? 'You’ll appear on the public placed-students page' : 'Removed from the public page') } catch (e) { toast(e.message, 'error') } }
  return (
    <label className="card mb-5 flex items-start gap-3 p-4 text-sm">
      <input type="checkbox" className="mt-0.5 accent-indigo-600" checked={data.consent} onChange={(e) => change(e.target.checked)} />
      <span><b>Show me on the college website’s “Placed students” page.</b> <span className="text-ink-soft">Only your name, branch, company and role are shown, never your package or contact details. You can turn this off any time.</span> <Link to="/placed" className="font-semibold text-indigo-600">See the page</Link></span>
    </label>
  )
}

export default function MyPlacements() {
  const { meta } = useAuth()
  const { data, loading, error, reload } = useData(() => api.get('/api/student/placements'))
  const [template, setTemplate] = useState('minimal')
  const [sel, setSel] = useState(0)
  if (loading) return <PageLoader />
  if (error) return <ErrorBox error={error} onRetry={reload} />
  if (!data.length) return (
    <div><PageHeader title="My placements" />
      <Empty icon={Award} title="No offers yet" action={<Link to="/opportunities" className="btn-primary">Find opportunities</Link>}>
        When the placement cell records your selection, your offer and announcement poster appear here.
      </Empty></div>
  )
  const p = data[Math.min(sel, data.length - 1)]
  const poster = {
    studentName: p.studentName, department: p.department, packageText: packageText(p), location: p.location,
    companyName: p.companyName, companyLogo: p.company?.logoUrl, collegeLogo: meta.settings.collegeLogoUrl, collegeName: meta.settings.collegeShortName,
  }
  return (
    <div>
      <PageHeader title="My placements" subtitle="Your offers and your official announcement poster." />
      <PublicConsent />
      <div className="grid gap-6 lg:grid-cols-[1fr_420px]">
        <div className="space-y-3">
          {data.map((x, i) => (
            <button key={x.id} onClick={() => setSel(i)} className={`card flex w-full items-center gap-4 p-4 text-left ${i === sel ? 'border-indigo-500 ring-2 ring-indigo-100' : ''}`}>
              <CompanyLogo company={x.company || { name: x.companyName }} />
              <div className="min-w-0 flex-1">
                <div className="font-display text-lg font-semibold">{x.companyName}</div>
                <div className="text-sm text-ink-soft">{x.role}, {JOB_TYPES[x.jobType]}. {x.location}</div>
                {x.joiningDate && <div className="text-xs text-ink-faint">Joining {fmtDate(x.joiningDate)}</div>}
              </div>
              <div className="num font-display text-xl font-bold text-open">{packageText(x)}</div>
            </button>
          ))}
        </div>
        <div>
          <label className="mb-3 block"><span className="label">Poster style</span>
            <select className="input" value={template} onChange={(e) => setTemplate(e.target.value)}>{TEMPLATES.map((t) => <option key={t.id} value={t.id}>{t.name}</option>)}</select>
          </label>
          <PosterPreview data={poster} template={template} />
        </div>
      </div>
    </div>
  )
}
