import { useEffect, useState } from 'react'
import { MessageSquareHeart, CheckCircle2, ChevronDown, ChevronUp } from 'lucide-react'
import { api } from '../../lib/api'
import { fmtDate } from '../../lib/format'
import FeedbackForm from '../../components/FeedbackForm'

/** "How did the drive go?" on the recruiter's drive page. */
export default function RecruiterFeedback({ driveId }) {
  const [d, setD] = useState(null)
  const [open, setOpen] = useState(false)
  useEffect(() => { api.get(`/api/recruiter/drives/${driveId}/feedback`).then(setD).catch(() => {}) }, [driveId])
  if (!d) return null
  if (d.submittedAt) return <div className="card mb-6 flex items-center gap-2 p-4 text-sm"><CheckCircle2 className="h-5 w-5 text-open" />Thanks for your feedback on this drive ({fmtDate(d.submittedAt)}).</div>
  return (
    <section className="card mb-6 p-5">
      <button className="flex w-full items-center gap-2 text-left" onClick={() => setOpen(!open)} aria-expanded={open}>
        <MessageSquareHeart className="h-5 w-5 text-indigo-600" /><h2 className="h-section flex-1">How did the drive go?</h2>
        <span className="text-sm text-ink-soft">3 minutes of feedback for the placement cell</span>{open ? <ChevronUp className="h-4 w-4" /> : <ChevronDown className="h-4 w-4" />}
      </button>
      {open && <div className="mt-4"><FeedbackForm onSubmit={async (body) => setD(await api.post(`/api/recruiter/drives/${driveId}/feedback`, body))} /></div>}
    </section>
  )
}
