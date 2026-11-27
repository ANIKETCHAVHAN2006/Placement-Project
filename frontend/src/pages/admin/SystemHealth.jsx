import { useState } from 'react'
import { Link } from 'react-router-dom'
import { CheckCircle2, AlertTriangle, XCircle, MinusCircle, RefreshCw, Send, ShieldAlert } from 'lucide-react'
import { api } from '../../lib/api'
import { useData, PageLoader, ErrorBox, useToast } from '../../components/ui'
import { fmtDateTime } from '../../lib/format'

const LOOK = {
  OK: { icon: CheckCircle2, cls: 'text-emerald-600', label: 'OK' },
  WARN: { icon: AlertTriangle, cls: 'text-amber-600', label: 'Keep an eye on it' },
  FAIL: { icon: XCircle, cls: 'text-red-600', label: 'Problem' },
  OFF: { icon: MinusCircle, cls: 'text-ink-faint', label: 'Not checked here' },
}

/** Settings → System health: the checks behind the problem-alert emails. */
export default function SystemHealth() {
  const toast = useToast()
  const { data, loading, error, reload, setData } = useData(() => api.get('/api/admin/health'))
  const [busy, setBusy] = useState(null)
  if (loading) return <PageLoader />
  if (error) return <ErrorBox error={error} onRetry={reload} />
  const runNow = async () => {
    setBusy('run')
    try { const r = await api.post('/api/admin/health/run'); setData(r) } catch (e) { toast(e.message, 'error') } finally { setBusy(null) }
  }
  const test = async () => {
    setBusy('test')
    try {
      const r = await api.post('/api/admin/health/test-alert')
      toast(r.sent ? `Test alert sent to ${r.recipients.join(', ')}` : 'No email sent: no mail server or no recipients set up', r.sent ? undefined : 'error')
    } catch (e) { toast(e.message, 'error') } finally { setBusy(null) }
  }
  const failing = data.checks.filter((c) => c.status === 'FAIL').length
  return (
    <div className="max-w-3xl space-y-4">
      <section className="card divide-y divide-line">
        <div className="flex flex-wrap items-center gap-3 p-4">
          <div className="mr-auto">
            <h2 className="font-semibold">{failing ? `${failing} ${failing === 1 ? 'problem needs' : 'problems need'} attention` : 'Everything is working'}</h2>
            <p className="text-xs text-ink-faint">Checked every 10 minutes{data.lastRun ? `; last at ${fmtDateTime(data.lastRun)}` : ''}</p>
          </div>
          <button className="btn-outline py-1.5 text-sm" disabled={!!busy} onClick={runNow}><RefreshCw className={`h-4 w-4 ${busy === 'run' ? 'animate-spin' : ''}`} />Check now</button>
        </div>
        {data.checks.map((c) => {
          const L = LOOK[c.status]
          return (
            <div key={c.key} className="flex gap-3 p-4">
              <L.icon className={`mt-0.5 h-5 w-5 shrink-0 ${L.cls}`} aria-hidden />
              <div className="min-w-0 flex-1">
                <div className="flex flex-wrap items-baseline gap-x-2"><b className="text-sm">{c.name}</b><span className={`text-xs font-semibold ${L.cls}`}>{L.label}</span>
                  {c.status !== 'OK' && c.status !== 'OFF' && c.since && <span className="text-xs text-ink-faint">since {fmtDateTime(c.since)}</span>}</div>
                <p className="break-words text-sm text-ink-soft">{c.detail}</p>
              </div>
            </div>
          )
        })}
      </section>
      <section className="card flex flex-wrap items-start gap-3 p-4 text-sm">
        <div className="mr-auto max-w-xl">
          <b>Problem alerts</b>
          <p className="text-ink-soft">{data.recipients.length
            ? <>When a check turns red, an email goes to <b>{data.recipients.join(', ')}</b>, again every 12 hours while it lasts, and once more when it’s fixed.</>
            : <>Nobody gets alert emails yet: add an email address to an admin account, or set <code>APP_ALERT_EMAILS</code> on the server.</>}</p>
          <p className="mt-1 text-xs text-ink-faint">If the whole site is down it can’t email anyone, so also add a free outside monitor (for example UptimeRobot) on <code>/api/public/health</code>, as described in deploy/DEPLOY.md.</p>
        </div>
        <button className="btn-outline py-1.5 text-sm" disabled={!!busy || !data.recipients.length} onClick={test}><Send className="h-4 w-4" />Send a test alert</button>
      </section>
    </div>
  )
}

/** Red strip on the admin dashboard while any check is failing. */
export function HealthBanner() {
  const { data } = useData(() => api.get('/api/admin/health').catch(() => null))
  const failing = data?.checks?.filter((c) => c.status === 'FAIL') || []
  if (!failing.length) return null
  return (
    <Link to="/admin/settings?tab=health" className="card flex items-center gap-3 border-red-200 bg-red-50 p-4 text-sm hover:border-red-300">
      <ShieldAlert className="h-5 w-5 shrink-0 text-red-600" />
      <span><b>{failing.map((c) => c.name).join(', ')}</b> {failing.length === 1 ? 'needs' : 'need'} attention. <span className="text-red-700 underline">See system health</span></span>
    </Link>
  )
}
