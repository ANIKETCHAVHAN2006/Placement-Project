import { useState } from 'react'
import { ResponsiveContainer, BarChart, Bar, XAxis, YAxis, CartesianGrid, Tooltip, LineChart, Line, PieChart, Pie, Cell, LabelList } from 'recharts'
import { Table2, BarChart3 } from 'lucide-react'

export const INDIGO = '#3A3FD1'
// Validated categorical order (CVD-separated, see dataviz validator): indigo, teal, amber, rose.
export const CATEGORICAL = ['#3A3FD1', '#0E9384', '#D08A12', '#C2477F']
const AXIS = { fontSize: 12, fill: '#4A5070' }
const GRID = '#EDEFF5'

function Tip({ active, payload, label, unit = '', valueLabel }) {
  if (!active || !payload?.length) return null
  return (
    <div className="rounded-lg border border-line bg-white px-3 py-2 text-xs shadow-card">
      <div className="font-semibold text-ink">{label ?? payload[0].payload.name}</div>
      {payload.map((p) => <div key={p.dataKey} className="num text-ink-soft">{valueLabel || p.name}: <b className="text-ink">{p.value}{unit}</b></div>)}
    </div>
  )
}

/** Chart card with a table view for every chart (accessibility + exact numbers). */
export function ChartCard({ title, subtitle, rows, columns, children, height = 260 }) {
  const [table, setTable] = useState(false)
  return (
    <section className="card p-4 sm:p-5">
      <div className="mb-3 flex items-start justify-between gap-3">
        <div><h3 className="font-display text-[16px] font-semibold">{title}</h3>{subtitle && <p className="text-xs text-ink-soft">{subtitle}</p>}</div>
        <button className="btn-ghost px-2 py-1 text-xs" onClick={() => setTable((t) => !t)} aria-pressed={table}>
          {table ? <><BarChart3 className="h-3.5 w-3.5" />Chart</> : <><Table2 className="h-3.5 w-3.5" />Table</>}
        </button>
      </div>
      {table ? (
        <div className="table-wrap" style={{ maxHeight: height + 20 }}>
          <table className="tbl"><thead><tr>{columns.map((c) => <th key={c.key}>{c.label}</th>)}</tr></thead>
            <tbody>{rows.map((r, i) => <tr key={i}>{columns.map((c) => <td key={c.key} className="num">{r[c.key]}</td>)}</tr>)}</tbody></table>
        </div>
      ) : rows.length === 0 ? <div className="flex items-center justify-center text-sm text-ink-faint" style={{ height }}>No data for these filters.</div>
        : <div style={{ height }}>{children}</div>}
    </section>
  )
}

export function HBar({ data, x, y, unit = '', valueLabel = 'Count' }) {
  return (
    <ResponsiveContainer>
      <BarChart data={data} layout="vertical" margin={{ left: 8, right: 36, top: 0, bottom: 0 }} barCategoryGap={6}>
        <CartesianGrid horizontal={false} stroke={GRID} />
        <XAxis type="number" tick={AXIS} axisLine={false} tickLine={false} allowDecimals={false} />
        <YAxis type="category" dataKey={y} tick={AXIS} width={150} axisLine={false} tickLine={false} interval={0} />
        <Tooltip cursor={{ fill: '#F3F4FA' }} content={<Tip unit={unit} valueLabel={valueLabel} />} />
        <Bar dataKey={x} fill={INDIGO} radius={[0, 4, 4, 0]} maxBarSize={18}>
          <LabelList dataKey={x} position="right" style={{ fontSize: 11, fill: '#4A5070' }} formatter={(v) => `${v}${unit}`} />
        </Bar>
      </BarChart>
    </ResponsiveContainer>
  )
}

export function VBar({ data, x, y, unit = '', valueLabel = 'Count', color = INDIGO }) {
  return (
    <ResponsiveContainer>
      <BarChart data={data} margin={{ left: -12, right: 8, top: 18, bottom: 0 }}>
        <CartesianGrid vertical={false} stroke={GRID} />
        <XAxis dataKey={x} tick={AXIS} axisLine={{ stroke: '#D8DCE8' }} tickLine={false} interval={0} />
        <YAxis tick={AXIS} axisLine={false} tickLine={false} allowDecimals={false} />
        <Tooltip cursor={{ fill: '#F3F4FA' }} content={<Tip unit={unit} valueLabel={valueLabel} />} />
        <Bar dataKey={y} fill={color} radius={[4, 4, 0, 0]} maxBarSize={44}>
          <LabelList dataKey={y} position="top" style={{ fontSize: 11, fill: '#4A5070' }} formatter={(v) => `${v}${unit}`} />
        </Bar>
      </BarChart>
    </ResponsiveContainer>
  )
}

export function TrendLine({ data, x, y, valueLabel }) {
  return (
    <ResponsiveContainer>
      <LineChart data={data} margin={{ left: -12, right: 16, top: 16, bottom: 0 }}>
        <CartesianGrid vertical={false} stroke={GRID} />
        <XAxis dataKey={x} tick={AXIS} axisLine={{ stroke: '#D8DCE8' }} tickLine={false} />
        <YAxis tick={AXIS} axisLine={false} tickLine={false} allowDecimals={false} />
        <Tooltip content={<Tip valueLabel={valueLabel} />} cursor={{ stroke: '#B9BCF4' }} />
        <Line type="linear" dataKey={y} stroke={INDIGO} strokeWidth={2} dot={{ r: 4, fill: INDIGO, stroke: '#fff', strokeWidth: 2 }} activeDot={{ r: 6 }} />
      </LineChart>
    </ResponsiveContainer>
  )
}

export function Donut({ data, name, value }) {
  const total = data.reduce((a, d) => a + d[value], 0)
  return (
    <div className="flex h-full flex-col items-center gap-4 sm:flex-row">
      <div className="h-full min-h-[160px] w-full sm:w-1/2">
        <ResponsiveContainer>
          <PieChart>
            <Pie data={data} dataKey={value} nameKey={name} innerRadius="58%" outerRadius="90%" paddingAngle={2} stroke="#fff" strokeWidth={2}>
              {data.map((_, i) => <Cell key={i} fill={CATEGORICAL[i % CATEGORICAL.length]} />)}
            </Pie>
            <Tooltip content={<Tip valueLabel="Offers" />} />
          </PieChart>
        </ResponsiveContainer>
      </div>
      <ul className="w-full space-y-2 text-sm sm:w-1/2">
        {data.map((d, i) => (
          <li key={d[name]} className="flex items-center gap-2">
            <span className="h-3 w-3 shrink-0 rounded-sm" style={{ background: CATEGORICAL[i % CATEGORICAL.length] }} />
            <span className="flex-1 text-ink-soft">{d[name]}</span>
            <span className="num font-semibold">{d[value]}</span>
            <span className="num w-10 text-right text-xs text-ink-faint">{total ? Math.round((100 * d[value]) / total) : 0}%</span>
          </li>
        ))}
      </ul>
    </div>
  )
}

/** Funnel as proportional bars, each labelled with count and share of the first stage. */
export function Funnel({ data, name = 'stage', value = 'count' }) {
  const max = Math.max(1, ...data.map((d) => d[value]))
  return (
    <ol className="space-y-2.5">
      {data.map((d, i) => (
        <li key={d[name]} className="grid grid-cols-[110px_1fr_70px] items-center gap-3 text-sm">
          <span className="text-ink-soft">{d[name]}</span>
          <span className="h-5 rounded bg-[#F0F1F7]"><span className="block h-5 rounded" style={{ width: `${Math.max(1.5, (100 * d[value]) / max)}%`, background: i === data.length - 1 || d[name] === 'Selected' ? '#127A57' : INDIGO, opacity: 1 - i * 0.08 }} /></span>
          <span className="num text-right"><b>{d[value]}</b> <span className="text-xs text-ink-faint">{i ? `${Math.round((100 * d[value]) / max)}%` : ''}</span></span>
        </li>
      ))}
    </ol>
  )
}
