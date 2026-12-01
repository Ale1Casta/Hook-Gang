import { useEffect, useRef } from 'preact/hooks'
import type { OraMeteo } from './dati/meteo'
import type { VoceIndice } from './dati/indice'

/** Colore di una variabile CSS del tema (per disegnare sul canvas). */
export const colore = (nome: string) => getComputedStyle(document.documentElement).getPropertyValue(nome).trim() || '#888'

/** Con alfa: "#2E7D74" → "rgba(...)". */
export function alfa(c: string, a: number): string {
  if (c.startsWith('#')) {
    const h = c.length === 4 ? c.slice(1).split('').map((x) => x + x).join('') : c.slice(1, 7)
    const n = parseInt(h, 16)
    return `rgba(${(n >> 16) & 255},${(n >> 8) & 255},${n & 255},${a})`
  }
  return c.replace(/rgba?\(([^)]+)\)/, (_, v) => `rgba(${v.split(',').slice(0, 3).join(',')},${a})`)
}

/**
 * Canvas che si ridisegna quando cambia la larghezza o i dati, nitido sugli schermi ad alta densità.
 * [disegna] riceve il contesto già scalato in pixel CSS.
 */
export function useCanvas(altezza: number, disegna: (g: CanvasRenderingContext2D, w: number, h: number) => void, dipendenze: unknown[]) {
  const ref = useRef<HTMLCanvasElement>(null)
  const ultima = useRef(disegna)
  ultima.current = disegna
  const ridisegna = () => {
    const c = ref.current
    if (!c) return
    const w = c.clientWidth
    const dpr = window.devicePixelRatio || 1
    c.width = Math.round(w * dpr)
    c.height = Math.round(altezza * dpr)
    const g = c.getContext('2d')!
    g.setTransform(dpr, 0, 0, dpr, 0, 0)
    g.clearRect(0, 0, w, altezza)
    ultima.current(g, w, altezza)
  }
  useEffect(() => {
    ridisegna()
    const o = new ResizeObserver(ridisegna)
    if (ref.current) o.observe(ref.current)
    const tema = matchMedia('(prefers-color-scheme: dark)')
    tema.addEventListener('change', ridisegna)
    return () => { o.disconnect(); tema.removeEventListener('change', ridisegna) }
  }, [])
  useEffect(ridisegna, dipendenze)
  return ref
}

/**
 * Tocca o trascina in orizzontale per scegliere un indice; lo scorrimento verticale resta della pagina.
 * Lo stato del dito sta in un ref: le ridisegnate durante il trascinamento non lo interrompono
 * (prima ogni nuova ora selezionata ricreava i gestori e il trascinamento si fermava a scatti).
 * Il dito resta agganciato al grafico anche fuori dal bordo; si aggiorna una volta per fotogramma.
 */
function useGesti(n: number, onSeleziona: (i: number) => void, indice: (x: number, w: number) => number) {
  const ultimi = useRef({ n, onSeleziona, indice })
  ultimi.current = { n, onSeleziona, indice }
  const stato = useRef({ premuto: false, ultimo: -1, fotogramma: 0, x: 0, rett: null as DOMRect | null })
  const gestori = useRef<Record<string, unknown> | null>(null)
  if (!gestori.current) {
    const st = stato.current
    const applica = () => {
      st.fotogramma = 0
      const { n: tot, onSeleziona: sel, indice: idx } = ultimi.current
      if (!st.rett || tot === 0) return
      const i = idx(st.x - st.rett.left, st.rett.width)
      if (i !== st.ultimo) { st.ultimo = i; sel(i) }
    }
    const muovi = (e: PointerEvent) => {
      st.x = e.clientX
      if (!st.fotogramma) st.fotogramma = requestAnimationFrame(applica)
    }
    const fine = () => { st.premuto = false; st.rett = null }
    gestori.current = {
      onPointerDown: (e: PointerEvent) => {
        const c = e.currentTarget as HTMLCanvasElement
        st.premuto = true
        st.ultimo = -1
        st.rett = c.getBoundingClientRect()
        c.setPointerCapture?.(e.pointerId)
        muovi(e)
      },
      onPointerMove: (e: PointerEvent) => { if (st.premuto) muovi(e) },
      onPointerUp: fine,
      onPointerCancel: fine,
      onLostPointerCapture: fine,
      style: { width: '100%', display: 'block', touchAction: 'pan-y', userSelect: 'none', WebkitUserSelect: 'none' },
    }
  }
  return gestori.current
}

const oraDi = (tSec: number) => new Date(tSec * 1000).getHours()
const nomeGiorno = new Intl.DateTimeFormat('it-IT', { weekday: 'short', day: 'numeric' })
const piccolo = '10px -apple-system, BlinkMacSystemFont, Roboto, sans-serif'

/** Passo "tondo" per l'asse: 1, 2, 2,5 o 5 per una potenza di dieci. */
function passoTondo(grezzo: number): number {
  if (grezzo <= 0) return 1
  const p = Math.pow(10, Math.floor(Math.log10(grezzo)))
  const n = grezzo / p
  return p * (n <= 1 ? 1 : n <= 2 ? 2 : n <= 2.5 ? 2.5 : n <= 5 ? 5 : 10)
}

export interface Segno { indice: number; etichetta: string }

/** Grafico orario a linea, copia di GraficoOrario.kt: tutti i grafici condividono l'ora scelta. */
export function GraficoOrario({ titolo, ore, valore, formato, coloreVar, selezionata, onSeleziona, secondario, etichettaSecondario, segni = [], daZero = false, formatoAsse }: {
  titolo: string
  ore: OraMeteo[]
  valore: (o: OraMeteo) => number | null
  formato: (v: number) => string
  coloreVar: string
  selezionata: number
  onSeleziona: (i: number) => void
  secondario?: (o: OraMeteo) => number | null
  etichettaSecondario?: string
  segni?: Segno[]
  daZero?: boolean
  formatoAsse?: (v: number) => string
}) {
  const valori = ore.map(valore)
  const valori2 = secondario ? ore.map(secondario) : null
  const tutti = [...valori, ...(valori2 ?? [])].filter((v): v is number => v != null)
  const sel = Math.min(Math.max(selezionata, 0), ore.length - 1)

  let minimo = tutti.length ? Math.min(...tutti) : 0
  let massimo = tutti.length ? Math.max(...tutti) : 1
  if (daZero) minimo = Math.min(0, minimo)
  if (massimo - minimo < 1e-6) { massimo += 0.5; minimo -= 0.5 }
  const margine = (massimo - minimo) * 0.1
  minimo -= daZero && minimo >= 0 ? 0 : margine
  massimo += margine

  // Valori dell'asse: colonna a sinistra larga quanto il valore più lungo.
  const passo = passoTondo((massimo - minimo) / 4)
  const valoriAsse: number[] = []
  if (formatoAsse) for (let v = Math.ceil(minimo / passo) * passo; v <= massimo + 1e-9; v += passo) valoriAsse.push(Math.abs(v) < passo / 1000 ? 0 : v)

  const ref = useCanvas(170, (g, w, h) => {
    const testo = colore('--testo-2')
    const griglia = colore('--contorno')
    const forte = colore('--testo')
    const col = colore(coloreVar)
    g.font = piccolo
    const sx = formatoAsse ? Math.max(0, ...valoriAsse.map((v) => g.measureText(formatoAsse(v)).width)) + 6 : 0
    const basso = h - 16
    const alto = 2
    const x = (i: number) => (ore.length <= 1 ? sx : sx + (i * (w - sx)) / (ore.length - 1))
    const y = (v: number) => basso - ((v - minimo) / (massimo - minimo)) * (basso - alto)
    const linea = (c: string, x1: number, y1: number, x2: number, y2: number, spessore = 1, tratto?: number[]) => {
      g.beginPath(); g.strokeStyle = c; g.lineWidth = spessore; g.setLineDash(tratto ?? []); g.moveTo(x1, y1); g.lineTo(x2, y2); g.stroke(); g.setLineDash([])
    }

    const unGiorno = ore.length <= 30
    g.fillStyle = testo
    g.textBaseline = 'top'
    ore.forEach((o, i) => {
      const ora = oraDi(o.t)
      if (unGiorno) {
        if (ora % 6 === 0) {
          const t = String(ora)
          const lw = g.measureText(t).width
          g.fillText(t, Math.min(Math.max(x(i) - lw / 2, sx), w - lw), basso + 2)
        }
      } else if (ora === 0 || i === 0) {
        if (i > 0) linea(griglia, x(i), 0, x(i), basso)
        const t = nomeGiorno.format(o.t * 1000)
        const testoG = t[0].toUpperCase() + t.slice(1)
        if (x(i) + g.measureText(testoG).width < w) g.fillText(testoG, x(i) + 3, basso + 2)
      }
    })

    if (formatoAsse) {
      g.textBaseline = 'middle'
      valoriAsse.forEach((v) => {
        const yy = y(v)
        if (yy < alto || yy > basso) return
        linea(alfa(griglia, 0.6), sx, yy, w, yy)
        g.fillStyle = testo
        g.fillText(formatoAsse(v), 0, Math.min(Math.max(yy, 6), basso - 6))
      })
      g.textBaseline = 'top'
    }
    if (minimo < 0 && massimo > 0) linea(griglia, sx, y(0), w, y(0), 1, [6, 6])
    segni.forEach((s) => {
      linea(alfa(col, 0.35), x(s.indice), 0, x(s.indice), basso)
      g.font = '9px -apple-system, Roboto, sans-serif'
      g.fillStyle = col
      const lw = g.measureText(s.etichetta).width
      g.fillText(s.etichetta, Math.min(Math.max(x(s.indice) - lw / 2, sx), w - lw), 0)
      g.font = piccolo
    })

    const serie = (vals: (number | null)[], tratteggio: boolean) => {
      g.beginPath()
      let aperto = false
      vals.forEach((v, i) => {
        if (v == null) { aperto = false; return }
        if (!aperto) g.moveTo(x(i), y(v)); else g.lineTo(x(i), y(v))
        aperto = true
      })
      g.strokeStyle = tratteggio ? alfa(col, 0.5) : col
      g.lineWidth = tratteggio ? 1.5 : 2.5
      g.lineCap = 'round'
      g.lineJoin = 'round'
      g.setLineDash(tratteggio ? [8, 6] : [])
      g.stroke()
      g.setLineDash([])
    }
    if (valori2) serie(valori2, true)
    serie(valori, false)

    linea(alfa(forte, 0.6), x(sel), 0, x(sel), basso)
    const vs = valori[sel]
    if (formatoAsse && vs != null) linea(alfa(col, 0.7), sx, y(vs), w, y(vs), 1, [10, 6])
    if (vs != null) { g.beginPath(); g.fillStyle = col; g.arc(x(sel), y(vs), 4.5, 0, Math.PI * 2); g.fill() }
  }, [ore, sel, coloreVar])

  const sxPx = () => {
    const c = ref.current?.getContext('2d')
    if (!c || !formatoAsse) return 0
    c.font = piccolo
    return Math.max(0, ...valoriAsse.map((x) => c.measureText(formatoAsse(x)).width)) + 6
  }
  const gestiOrario = useGesti(ore.length, onSeleziona, (px, w) => {
    const s = sxPx()
    const f = ((px - s) / (w - s)) * (ore.length - 1)
    return Math.min(Math.max(Math.round(f), 0), ore.length - 1)
  })
  if (tutti.length === 0) return null
  const v = valori[sel]
  const v2 = valori2?.[sel]
  return (
    <div>
      <div class="riga" style={{ paddingBottom: '4px' }}>
        <span class="cresce" style={{ fontWeight: 500, fontSize: '15px' }}>{titolo}</span>
        <span style={{ fontWeight: 600, fontSize: '15px', color: `var(${coloreVar})` }}>
          {v != null ? formato(v) : '—'}{v2 != null && etichettaSecondario ? `  ·  ${etichettaSecondario} ${formato(v2)}` : ''}
        </span>
      </div>
      <canvas ref={ref} height={170} {...gestiOrario} aria-label={`Grafico ${titolo}`} />
    </div>
  )
}

/** Colore dell'indice: dal verde tenue al verde pieno (come coloreIndice su Android). */
export function coloreIndice(valore: number): string {
  const f = Math.min(1, Math.max(0.15, valore / 80))
  return `color-mix(in srgb, var(--verde) ${Math.round(f * 100)}%, var(--vetro-alto))`
}
export const testoIndice = (valore: number) => (Math.min(1, Math.max(0.15, valore / 80)) > 0.55 ? 'var(--su-verde)' : 'var(--testo)')

/** Barre orarie dell'indice di attività (GraficoIndice.kt). */
export function GraficoIndice({ voci, selezionata, onSeleziona }: { voci: VoceIndice[]; selezionata: number; onSeleziona: (i: number) => void }) {
  const ref = useCanvas(180, (g, w, h) => {
    const verde = colore('--verde')
    const fondo = colore('--vetro-alto')
    const testo = colore('--testo-2')
    const forte = colore('--testo')
    const basso = h - 16
    const larghezza = w / voci.length
    const spazio = larghezza * 0.18
    g.font = piccolo
    g.textBaseline = 'top'
    voci.forEach((v, i) => {
      const altezza = basso * (Math.max(v.valore, 3) / 100)
      const f = Math.min(1, Math.max(0.15, v.valore / 80))
      const x = i * larghezza + spazio / 2
      g.beginPath()
      g.roundRect(x, basso - altezza, larghezza - spazio, altezza, 3)
      g.fillStyle = fondo
      g.fill()
      g.fillStyle = alfa(verde, f)
      g.fill()
      if (i === selezionata) { g.strokeStyle = forte; g.lineWidth = 1.5; g.stroke() }
      const ora = oraDi(v.t)
      if (ora % 6 === 0) {
        g.fillStyle = testo
        const t = String(ora)
        g.fillText(t, x - spazio / 2 + (larghezza - g.measureText(t).width) / 2, basso + 2)
      }
    })
  }, [voci, selezionata])
  const g = useGesti(voci.length, onSeleziona, (px, w) => Math.min(Math.max(Math.floor((px / w) * voci.length), 0), voci.length - 1))
  if (voci.length === 0) return null
  return <canvas ref={ref} height={180} {...g}
    aria-label="Indice di attività ora per ora" />
}
