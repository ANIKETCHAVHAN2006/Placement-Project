import { useEffect, useRef, useState } from 'react'
import { Link, useParams, useSearchParams } from 'react-router-dom'
import { CheckCircle2, XCircle, Loader2 } from 'lucide-react'
import { api } from '../../lib/api'
import { useT } from '../../lib/i18n'

/** Opened by scanning the projector QR code: marks the signed-in student present straight away. */
export default function Attend() {
  const { id } = useParams()
  const [params] = useSearchParams()
  const { t } = useT()
  const [state, setState] = useState({ status: 'working' })
  const sent = useRef(false)
  useEffect(() => {
    if (sent.current) return
    sent.current = true
    api.post(`/api/student/training/${id}/attend`, { token: params.get('t') })
      .then((r) => setState({ status: 'ok', r }))
      .catch((e) => setState({ status: 'error', message: e.message }))
  }, [id, params])
  return (
    <div className="mx-auto max-w-md py-10 text-center">
      {state.status === 'working' && <><Loader2 className="mx-auto h-12 w-12 animate-spin text-indigo-600" /><p className="mt-4 font-semibold">{t('Marking your attendance…')}</p></>}
      {state.status === 'ok' && (
        <>
          <CheckCircle2 className="mx-auto h-16 w-16 text-emerald-600" />
          <h1 className="mt-4 text-2xl font-bold">{t(state.r.alreadyMarked ? 'Already marked' : 'You’re marked present')}</h1>
          <p className="mt-1 text-ink-soft">{state.r.title}</p>
          {state.r.attendance.percent != null && <p className="mt-4 text-sm">{t('Your attendance:')} <b className="num">{state.r.attendance.percent}%</b> ({t('{a} of {h} compulsory sessions so far', { a: state.r.attendance.attended, h: state.r.attendance.held })})</p>}
        </>
      )}
      {state.status === 'error' && (
        <>
          <XCircle className="mx-auto h-16 w-16 text-red-500" />
          <h1 className="mt-4 text-2xl font-bold">{t('Not marked')}</h1>
          <p className="mt-2 text-ink-soft">{state.message}</p>
        </>
      )}
      <Link to="/training" className="btn-outline mt-8 inline-flex">{t('My training')}</Link>
    </div>
  )
}
