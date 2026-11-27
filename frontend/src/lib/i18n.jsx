import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react'
import { api } from './api'
import { useAuth } from './auth'
import { setFormatLanguage } from './format'
import mr from '../locales/mr'
import hi from '../locales/hi'

/**
 * Marathi and Hindi for the student side of the portal.
 * Texts are looked up by their English wording, so anything not translated yet simply shows in English.
 * The student's choice is saved on their account (emails and phone notifications use it too); before login it is
 * remembered in this browser. Staff screens stay in English.
 */
export const LANGS = [{ code: 'en', label: 'English' }, { code: 'mr', label: 'मराठी' }, { code: 'hi', label: 'हिंदी' }]
const DICTS = { mr, hi }
const KEY = 'placehub.lang'
const read = () => { try { return localStorage.getItem(KEY) } catch { return null } }
const write = (v) => { try { localStorage.setItem(KEY, v) } catch { /* private mode */ } }

const Ctx = createContext({ lang: 'en', setLang: () => {}, t: (s) => s })

export function I18nProvider({ children }) {
  const { user, setUser } = useAuth()
  const [chosen, setChosen] = useState(() => (LANGS.some((l) => l.code === read()) ? read() : 'en'))
  const isStudent = user?.role === 'STUDENT'
  const saved = isStudent ? user.student?.language : null

  // Signed in: the account's language wins. First sign-in after choosing a language on the login page: save it.
  useEffect(() => {
    if (!isStudent) return
    if (saved && saved !== chosen) { setChosen(saved); write(saved) }
    else if (!saved && chosen !== 'en') api.put('/api/student/language', { language: chosen }).catch(() => {})
  }, [isStudent, saved]) // eslint-disable-line react-hooks/exhaustive-deps

  const lang = user && !isStudent ? 'en' : chosen
  useEffect(() => { document.documentElement.lang = lang }, [lang])

  const setLang = useCallback(async (code) => {
    setChosen(code); write(code)
    if (isStudent) {
      await api.put('/api/student/language', { language: code })
      setUser((u) => (u ? { ...u, student: { ...u.student, language: code } } : u))
    }
  }, [isStudent, setUser])

  const t = useCallback((s, vars) => {
    let out = (lang !== 'en' && DICTS[lang][s]) || s
    if (vars) out = out.replace(/\{(\w+)\}/g, (m, k) => (vars[k] ?? m))
    return out
  }, [lang])

  // Before children render: shared date/money helpers follow the language too.
  useMemo(() => setFormatLanguage(lang, t), [lang, t])
  const value = useMemo(() => ({ lang, setLang, t }), [lang, setLang, t])
  return <Ctx.Provider value={value}>{children}</Ctx.Provider>
}

export const useT = () => useContext(Ctx)

export function LanguageSwitcher({ className = '' }) {
  const { lang, setLang } = useT()
  return (
    <div className={`flex rounded-lg border border-line p-0.5 text-sm ${className}`} role="group" aria-label="Language / भाषा">
      {LANGS.map((l) => (
        <button key={l.code} type="button" lang={l.code} onClick={() => setLang(l.code)} aria-pressed={lang === l.code}
          className={`flex-1 rounded-md px-2.5 py-1 ${lang === l.code ? 'bg-indigo-600 font-semibold text-white' : 'text-ink-soft hover:bg-paper'}`}>{l.label}</button>
      ))}
    </div>
  )
}
