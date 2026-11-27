import { jsPDF } from 'jspdf'
import autoTable from 'jspdf-autotable'

async function imageData(url) {
  try {
    const blob = await (await fetch(url)).blob()
    return await new Promise((res) => { const r = new FileReader(); r.onload = () => res(r.result); r.readAsDataURL(blob) })
  } catch { return null }
}

/** Builds the college-format resume (A4) from the ERP record and the resume profile. Returns a jsPDF document. */
export async function buildResume(student, profile, settings = {}) {
  const doc = new jsPDF({ unit: 'pt', format: 'a4' })
  const W = doc.internal.pageSize.getWidth(), H = doc.internal.pageSize.getHeight(), M = 42
  let y = 44
  const ensure = (h) => { if (y + h > H - 40) { doc.addPage(); y = 44 } }
  const logo = await imageData('/college-logo.png')
  if (logo) doc.addImage(logo, 'PNG', W - M - 46, y - 6, 46, 46)
  doc.setFont('helvetica', 'bold'); doc.setFontSize(20); doc.setTextColor(20, 24, 40)
  doc.text(student.name, M, y + 12)
  doc.setFont('helvetica', 'normal'); doc.setFontSize(10); doc.setTextColor(80, 86, 100)
  let hy = y + 28
  const line = (t) => { const ls = doc.splitTextToSize(t, W - 2 * M - 60); doc.text(ls, M, hy); hy += ls.length * 13 }
  if (profile.headline) line(profile.headline)
  line([student.collegeEmail || student.email, student.mobile].filter(Boolean).join('  |  '))
  const links = Object.values(profile.links || {}).filter(Boolean)
  if (links.length) line(links.join('  |  '))
  line(`${student.department}, ${settings.collegeName || student.college}  |  PRN ${student.prn}`)
  y = Math.max(hy, y + 56) + 4
  doc.setDrawColor(60, 70, 200); doc.setLineWidth(1.2); doc.line(M, y, W - M, y); y += 16

  const heading = (t) => {
    ensure(30)
    doc.setFont('helvetica', 'bold'); doc.setFontSize(11.5); doc.setTextColor(60, 70, 200)
    doc.text(t.toUpperCase(), M, y); y += 5
    doc.setDrawColor(220, 224, 235); doc.setLineWidth(0.6); doc.line(M, y, W - M, y); y += 13
    doc.setTextColor(20, 24, 40)
  }
  const para = (t, size = 10, bold = false, indent = 0) => {
    doc.setFont('helvetica', bold ? 'bold' : 'normal'); doc.setFontSize(size)
    const lines = doc.splitTextToSize(t, W - 2 * M - indent)
    ensure(lines.length * (size + 3))
    doc.text(lines, M + indent, y); y += lines.length * (size + 3)
  }
  const item = (title, right, sub, desc) => {
    ensure(28)
    doc.setFont('helvetica', 'bold'); doc.setFontSize(10.5); doc.text(doc.splitTextToSize(title, W - 2 * M - 120)[0], M, y)
    if (right) { doc.setFont('helvetica', 'normal'); doc.setFontSize(9.5); doc.setTextColor(90, 96, 110); doc.text(right, W - M, y, { align: 'right' }); doc.setTextColor(20, 24, 40) }
    y += 13
    if (sub) { doc.setFont('helvetica', 'italic'); doc.setFontSize(9.5); doc.setTextColor(90, 96, 110); para(sub, 9.5); doc.setTextColor(20, 24, 40) }
    if (desc) para(desc, 9.8)
    y += 5
  }

  if (profile.summary) { heading('Profile'); para(profile.summary); y += 6 }

  heading('Education')
  const sc = profile.schooling || {}
  const rows = [[`${student.course || 'B.E.'} ${student.department}`, settings.collegeName || student.college, String(student.passoutYear || ''), student.cgpa != null ? `CGPA ${student.cgpa}` : '']]
  if (sc.twelfthPercent) rows.push(['HSC (12th)', sc.twelfthBoard || '', sc.twelfthYear || '', `${sc.twelfthPercent}%`])
  if (sc.diplomaPercent) rows.push(['Diploma', '', sc.diplomaYear || '', `${sc.diplomaPercent}%`])
  if (sc.tenthPercent) rows.push(['SSC (10th)', sc.tenthBoard || '', sc.tenthYear || '', `${sc.tenthPercent}%`])
  autoTable(doc, { startY: y, margin: { left: M, right: M }, head: [['Qualification', 'Institute / Board', 'Year', 'Score']], body: rows,
    styles: { fontSize: 9.5, cellPadding: 4 }, headStyles: { fillColor: [238, 240, 250], textColor: [30, 34, 60] }, theme: 'grid' })
  y = doc.lastAutoTable.finalY + 10
  if (student.activeBacklogs != null) { doc.setFontSize(9); doc.setTextColor(90, 96, 110); doc.text(`Active backlogs: ${student.activeBacklogs}`, M, y); doc.setTextColor(20, 24, 40); y += 20 }

  if (profile.skills?.length) { heading('Skills'); para(profile.skills.join('  •  ')); y += 6 }
  if (profile.internships?.length) { heading('Internships and training'); profile.internships.forEach((i) => item(i.company + (i.role ? `, ${i.role}` : ''), i.period, null, i.description)) }
  if (profile.projects?.length) { heading('Projects'); profile.projects.forEach((p) => item(p.title, p.period, [p.tech, p.link].filter(Boolean).join('  |  '), p.description)) }
  if (profile.certifications?.length) { heading('Certifications'); profile.certifications.forEach((c) => item(c.name, c.year, [c.issuer, c.link].filter(Boolean).join('  |  '))) }
  if (profile.achievements?.length) { heading('Achievements'); profile.achievements.forEach((a) => para(`•  ${a}`, 10, false, 4)); y += 6 }

  const n = doc.getNumberOfPages()
  for (let i = 1; i <= n; i++) {
    doc.setPage(i); doc.setFontSize(8); doc.setTextColor(150, 155, 165)
    doc.text(`Generated from the ${settings.collegeShortName || 'college'} placement portal. Academic details as per college records.`, M, H - 22)
  }
  return doc
}
