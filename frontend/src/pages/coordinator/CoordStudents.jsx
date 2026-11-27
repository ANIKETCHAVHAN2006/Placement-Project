import { useState } from 'react'
import { api } from '../../lib/api'
import { useData, PageLoader, ErrorBox, PageHeader, Pill } from '../../components/ui'
import { PSTATUS } from '../admin/AdminStudents'
import { exportXlsx } from '../../lib/exporters'

export default function CoordStudents() {
  const { data, loading, error, reload } = useData(() => api.get('/api/coordinator/students'))
  const [q, setQ] = useState('')
  if (loading) return <PageLoader />
  if (error) return <ErrorBox error={error} onRetry={reload} />
  const list = data.filter((x) => !q || `${x.student.name} ${x.student.prn}`.toLowerCase().includes(q.toLowerCase()))
  const cols = [{ key: 'p', label: 'PRN', value: (r) => r.student.prn }, { key: 'n', label: 'Name', value: (r) => r.student.name }, { key: 'y', label: 'Pass-out', value: (r) => r.student.passoutYear },
    { key: 'c', label: 'CGPA', value: (r) => r.student.cgpa }, { key: 'a', label: 'Applications', value: (r) => r.applications }, { key: 's', label: 'Status', value: (r) => PSTATUS[r.student.placementStatus][1] }]
  return (
    <div>
      <PageHeader title="Students" subtitle="Everyone in your department and how far they’ve got." actions={<button className="btn-outline" onClick={() => exportXlsx('department-students', list, cols)}>Excel</button>} />
      <input className="input mb-4 max-w-sm" placeholder="Search name or PRN" value={q} onChange={(e) => setQ(e.target.value)} />
      <div className="card table-wrap">
        <table className="tbl">
          <thead><tr><th>Student</th><th>Batch</th><th>CGPA</th><th>Backlogs</th><th className="text-right">Applications</th><th className="text-right">Selected</th><th>Status</th></tr></thead>
          <tbody>
            {list.map(({ student: s, applications, selected }) => (
              <tr key={s.id}>
                <td><div className="font-semibold">{s.name}</div><div className="num text-xs text-ink-faint">{s.prn}, {s.college}</div></td>
                <td className="num">{s.passoutYear}</td><td className="num">{s.cgpa}</td><td className="num">{s.totalBacklogs}</td>
                <td className="num text-right">{applications}</td><td className="num text-right">{selected}</td>
                <td><Pill tone={PSTATUS[s.placementStatus][0]}>{PSTATUS[s.placementStatus][1]}</Pill></td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  )
}
