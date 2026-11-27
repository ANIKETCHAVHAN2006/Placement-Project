import { useState } from 'react'
import { FileSpreadsheet, FileText, FileDown } from 'lucide-react'
import { api, qs } from '../lib/api'
import { useAuth } from '../lib/auth'
import { useData, PageLoader, ErrorBox, PageHeader, Stat } from '../components/ui'
import { ChartCard, HBar, VBar, TrendLine, Donut, Funnel } from '../components/charts'
import { fmtLpa, shortDept } from '../lib/format'
import { exportCsv, exportXlsx, exportPdf } from '../lib/exporters'

const YEARS = [2024, 2025, 2026, 2027, 2028]
const AYS = ['2023-24', '2024-25', '2025-26', '2026-27']

export default function Analytics() {
  const { user, meta } = useAuth()
  const coord = user.role === 'COORDINATOR'
  const [f, setF] = useState({ academicYear: '', department: '', college: '', passoutYear: '', company: '', jobType: '' })
  const { data, loading, error, reload } = useData(() => api.get(`/api/analytics/overview${qs(f)}`), [JSON.stringify(f)])
  const companies = useData(() => api.get('/api/companies'))
  const set = (k) => (e) => setF({ ...f, [k]: e.target.value })

  const exportSummary = (kind) => {
    if (!data) return
    const rows = [
      ...data.departmentWise.map((d) => ({ section: 'Department', name: d.department, a: d.total, b: d.placed, c: `${d.percentage}%` })),
      ...data.companyWise.map((c) => ({ section: 'Company', name: c.name, a: '', b: c.count, c: '' })),
      ...data.packageDistribution.map((p) => ({ section: 'Package range', name: p.range, a: '', b: p.count, c: '' })),
    ]
    const cols = [{ key: 'section', label: 'Section' }, { key: 'name', label: 'Name' }, { key: 'a', label: 'Students' }, { key: 'b', label: 'Placed / offers' }, { key: 'c', label: 'Placement %' }]
    const name = `placement-report-${new Date().toISOString().slice(0, 10)}`
    if (kind === 'csv') exportCsv(name, rows, cols)
    else if (kind === 'xlsx') exportXlsx(name, rows, cols)
    else exportPdf(name, `Placement report${coord ? ` - ${user.department}` : ''}`, rows, cols)
  }

  return (
    <div>
      <PageHeader title={coord ? `${user.department} analytics` : 'Placement analytics'}
        subtitle="Placement percentage counts students currently in the system. Offers, packages and trends include past batches."
        actions={<>
          <button className="btn-outline" onClick={() => exportSummary('xlsx')}><FileSpreadsheet className="h-4 w-4" />Excel</button>
          <button className="btn-outline" onClick={() => exportSummary('csv')}><FileDown className="h-4 w-4" />CSV</button>
          <button className="btn-outline" onClick={() => exportSummary('pdf')}><FileText className="h-4 w-4" />PDF</button>
        </>} />

      <div className="card mb-6 grid gap-3 p-3 sm:grid-cols-3 lg:grid-cols-6">
        <select className="input" value={f.academicYear} onChange={set('academicYear')} aria-label="Academic year"><option value="">All academic years</option>{AYS.map((a) => <option key={a}>{a}</option>)}</select>
        {!coord && <select className="input" value={f.department} onChange={set('department')} aria-label="Department"><option value="">All departments</option>{meta.departments.map((d) => <option key={d} value={d}>{shortDept(d)}</option>)}</select>}
        <select className="input" value={f.college} onChange={set('college')} aria-label="College"><option value="">All colleges</option>{meta.colleges.map((c) => <option key={c}>{c}</option>)}</select>
        <select className="input" value={f.passoutYear} onChange={set('passoutYear')} aria-label="Pass-out year"><option value="">All pass-out years</option>{YEARS.map((y) => <option key={y}>{y}</option>)}</select>
        <select className="input" value={f.company} onChange={set('company')} aria-label="Company"><option value="">All companies</option>{(companies.data || []).map((c) => <option key={c.company.id}>{c.company.name}</option>)}</select>
        <select className="input" value={f.jobType} onChange={set('jobType')} aria-label="Job type"><option value="">Full-time and internships</option><option value="FULL_TIME">Full-time</option><option value="INTERNSHIP">Internships</option></select>
      </div>

      {loading && !data ? <PageLoader /> : error ? <ErrorBox error={error} onRetry={reload} /> : (
        <div className={`space-y-6 ${loading ? 'opacity-60' : ''}`}>
          <div className="grid grid-cols-2 gap-3 md:grid-cols-4 xl:grid-cols-6">
            <Stat label="Students" value={data.totalStudents} hint={`${data.eligibleStudents} eligible`} />
            <Stat label="Registered" value={data.registeredStudents} hint={`${data.totalApplications} applications`} />
            <Stat label="Placed" value={data.placedStudents} tone="open" hint={`${data.totalOffers} offers in total`} />
            <Stat label="Placement %" value={`${data.placementPercentage}%`} tone="indigo" />
            <Stat label="Companies visited" value={data.companiesVisited} hint={`${data.totalCompanies} in database`} />
            <Stat label="Internship drives" value={data.internshipOpportunities} hint={`${data.internshipOffers} internship offers`} />
          </div>
          <div className="grid grid-cols-2 gap-3 md:grid-cols-4">
            <Stat label="Highest package" value={fmtLpa(data.highestPackage)} />
            <Stat label="Average package" value={fmtLpa(data.averagePackage)} />
            <Stat label="Median package" value={fmtLpa(data.medianPackage)} />
            <Stat label="Lowest package" value={fmtLpa(data.lowestPackage)} />
          </div>

          <div className="grid gap-6 lg:grid-cols-2">
            <ChartCard title="Placements by department" subtitle="Placed students as a share of each department’s students"
              rows={data.departmentWise.map((d) => ({ ...d, short: shortDept(d.department) }))}
              columns={[{ key: 'department', label: 'Department' }, { key: 'total', label: 'Students' }, { key: 'placed', label: 'Placed' }, { key: 'percentage', label: '%' }]}>
              <HBar data={data.departmentWise.map((d) => ({ ...d, short: shortDept(d.department) }))} x="percentage" y="short" unit="%" valueLabel="Placed" />
            </ChartCard>
            <ChartCard title="Offers by company" subtitle="Top recruiters for the current filters" rows={data.companyWise}
              columns={[{ key: 'name', label: 'Company' }, { key: 'count', label: 'Offers' }]}>
              <HBar data={data.companyWise} x="count" y="name" valueLabel="Offers" />
            </ChartCard>
            <ChartCard title="Offers per year" rows={data.yearTrend}
              columns={[{ key: 'year', label: 'Year' }, { key: 'offers', label: 'Offers' }, { key: 'averagePackage', label: 'Avg LPA' }]}>
              <TrendLine data={data.yearTrend} x="year" y="offers" valueLabel="Offers" />
            </ChartCard>
            <ChartCard title="Package distribution" subtitle="Full-time offers" rows={data.packageDistribution}
              columns={[{ key: 'range', label: 'Range' }, { key: 'count', label: 'Offers' }]}>
              <VBar data={data.packageDistribution} x="range" y="count" valueLabel="Offers" />
            </ChartCard>
            <ChartCard title="Internship vs full-time" subtitle="Offers by type" rows={data.offerTypes}
              columns={[{ key: 'type', label: 'Type' }, { key: 'count', label: 'Offers' }]} height={220}>
              <Donut data={data.offerTypes} name="type" value="count" />
            </ChartCard>
            <ChartCard title="Placement funnel" subtitle="Applications at each stage" rows={data.funnel}
              columns={[{ key: 'stage', label: 'Stage' }, { key: 'count', label: 'Applications' }]} height={220}>
              <Funnel data={data.funnel} />
            </ChartCard>
            <ChartCard title="Internship conversion" subtitle="Internship to PPO to full-time offer" rows={data.internshipConversion}
              columns={[{ key: 'stage', label: 'Stage' }, { key: 'count', label: 'Students' }]} height={160}>
              <Funnel data={data.internshipConversion} />
            </ChartCard>
          </div>
        </div>
      )}
    </div>
  )
}
