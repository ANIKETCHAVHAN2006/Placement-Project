// "Add to Google Calendar" links and .ics files for placement events. Times are India time (Asia/Kolkata).
const pad = (n) => String(n).padStart(2, '0')
const local = (d) => `${d.getFullYear()}${pad(d.getMonth() + 1)}${pad(d.getDate())}T${pad(d.getHours())}${pad(d.getMinutes())}00`
const duration = (type) => (type === 'DEADLINE' ? 15 : 60)

export function eventTitle(e) { return e.company && !e.title.includes(e.company) ? `${e.company}: ${e.title}` : e.title }

export function googleLink(e) {
  const start = new Date(e.date), end = new Date(start.getTime() + duration(e.type) * 60000)
  const p = new URLSearchParams({ action: 'TEMPLATE', text: eventTitle(e), dates: `${local(start)}/${local(end)}`, ctz: 'Asia/Kolkata',
    details: `${e.role || ''}\n${location.origin}/opportunities/${e.opportunityId || ''}` })
  return `https://calendar.google.com/calendar/render?${p}`
}

const esc = (s = '') => s.replace(/\\/g, '\\\\').replace(/;/g, '\;').replace(/,/g, '\\,').replace(/\n/g, '\\n')

export function downloadIcs(events, name = 'placement-calendar') {
  const now = new Date().toISOString().replace(/[-:]/g, '').replace(/\.\d+Z$/, 'Z')
  const lines = ['BEGIN:VCALENDAR', 'VERSION:2.0', 'PRODID:-//PlaceHub//Placement calendar//EN', 'CALSCALE:GREGORIAN',
    'BEGIN:VTIMEZONE', 'TZID:Asia/Kolkata', 'BEGIN:STANDARD', 'DTSTART:19700101T000000', 'TZOFFSETFROM:+0530', 'TZOFFSETTO:+0530', 'TZNAME:IST', 'END:STANDARD', 'END:VTIMEZONE']
  events.forEach((e, i) => {
    const start = new Date(e.date), end = new Date(start.getTime() + duration(e.type) * 60000)
    lines.push('BEGIN:VEVENT', `UID:placehub-${e.opportunityId || 'x'}-${e.type}-${i}@placehub`, `DTSTAMP:${now}`, `DTSTART;TZID=Asia/Kolkata:${local(start)}`,
      `DTEND;TZID=Asia/Kolkata:${local(end)}`, `SUMMARY:${esc(eventTitle(e))}`, `DESCRIPTION:${esc(e.role || '')}`,
      ...(e.type === 'DEADLINE' ? ['BEGIN:VALARM', 'TRIGGER:-PT24H', 'ACTION:DISPLAY', `DESCRIPTION:${esc(eventTitle(e))}`, 'END:VALARM'] : []), 'END:VEVENT')
  })
  lines.push('END:VCALENDAR')
  const a = document.createElement('a')
  a.href = URL.createObjectURL(new Blob([lines.join('\r\n')], { type: 'text/calendar' }))
  a.download = `${name}.ics`
  a.click()
}
