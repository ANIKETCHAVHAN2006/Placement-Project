import { createContext, useContext, useEffect, useState, useCallback } from 'react'
import { api, setUnauthorizedHandler } from './api'
import { clearForLogout, unreachable } from './checkinOffline'

const AuthCtx = createContext(null)

/**
 * Sign-in calls return either { user } (signed in; the session cookie is set by the server)
 * or a pending step: { verificationRequired } (student college email), { mfaRequired } / { mfaSetupRequired } (staff).
 */
export function AuthProvider({ children }) {
  const [user, setUser] = useState(null)
  const [loading, setLoading] = useState(true)
  const [offline, setOffline] = useState(false)
  const [meta, setMeta] = useState({ departments: [], colleges: [], courses: [], settings: {}, emailDomains: [] })

  const dropUser = useCallback(() => setUser(null), [])
  const refreshMeta = useCallback(() => api.get('/api/public/meta').then(setMeta).catch(() => {}), [])

  useEffect(() => {
    setUnauthorizedHandler(dropUser)
    refreshMeta()
    api.get('/api/auth/me').then((u) => { setUser(u); setOffline(false) })
      .catch((e) => { setUser(null); setOffline(unreachable(e)) })
      .finally(() => setLoading(false))
  }, [dropUser, refreshMeta])

  const finish = (r) => { if (r.user) setUser(r.user); return r }
  const studentLogin = async (prn, password) => finish(await api.post('/api/auth/student-login', { prn, password }))
  const staffLogin = async (username, password) => finish(await api.post('/api/auth/login', { username, password }))
  const googleLogin = async (credential) => finish(await api.post('/api/auth/google', { credential }))
  const sendEmailCode = (verificationToken, email) => api.post('/api/auth/email/send-code', { verificationToken, email })
  const verifyEmailCode = async (verificationToken, email, code) => finish(await api.post('/api/auth/email/verify', { verificationToken, email, code }))
  const verifyEmailWithGoogle = async (verificationToken, credential) => finish(await api.post('/api/auth/email/verify-google', { verificationToken, credential }))
  const mfaVerify = async (mfaToken, code, recoveryCode) => finish(await api.post('/api/auth/mfa/verify', { mfaToken, code, recoveryCode }))
  /** Returns the backup codes; the caller shows them before entering the app (call enter(r) afterwards). */
  const mfaSetupConfirm = (mfaToken, code) => api.post('/api/auth/mfa/setup-confirm', { mfaToken, code })
  const enter = (r) => finish(r)
  const logout = useCallback(async () => {
    try { await api.post('/api/auth/logout') } catch { /* already logged out */ }
    clearForLogout()
    setUser(null)
  }, [])

  return (
    <AuthCtx.Provider value={{ user, setUser, loading, studentLogin, staffLogin, googleLogin, sendEmailCode, verifyEmailCode,
      verifyEmailWithGoogle, mfaVerify, mfaSetupConfirm, enter, logout, meta, refreshMeta, offline }}>
      {children}
    </AuthCtx.Provider>
  )
}

export const useAuth = () => useContext(AuthCtx)
