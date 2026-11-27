import { useState } from 'react'
import { Link, NavLink } from 'react-router-dom'
import { Menu, X } from 'lucide-react'
import { useAuth } from '../lib/auth'

const LINKS = [['/record', 'Placement record'], ['/recruiters', 'Our recruiters'], ['/placed', 'Placed students'], ['/recruit', 'Recruit from PCCOE']]
const HOME = { STUDENT: '/', ADMIN: '/admin', COORDINATOR: '/coordinator', RECRUITER: '/recruiter' }

export default function PublicLayout({ children }) {
  const { user, meta } = useAuth()
  const [open, setOpen] = useState(false)
  const s = meta.settings || {}
  const link = ([to, l]) => <NavLink key={to} to={to} onClick={() => setOpen(false)} className={({ isActive }) => `rounded-lg px-3 py-2 text-sm font-semibold ${isActive ? 'text-indigo-700' : 'text-ink-soft hover:text-ink'}`}>{l}</NavLink>
  return (
    <div className="flex min-h-screen flex-col bg-paper">
      <header className="sticky top-0 z-30 border-b border-line bg-white/90 backdrop-blur">
        <div className="mx-auto flex max-w-6xl items-center gap-3 px-4 py-3 sm:px-6">
          <Link to={user ? HOME[user.role] : '/'} className="flex items-center gap-2.5">
            <img src="/favicon.svg" alt="" className="h-8 w-8" /><span className="font-display text-lg font-bold">PlaceHub</span>
            <span className="hidden text-sm text-ink-faint sm:inline">· {s.collegeShortName || 'PCCOE'} Training & Placement</span>
          </Link>
          <nav className="ml-auto hidden items-center lg:flex" aria-label="Site">{LINKS.map(link)}</nav>
          <Link to={user ? HOME[user.role] : '/login'} className="btn-primary ml-auto py-2 text-sm lg:ml-2">{user ? 'My dashboard' : 'Log in'}</Link>
          <button className="btn-ghost p-2 lg:hidden" onClick={() => setOpen(!open)} aria-label="Menu" aria-expanded={open}>{open ? <X className="h-5 w-5" /> : <Menu className="h-5 w-5" />}</button>
        </div>
        {open && <nav className="flex flex-col border-t border-line px-4 py-2 lg:hidden" aria-label="Site">{LINKS.map(link)}</nav>}
      </header>
      <main className="flex-1">{children}</main>
      <footer className="border-t border-line bg-white">
        <div className="mx-auto grid max-w-6xl gap-6 px-4 py-8 text-sm text-ink-soft sm:grid-cols-3 sm:px-6">
          <div className="flex items-start gap-3">{s.collegeLogoUrl && <img src={s.collegeLogoUrl} alt="" className="h-12 w-12 object-contain" />}
            <div><div className="font-semibold text-ink">{s.collegeName || 'Pimpri Chinchwad College of Engineering'}</div><div>Training & Placement Cell</div></div></div>
          <div className="flex flex-col gap-1">{LINKS.map(([to, l]) => <Link key={to} to={to} className="hover:text-ink">{l}</Link>)}</div>
          <div className="flex flex-col gap-1"><Link to="/login" className="hover:text-ink">Student login</Link><Link to="/login?as=company" className="hover:text-ink">Recruiter login</Link><Link to="/login?as=staff" className="hover:text-ink">Placement cell login</Link></div>
        </div>
      </footer>
    </div>
  )
}
