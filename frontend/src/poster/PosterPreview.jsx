import { useEffect, useRef, useState } from 'react'
import { Download, Share2 } from 'lucide-react'
import { renderPoster, downloadCanvas, shareCanvas } from './renderPoster'
import { useToast } from '../components/ui'

export default function PosterPreview({ data, template, className = '', actions = true }) {
  const ref = useRef(null)
  const [ready, setReady] = useState(false)
  const toast = useToast()
  useEffect(() => {
    let alive = true
    setReady(false)
    renderPoster(ref.current, data, template).then(() => alive && setReady(true))
    return () => { alive = false }
  }, [data, template])

  const share = async () => {
    try {
      const ok = await shareCanvas(ref.current, data.studentName)
      if (!ok) { downloadCanvas(ref.current, data.studentName, 'png'); toast('Sharing is not available here, so the PNG was downloaded.') }
    } catch { /* user cancelled */ }
  }

  return (
    <div className={className}>
      <canvas ref={ref} className="h-auto w-full rounded-xl border border-line bg-white" aria-label={`Placement poster for ${data.studentName}`} />
      {actions && (
        <div className="mt-3 flex flex-wrap gap-2">
          {['png', 'jpg', 'pdf'].map((f) => (
            <button key={f} className="btn-outline" disabled={!ready} onClick={() => downloadCanvas(ref.current, data.studentName, f)}>
              <Download className="h-4 w-4" />{f.toUpperCase()}
            </button>
          ))}
          <button className="btn-outline" disabled={!ready} onClick={share}><Share2 className="h-4 w-4" />Share</button>
        </div>
      )}
    </div>
  )
}
