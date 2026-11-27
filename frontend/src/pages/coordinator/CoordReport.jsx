import { api } from '../../lib/api'
import { useData, PageLoader, ErrorBox, PageHeader } from '../../components/ui'
import { ReportFrame } from '../admin/WeeklyReport'

/** The coordinator's own branch report (the same one the head of department gets on Monday). */
export default function CoordReport() {
  const { data, loading, error, reload } = useData(() => api.get('/api/coordinator/weekly-report'), [])
  if (loading) return <PageLoader />
  if (error) return <ErrorBox error={error} onRetry={reload} />
  return (
    <div>
      <PageHeader title="Weekly report" subtitle="Last week for your branch, as the head of department receives it on Monday morning." />
      <ReportFrame html={data.html} />
    </div>
  )
}
