import { useState } from 'react'
import { Link } from 'react-router-dom'
import { FileText, AlarmClock, Ban, Info, CheckCircle2 } from 'lucide-react'
import { api, downloadPrivate } from '../../lib/api'
import { useData, PageLoader, ErrorBox, PageHeader, Pill, Empty, Modal, Field, useToast } from '../../components/ui'
import { fmtLpa, fmtStipend, fmtDate, fmtDateTime, countdown, JOB_TYPES, TIER_LABEL, TIER_TONE, OFFER_STATUS, OFFER_TONE } from '../../lib/format'
import { useT } from '../../lib/i18n'

function PolicyNote({ policy, held, accepted }) {
  const { t } = useT()
  if (!policy.enabled) return null
  return (
    <section className="card flex gap-3 p-4 text-sm">
      <Info className="mt-0.5 h-5 w-5 shrink-0 text-indigo-600" />
      <div className="space-y-1 text-ink-soft">
        <p><b className="text-ink">{t('Placement policy.')}</b> {t('Jobs are Regular (below ₹{dream} LPA), Dream (₹{dream} LPA and above) or Super Dream (₹{superDream} LPA and above).', { dream: policy.dreamMinLpa, superDream: policy.superDreamMinLpa })}
          {' '}{t('Once you accept an offer, you can only apply for higher-tier jobs, and you can accept at most {n} offers.', { n: policy.maxAcceptedOffers })}
          {policy.declinedCountsAsPlaced && ' ' + t('Declining an offer, or not answering it in time, counts the same as accepting it.')}
          {policy.internshipsExempt && ' ' + t('Internships are not affected.')}</p>
        {held && <p className="text-ink">{t('Right now you hold a {tier} offer from {company}{accepted}, so only {open} jobs are open to you.', { tier: t(TIER_LABEL[held.tier]), company: held.company, accepted: accepted ? ` (${t('{n} accepted', { n: accepted })})` : '', open: t(held.tier === 'REGULAR' ? 'Dream and Super Dream' : held.tier === 'DREAM' ? 'Super Dream' : 'no further') })}</p>}
      </div>
    </section>
  )
}

function OfferCard({ o, onAccept, onDecline }) {
  const { t } = useT()
  const pending = o.status === 'PENDING'
  const cd = pending ? countdown(o.respondBy) : null
  return (
    <article className={`card p-5 ${pending ? 'ring-2 ring-soon/40' : ''}`}>
      <div className="flex flex-wrap items-start gap-3">
        <div className="min-w-0 flex-1">
          <div className="text-sm font-semibold text-ink-soft">{o.companyName}</div>
          <h2 className="font-display text-xl font-bold">{o.role}</h2>
          <div className="mt-1 flex flex-wrap items-center gap-2 text-sm text-ink-soft">
            <Pill tone={TIER_TONE[o.tier]}>{t(TIER_LABEL[o.tier])}</Pill>
            <span>{t(JOB_TYPES[o.jobType])}</span>
            {o.location && <span>· {o.location}</span>}
          </div>
        </div>
        <div className="text-right">
          <div className="num font-display text-2xl font-bold">{o.packageLpa != null ? fmtLpa(o.packageLpa) : fmtStipend(o.stipendPerMonth) || '—'}</div>
          <Pill tone={OFFER_TONE[o.status]}>{t(OFFER_STATUS[o.status])}</Pill>
        </div>
      </div>
      <dl className="mt-4 grid gap-3 border-t border-line pt-4 text-sm sm:grid-cols-3">
        <div><dt className="text-ink-faint">{t('Offered on')}</dt><dd>{fmtDate(o.issuedAt)}</dd></div>
        {o.joiningDate && <div><dt className="text-ink-faint">{t('Joining')}</dt><dd>{fmtDate(o.joiningDate)}</dd></div>}
        {pending ? <div><dt className="text-ink-faint">{t('Answer by')}</dt><dd className="font-semibold text-due">{fmtDateTime(o.respondBy)}</dd></div>
          : o.respondedAt && <div><dt className="text-ink-faint">{t('Answered')}</dt><dd>{fmtDate(o.respondedAt)}{o.respondedBy && !['STUDENT', 'SYSTEM'].includes(o.respondedBy) ? ` (${t('recorded by placement cell')})` : ''}</dd></div>}
      </dl>
      {o.responseNote && <p className="mt-3 rounded-lg bg-paper px-3 py-2 text-sm text-ink-soft">{o.responseNote}</p>}
      <div className="mt-4 flex flex-wrap items-center gap-2">
        {o.hasLetter
          ? <button className="btn-outline" onClick={() => downloadPrivate(`/api/student/offers/${o.id}/letter`, o.letterFileName)}><FileText className="h-4 w-4" />{t('Offer letter')}</button>
          : <span className="text-xs text-ink-faint">{t('The placement cell will upload the offer letter when the company sends it.')}</span>}
        {pending && (
          <div className="ml-auto flex items-center gap-2">
            {cd && <span className="num mr-1 inline-flex items-center gap-1 text-sm font-semibold text-due"><AlarmClock className="h-4 w-4" />{cd.value} {cd.unit}</span>}
            <button className="btn-ghost" onClick={() => onDecline(o)}>{t('Decline')}</button>
            <button className="btn-primary" onClick={() => onAccept(o)}>{t('Accept offer')}</button>
          </div>
        )}
      </div>
    </article>
  )
}

export default function Offers() {
  const toast = useToast()
  const { t } = useT()
  const { data, loading, error, reload } = useData(() => api.get('/api/student/offers'), [])
  const [confirm, setConfirm] = useState(null)
  const [reason, setReason] = useState('')
  const [busy, setBusy] = useState(false)
  const [err, setErr] = useState(null)
  if (loading) return <PageLoader />
  if (error) return <ErrorBox error={error} onRetry={reload} />
  const { offers, policy, highestHeld, acceptedCount, debarment } = data

  const open = (o, kind) => { setConfirm({ o, kind }); setReason(''); setErr(null) }
  const submit = async () => {
    setBusy(true); setErr(null)
    try {
      const { o, kind } = confirm
      if (kind === 'accept') await api.post(`/api/student/offers/${o.id}/accept`)
      else await api.post(`/api/student/offers/${o.id}/decline`, { reason })
      toast(kind === 'accept' ? t('Accepted. Congratulations on {company}!', { company: o.companyName }) : t('Offer declined'))
      setConfirm(null); reload()
      window.dispatchEvent(new Event('placehub:notifications'))
    } catch (x) { setErr(x) } finally { setBusy(false) }
  }
  const c = confirm?.o
  const lower = { REGULAR: 'Dream and Super Dream', DREAM: 'Super Dream', SUPER_DREAM: 'no further' }

  return (
    <div className="space-y-5">
      <PageHeader title={t('My offers')} subtitle={t('Accept or decline each offer before its deadline. An accepted offer becomes your placement.')} />
      {debarment && (
        <section className="flex gap-3 rounded-xl2 border border-due/30 bg-due-bg p-4 text-sm text-due">
          <Ban className="mt-0.5 h-5 w-5 shrink-0" />
          <div><b>{t('You can’t register for drives right now.')}</b> {debarment.reason}{debarment.until ? ' ' + t('This lasts until {date}.', { date: fmtDate(debarment.until) }) : ''} {t('Contact the placement cell if this is a mistake.')}</div>
        </section>
      )}
      <PolicyNote policy={policy} held={highestHeld} accepted={acceptedCount} />
      {offers.length === 0
        ? <Empty icon={CheckCircle2} title={t('No offers yet')}>{t('When a company selects you, the offer appears here.')} <Link to="/applications" className="font-semibold text-indigo-600">{t('Track your applications')}</Link>.</Empty>
        : offers.map((o) => <OfferCard key={o.id} o={o} onAccept={(x) => open(x, 'accept')} onDecline={(x) => open(x, 'decline')} />)}

      <Modal open={!!confirm} onClose={() => setConfirm(null)} title={t(confirm?.kind === 'accept' ? 'Accept {company}?' : 'Decline {company}?', { company: c?.companyName })}
        footer={<>
          <button className="btn-ghost" onClick={() => setConfirm(null)}>{t('Cancel')}</button>
          <button className={confirm?.kind === 'accept' ? 'btn-primary' : 'btn-danger'} disabled={busy} onClick={submit}>{t(busy ? 'Saving…' : confirm?.kind === 'accept' ? 'Yes, accept' : 'Yes, decline')}</button>
        </>}>
        {c && (
          <div className="space-y-3 text-sm">
            <p>{c.role}, {c.packageLpa != null ? fmtLpa(c.packageLpa) : fmtStipend(c.stipendPerMonth)}. {t('This is a {tier} offer.', { tier: t(TIER_LABEL[c.tier]) })}</p>
            {policy.enabled && c.jobType !== 'INTERNSHIP' && (
              confirm.kind === 'accept'
                ? <p className="rounded-lg bg-soon-bg px-3 py-2 text-soon">{t('After accepting, you can only apply for {open} jobs. Other unanswered offers at this tier or below will close.', { open: t(lower[c.tier]) })}</p>
                : <p className="rounded-lg bg-soon-bg px-3 py-2 text-soon">{policy.declinedCountsAsPlaced ? t('Under the placement policy, declining still counts as holding a {tier} offer, so only {open} jobs stay open to you.', { tier: t(TIER_LABEL[c.tier]), open: t(lower[c.tier]) }) : t('You can keep applying to other drives.')} {t('You can’t undo this.')}</p>
            )}
            {confirm.kind === 'decline' && <Field label={t('Reason (optional, the placement cell sees it)')}><textarea className="input" maxLength={1000} value={reason} onChange={(e) => setReason(e.target.value)} placeholder={t('e.g. Location, higher studies')} /></Field>}
            <ErrorBox error={err} />
          </div>
        )}
      </Modal>
    </div>
  )
}
