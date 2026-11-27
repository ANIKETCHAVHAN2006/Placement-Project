import { jsPDF } from 'jspdf'

/**
 * Canvas renderer for placement announcement posters (1080 x 1350).
 * Every template shows ONLY: student name, package, location, department, company logo, college logo.
 * Optional extras (e.g. role) appear only when the admin enables them.
 */
export const TEMPLATES = [
  { id: 'minimal', name: 'Minimal corporate' },
  { id: 'gradient', name: 'Modern gradient' },
  { id: 'engineering', name: 'Engineering blueprint' },
  { id: 'college', name: 'College placement' },
  { id: 'dark', name: 'Premium dark' },
]

const W = 1080, H = 1350
const DISPLAY = '"Bricolage Grotesque", system-ui, sans-serif'
const SANS = '"Instrument Sans", system-ui, sans-serif'

const loadImage = (src) => new Promise((resolve) => {
  if (!src) return resolve(null)
  const img = new Image()
  if (!src.startsWith('blob:') && !src.startsWith('data:')) img.crossOrigin = 'anonymous'
  img.onload = () => resolve(img)
  img.onerror = () => resolve(null)
  img.src = src
})

function fitText(ctx, text, maxWidth, startSize, weight, family, min = 40) {
  let size = startSize
  do { ctx.font = `${weight} ${size}px ${family}`; size -= 4 } while (ctx.measureText(text).width > maxWidth && size > min)
  return size + 4
}

function roundRect(ctx, x, y, w, h, r) {
  ctx.beginPath()
  ctx.moveTo(x + r, y); ctx.arcTo(x + w, y, x + w, y + h, r); ctx.arcTo(x + w, y + h, x, y + h, r)
  ctx.arcTo(x, y + h, x, y, r); ctx.arcTo(x, y, x + w, y, r); ctx.closePath()
}

function drawLogo(ctx, img, fallbackText, cx, cy, maxW, maxH, { plate = '#FFFFFF', textColor = '#161A33' } = {}) {
  const pad = 26
  const pw = maxW + pad * 2, ph = maxH + pad * 2
  ctx.save()
  ctx.fillStyle = plate
  roundRect(ctx, cx - pw / 2, cy - ph / 2, pw, ph, 28)
  ctx.fill()
  if (img) {
    const s = Math.min(maxW / img.width, maxH / img.height)
    const w = img.width * s, h = img.height * s
    ctx.drawImage(img, cx - w / 2, cy - h / 2, w, h)
  } else {
    ctx.fillStyle = textColor
    ctx.textAlign = 'center'
    ctx.textBaseline = 'middle'
    fitText(ctx, fallbackText, maxW, 64, 700, DISPLAY, 26)
    ctx.fillText(fallbackText, cx, cy)
  }
  ctx.restore()
}

const PALETTES = {
  minimal: { bg: '#FFFFFF', ink: '#161A33', soft: '#4A5070', accent: '#3A3FD1', plate: '#F3F4FA' },
  gradient: { bg: null, ink: '#FFFFFF', soft: 'rgba(255,255,255,.82)', accent: '#FFC857', plate: '#FFFFFF' },
  engineering: { bg: '#0F2D5C', ink: '#FFFFFF', soft: '#A9C3EA', accent: '#FFC857', plate: '#FFFFFF' },
  college: { bg: '#F7F3EA', ink: '#1C1F66', soft: '#4A5070', accent: '#B5261E', plate: '#FFFFFF' },
  dark: { bg: '#0E0F1A', ink: '#F4F1E8', soft: '#A7A9BC', accent: '#D4AF6A', plate: '#F4F1E8' },
}

function background(ctx, t, p) {
  if (t === 'gradient') {
    const g = ctx.createLinearGradient(0, 0, W, H)
    g.addColorStop(0, '#2E32A8'); g.addColorStop(0.55, '#4A4FE0'); g.addColorStop(1, '#8B5CF6')
    ctx.fillStyle = g; ctx.fillRect(0, 0, W, H)
    ctx.fillStyle = 'rgba(255,255,255,.08)'
    ctx.beginPath(); ctx.arc(W - 80, 160, 300, 0, Math.PI * 2); ctx.fill()
    ctx.beginPath(); ctx.arc(60, H - 120, 220, 0, Math.PI * 2); ctx.fill()
    return
  }
  ctx.fillStyle = p.bg; ctx.fillRect(0, 0, W, H)
  if (t === 'engineering') {
    ctx.strokeStyle = 'rgba(169,195,234,.13)'; ctx.lineWidth = 1
    for (let x = 0; x <= W; x += 36) { ctx.beginPath(); ctx.moveTo(x, 0); ctx.lineTo(x, H); ctx.stroke() }
    for (let y = 0; y <= H; y += 36) { ctx.beginPath(); ctx.moveTo(0, y); ctx.lineTo(W, y); ctx.stroke() }
    ctx.strokeStyle = 'rgba(169,195,234,.5)'; ctx.lineWidth = 3; ctx.strokeRect(40, 40, W - 80, H - 80)
    // gear motif
    ctx.save(); ctx.translate(W - 150, H - 170); ctx.strokeStyle = 'rgba(255,200,87,.35)'; ctx.lineWidth = 6
    ctx.beginPath(); ctx.arc(0, 0, 70, 0, Math.PI * 2); ctx.stroke()
    for (let i = 0; i < 12; i++) { ctx.rotate(Math.PI / 6); ctx.fillStyle = 'rgba(255,200,87,.35)'; ctx.fillRect(-9, -98, 18, 26) }
    ctx.restore()
  }
  if (t === 'minimal') { ctx.fillStyle = p.accent; ctx.fillRect(0, 0, 18, H) }
  if (t === 'college') {
    ctx.fillStyle = p.ink; ctx.fillRect(0, 0, W, 28); ctx.fillRect(0, H - 28, W, 28)
    ctx.strokeStyle = p.accent; ctx.lineWidth = 4; ctx.strokeRect(54, 70, W - 108, H - 140)
  }
  if (t === 'dark') {
    ctx.strokeStyle = p.accent; ctx.lineWidth = 2; ctx.strokeRect(48, 48, W - 96, H - 96)
    ctx.strokeRect(60, 60, W - 120, H - 120)
  }
}

export async function renderPoster(canvas, data, template = 'minimal') {
  const t = PALETTES[template] ? template : 'minimal'
  const p = PALETTES[t]
  try { await Promise.all([document.fonts.load(`800 120px ${DISPLAY}`), document.fonts.load(`600 40px ${SANS}`)]) } catch { /* fonts optional */ }
  const [companyImg, collegeImg] = await Promise.all([loadImage(data.companyLogo), loadImage(data.collegeLogo)])

  canvas.width = W; canvas.height = H
  const ctx = canvas.getContext('2d')
  background(ctx, t, p)
  ctx.textAlign = 'center'
  ctx.textBaseline = 'alphabetic'

  // PLACED!
  ctx.fillStyle = p.accent
  ctx.font = `800 132px ${DISPLAY}`
  ctx.fillText('PLACED!', W / 2, 250)

  // Company logo
  drawLogo(ctx, companyImg, data.companyName || 'Company', W / 2, 440, 380, 150, { plate: p.plate, textColor: '#161A33' })

  // Name
  const name = (data.studentName || 'Student Name').toUpperCase()
  ctx.fillStyle = p.ink
  fitText(ctx, name, W - 180, 92, 800, DISPLAY, 48)
  ctx.fillText(name, W / 2, 690)

  // Department
  ctx.fillStyle = p.soft
  ctx.font = `600 44px ${SANS}`
  ctx.fillText(data.department || '', W / 2, 760)

  // Package
  ctx.fillStyle = p.accent
  fitText(ctx, data.packageText || '', W - 200, 120, 800, DISPLAY, 60)
  ctx.fillText(data.packageText || '', W / 2, 920)

  // Location
  ctx.fillStyle = p.soft
  ctx.font = `500 42px ${SANS}`
  ctx.fillText(data.location || '', W / 2, 990)

  // Optional extras enabled by admin
  let y = 1042
  for (const extra of data.extras || []) {
    if (!extra) continue
    ctx.font = `500 34px ${SANS}`
    ctx.fillText(extra, W / 2, y); y += 46
  }

  // College logo
  drawLogo(ctx, collegeImg, data.collegeName || 'College', W / 2, 1180, collegeImg ? 170 : 300, collegeImg ? 150 : 90, { plate: p.plate, textColor: '#161A33' })
  return canvas
}

export function packageText(p) {
  if (p.packageLpa != null && p.packageLpa !== '') return `₹${Number(p.packageLpa).toFixed(2)} LPA`
  if (p.stipendPerMonth != null && p.stipendPerMonth !== '') return `₹${Number(p.stipendPerMonth).toLocaleString('en-IN')}/month`
  return ''
}

const slug = (s) => (s || 'poster').toLowerCase().replace(/[^a-z0-9]+/g, '-').replace(/(^-|-$)/g, '')

export function downloadCanvas(canvas, name, format) {
  const base = `placed-${slug(name)}`
  if (format === 'pdf') {
    const pdf = new jsPDF({ unit: 'px', format: [W, H], orientation: 'portrait', hotfixes: ['px_scaling'] })
    pdf.addImage(canvas.toDataURL('image/jpeg', 0.95), 'JPEG', 0, 0, W, H)
    pdf.save(`${base}.pdf`)
    return
  }
  const mime = format === 'jpg' ? 'image/jpeg' : 'image/png'
  const a = document.createElement('a')
  a.href = canvas.toDataURL(mime, 0.95)
  a.download = `${base}.${format}`
  document.body.appendChild(a); a.click(); a.remove()
}

export async function shareCanvas(canvas, name) {
  const blob = await new Promise((r) => canvas.toBlob(r, 'image/png'))
  const file = new File([blob], `placed-${slug(name)}.png`, { type: 'image/png' })
  if (navigator.canShare && navigator.canShare({ files: [file] })) {
    await navigator.share({ files: [file], title: `${name} - Placed!` })
    return true
  }
  return false
}
