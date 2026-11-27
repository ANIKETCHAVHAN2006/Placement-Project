import { fmtClock } from '../lib/format'
import { useEffect, useState } from 'react'
import { Smartphone, Mail, Download, BellRing, BellOff } from 'lucide-react'
import { api } from '../lib/api'
import { useAuth } from '../lib/auth'
import { useData, ErrorBox, useToast } from './ui'
import { canInstall, install, isInstalled, isIos, onPwaChange, pushSupported, currentSubscription, enablePush, disablePush } from '../lib/pwa'
import { useT } from '../lib/i18n'

const GROUP_LABEL = { NEW_DRIVES: 'New drives you’re eligible for', DEADLINES: 'Registration deadline reminders', ROUNDS: 'Shortlists, tests, interviews and results',
  OFFERS: 'Offers', ANNOUNCEMENTS: 'Announcements and live drive updates', ACCOUNT: 'Account notices' }

function Toggle({ checked, onChange, disabled, label }) {
  return (
    <button type="button" role="switch" aria-checked={checked} aria-label={label} disabled={disabled} onClick={() => onChange(!checked)}
      className={`relative h-6 w-11 shrink-0 rounded-full transition-colors disabled:opacity-50 ${checked ? 'bg-indigo-600' : 'bg-line'}`}>
      <span className={`absolute top-0.5 h-5 w-5 rounded-full bg-white shadow transition-all ${checked ? 'left-[22px]' : 'left-0.5'}`} />
    </button>
  )
}

export default function NotificationSettings() {
  const toast = useToast()
  const { t } = useT()
  const { meta } = useAuth()
  const { data, error, reload, setData } = useData(() => api.get('/api/student/notification-settings'), [])
  const [onThisDevice, setOnThisDevice] = useState(false)
  const [installable, setInstallable] = useState(canInstall())
  const [busy, setBusy] = useState(false)
  const [err, setErr] = useState(null)
  useEffect(() => { currentSubscription().then((s) => setOnThisDevice(!!s)).catch(() => {}); return onPwaChange(() => setInstallable(canInstall())) }, [])
  if (error) return <ErrorBox error={error} onRetry={reload} />
  if (!data) return null
  const p = data.preferences

  const save = async (next) => {
    try { const saved = await api.put('/api/student/notification-settings', next); setData({ ...data, preferences: saved }) } catch (x) { toast(x.message, 'error') }
  }
  const togglePush = async (on) => {
    setBusy(true); setErr(null)
    try {
      if (on) { await enablePush(meta.pushPublicKey); setOnThisDevice(true); const r = await api.post('/api/student/push/test'); toast(t(r.delivered ? 'Notifications are on. We sent a test.' : 'Notifications are on for this device')) }
      else { await disablePush(); setOnThisDevice(false); toast(t('Turned off on this device')) }
      reload()
    } catch (x) { setErr(x) } finally { setBusy(false) }
  }

  return (
    <section className="card mb-6 space-y-5 p-5">
      <h2 className="h-section">{t('How you get alerts')}</h2>
      {!isInstalled() && (installable || isIos()) && (
        <div className="flex flex-wrap items-center gap-3 rounded-xl bg-indigo-50 p-3 text-sm">
          <Download className="h-5 w-5 text-indigo-600" />
          <span className="flex-1">{t(installable ? 'Install PlaceHub on your phone or computer. It opens like an app and works with notifications.' : 'On iPhone: tap Share, then “Add to Home Screen” to install PlaceHub and get notifications.')}</span>
          {installable && <button className="btn-primary py-1.5 text-sm" onClick={install}>{t('Install app')}</button>}
        </div>
      )}
      <div className="flex items-start gap-3">
        <Smartphone className="mt-0.5 h-5 w-5 text-ink-soft" />
        <div className="flex-1 text-sm">
          <div className="font-semibold">{t('Push notifications on this device')}</div>
          <div className="text-ink-soft">{!pushSupported() ? t(isIos() ? 'Install the app to your Home Screen first.' : 'Not supported in this browser.') : onThisDevice ? t('On. {n} device(s) receive alerts.', { n: data.devices }) : t('Get deadline and result alerts like a message, even when the portal is closed.')}</div>
        </div>
        {pushSupported() && <button className={onThisDevice ? 'btn-outline py-1.5 text-sm' : 'btn-primary py-1.5 text-sm'} disabled={busy} onClick={() => togglePush(!onThisDevice)}>
          {onThisDevice ? <><BellOff className="h-4 w-4" />{t('Turn off')}</> : <><BellRing className="h-4 w-4" />{t('Turn on')}</>}</button>}
      </div>
      <ErrorBox error={err} />
      <div className="grid gap-3 border-t border-line pt-4 sm:grid-cols-2">
        <label className="flex items-center gap-3 text-sm"><Toggle checked={p.pushEnabled} label={t('Push notifications')} onChange={(v) => save({ ...p, pushEnabled: v })} /><span>{t('Push on all my devices')}</span></label>
        {data.whatsappAvailable && <label className="flex items-center gap-3 text-sm sm:col-span-2"><Toggle checked={p.whatsappEnabled} label="WhatsApp" onChange={(v) => save({ ...p, whatsappEnabled: v })} /><span>{t('WhatsApp from the college’s official number to {mobile}', { mobile: data.mobile || t('your ERP mobile number') })}</span></label>}
        <label className="flex items-center gap-3 text-sm"><Toggle checked={p.emailEnabled} label={t('Email')} onChange={(v) => save({ ...p, emailEnabled: v })} /><span className="min-w-0">{t('Email to')} <span className="break-all">{data.email || t('your college email')}</span></span></label>
      </div>
      {p.emailEnabled && (
        <fieldset className="border-t border-line pt-4">
          <legend className="sr-only">{t('Email for new drives, deadlines and announcements')}</legend>
          <div className="mb-1 text-sm font-semibold">{t('Email for new drives, deadlines and announcements')}</div>
          <p className="mb-2 text-xs text-ink-faint">{t('Offers, interview rounds and account messages are always emailed straight away.')}</p>
          <div className="grid gap-2 sm:grid-cols-2">
            {[[true, t('One summary a day'), t('A single email at {time} with everything new. Recommended.', { time: fmtClock(data.digestTime) })],
              [false, t('Each one straight away'), t('A separate email for every update. On busy days some may still arrive in the next summary.')]].map(([v, title, desc]) => (
              <label key={String(v)} className={`flex cursor-pointer gap-3 rounded-lg border p-3 text-sm ${p.emailDigest === v ? 'border-indigo-600 bg-indigo-50' : 'border-line hover:bg-paper'}`}>
                <input type="radio" name="emailDigest" className="mt-0.5 accent-indigo-600" checked={p.emailDigest === v} onChange={() => save({ ...p, emailDigest: v })} />
                <span><b>{title}</b><span className="block text-xs text-ink-soft">{desc}</span></span>
              </label>
            ))}
          </div>
        </fieldset>
      )}
      <div className="border-t border-line pt-4">
        <div className="mb-2 text-sm font-semibold">{t('Send me')}</div>
        <ul className="space-y-2">{data.groups.map((g) => {
          const always = data.alwaysOn.includes(g)
          const on = always || !p.muted.includes(g)
          return (
            <li key={g} className="flex items-center gap-3 text-sm">
              <Toggle checked={on} disabled={always} label={t(GROUP_LABEL[g])} onChange={(v) => save({ ...p, muted: v ? p.muted.filter((x) => x !== g) : [...p.muted, g] })} />
              <span>{t(GROUP_LABEL[g])}{always && <span className="text-ink-faint"> ({t('always on')})</span>}</span>
            </li>
          )
        })}</ul>
        <p className="mt-3 flex items-center gap-1.5 text-xs text-ink-faint"><Mail className="h-3.5 w-3.5" />{t('Everything always appears in this Notifications list, whatever you choose here.')}</p>
      </div>
    </section>
  )
}
