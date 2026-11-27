import { useEffect, useState } from 'react'
import { useParams } from 'react-router-dom'
import { CheckCircle2 } from 'lucide-react'
import { api } from '../../lib/api'
import { PageLoader, ErrorBox } from '../../components/ui'
import { fmtDate } from '../../lib/format'
import FeedbackForm from '../../components/FeedbackForm'

/** Opened from the link emailed to the company after a drive. No login. */
export default function Feedback() {
  const { token } = useParams()
  const [d, setD] = useState(null)
  const [err, setErr] = useState(null)
  const [done, setDone] = useState(false)
  useEffect(() => { api.get(`/api/public/feedback/${encodeURIComponent(token)}`).then(setD).catch(setErr) }, [token])
  return (
    <div className="min-h-screen bg-paper px-4 py-8">
      <div className="mx-auto max-w-2xl">
        <div className="mb-5 flex items-center gap-3"><img src="/college-logo.png" alt="" className="h-12 w-12" /><div className="font-display text-lg font-bold">{d?.college || 'PCCOE'} · Training &amp; Placement Cell</div></div>
        {err ? <ErrorBox error={err} /> : !d ? <PageLoader /> : done ? (
          <div className="card flex gap-3 p-6"><CheckCircle2 className="h-8 w-8 shrink-0 text-open" /><div><h1 className="font-display text-xl font-bold">Thank you!</h1><p className="text-ink-soft">Your feedback has reached the placement cell. We look forward to welcoming {d.company} again.</p></div></div>
        ) : (
          <div className="card p-6">
            <h1 className="font-display text-2xl font-bold">How did the drive go?</h1>
            <p className="mt-1 text-ink-soft">{d.company}, {d.role}{d.driveDate ? ` · ${fmtDate(d.driveDate)}` : ''}{d.selected ? ` · ${d.selected} selected` : ''}. About three minutes; only the overall rating is required.</p>
            <div className="mt-5"><FeedbackForm onSubmit={async (body) => { await api.post(`/api/public/feedback/${encodeURIComponent(token)}`, body); setDone(true) }} /></div>
          </div>
        )}
      </div>
    </div>
  )
}
