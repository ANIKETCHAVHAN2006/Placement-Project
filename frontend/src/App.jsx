import { Routes, Route, Navigate, useLocation, useSearchParams } from 'react-router-dom'
import { useAuth } from './lib/auth'
import { PageLoader } from './components/ui'
import Layout from './components/Layout'
import Landing from './pages/Landing'
import Login from './pages/Login'
import StudentDashboard from './pages/student/Dashboard'
import Opportunities from './pages/student/Opportunities'
import OpportunityDetail from './pages/student/OpportunityDetail'
import Applications from './pages/student/Applications'
import CalendarPage from './pages/CalendarPage'
import Companies from './pages/Companies'
import CompanyDetail from './pages/CompanyDetail'
import Documents from './pages/student/Documents'
import MyPlacements from './pages/student/MyPlacements'
import Notifications from './pages/student/Notifications'
import Profile from './pages/student/Profile'
import Gallery from './pages/Gallery'
import AdminDashboard from './pages/admin/AdminDashboard'
import AdminCompanies from './pages/admin/AdminCompanies'
import AdminOpportunities from './pages/admin/AdminOpportunities'
import OpportunityForm from './pages/admin/OpportunityForm'
import OpportunityManage from './pages/admin/OpportunityManage'
import AdminApplications from './pages/admin/AdminApplications'
import AdminStudents from './pages/admin/AdminStudents'
import AdminPlacements from './pages/admin/AdminPlacements'
import Posters from './pages/admin/Posters'
import Analytics from './pages/Analytics'
import AdminNotifications from './pages/admin/AdminNotifications'
import ImportPage from './pages/admin/ImportPage'
import SettingsPage from './pages/admin/SettingsPage'
import Security from './pages/Security'
import Offers from './pages/student/Offers'
import AdminOffers from './pages/admin/AdminOffers'
import Debarments from './pages/admin/Debarments'
import RecruiterSignup from './pages/RecruiterSignup'
import RecruiterDashboard from './pages/recruiter/RecruiterDashboard'
import JnfForm from './pages/recruiter/JnfForm'
import RecruiterDrive from './pages/recruiter/RecruiterDrive'
import AdminRecruiters from './pages/admin/AdminRecruiters'
import CheckIn from './pages/CheckIn'
import CoordReport from './pages/coordinator/CoordReport'
import Feedback from './pages/public/Feedback'
import CompanyFeedback from './pages/admin/CompanyFeedback'
import DrivePlan from './pages/admin/DrivePlan'
import DaySheet from './pages/admin/DaySheet'
import Venues from './pages/admin/Venues'
import { hasKits as hasCheckinKits } from './lib/checkinOffline'
import Prep from './pages/prep/Prep'
import CodingProblemPage from './pages/prep/CodingProblemPage'
import CodingAttemptPage from './pages/prep/CodingAttemptPage'
import MockTestPage from './pages/prep/MockTestPage'
import AdminPrep from './pages/prep/AdminPrep'
import HelpDesk from './pages/help/HelpDesk'
import StaffHelpDesk from './pages/help/StaffHelpDesk'
import Record from './pages/public/Record'
import Recruiters from './pages/public/Recruiters'
import Placed from './pages/public/Placed'
import Recruit from './pages/public/Recruit'
import Reports from './pages/reports/Reports'
import DataImport from './pages/admin/DataImport'
import Referrals from './pages/alumni/Referrals'
import Privacy from './pages/alumni/Privacy'
import ConsentGate from './components/ConsentGate'

const PUBLIC = [['/record', <Record />], ['/recruiters', <Recruiters />], ['/placed', <Placed />], ['/recruit', <Recruit />], ['/feedback/:token', <Feedback />]]
import CoordDashboard from './pages/coordinator/CoordDashboard'
import CoordOpportunities from './pages/coordinator/CoordOpportunities'
import CoordStudents from './pages/coordinator/CoordStudents'
import StudentTraining from './pages/training/StudentTraining'
import Attend from './pages/training/Attend'
import StaffTraining from './pages/training/StaffTraining'
import TrainingSheet from './pages/training/TrainingSheet'
import ProjectorScreen from './pages/training/ProjectorScreen'
import { safeNext } from './lib/next'

const HOME = { STUDENT: '/', ADMIN: '/admin', COORDINATOR: '/coordinator', RECRUITER: '/recruiter' }

function Guard({ roles, children }) {
  const { user } = useAuth()
  const loc = useLocation()
  if (!user) return <Navigate to={`/login?next=${encodeURIComponent(loc.pathname + loc.search)}`} replace />
  if (roles && !roles.includes(user.role)) return <Navigate to={HOME[user.role]} replace />
  return children
}

/** Signed out on a private page (e.g. a scanned attendance QR): go to login, then come back. */
function ToLogin() {
  const loc = useLocation()
  const here = loc.pathname + loc.search
  return <Navigate to={here === '/' ? '/login' : `/login?next=${encodeURIComponent(here)}`} replace />
}

/** Signed in while on /login: continue to where they were going, or their home page. */
function AfterLogin({ home }) {
  const [params] = useSearchParams()
  return <Navigate to={safeNext(params.get('next')) || home} replace />
}

export default function App() {
  const { user, loading, offline } = useAuth()
  if (loading) return <PageLoader />
  // Drive-day scanner phones keep checking students in from the lists saved on the phone.
  if (!user && offline && hasCheckinKits() && window.location.pathname === '/checkin') return (
    <div className="min-h-screen bg-paper px-4 py-6 sm:px-8"><CheckIn offlineOnly /></div>
  )
  if (!user && offline) return (
    <div className="flex min-h-screen flex-col items-center justify-center gap-3 bg-paper px-6 text-center">
      <img src="/icon-192.png" alt="" className="h-16 w-16" />
      <h1 className="font-display text-2xl font-bold">You’re offline</h1>
      <p className="max-w-sm text-ink-soft">PlaceHub needs an internet connection to show your drives and applications. You’re still logged in.</p>
      <button className="btn-primary" onClick={() => location.reload()}>Try again</button>
      {hasCheckinKits() && <a href="/checkin" className="btn-outline">Open drive check-in (saved lists)</a>}
    </div>
  )

  if (!user) {
    return (
      <Routes>
        <Route path="/" element={<Landing />} />
        <Route path="/login" element={<Login />} />
        <Route path="/recruit/signup" element={<RecruiterSignup />} />
        {PUBLIC.map(([p, el]) => <Route key={p} path={p} element={el} />)}
        <Route path="*" element={<ToLogin />} />
      </Routes>
    )
  }

  return (
    <ConsentGate>
    <Routes>
      <Route path="/login" element={<AfterLogin home={HOME[user.role]} />} />
      <Route path="/admin/opportunities/:id/plan/print" element={<Guard roles={['ADMIN']}><DaySheet /></Guard>} />
      <Route path="/staff/training/:id/screen" element={<Guard roles={['ADMIN', 'COORDINATOR']}><ProjectorScreen /></Guard>} />
      {PUBLIC.map(([p, el]) => <Route key={p} path={p} element={el} />)}
      <Route element={<Layout />}>
        {/* Student */}
        <Route path="/" element={user.role === 'STUDENT' ? <StudentDashboard /> : <Navigate to={HOME[user.role]} replace />} />
        <Route path="/opportunities" element={<Guard roles={['STUDENT']}><Opportunities /></Guard>} />
        <Route path="/internships" element={<Guard roles={['STUDENT']}><Opportunities internships /></Guard>} />
        <Route path="/opportunities/:id" element={<Guard roles={['STUDENT']}><OpportunityDetail /></Guard>} />
        <Route path="/applications" element={<Guard roles={['STUDENT']}><Applications /></Guard>} />
        <Route path="/calendar" element={<Guard roles={['STUDENT']}><CalendarPage /></Guard>} />
        <Route path="/documents" element={<Guard roles={['STUDENT']}><Documents /></Guard>} />
        <Route path="/placements" element={<Guard roles={['STUDENT']}><MyPlacements /></Guard>} />
        <Route path="/offers" element={<Guard roles={['STUDENT']}><Offers /></Guard>} />
        <Route path="/notifications" element={<Guard roles={['STUDENT']}><Notifications /></Guard>} />
        <Route path="/profile" element={<Guard roles={['STUDENT']}><Profile /></Guard>} />
        {/* Shared */}
        <Route path="/companies" element={<Guard roles={['STUDENT', 'ADMIN', 'COORDINATOR']}><Companies /></Guard>} />
        <Route path="/companies/:id" element={<Guard roles={['STUDENT', 'ADMIN', 'COORDINATOR']}><CompanyDetail /></Guard>} />
        <Route path="/gallery" element={<Guard roles={['STUDENT', 'ADMIN', 'COORDINATOR']}><Gallery /></Guard>} />
        <Route path="/security" element={<Security />} />
        <Route path="/referrals" element={<Guard roles={['STUDENT']}><Referrals /></Guard>} />
        <Route path="/privacy" element={<Guard roles={['STUDENT']}><Privacy /></Guard>} />
        <Route path="/admin/reports" element={<Guard roles={['ADMIN']}><Reports /></Guard>} />
        <Route path="/admin/import" element={<Guard roles={['ADMIN']}><DataImport /></Guard>} />
        <Route path="/checkin" element={<Guard roles={['ADMIN', 'COORDINATOR']}><CheckIn /></Guard>} />
        <Route path="/prep" element={<Guard roles={['STUDENT']}><Prep /></Guard>} />
        <Route path="/training" element={<Guard roles={['STUDENT']}><StudentTraining /></Guard>} />
        <Route path="/attend/:id" element={<Guard roles={['STUDENT']}><Attend /></Guard>} />
        <Route path="/staff/training" element={<Guard roles={['ADMIN', 'COORDINATOR']}><StaffTraining /></Guard>} />
        <Route path="/staff/training/:id" element={<Guard roles={['ADMIN', 'COORDINATOR']}><TrainingSheet /></Guard>} />
        <Route path="/prep/tests/:id" element={<Guard roles={['STUDENT']}><MockTestPage /></Guard>} />
        <Route path="/prep/coding/:id" element={<Guard roles={['STUDENT']}><CodingProblemPage /></Guard>} />
        <Route path="/prep/coding/attempts/:id" element={<Guard roles={['STUDENT']}><CodingAttemptPage /></Guard>} />
        <Route path="/help" element={<Guard roles={['STUDENT']}><HelpDesk /></Guard>} />
        <Route path="/help/:id" element={<Guard roles={['STUDENT']}><HelpDesk /></Guard>} />
        <Route path="/admin/prep" element={<Guard roles={['ADMIN']}><AdminPrep /></Guard>} />
        <Route path="/staff/help" element={<Guard roles={['ADMIN', 'COORDINATOR']}><StaffHelpDesk /></Guard>} />
        <Route path="/staff/help/:id" element={<Guard roles={['ADMIN', 'COORDINATOR']}><StaffHelpDesk /></Guard>} />
        {/* Admin */}
        <Route path="/admin" element={<Guard roles={['ADMIN']}><AdminDashboard /></Guard>} />
        <Route path="/admin/companies" element={<Guard roles={['ADMIN']}><AdminCompanies /></Guard>} />
        <Route path="/admin/opportunities" element={<Guard roles={['ADMIN']}><AdminOpportunities /></Guard>} />
        <Route path="/admin/opportunities/new" element={<Guard roles={['ADMIN']}><OpportunityForm /></Guard>} />
        <Route path="/admin/opportunities/:id/edit" element={<Guard roles={['ADMIN']}><OpportunityForm /></Guard>} />
        <Route path="/admin/opportunities/:id/plan" element={<Guard roles={['ADMIN']}><DrivePlan /></Guard>} />
        <Route path="/admin/feedback" element={<Guard roles={['ADMIN']}><CompanyFeedback /></Guard>} />
        <Route path="/admin/venues" element={<Guard roles={['ADMIN']}><Venues /></Guard>} />
        <Route path="/admin/opportunities/:id" element={<Guard roles={['ADMIN']}><OpportunityManage /></Guard>} />
        <Route path="/admin/applications" element={<Guard roles={['ADMIN']}><AdminApplications /></Guard>} />
        <Route path="/admin/students" element={<Guard roles={['ADMIN']}><AdminStudents /></Guard>} />
        <Route path="/admin/placements" element={<Guard roles={['ADMIN']}><AdminPlacements /></Guard>} />
        <Route path="/admin/offers" element={<Guard roles={['ADMIN']}><AdminOffers /></Guard>} />
        <Route path="/admin/debarments" element={<Guard roles={['ADMIN']}><Debarments /></Guard>} />
        <Route path="/admin/recruiters" element={<Guard roles={['ADMIN']}><AdminRecruiters /></Guard>} />
        {/* Recruiter */}
        <Route path="/recruiter" element={<Guard roles={['RECRUITER']}><RecruiterDashboard /></Guard>} />
        <Route path="/recruiter/jnf" element={<Guard roles={['RECRUITER']}><JnfForm /></Guard>} />
        <Route path="/recruiter/drives/:id" element={<Guard roles={['RECRUITER']}><RecruiterDrive /></Guard>} />
        <Route path="/admin/posters" element={<Guard roles={['ADMIN']}><Posters /></Guard>} />
        <Route path="/admin/analytics" element={<Guard roles={['ADMIN']}><Analytics /></Guard>} />
        <Route path="/admin/notifications" element={<Guard roles={['ADMIN']}><AdminNotifications /></Guard>} />
        <Route path="/admin/email-import" element={<Guard roles={['ADMIN']}><ImportPage source="EMAIL" /></Guard>} />
        <Route path="/admin/whatsapp-import" element={<Guard roles={['ADMIN']}><ImportPage source="WHATSAPP" /></Guard>} />
        <Route path="/admin/calendar" element={<Guard roles={['ADMIN']}><CalendarPage admin /></Guard>} />
        <Route path="/admin/settings" element={<Guard roles={['ADMIN']}><SettingsPage /></Guard>} />
        {/* Coordinator */}
        <Route path="/coordinator" element={<Guard roles={['COORDINATOR']}><CoordDashboard /></Guard>} />
        <Route path="/coordinator/opportunities" element={<Guard roles={['COORDINATOR']}><CoordOpportunities /></Guard>} />
        <Route path="/coordinator/students" element={<Guard roles={['COORDINATOR']}><CoordStudents /></Guard>} />
        <Route path="/coordinator/analytics" element={<Guard roles={['COORDINATOR']}><Analytics /></Guard>} />
        <Route path="/coordinator/report" element={<Guard roles={['COORDINATOR']}><CoordReport /></Guard>} />
        <Route path="*" element={<Navigate to={HOME[user.role]} replace />} />
      </Route>
    </Routes>
    </ConsentGate>
  )
}
