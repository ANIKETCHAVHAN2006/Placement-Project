import { useT } from '../../lib/i18n'
import { Pill } from '../../components/ui'

export const LANG_LABEL = { python: 'Python 3', c: 'C', cpp: 'C++', java: 'Java' }
export const STARTER = {
  python: 'import sys\n\ndef main():\n    data = sys.stdin.read().split()\n    # write your solution here\n\nmain()\n',
  c: '#include <stdio.h>\n\nint main(void) {\n    // write your solution here\n    return 0;\n}\n',
  cpp: '#include <bits/stdc++.h>\nusing namespace std;\n\nint main() {\n    ios::sync_with_stdio(false);\n    cin.tie(nullptr);\n    // write your solution here\n    return 0;\n}\n',
  java: 'import java.util.*;\nimport java.io.*;\n\npublic class Main {\n    public static void main(String[] args) throws IOException {\n        BufferedReader in = new BufferedReader(new InputStreamReader(System.in));\n        // write your solution here\n    }\n}\n',
}
export const DIFF = { EASY: ['open', 'Easy'], MEDIUM: ['soon', 'Medium'], HARD: ['due', 'Hard'] }
const VERDICT = {
  ACCEPTED: ['open', 'Accepted'], PASSED: ['open', 'Passed'], OK: ['indigo', 'Ran'],
  WRONG_ANSWER: ['due', 'Wrong answer'], TIME_LIMIT: ['soon', 'Time limit exceeded'], MEMORY_LIMIT: ['soon', 'Memory limit exceeded'],
  OUTPUT_LIMIT: ['soon', 'Too much output'], RUNTIME_ERROR: ['due', 'Runtime error'], COMPILE_ERROR: ['due', 'Compile error'],
}

export function Verdict({ v }) {
  const { t } = useT()
  const [tone, label] = VERDICT[v] || ['grey', v || '—']
  return <Pill tone={tone}>{t(label)}</Pill>
}

export function Difficulty({ d }) {
  const { t } = useT()
  const [tone, label] = DIFF[d] || DIFF.EASY
  return <Pill tone={tone}>{t(label)}</Pill>
}

/** Plain textarea editor: monospace, Tab inserts spaces, Enter keeps indentation. */
export function CodeEditor({ value, onChange, label, minRows = 18 }) {
  const key = (e) => {
    const el = e.target
    const { selectionStart: s, selectionEnd: en } = el
    if (e.key === 'Tab' && !e.shiftKey) {
      e.preventDefault()
      const v = value.slice(0, s) + '    ' + value.slice(en)
      onChange(v)
      requestAnimationFrame(() => { el.selectionStart = el.selectionEnd = s + 4 })
    } else if (e.key === 'Enter' && !e.ctrlKey && !e.metaKey) {
      const line = value.slice(value.lastIndexOf('\n', s - 1) + 1, s)
      let indent = line.match(/^\s*/)[0]
      if (/[:{]\s*$/.test(line)) indent += '    '
      e.preventDefault()
      onChange(value.slice(0, s) + '\n' + indent + value.slice(en))
      requestAnimationFrame(() => { el.selectionStart = el.selectionEnd = s + 1 + indent.length })
    }
  }
  return (
    <textarea aria-label={label} spellCheck={false} autoCapitalize="off" autoComplete="off" value={value} rows={minRows}
      onChange={(e) => onChange(e.target.value)} onKeyDown={key}
      className="w-full resize-y rounded-xl border border-line bg-slate-950 p-3 font-mono text-[13px] leading-5 text-slate-100 focus:outline-none focus:ring-2 focus:ring-indigo-500" />
  )
}

export function OutputBlock({ label, text }) {
  if (text == null || text === '') return null
  return (
    <div>
      <div className="mb-1 text-xs font-semibold uppercase tracking-wide text-ink-soft">{label}</div>
      <pre className="max-h-48 overflow-auto whitespace-pre-wrap rounded-lg bg-slate-100 p-2 font-mono text-xs">{text}</pre>
    </div>
  )
}

export const store = {
  get: (k) => { try { return localStorage.getItem(k) } catch { return null } },
  set: (k, v) => { try { localStorage.setItem(k, v) } catch { /* private mode */ } },
}
