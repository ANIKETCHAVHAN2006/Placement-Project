import { Mail, Clock, AlertTriangle } from 'lucide-react'
import { api } from '../../lib/api'
import { useData, PageLoader, ErrorBox, Stat } from '../../components/ui'
import { fmtClock } from '../../lib/format'

const KIND = {
  CODE: 'Login and verification codes',
  URGENT: 'Offers, rounds, account',
  NORMAL: 'Instant alerts',
  DIGEST: 'Daily summaries',
}

/** How much of the daily email allowance the portal has used, and what waits for the morning summary. */
export default function EmailUsage() {
  const { data, loading, error, reload } = useData(() => api.get('/api/admin/email-usage'))
  if (loading) return <PageLoader />
  if (error) return <ErrorBox error={error} onRetry={reload} />
  const pct = Math.min(100, Math.round((data.used / data.limit) * 100))
  const bar = pct >= 85 ? 'bg-red-500' : pct >= 70 ? 'bg-amber-500' : 'bg-emerald-500'
  const marks = [['NORMAL', 'Instant alerts pause'], ['DIGEST', 'Summaries pause'], ['URGENT', 'Urgent pause']]
  return (
    <div className="max-w-3xl space-y-4">
      {!data.mailConfigured && (
        <div className="card flex gap-3 border-amber-300 bg-amber-50 p-4 text-sm">
          <AlertTriangle className="h-5 w-5 shrink-0 text-amber-600" />
          <span>No mail server is set up, so no emails are sent. Students still get in-app and push notifications. See the README (or <code>deploy/DEPLOY.md</code> on the server) to connect the college email account.</span>
        </div>
      )}
      <section className="card space-y-4 p-5">
        <div className="flex items-center gap-2"><Mail className="h-5 w-5 text-indigo-600" /><h2 className="font-semibold">Emails sent in the last 24 hours</h2></div>
        <div>
          <div className="mb-1 flex items-baseline justify-between text-sm">
            <span><b className="num text-2xl">{data.used.toLocaleString('en-IN')}</b> <span className="text-ink-soft">of {data.limit.toLocaleString('en-IN')}</span></span>
            <span className="num text-ink-soft">{pct}%</span>
          </div>
          <div className="relative h-3 overflow-hidden rounded-full bg-line" role="progressbar" aria-valuenow={data.used} aria-valuemin={0} aria-valuemax={data.limit} aria-label="Daily email allowance used">
            <div className={`h-full ${bar}`} style={{ width: `${pct}%` }} />
            {marks.map(([k]) => <span key={k} className="absolute top-0 h-full w-px bg-ink/40" style={{ left: `${(data.caps[k] / data.limit) * 100}%` }} />)}
          </div>
          <ul className="mt-2 flex flex-wrap gap-x-4 gap-y-1 text-xs text-ink-faint">
            {marks.map(([k, label]) => <li key={k}>{label} at <span className="num">{data.caps[k].toLocaleString('en-IN')}</span></li>)}
            <li>Login codes always go out</li>
          </ul>
        </div>
        <div className="grid gap-3 sm:grid-cols-4">
          {Object.entries(KIND).map(([k, label]) => <Stat key={k} label={label} value={(data.byKind[k] || 0).toLocaleString('en-IN')} />)}
        </div>
      </section>
      <section className="card flex items-start gap-3 p-5 text-sm">
        <Clock className="mt-0.5 h-5 w-5 shrink-0 text-indigo-600" />
        <div>
          <b className="num">{data.waitingForSummary.toLocaleString('en-IN')}</b> updates are waiting for the next daily summary at <b>{fmtClock(data.digestTime)}</b>.
          <p className="mt-1 text-ink-soft">By default students get new drives, deadline reminders and announcements as one email a day, so announcing a drive to a whole batch uses one email per student per day instead of one per update. Offers, interview rounds and account messages are always emailed at once. Everything also appears in the app and as push notifications straight away.</p>
          <p className="mt-1 text-ink-soft">The limit is a setting (<code>APP_MAIL_DAILY_LIMIT</code>). Google Workspace allows about 2,000 emails a day per account. Raise it only if you move to Google's SMTP relay or an email service with a higher limit.</p>
        </div>
      </section>
    </div>
  )
}
