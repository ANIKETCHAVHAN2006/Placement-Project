import { useAuth } from '../lib/auth'

/** Thin strip on every page of the public demo site, so nobody mistakes it for the real portal. */
export default function DemoBanner() {
  const { meta } = useAuth()
  if (!meta.demo) return null
  return (
    <div className="bg-amber-100 px-3 py-1 text-center text-xs font-medium text-amber-900 print:hidden" role="note">
      Demo site: all students, companies and drives are fictional. Anything you change is reset when the server restarts.
    </div>
  )
}
