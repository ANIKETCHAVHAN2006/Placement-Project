import { Link } from 'react-router-dom'
import { Bell, AlarmClock, Briefcase, GraduationCap, PartyPopper, XCircle, CalendarClock, Megaphone, ListChecks } from 'lucide-react'
import { api } from '../../lib/api'
import { useData, PageLoader, ErrorBox, PageHeader, Empty, useToast } from '../../components/ui'
import { fmtDateTime } from '../../lib/format'
import NotificationSettings from '../../components/NotificationSettings'
import { useT } from '../../lib/i18n'

const ICONS = {
  NEW_OPPORTUNITY: [Briefcase, 'text-indigo-600'], NEW_INTERNSHIP: [GraduationCap, 'text-indigo-600'], DEADLINE: [AlarmClock, 'text-due'],
  TEST_SCHEDULED: [CalendarClock, 'text-soon'], INTERVIEW_SCHEDULED: [CalendarClock, 'text-soon'], SHORTLISTED: [ListChecks, 'text-indigo-600'],
  SELECTED: [PartyPopper, 'text-open'], JOINING: [PartyPopper, 'text-open'], REJECTED: [XCircle, 'text-ink-faint'], ANNOUNCEMENT: [Megaphone, 'text-indigo-600'], OFFER: [PartyPopper, 'text-open'], DEBARMENT: [XCircle, 'text-due'], STATUS_UPDATE: [ListChecks, 'text-indigo-600'],
}

export default function Notifications() {
  const toast = useToast()
  const { t } = useT()
  const { data, loading, error, reload } = useData(() => api.get('/api/student/notifications'))
  const ping = () => window.dispatchEvent(new Event('placehub:notifications'))
  const readAll = async () => { await api.post('/api/student/notifications/read-all'); reload(); ping(); toast(t('All marked as read')) }
  const read = async (n) => { if (!n.readFlag) { await api.post(`/api/student/notifications/${n.id}/read`).catch(() => {}); ping() } }

  if (loading) return <PageLoader />
  if (error) return <ErrorBox error={error} onRetry={reload} />
  return (
    <div>
      <PageHeader title={t('Notifications')} subtitle={t('New drives, deadline reminders and result updates, in the app, by email and on your phone.')}
        actions={data.unread > 0 && <button className="btn-outline" onClick={readAll}>{t('Mark all as read')}</button>} />
      <NotificationSettings />
      {data.items.length === 0 ? <Empty icon={Bell} title={t('You’re all caught up')} /> : (
        <div className="card divide-y divide-line">
          {data.items.map((n) => {
            const [Icon, color] = ICONS[n.type] || [Bell, 'text-indigo-600']
            const body = (
              <div className={`flex gap-3 px-4 py-3.5 ${n.readFlag ? '' : 'bg-indigo-50/50'}`}>
                <Icon className={`mt-0.5 h-5 w-5 shrink-0 ${color}`} />
                <div className="min-w-0 flex-1">
                  <div className={`text-sm ${n.readFlag ? 'font-medium' : 'font-bold'}`}>{n.title}</div>
                  <div className="text-sm text-ink-soft">{n.message}</div>
                  <div className="num mt-1 text-xs text-ink-faint">{fmtDateTime(n.createdAt)}</div>
                </div>
                {!n.readFlag && <span className="mt-1.5 h-2 w-2 shrink-0 rounded-full bg-indigo-600" aria-label={t('Unread')} />}
              </div>
            )
            return n.link ? <Link key={n.id} to={n.link} onClick={() => read(n)} className="block hover:bg-paper">{body}</Link> : <div key={n.id}>{body}</div>
          })}
        </div>
      )}
    </div>
  )
}
