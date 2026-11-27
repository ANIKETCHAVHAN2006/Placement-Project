import { NavLink, Outlet, useNavigate } from 'react-router-dom'
import { useEffect, useState } from 'react'
import {
  LayoutDashboard, Briefcase, GraduationCap, ClipboardList, CalendarDays, Building2, FolderLock, Award, Bell, User,
  Users, BarChart3, Image, Mail, MessageSquare, Settings, LogOut, Menu, X, Trophy, Home, Inbox, ShieldCheck, BadgeCheck, Ban, Handshake, FilePlus2, ScanLine, BookOpen, LifeBuoy, HeartHandshake, Lock, FileBarChart,
  FileUp, Presentation, DoorOpen, MessageSquareHeart } from 'lucide-react'
import { useAuth } from '../lib/auth'
import { useT, LanguageSwitcher } from '../lib/i18n'
import { api } from '../lib/api'

const NAV = {
  STUDENT: [
    ['/', 'Dashboard', LayoutDashboard], ['/opportunities', 'Opportunities', Briefcase], ['/internships', 'Internships', GraduationCap],
    ['/applications', 'My Applications', ClipboardList], ['/offers', 'My Offers', BadgeCheck], ['/calendar', 'Calendar', CalendarDays], ['/companies', 'Companies', Building2],
    ['/documents', 'My Documents', FolderLock], ['/placements', 'My Placements', Award], ['/gallery', 'Placed Students', Trophy], ['/prep', 'Prep hub', BookOpen], ['/training', 'Training', Presentation], ['/referrals', 'Alumni referrals', HeartHandshake], ['/help', 'Help desk', LifeBuoy],
    ['/notifications', 'Notifications', Bell], ['/profile', 'Profile & resume', User], ['/privacy', 'My data & privacy', Lock], ['/security', 'Account security', ShieldCheck],
  ],
  ADMIN: [
    ['/admin', 'Dashboard', LayoutDashboard], ['/admin/companies', 'Companies', Building2], ['/admin/opportunities', 'Opportunities', Briefcase],
    ['/admin/students', 'Students', Users], ['/admin/applications', 'Applications', ClipboardList], ['/admin/offers', 'Offers', BadgeCheck], ['/admin/placements', 'Placements', Award], ['/admin/debarments', 'Debarred', Ban], ['/admin/recruiters', 'Recruiters', Handshake], ['/admin/feedback', 'Company feedback', MessageSquareHeart],
    ['/admin/posters', 'Posters', Image], ['/admin/prep', 'Prep hub', BookOpen], ['/staff/training', 'Training', Presentation], ['/staff/help', 'Help desk', LifeBuoy], ['/admin/analytics', 'Analytics', BarChart3], ['/admin/reports', 'NAAC / NIRF reports', FileBarChart], ['/admin/import', 'Data import', FileUp], ['/admin/notifications', 'Notifications', Bell],
    ['/admin/email-import', 'Email Import', Mail], ['/admin/whatsapp-import', 'WhatsApp Import', MessageSquare],
    ['/admin/calendar', 'Calendar', CalendarDays], ['/admin/venues', 'Rooms & labs', DoorOpen], ['/checkin', 'Drive check-in', ScanLine], ['/admin/settings', 'Settings', Settings], ['/security', 'Account security', ShieldCheck],
  ],
  COORDINATOR: [
    ['/coordinator', 'Department', LayoutDashboard], ['/coordinator/opportunities', 'Opportunities', Briefcase],
    ['/coordinator/students', 'Students', Users], ['/coordinator/analytics', 'Analytics', BarChart3], ['/coordinator/report', 'Weekly report', FileBarChart], ['/checkin', 'Drive check-in', ScanLine], ['/staff/training', 'Training', Presentation], ['/staff/help', 'Help desk', LifeBuoy], ['/companies', 'Companies', Building2], ['/security', 'Account security', ShieldCheck],
  ],
}
NAV.RECRUITER = [['/recruiter', 'My drives', LayoutDashboard], ['/recruiter/jnf', 'Submit a drive', FilePlus2], ['/security', 'Account security', ShieldCheck]]
const BOTTOM = {
  STUDENT: [['/', 'Home', Home], ['/opportunities', 'Opportunities', Briefcase], ['/applications', 'Applications', ClipboardList], ['/calendar', 'Calendar', CalendarDays], ['/profile', 'Profile', User]],
  ADMIN: [['/admin', 'Home', Home], ['/admin/opportunities', 'Notices', Briefcase], ['/admin/email-import', 'Imports', Inbox], ['/admin/placements', 'Results', Award], ['/admin/analytics', 'Analytics', BarChart3]],
  RECRUITER: [['/recruiter', 'Drives', Home], ['/recruiter/jnf', 'New drive', FilePlus2], ['/security', 'Security', ShieldCheck]],
  COORDINATOR: [['/coordinator', 'Home', Home], ['/coordinator/opportunities', 'Notices', Briefcase], ['/coordinator/students', 'Students', Users], ['/coordinator/analytics', 'Analytics', BarChart3]],
}
const ROOTS = ['/', '/admin', '/coordinator', '/recruiter']

function Brand({ settings }) {
  return (
    <div className="flex items-center gap-2.5">
      <img src="/favicon.svg" alt="" className="h-8 w-8" />
      <div className="flex-1 leading-tight">
        <div className="font-display text-[17px] font-bold">PlaceHub</div>
        <div className="text-[11.5px] text-ink-faint">{settings?.collegeShortName || 'Placement Cell'}</div>
      </div>
      {settings?.collegeLogoUrl && <img src={settings.collegeLogoUrl} alt={`${settings.collegeShortName || 'College'} logo`} className="h-9 w-9 object-contain" />}
    </div>
  )
}

export default function Layout() {
  const { user, logout, meta } = useAuth()
  const { t } = useT()
  const nav = useNavigate()
  const [open, setOpen] = useState(false)
  const [unread, setUnread] = useState(0)
  const role = user.role

  useEffect(() => {
    if (role !== 'STUDENT') return
    const load = () => api.get('/api/student/notifications').then((r) => setUnread(r.unread)).catch(() => {})
    load()
    const t = setInterval(load, 60000)
    window.addEventListener('placehub:notifications', load)
    return () => { clearInterval(t); window.removeEventListener('placehub:notifications', load) }
  }, [role])

  const link = ([to, label, Icon]) => (
    <NavLink key={to} to={to} end={ROOTS.includes(to)} onClick={() => setOpen(false)}
      className={({ isActive }) => `flex items-center gap-3 rounded-xl px-3 py-2 text-[14px] font-medium transition-colors ${isActive ? 'bg-indigo-50 text-indigo-700' : 'text-ink-soft hover:bg-[#EEF0F5] hover:text-ink'}`}>
      <Icon className="h-[18px] w-[18px]" />
      <span className="flex-1">{t(label)}</span>
      {label === 'Notifications' && unread > 0 && <span className="num rounded-full bg-due px-1.5 text-[11px] font-bold text-white">{unread}</span>}
    </NavLink>
  )

  const sidebar = (
    <div className="flex h-full flex-col">
      <div className="px-4 pb-4 pt-5"><Brand settings={meta.settings} /></div>
      <nav className="flex-1 space-y-0.5 overflow-y-auto px-3" aria-label="Main">{NAV[role].map(link)}</nav>
      <div className="border-t border-line p-3">
        <div className="mb-2 px-2 text-sm">
          <div className="truncate font-semibold">{user.displayName || user.username}</div>
          <div className="truncate text-xs text-ink-faint">{role === 'STUDENT' ? user.username : role === 'COORDINATOR' ? user.department : role === 'RECRUITER' ? user.company?.name || 'Recruiter' : user.college ? `Placement cell · ${user.college}` : 'Placement cell · all colleges'}</div>
        </div>
        {role === 'STUDENT' && <LanguageSwitcher className="mb-2" />}
        <button className="btn-ghost w-full justify-start" onClick={async () => { await logout(); nav('/') }}><LogOut className="h-4 w-4" />{t('Log out')}</button>
      </div>
    </div>
  )

  return (
    <div className="min-h-screen lg:pl-[248px]">
      <aside className="fixed inset-y-0 left-0 z-30 hidden w-[248px] border-r border-line bg-white lg:block">{sidebar}</aside>

      <header className="sticky top-0 z-20 flex items-center justify-between border-b border-line bg-white/90 px-4 py-2.5 backdrop-blur lg:hidden">
        <Brand settings={meta.settings} />
        <div className="flex items-center gap-1">
          {role === 'STUDENT' && (
            <NavLink to="/notifications" className="btn-ghost relative p-2" aria-label={t('Notifications')}>
              <Bell className="h-5 w-5" />
              {unread > 0 && <span className="absolute right-1 top-1 h-2 w-2 rounded-full bg-due" />}
            </NavLink>
          )}
          <button className="btn-ghost p-2" onClick={() => setOpen(true)} aria-label={t('Open menu')}><Menu className="h-5 w-5" /></button>
        </div>
      </header>

      {open && (
        <div className="fixed inset-0 z-40 lg:hidden" onClick={() => setOpen(false)}>
          <div className="absolute inset-0 bg-ink/40" />
          <aside className="absolute inset-y-0 right-0 w-[280px] bg-white" onClick={(e) => e.stopPropagation()}>
            <button className="btn-ghost absolute right-2 top-3 p-2" onClick={() => setOpen(false)} aria-label={t('Close menu')}><X className="h-5 w-5" /></button>
            {sidebar}
          </aside>
        </div>
      )}

      <main className="mx-auto max-w-[1200px] px-4 pb-28 pt-6 sm:px-6 lg:px-10 lg:pb-12 lg:pt-8">
        <Outlet />
      </main>

      <nav className="fixed inset-x-0 bottom-0 z-20 grid border-t border-line bg-white lg:hidden" style={{ gridTemplateColumns: `repeat(${BOTTOM[role].length}, 1fr)` }} aria-label="Quick">
        {BOTTOM[role].map(([to, label, Icon]) => (
          <NavLink key={to} to={to} end={ROOTS.includes(to)}
            className={({ isActive }) => `flex flex-col items-center gap-0.5 py-2 text-[11px] font-semibold ${isActive ? 'text-indigo-600' : 'text-ink-faint'}`}>
            <Icon className="h-5 w-5" />{t(label)}
          </NavLink>
        ))}
      </nav>
    </div>
  )
}
