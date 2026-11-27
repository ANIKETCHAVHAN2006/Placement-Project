let dtf, dtfShort, tf
let tr = (s, v) => (v ? s.replace(/\{(\w+)\}/g, (m, k) => (v[k] ?? m)) : s)
/** Called by the language provider: dates in Marathi / Hindi (with 0–9 digits, like the emails), and translated words. */
export function setFormatLanguage(lang, t) {
  const loc = { mr: 'mr-IN-u-nu-latn', hi: 'hi-IN-u-nu-latn' }[lang] || 'en-IN'
  dtf = new Intl.DateTimeFormat(loc, { day: 'numeric', month: 'short', year: 'numeric' })
  dtfShort = new Intl.DateTimeFormat(loc, { day: 'numeric', month: 'short' })
  tf = new Intl.DateTimeFormat(loc, { hour: 'numeric', minute: '2-digit' })
  if (t) tr = t
}
setFormatLanguage('en')

export const toDate = (s) => (s ? new Date(s) : null)
export const fmtDate = (s) => (s ? dtf.format(new Date(s)) : '—')
export const fmtShort = (s) => (s ? dtfShort.format(new Date(s)) : '—')
export const fmtTime = (s) => (s ? tf.format(new Date(s)) : '')
export const fmtDateTime = (s) => (s ? `${dtf.format(new Date(s))}, ${tf.format(new Date(s))}` : '—')
export const fmtLpa = (v) => (v == null ? null : `₹${Number(v).toLocaleString('en-IN', { maximumFractionDigits: 2 })} LPA`)
export const fmtInr = (v) => (v == null ? null : `₹${Number(v).toLocaleString('en-IN')}`)
export const fmtStipend = (v) => (v == null ? null : v === 0 ? tr('Unpaid') : tr('{amount}/month', { amount: fmtInr(v) }))
export const fmtSize = (b) => (b == null ? '' : b < 1024 * 1024 ? `${Math.max(1, Math.round(b / 1024))} KB` : `${(b / 1024 / 1024).toFixed(1)} MB`)

const num = (v) => Number(v).toLocaleString('en-IN', { maximumFractionDigits: 2 })
export const fmtLpaRange = (a, b) => (a == null ? null : b != null && b > a ? `₹${num(a)}–${num(b)} LPA` : fmtLpa(a))
export const pay = (o) => (o.packageLpa != null ? fmtLpaRange(o.packageLpa, o.packageMaxLpa) : o.stipendPerMonth != null ? fmtStipend(o.stipendPerMonth) : tr('Not disclosed'))
export const ppoText = (o) => (o.ppoPackageLpa != null ? tr('PPO up to {amount}', { amount: fmtLpa(o.ppoPackageLpa) }) : o.ppoAvailable || o.jobType === 'INTERNSHIP_PPO' ? tr('PPO possible') : null)

export const JOB_TYPES = { FULL_TIME: 'Full-time', INTERNSHIP: 'Internship', INTERNSHIP_PPO: 'Internship + PPO', APPRENTICESHIP: 'Apprenticeship' }
export const WORK_MODES = { ON_SITE: 'On-site', HYBRID: 'Hybrid', REMOTE: 'Remote' }
export const APP_STATUSES = ['REGISTERED', 'SHORTLISTED', 'TEST', 'TECHNICAL_INTERVIEW', 'HR_INTERVIEW', 'SELECTED', 'REJECTED', 'WAITLISTED', 'JOINED']
export const APP_LABEL = {
  REGISTERED: 'Registered', SHORTLISTED: 'Shortlisted', TEST: 'Test', TECHNICAL_INTERVIEW: 'Technical interview',
  HR_INTERVIEW: 'HR interview', SELECTED: 'Selected', REJECTED: 'Rejected', WAITLISTED: 'Waitlisted', JOINED: 'Joined',
}
export const PROGRESS = ['REGISTERED', 'SHORTLISTED', 'TEST', 'TECHNICAL_INTERVIEW', 'HR_INTERVIEW', 'SELECTED', 'JOINED']

export const split = (csv) => (csv ? csv.split(',').map((s) => s.trim()).filter(Boolean) : [])

/** Whole days / hours until a date, for the deadline stub. */
export function countdown(s) {
  if (!s) return null
  const ms = new Date(s).getTime() - Date.now()
  if (ms <= 0) return { past: true, value: 0, unit: tr('closed') }
  const h = ms / 36e5
  if (h < 48) return { past: false, value: Math.max(1, Math.floor(h)), unit: tr(Math.floor(h) === 1 ? 'hour left' : 'hours left'), urgent: true }
  const d = Math.floor(h / 24)
  return { past: false, value: d, unit: tr(d === 1 ? 'day left' : 'days left'), urgent: d <= 3 }
}

export const initials = (name = '') => name.split(/\s+/).filter(Boolean).slice(0, 2).map((w) => w[0]).join('').toUpperCase()

export const shortDept = (d = '') => ({
  'Computer Engineering': 'Computer', 'Information Technology': 'IT', 'Electronics & Telecommunication': 'E&TC',
  'Mechanical Engineering': 'Mechanical', 'Civil Engineering': 'Civil', 'Electrical Engineering': 'Electrical',
  'Artificial Intelligence & Data Science': 'AI & DS', 'Automobile Engineering': 'Automobile', 'Production Engineering': 'Production',
}[d] || d)

// ---------- placement policy tiers
export const TIER_LABEL = { REGULAR: 'Regular', DREAM: 'Dream', SUPER_DREAM: 'Super Dream' }
export const TIER_TONE = { REGULAR: 'grey', DREAM: 'indigo', SUPER_DREAM: 'dark' }
/** Tier of an opportunity under the policy thresholds from /api/public/meta. */
export function tierOf(o, policy) {
  if (o.tierOverride) return o.tierOverride
  if (!policy || o.packageLpa == null) return 'REGULAR'
  if (o.packageLpa >= policy.superDreamMinLpa) return 'SUPER_DREAM'
  if (o.packageLpa >= policy.dreamMinLpa) return 'DREAM'
  return 'REGULAR'
}
export const OFFER_STATUS = { PENDING: 'Waiting for your answer', ACCEPTED: 'Accepted', DECLINED: 'Declined', EXPIRED: 'Expired (not answered)', REVOKED: 'Withdrawn' }
export const OFFER_TONE = { PENDING: 'soon', ACCEPTED: 'open', DECLINED: 'grey', EXPIRED: 'due', REVOKED: 'due' }

/** "07:30" -> "7:30 am" (in the current language) */
export function fmtClock(hhmm) {
  if (!hhmm || !/^\d{1,2}:\d{2}$/.test(hhmm)) return hhmm || ''
  const [h, m] = hhmm.split(':').map(Number)
  const d = new Date(); d.setHours(h, m, 0, 0)
  return tf.format(d)
}

/** The portal's branch names, in the usual order. */
export const DEPARTMENTS = ['Computer Engineering', 'Information Technology', 'Electronics & Telecommunication', 'Mechanical Engineering',
  'Civil Engineering', 'Electrical Engineering', 'Artificial Intelligence & Data Science', 'Automobile Engineering', 'Production Engineering']
