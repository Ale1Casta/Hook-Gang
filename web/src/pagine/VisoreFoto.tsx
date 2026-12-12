// La foto di una cattura a tutto schermo, intera (non tagliata come nella scheda). Si ingrandisce con
// due dita o con la rotellina; un doppio tocco passa da 1× a 2,5× e ritorno; ingrandita si sposta
// trascinandola. Si chiude con la X, con Esc o con il tasto Indietro del telefono.

import { useEffect, useRef, useState } from 'preact/hooks'
import type { CatturaGruppo } from '../dati/gruppo'
import { FotoCattura, Icona } from '../ui'

const MASSIMO = 5
const DOPPIO_TOCCO = 2.5

type Vista = { s: number; x: number; y: number }
type Punto = { x: number; y: number }
const INTERA: Vista = { s: 1, x: 0, y: 0 }

export function VisoreFoto({ c, onChiudi }: { c: CatturaGruppo; onChiudi: () => void }) {
  const fondo = useRef<HTMLDivElement>(null)
  const [vista, setVista] = useState<Vista>(INTERA)
  /** La vista aggiornata subito: più movimenti nello stesso fotogramma si sommano. */
  const ora = useRef(vista)
  const mostra = (v: Vista) => { ora.current = v; setVista(v) }
  const dita = useRef(new Map<number, Punto>())
  const pizzico = useRef<{ vista: Vista; distanza: number; centro: Punto } | null>(null)
  const tocco = useRef<{ inizio: number; punto: Punto; mosso: boolean } | null>(null)
  const ultimoTocco = useRef<{ quando: number; punto: Punto } | null>(null)

  // Il tasto Indietro chiude il visore invece di lasciare la cattura.
  useEffect(() => {
    history.pushState({ visore: true }, '')
    const indietro = () => onChiudi()
    const esc = (e: KeyboardEvent) => { if (e.key === 'Escape') history.back() }
    addEventListener('popstate', indietro)
    addEventListener('keydown', esc)
    return () => { removeEventListener('popstate', indietro); removeEventListener('keydown', esc) }
  }, [])

  /** Un punto dello schermo rispetto al centro del visore. */
  const rispettoAlCentro = (e: { clientX: number; clientY: number }): Punto => {
    const r = fondo.current!.getBoundingClientRect()
    return { x: e.clientX - r.left - r.width / 2, y: e.clientY - r.top - r.height / 2 }
  }

  /** La foto non esce dai bordi: ingrandita si sposta solo fin dove c'è foto da vedere. */
  const limita = (v: Vista): Vista => {
    const r = fondo.current!.getBoundingClientRect()
    const img = fondo.current!.querySelector('img')
    const adatta = img?.naturalWidth ? Math.min(r.width / img.naturalWidth, r.height / img.naturalHeight) : 1
    const larga = img?.naturalWidth ? img.naturalWidth * adatta : r.width
    const alta = img?.naturalHeight ? img.naturalHeight * adatta : r.height
    const mx = Math.max(0, (larga * v.s - r.width) / 2)
    const my = Math.max(0, (alta * v.s - r.height) / 2)
    return { s: v.s, x: Math.min(mx, Math.max(-mx, v.x)), y: Math.min(my, Math.max(-my, v.y)) }
  }

  /** Ingrandisce a [s] tenendo fermo sotto il dito (o il puntatore) il punto [p] della foto. */
  const ingrandisci = (da: Vista, s: number, p: Punto, verso: Punto = p): Vista => {
    const nuova = Math.min(MASSIMO, Math.max(1, s))
    if (nuova === 1) return INTERA
    const q = { x: (p.x - da.x) / da.s, y: (p.y - da.y) / da.s }
    return limita({ s: nuova, x: verso.x - q.x * nuova, y: verso.y - q.y * nuova })
  }

  const giu = (e: PointerEvent) => {
    try { fondo.current!.setPointerCapture(e.pointerId) } catch { /* puntatore già sparito */ }
    const p = rispettoAlCentro(e)
    dita.current.set(e.pointerId, p)
    if (dita.current.size === 2) {
      const [a, b] = [...dita.current.values()]
      pizzico.current = { vista: ora.current, distanza: Math.hypot(a.x - b.x, a.y - b.y), centro: { x: (a.x + b.x) / 2, y: (a.y + b.y) / 2 } }
      tocco.current = null
    } else if (dita.current.size === 1) {
      tocco.current = { inizio: e.timeStamp, punto: p, mosso: false }
    }
  }

  const muovi = (e: PointerEvent) => {
    const prima = dita.current.get(e.pointerId)
    if (!prima) return
    const p = rispettoAlCentro(e)
    dita.current.set(e.pointerId, p)
    if (tocco.current && Math.hypot(p.x - tocco.current.punto.x, p.y - tocco.current.punto.y) > 10) tocco.current.mosso = true
    const z = pizzico.current
    if (z && dita.current.size === 2) {
      const [a, b] = [...dita.current.values()]
      const centro = { x: (a.x + b.x) / 2, y: (a.y + b.y) / 2 }
      mostra(ingrandisci(z.vista, z.vista.s * Math.hypot(a.x - b.x, a.y - b.y) / z.distanza, z.centro, centro))
    } else if (dita.current.size === 1 && ora.current.s > 1) {
      mostra(limita({ ...ora.current, x: ora.current.x + p.x - prima.x, y: ora.current.y + p.y - prima.y }))
    }
  }

  const su = (e: PointerEvent) => {
    if (!dita.current.delete(e.pointerId)) return
    if (dita.current.size < 2) pizzico.current = null
    // Un tocco breve e fermo: se è il secondo di fila, ingrandisce lì (o torna intera).
    const t = tocco.current
    tocco.current = null
    if (!t || t.mosso || e.timeStamp - t.inizio > 300 || e.type === 'pointercancel') return
    const prec = ultimoTocco.current
    if (prec && e.timeStamp - prec.quando < 350 && Math.hypot(t.punto.x - prec.punto.x, t.punto.y - prec.punto.y) < 40) {
      ultimoTocco.current = null
      mostra(ora.current.s > 1 ? INTERA : ingrandisci(ora.current, DOPPIO_TOCCO, t.punto))
    } else {
      ultimoTocco.current = { quando: e.timeStamp, punto: t.punto }
    }
  }

  const rotella = (e: WheelEvent) => {
    e.preventDefault()
    mostra(ingrandisci(ora.current, ora.current.s * Math.exp(-e.deltaY * 0.002), rispettoAlCentro(e)))
  }

  return (
    <div ref={fondo} class="visore" role="dialog" aria-label="Foto della cattura"
      onPointerDown={giu} onPointerMove={muovi} onPointerUp={su} onPointerCancel={su} onWheel={rotella}>
      <FotoCattura c={c} alt="Foto della cattura" style={{ transform: `translate(${vista.x}px, ${vista.y}px) scale(${vista.s})` }} />
      <button class="tondo chiudi" aria-label="Chiudi" onPointerDown={(e) => e.stopPropagation()} onClick={() => history.back()}>
        <Icona nome="chiudi" />
      </button>
    </div>
  )
}
