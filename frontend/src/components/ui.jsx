import { useEffect, useState, createContext, useContext, useCallback } from 'react'
import { useT } from '../lib/i18n'
import { X, Loader2, CheckCircle2, AlertCircle } from 'lucide-react'
import { initials, APP_LABEL } from '../lib/format'

export function Spinner({ className = '' }) {
  return <Loader2 className={`h-5 w-5 animate-spin text-indigo-600 ${className}`} aria-label="Loading" />
}

export function PageLoader() {
  return <div className="flex h-64 items-center justify-center"><Spinner /></div>
}

export function ErrorBox({ error, onRetry }) {
  const { t } = useT()
  if (!error) return null
  return (
    <div role="alert" className="flex items-start gap-3 rounded-xl border border-due/25 bg-due-bg px-4 py-3 text-sm text-due">
      <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" />
      <div className="flex-1">{String(error.message || error)}</div>
      {onRetry && <button className="font-semibold underline" onClick={onRetry}>{t('Try again')}</button>}
    </div>
  )
}

export function PageHeader({ title, subtitle, actions }) {
  return (
    <div className="mb-6 flex flex-col gap-3 sm:flex-row sm:items-end sm:justify-between">
      <div>
        <h1 className="h-page">{title}</h1>
        {subtitle && <p className="mt-1 max-w-2xl text-ink-soft">{subtitle}</p>}
      </div>
      {actions && <div className="flex flex-wrap gap-2">{actions}</div>}
    </div>
  )
}

const TONES = {
  open: 'bg-open-bg text-open', soon: 'bg-soon-bg text-soon', due: 'bg-due-bg text-due',
  indigo: 'bg-indigo-50 text-indigo-700', grey: 'bg-[#EEF0F5] text-ink-soft', dark: 'bg-ink text-white',
}
export function Pill({ tone = 'grey', children, className = '' }) {
  return <span className={`inline-flex items-center gap-1 whitespace-nowrap rounded-full px-2.5 py-0.5 text-xs font-semibold ${TONES[tone]} ${className}`}>{children}</span>
}

export function DisplayStatus({ status }) {
  const { t } = useT()
  const map = { OPEN: ['open', 'Open'], CLOSING_SOON: ['soon', 'Closing soon'], CLOSED: ['grey', 'Closed'], UPCOMING: ['indigo', 'Opens soon'] }
  const [tone, label] = map[status] || ['grey', status]
  return <Pill tone={tone}>{t(label)}</Pill>
}

export function AppStatus({ status }) {
  const { t } = useT()
  const tone = { SELECTED: 'open', JOINED: 'open', REJECTED: 'due', WAITLISTED: 'soon', REGISTERED: 'grey' }[status] || 'indigo'
  return <Pill tone={tone}>{t(APP_LABEL[status] || status)}</Pill>
}

export function CompanyLogo({ company, size = 44, className = '' }) {
  const [broken, setBroken] = useState(false)
  const name = company?.name || company?.companyName || '?'
  const url = company?.logoUrl || company?.companyLogo
  const hue = [...name].reduce((a, c) => a + c.charCodeAt(0), 0) % 360
  if (url && !broken) {
    return <img src={url} alt={`${name} logo`} onError={() => setBroken(true)} style={{ width: size, height: size }}
      className={`shrink-0 rounded-xl border border-line bg-white object-contain p-1 ${className}`} />
  }
  return (
    <div aria-hidden="true" style={{ width: size, height: size, background: `hsl(${hue} 55% 94%)`, color: `hsl(${hue} 45% 32%)`, fontSize: size * 0.36 }}
      className={`flex shrink-0 items-center justify-center rounded-xl font-display font-bold ${className}`}>
      {initials(name)}
    </div>
  )
}

export function Stat({ label, value, hint, tone }) {
  const color = { open: 'text-open', due: 'text-due', soon: 'text-soon', indigo: 'text-indigo-600' }[tone] || 'text-ink'
  return (
    <div className="card px-4 py-3.5">
      <div className="text-[13px] text-ink-soft">{label}</div>
      <div className={`num mt-1 font-display text-[26px] font-bold leading-none ${color}`}>{value ?? '—'}</div>
      {hint && <div className="mt-1.5 text-xs text-ink-faint">{hint}</div>}
    </div>
  )
}

export function Empty({ icon: Icon, title, children, action }) {
  return (
    <div className="card flex flex-col items-center px-6 py-12 text-center">
      {Icon && <Icon className="mb-3 h-8 w-8 text-indigo-200" />}
      <div className="font-display text-lg font-semibold">{title}</div>
      {children && <p className="mt-1 max-w-md text-sm text-ink-soft">{children}</p>}
      {action && <div className="mt-4">{action}</div>}
    </div>
  )
}

export function Modal({ open, onClose, title, children, wide = false, footer }) {
  const { t } = useT()
  useEffect(() => {
    if (!open) return
    const k = (e) => e.key === 'Escape' && onClose()
    window.addEventListener('keydown', k)
    return () => window.removeEventListener('keydown', k)
  }, [open, onClose])
  if (!open) return null
  return (
    <div className="fixed inset-0 z-50 flex items-end justify-center bg-ink/40 p-0 sm:items-center sm:p-4" onMouseDown={onClose}>
      <div role="dialog" aria-modal="true" aria-label={title} onMouseDown={(e) => e.stopPropagation()}
        className={`flex max-h-[92vh] w-full flex-col rounded-t-2xl bg-white shadow-xl sm:rounded-2xl ${wide ? 'sm:max-w-3xl' : 'sm:max-w-lg'}`}>
        <div className="flex items-center justify-between border-b border-line px-5 py-3.5">
          <h2 className="font-display text-lg font-semibold">{title}</h2>
          <button className="btn-ghost -mr-2 p-1.5" onClick={onClose} aria-label={t('Close')}><X className="h-5 w-5" /></button>
        </div>
        <div className="overflow-y-auto px-5 py-4">{children}</div>
        {footer && <div className="flex justify-end gap-2 border-t border-line px-5 py-3">{footer}</div>}
      </div>
    </div>
  )
}

export function Field({ label, children, hint, className = '' }) {
  return (
    <label className={`block ${className}`}>
      <span className="label">{label}</span>
      {children}
      {hint && <span className="mt-1 block text-xs text-ink-faint">{hint}</span>}
    </label>
  )
}

export function Tabs({ tabs, value, onChange }) {
  return (
    <div className="mb-5 flex gap-1 overflow-x-auto border-b border-line" role="tablist">
      {tabs.map((t) => (
        <button key={t.value} role="tab" aria-selected={value === t.value} onClick={() => onChange(t.value)}
          className={`-mb-px whitespace-nowrap border-b-2 px-3 py-2 text-sm font-semibold transition-colors ${value === t.value ? 'border-indigo-600 text-indigo-700' : 'border-transparent text-ink-soft hover:text-ink'}`}>
          {t.label}{t.count != null && <span className="num ml-1.5 text-ink-faint">{t.count}</span>}
        </button>
      ))}
    </div>
  )
}

// ---------- toasts
const ToastCtx = createContext(() => {})
export function ToastProvider({ children }) {
  const [items, setItems] = useState([])
  const push = useCallback((message, tone = 'ok') => {
    const id = Math.random()
    setItems((x) => [...x, { id, message, tone }])
    setTimeout(() => setItems((x) => x.filter((i) => i.id !== id)), 4200)
  }, [])
  return (
    <ToastCtx.Provider value={push}>
      {children}
      <div className="pointer-events-none fixed inset-x-0 bottom-20 z-[60] flex flex-col items-center gap-2 px-4 lg:bottom-6" aria-live="polite">
        {items.map((t) => (
          <div key={t.id} className={`pointer-events-auto flex max-w-md items-center gap-2 rounded-xl px-4 py-2.5 text-sm font-medium shadow-lg ${t.tone === 'error' ? 'bg-due text-white' : 'bg-ink text-white'}`}>
            {t.tone === 'error' ? <AlertCircle className="h-4 w-4" /> : <CheckCircle2 className="h-4 w-4 text-[#7BE0B6]" />}
            {t.message}
          </div>
        ))}
      </div>
    </ToastCtx.Provider>
  )
}
export const useToast = () => useContext(ToastCtx)

// ---------- data hook
export function useData(fn, deps = []) {
  const [state, setState] = useState({ data: null, loading: true, error: null })
  const load = useCallback(() => {
    setState((s) => ({ ...s, loading: true, error: null }))
    return fn().then((data) => setState({ data, loading: false, error: null }))
      .catch((error) => setState({ data: null, loading: false, error }))
  // eslint-disable-next-line react-hooks/exhaustive-deps
  }, deps)
  useEffect(() => { load() }, [load])
  return { ...state, reload: load, setData: (data) => setState((s) => ({ ...s, data })) }
}
