/** Where to go after signing in: only paths on this site (never "//other-site" or "https://…"). */
export function safeNext(value) {
  if (!value || typeof value !== 'string') return null
  if (!value.startsWith('/') || value.startsWith('//') || value.startsWith('/\\')) return null
  return value
}
