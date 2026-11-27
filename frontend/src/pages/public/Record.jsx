import { useState } from 'react'
import { ResponsiveContainer, BarChart, Bar, XAxis, YAxis, Tooltip, CartesianGrid, LineChart, Line, Legend } from 'recharts'
import { api } from '../../lib/api'
import { useData, PageLoader, ErrorBox } from '../../components/ui'
import { shortDept } from '../../lib/format'
import PublicLayout from '../../components/PublicLayout'

const lpa = (v) => (v == null ? '—' : `₹${Number(v).toLocaleString('en-IN', { maximumFractionDigits: 2 })} LPA`)

function Big({ label, value, note }) {
  return <div className="card p-5"><div className="text-sm text-ink-soft">{label}</div><div className="num mt-1 font-display text-[28px] font-extrabold leading-none">{value}</div>{note && <div className="mt-1 text-xs text-ink-faint">{note}</div>}</div>
}

export default function Record() {
  const [batch, setBatch] = useState('')
  const { data, loading, error, reload } = useData(() => api.get(`/api/public/site/record${batch ? `?batch=${batch}` : ''}`), [batch])
  return (
    <PublicLayout>
      <section className="mx-auto max-w-6xl px-4 py-10 sm:px-6">
        <div className="mb-6 flex flex-wrap items-end justify-between gap-3">
          <div><h1 className="font-display text-[34px] font-extrabold tracking-tight">Placement record</h1><p className="text-ink-soft">Full-time offers by pass-out batch. Each student counts once, at their best offer.</p></div>
          {data?.batches?.length > 0 && <select className="input w-auto" value={batch || data.batch} onChange={(e) => setBatch(e.target.value)} aria-label="Batch">{data.batches.map((b) => <option key={b} value={b}>Batch {b}{b > data.currentYear ? ' (in progress)' : ''}</option>)}</select>}
        </div>
        {loading ? <PageLoader /> : error ? <ErrorBox error={error} onRetry={reload} /> : !data.summary ? <p className="text-ink-soft">Results will appear here once placements are recorded.</p> : <>
          {data.inProgress && <p className="mb-3 rounded-lg bg-soon-bg px-3 py-2 text-sm text-soon">Batch {data.batch} is still being placed. These numbers will grow as drives finish.</p>}
          <div className="grid grid-cols-2 gap-3 lg:grid-cols-4">
            <Big label="Students placed" value={`${data.summary.placed}`} note={data.summary.placementPercent != null ? `of ${data.summary.students} seeking placement (${data.summary.placementPercent}%)` : 'Batch size not available'} />
            <Big label="Highest package" value={lpa(data.summary.highestLpa)} />
            <Big label="Median package" value={lpa(data.summary.medianLpa)} note={`Average ${lpa(data.summary.averageLpa)}`} />
            <Big label="Offers" value={data.summary.offers} note={`${data.summary.companies} companies${data.summary.internships ? `, plus ${data.summary.internships} internships` : ''}`} />
          </div>
          <div className="mt-6 grid gap-6 lg:grid-cols-2">
            <div className="card p-5">
              <h2 className="h-section mb-3">Branch-wise placement (%)</h2>
              <ResponsiveContainer width="100%" height={260}>
                <BarChart data={data.departments.map((d) => ({ name: shortDept(d.department), pct: d.stats.placementPercent }))} margin={{ left: -20 }}>
                  <CartesianGrid strokeDasharray="3 3" vertical={false} stroke="#E4E7EF" /><XAxis dataKey="name" tick={{ fontSize: 12 }} /><YAxis domain={[0, 100]} tick={{ fontSize: 12 }} />
                  <Tooltip formatter={(v) => `${v}%`} /><Bar dataKey="pct" name="Placed" fill="#3A3FD1" radius={[6, 6, 0, 0]} />
                </BarChart>
              </ResponsiveContainer>
            </div>
            <div className="card p-5">
              <h2 className="h-section mb-3">Year on year</h2>
              <ResponsiveContainer width="100%" height={260}>
                <LineChart data={data.trend.map((t) => ({ ...t, batch: String(t.batch) }))} margin={{ left: -10, right: -10 }}>
                  <CartesianGrid strokeDasharray="3 3" stroke="#E4E7EF" /><XAxis dataKey="batch" tick={{ fontSize: 12 }} padding={{ left: 20, right: 20 }} />
                  <YAxis yAxisId="pct" domain={[0, 100]} tick={{ fontSize: 12 }} unit="%" /><YAxis yAxisId="lpa" orientation="right" tick={{ fontSize: 12 }} />
                  <Tooltip /><Legend />
                  <Line yAxisId="pct" type="linear" connectNulls={false} dataKey="placementPercent" name="Placed %" stroke="#3A3FD1" strokeWidth={2} dot isAnimationActive={false} />
                  <Line yAxisId="lpa" type="linear" dataKey="medianLpa" name="Median LPA" stroke="#0E8A5F" strokeWidth={2} dot isAnimationActive={false} />
                </LineChart>
              </ResponsiveContainer>
            </div>
          </div>
          <div className="card table-wrap mt-6">
            <table className="tbl">
              <thead><tr><th>Branch</th><th>Students</th><th>Placed</th><th>Placed %</th><th>Median</th><th>Highest</th></tr></thead>
              <tbody>{data.departments.map((d) => (
                <tr key={d.department}><td className="font-semibold">{d.department}</td><td className="num">{d.stats.students}</td><td className="num">{d.stats.placed}</td><td className="num">{d.stats.placementPercent != null ? `${d.stats.placementPercent}%` : '—'}</td><td className="num">{lpa(d.stats.medianLpa)}</td><td className="num">{lpa(d.stats.highestLpa)}</td></tr>
              ))}</tbody>
            </table>
          </div>
          {data.topRecruiters.length > 0 && <p className="mt-4 text-sm text-ink-soft"><b className="text-ink">Top recruiters this batch:</b> {data.topRecruiters.map((r) => `${r.company} (${r.offers})`).join(', ')}</p>}
          <p className="mt-2 text-xs text-ink-faint">Students who chose higher studies or opted out of placement are not counted. Figures update as results are recorded.</p>
        </>}
      </section>
    </PublicLayout>
  )
}
