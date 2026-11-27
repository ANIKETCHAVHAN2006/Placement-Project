import { useState } from 'react'
import { Link } from 'react-router-dom'
import { MessageSquareHeart } from 'lucide-react'
import { api } from '../lib/api'
import { useData } from './ui'
import { fmtDate } from '../lib/format'
import { AskFeedback } from '../pages/admin/CompanyFeedback'

/** Drive page card: has the company given feedback, and a button to ask. */
export default function DriveFeedbackCard({ o }) {
  const { data, reload } = useData(() => api.get(`/api/admin/opportunities/${o.id}/feedback`), [o.id])
  const [ask, setAsk] = useState(false)
  if (!data) return null
  const f = data.feedback
  return (
    <div className="card p-5">
      <h2 className="h-section mb-2 flex items-center gap-2"><MessageSquareHeart className="h-5 w-5 text-indigo-600" />Company feedback</h2>
      {f?.submittedAt ? <p className="text-sm">Received {fmtDate(f.submittedAt)}: overall <b>{f.overall}/5</b>. <Link to="/admin/feedback" className="font-semibold text-indigo-600">Read it</Link></p>
        : f?.requestedAt ? <p className="text-sm text-ink-soft">Asked {fmtDate(f.requestedAt)}{f.sentTo ? ` (${f.sentTo})` : ''}; no answer yet.{f.reminderSentAt ? ` Reminder sent ${fmtDate(f.reminderSentAt)}.` : ''}</p>
          : <p className="text-sm text-ink-soft">{data.over ? 'The drive is over. Ask the company how it went.' : 'You can ask once the drive is over.'}</p>}
      {!f?.submittedAt && <button className="btn-outline mt-3 py-1.5 text-sm" onClick={() => setAsk(true)}>{f?.requestedAt ? 'Send a new link' : 'Ask for feedback'}</button>}
      {ask && <AskFeedback opportunityId={o.id} company={o.company.name} email={f?.sentTo || data.contactEmail} onDone={reload} onClose={() => setAsk(false)} />}
    </div>
  )
}
