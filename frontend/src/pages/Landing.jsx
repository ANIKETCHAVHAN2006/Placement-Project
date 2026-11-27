import { Link } from 'react-router-dom'
import PublicLayout from '../components/PublicLayout'
import { api } from '../lib/api'
import { useData } from '../components/ui'
import { Briefcase, GraduationCap, ClipboardCheck, FolderLock, BarChart3, Image } from 'lucide-react'

const FEATURES = [
  [Briefcase, 'Placement opportunities', 'Every drive in one list, with role, package, eligibility and deadline on the card.'],
  [GraduationCap, 'Internship tracking', 'Summer, winter and PPO internships with stipend and duration filters.'],
  [ClipboardCheck, 'Application tracking', 'See where you stand, from registration to the final offer letter.'],
  [FolderLock, 'Document vault', 'Keep resumes and marksheets in private, encrypted storage and pick one when you apply.'],
  [BarChart3, 'Placement analytics', 'Department-wise results, package spread and company history for the placement cell.'],
  [Image, 'Poster generator', 'One-click announcement posters for every placed student.'],
]

/* The hero shows the product's core object: a stack of deadline tickets. */
function TicketStack() {
  const rows = [
    ['Deccan Design Labs', 'Mechanical Design Engineer', '₹5.5 LPA', 10, 'days left', false],
    ['Sahyadri Auto Systems', 'Graduate Engineer Trainee', '₹4.8 LPA', 30, 'hours left', true],
    ['DataNest Analytics', 'Data Analyst Intern', '₹25,000/month', 12, 'days left', false],
  ]
  return (
    <div className="relative mx-auto w-full max-w-[440px]" aria-hidden="true">
      {rows.map(([c, r, p, n, u, urgent], i) => (
        <div key={c} className="ticket mb-3" style={{ transform: `translateX(${i * 18}px) rotate(${(i - 1) * 1.2}deg)` }}>
          <div className="flex-1 p-4">
            <div className="text-[12.5px] font-medium text-ink-soft">{c}</div>
            <div className="font-display text-[16px] font-semibold">{r}</div>
            <div className="num mt-2 font-display text-[17px] font-bold">{p}</div>
          </div>
          <div className={`ticket-stub w-[92px] ${urgent ? 'bg-due-bg/60' : 'bg-indigo-50/60'}`}>
            <div className={`num font-display text-[30px] font-extrabold leading-none ${urgent ? 'text-due' : 'text-indigo-600'}`}>{n}</div>
            <div className={`mt-1 text-[11px] font-semibold ${urgent ? 'text-due' : 'text-indigo-600'}`}>{u}</div>
          </div>
        </div>
      ))}
    </div>
  )
}

function RecordTeaser() {
  const { data } = useData(() => api.get('/api/public/site/record'), [])
  const r = useData(() => api.get('/api/public/site/recruiters'), [])
  const s = data?.summary
  if (!s) return null
  const lpa = (v) => (v == null ? '—' : `₹${v} LPA`)
  return (
    <section className="mx-auto max-w-6xl px-4 py-14 sm:px-6">
      <div className="flex flex-wrap items-end justify-between gap-3"><h2 className="font-display text-2xl font-bold">Batch {data.batch} at a glance</h2><Link to="/record" className="text-sm font-semibold text-indigo-600">Full placement record →</Link></div>
      <div className="mt-4 grid grid-cols-2 gap-3 lg:grid-cols-4">
        {[[s.placementPercent != null ? `${s.placementPercent}%` : s.placed, s.placementPercent != null ? 'students placed' : 'students placed'], [lpa(s.highestLpa), 'highest package'], [lpa(s.medianLpa), 'median package'], [s.companies, 'recruiting companies']].map(([v, l]) => (
          <div key={l} className="card p-5"><div className="num font-display text-[28px] font-extrabold">{v}</div><div className="text-sm text-ink-soft">{l}</div></div>))}
      </div>
      {r.data?.length > 0 && <div className="mt-6 flex flex-wrap gap-2">{r.data.slice(0, 12).map((c) => <span key={c.name} className="rounded-full border border-line bg-white px-3 py-1 text-sm text-ink-soft">{c.name}</span>)}</div>}
    </section>
  )
}

export default function Landing() {
  return (
    <PublicLayout>


      <section className="mx-auto grid max-w-6xl items-center gap-12 px-4 pb-16 pt-8 sm:px-6 lg:grid-cols-[1.1fr_1fr] lg:pt-16">
        <div>
          <h1 className="font-display text-[40px] font-extrabold leading-[1.04] tracking-[-0.03em] sm:text-[56px]">
            One platform for your entire placement journey
          </h1>
          <p className="mt-5 max-w-xl text-lg text-ink-soft">
            Discover opportunities, track applications, manage documents and stay updated with every placement activity.
          </p>
          <div className="mt-8 flex flex-wrap gap-3">
            <Link to="/login" className="btn-primary px-5 py-3 text-[15px]">Student Login</Link>
            <Link to="/login?as=staff" className="btn-outline px-5 py-3 text-[15px]">Placement Cell Login</Link>
            <Link to="/recruit" className="btn-ghost px-5 py-3 text-[15px]">Recruiters: hire from PCCOE</Link>
          </div>
          <p className="mt-4 text-sm text-ink-faint">Students sign in with their college ERP ID and password.</p>
        </div>
        <TicketStack />
      </section>

      <section className="border-t border-line bg-white">
        <div className="mx-auto grid max-w-6xl gap-x-10 gap-y-8 px-4 py-14 sm:grid-cols-2 sm:px-6 lg:grid-cols-3">
          {FEATURES.map(([Icon, t, d]) => (
            <div key={t} className="flex gap-4">
              <Icon className="mt-1 h-5 w-5 shrink-0 text-indigo-600" />
              <div>
                <h2 className="font-display text-[17px] font-semibold">{t}</h2>
                <p className="mt-1 text-[14.5px] text-ink-soft">{d}</p>
              </div>
            </div>
          ))}
        </div>
      </section>
      <RecordTeaser />
    </PublicLayout>
  )
}
