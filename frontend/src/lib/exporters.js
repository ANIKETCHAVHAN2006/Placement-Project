import * as XLSX from 'xlsx'
import { jsPDF } from 'jspdf'
import autoTable from 'jspdf-autotable'

/** columns: [{ key, label, value?(row) }] */
function matrix(rows, columns) {
  return rows.map((r) => columns.map((c) => {
    const v = c.value ? c.value(r) : r[c.key]
    return v == null ? '' : v
  }))
}

export function exportCsv(name, rows, columns) {
  const esc = (v) => { const s = String(v); return /[",\n]/.test(s) ? `"${s.replace(/"/g, '""')}"` : s }
  const lines = [columns.map((c) => esc(c.label)).join(','), ...matrix(rows, columns).map((r) => r.map(esc).join(','))]
  const blob = new Blob(['﻿' + lines.join('\n')], { type: 'text/csv;charset=utf-8' })
  save(blob, `${name}.csv`)
}

export function exportXlsx(name, rows, columns) {
  const ws = XLSX.utils.aoa_to_sheet([columns.map((c) => c.label), ...matrix(rows, columns)])
  ws['!cols'] = columns.map((c) => ({ wch: Math.max(10, c.label.length + 2) }))
  const wb = XLSX.utils.book_new()
  XLSX.utils.book_append_sheet(wb, ws, name.slice(0, 31))
  XLSX.writeFile(wb, `${name}.xlsx`)
}

export function exportPdf(name, title, rows, columns) {
  const doc = new jsPDF({ orientation: columns.length > 6 ? 'landscape' : 'portrait' })
  doc.setFontSize(15)
  doc.text(title, 14, 16)
  doc.setFontSize(9)
  doc.setTextColor(120)
  doc.text(`Generated ${new Date().toLocaleString('en-IN')}`, 14, 22)
  autoTable(doc, {
    startY: 27,
    head: [columns.map((c) => c.label)],
    body: matrix(rows, columns).map((r) => r.map((v) => String(v).replace('₹', 'Rs. '))),
    styles: { fontSize: 8 },
    headStyles: { fillColor: [58, 63, 209] },
  })
  doc.save(`${name}.pdf`)
}

function save(blob, filename) {
  const a = document.createElement('a')
  a.href = URL.createObjectURL(blob)
  a.download = filename
  document.body.appendChild(a)
  a.click()
  a.remove()
  setTimeout(() => URL.revokeObjectURL(a.href), 3000)
}
