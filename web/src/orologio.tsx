import { useEffect, useMemo, useRef, useState } from 'preact/hooks'
import { altezzaLuna, altezzaSole, eventi, faseLunare, illuminazione, nomeFase, type TipoAstro } from './dati/astro'
import { alfa, colore, useCanvas } from './grafici'
import { formato } from './ui'

const SOLE = '#F2B33D'
const LUNA_CHIARA = '#FFF4CC'
const LUNA_SCURA = '#3B4357'
const CIELO_GIORNO = '#D9EAFB'
const CIELO_CREPUSCOLO = '#8FA5C6'
const CIELO_NOTTE = '#2E3546'
const TESTO_GIORNO = '#1C2B3D'
const TESTO_NOTTE = '#E6EAF2'
const PASSO_MS = 10 * 60_000
const GIORNO_MS = 24 * 3600_000

/** Sole e luna di un giorno: eventi e fasce sopra l'orizzonte (GiornoAstro in OrologioAstro.kt). */
function giornoAstro(inizio: number, lat: number, lon: number) {
  const fasce = (sopra: (t: number) => boolean) => {
    const r: [number, number][] = []
    let da: number | null = null
    for (let t = inizio; t <= inizio + GIORNO_MS; t += PASSO_MS) {
      const su = sopra(t)
      if (su && da == null) da = t
      if ((!su || t === inizio + GIORNO_MS) && da != null) { r.push([da, t]); da = null }
    }
    return r
  }
  const ev = eventi(inizio, inizio + GIORNO_MS, lat, lon)
  const sole = fasce((t) => altezzaSole(t, lat, lon) > -0.833)
  let migliore = inizio
  for (let t = inizio; t <= inizio + GIORNO_MS; t += PASSO_MS) if (altezzaSole(t, lat, lon) > altezzaSole(migliore, lat, lon)) migliore = t
  let mezzogiorno = migliore
  for (let t = migliore - PASSO_MS; t <= migliore + PASSO_MS; t += 60_000) if (altezzaSole(t, lat, lon) > altezzaSole(mezzogiorno, lat, lon)) mezzogiorno = t
  return {
    inizio,
    eventi: ev,
    sole,
    chiaro: fasce((t) => altezzaSole(t, lat, lon) > -6),
    luna: fasce((t) => altezzaLuna(t, lat, lon) > 0.125),
    fase: faseLunare(inizio + GIORNO_MS / 2),
    illuminata: illuminazione(inizio + GIORNO_MS / 2),
    minutiLuce: Math.round(sole.reduce((s, [a, b]) => s + b - a, 0) / 60_000),
    mezzogiorno,
    primo: (tipo: TipoAstro) => ev.find((e) => e.tipo === tipo)?.t,
    ora: (tipo: TipoAstro) => ev.filter((e) => e.tipo === tipo).map((e) => formato.ora(e.t)).join(', ') || '—',
    soleSu: (t: number) => altezzaSole(t, lat, lon) > -0.833,
  }
}

/** Gradi sul quadrante (0 = destra, senso orario) per un istante dall'inizio del giorno: mezzanotte in basso. */
const angolo = (dallInizio: number) => 90 + dallInizio / 240_000

/**
 * Sole e luna come un quadrante di 24 ore (copia di SoleELuna in OrologioAstro.kt).
 * Dentro il cielo del giorno, del crepuscolo e della notte; intorno l'anello della luna sopra
 * l'orizzonte con i transiti; al centro la fase. La lancetta è l'ora scelta nei grafici.
 */
export function SoleELuna({ inizio, lat, lon, selezionata }: { inizio: number; lat: number; lon: number; selezionata: number }) {
  const g = useMemo(() => giornoAstro(inizio, lat, lon), [inizio, lat, lon])
  return (
    <div class="vetro scheda colonna" style={{ gap: '12px' }}>
      <div class="riga">
        <span class="cresce" style={{ fontWeight: 500, fontSize: '15px' }}>Sole e luna</span>
        <span class="tenue" style={{ fontWeight: 500, fontSize: '14px' }}>{nomeFase(g.fase)} · {Math.floor(g.illuminata * 100)}%</span>
      </div>
      <Quadrante g={g} selezionata={selezionata} />
      <hr class="divisore" style={{ margin: '0' }} />
      <div class="riga" style={{ gap: '20px', alignItems: 'flex-start' }}>
        <div class="cresce colonna" style={{ gap: '6px' }}>
          <Voce riempimento={LUNA_CHIARA} etichetta="Transito sopra" valore={g.ora('LUNA_TRANSITO_SUP')} />
          <Voce etichetta="Luna sorge" valore={g.ora('LUNA_SORGE')} />
        </div>
        <div class="cresce colonna" style={{ gap: '6px' }}>
          <Voce riempimento={LUNA_SCURA} etichetta="Transito sotto" valore={g.ora('LUNA_TRANSITO_INF')} />
          <Voce etichetta="Luna tramonta" valore={g.ora('LUNA_TRAMONTA')} />
        </div>
      </div>
    </div>
  )
}

function Voce({ riempimento, etichetta, valore }: { riempimento?: string; etichetta: string; valore: string }) {
  return (
    <div class="riga" style={{ gap: '8px', fontSize: '13px' }}>
      <span style={{ width: '14px', display: 'grid', placeItems: 'center' }}>
        {riempimento
          ? <span style={{ width: '12px', height: '12px', borderRadius: '50%', background: riempimento, boxShadow: 'inset 0 0 0 1.5px var(--arancio)' }} />
          : <span style={{ width: '14px', height: '5px', borderRadius: '3px', background: 'var(--arancio)' }} />}
      </span>
      <span class="cresce tenue">{etichetta}</span>
      <b>{valore}</b>
    </div>
  )
}

/** Animazione della lancetta verso l'ora scelta. */
function useAngolo(obiettivo: number) {
  const [a, setA] = useState(obiettivo)
  const corrente = useRef(obiettivo)
  useEffect(() => {
    let id = 0
    const da = corrente.current
    const inizio = performance.now()
    const passo = (ora: number) => {
      const f = Math.min(1, (ora - inizio) / 300)
      const v = da + (obiettivo - da) * (1 - Math.pow(1 - f, 3))
      corrente.current = v
      setA(v)
      if (f < 1) id = requestAnimationFrame(passo)
    }
    id = requestAnimationFrame(passo)
    return () => cancelAnimationFrame(id)
  }, [obiettivo])
  return a
}

function Quadrante({ g, selezionata }: { g: ReturnType<typeof giornoAstro>; selezionata: number }) {
  const angoloSel = useAngolo(angolo(selezionata - g.inizio))
  const soleSu = g.soleSu(selezionata)
  const ref = useCanvas(236, (x, w) => {
    const testo = colore('--testo-2')
    const forte = colore('--testo')
    const carta = colore('--vetro-pieno')
    const bordo = colore('--contorno')
    const luna = colore('--arancio')
    const r = 76
    const rLuna = r + 9
    const sLuna = 6
    const c = { x: w / 2, y: 24 + rLuna + sLuna }
    const RAD = Math.PI / 180
    const punto = (raggio: number, gradi: number) => ({ x: c.x + raggio * Math.cos(gradi * RAD), y: c.y + raggio * Math.sin(gradi * RAD) })
    const settore = (col: string, da: number, a: number) => {
      x.beginPath(); x.moveTo(c.x, c.y)
      x.arc(c.x, c.y, r, angolo(da - g.inizio) * RAD, angolo(a - g.inizio) * RAD)
      x.closePath(); x.fillStyle = col; x.fill()
    }
    const anello = (col: string, da: number, ampiezza: number) => {
      x.beginPath(); x.arc(c.x, c.y, rLuna, da * RAD, (da + ampiezza) * RAD)
      x.strokeStyle = col; x.lineWidth = sLuna; x.lineCap = 'butt'; x.stroke()
    }
    const scrivi = (t: string, font: string, col: string, px: number, py: number, allinea: number) => {
      x.font = font; x.fillStyle = col; x.textBaseline = 'top'
      const lw = x.measureText(t).width
      x.fillText(t, Math.min(Math.max(px - lw * allinea, 0), w - lw), py)
    }
    const fonte = (px: number, peso = 400) => `${peso} ${px}px -apple-system, BlinkMacSystemFont, Roboto, sans-serif`

    // Cielo: notte, crepuscolo, giorno.
    x.beginPath(); x.arc(c.x, c.y, r, 0, Math.PI * 2); x.fillStyle = CIELO_NOTTE; x.fill()
    g.chiaro.forEach(([da, a]) => settore(CIELO_CREPUSCOLO, da, a))
    g.sole.forEach(([da, a]) => settore(CIELO_GIORNO, da, a))
    x.beginPath(); x.arc(c.x, c.y, r, 0, Math.PI * 2); x.strokeStyle = bordo; x.lineWidth = 1; x.stroke()

    // Tacche e numeri 0, 6, 12, 18.
    for (let h = 0; h < 24; h++) {
      const a = 90 + h * 15
      const col = g.soleSu(g.inizio + h * 3600_000) ? TESTO_GIORNO : TESTO_NOTTE
      const lunga = h % 6 === 0
      const p1 = punto(r - 1, a)
      const p2 = punto(r - (lunga ? 7 : 4), a)
      x.beginPath(); x.moveTo(p1.x, p1.y); x.lineTo(p2.x, p2.y)
      x.strokeStyle = alfa(col, lunga ? 0.7 : 0.35); x.lineWidth = lunga ? 1.5 : 1; x.stroke()
      if (lunga) {
        x.font = fonte(10); x.fillStyle = alfa(col, 0.8); x.textBaseline = 'middle'; x.textAlign = 'center'
        const p = punto(r - 16, a)
        x.fillText(String(h), p.x, p.y)
        x.textAlign = 'left'
      }
    }

    // Durata di giorno e notte.
    const durata = (m: number) => `${Math.floor(m / 60)} h ${String(m % 60).padStart(2, '0')}`
    scrivi('Giorno', fonte(10), alfa(TESTO_GIORNO, 0.7), c.x, c.y - 52, 0.5)
    scrivi(durata(g.minutiLuce), fonte(12, 700), TESTO_GIORNO, c.x, c.y - 40, 0.5)
    scrivi(durata(24 * 60 - g.minutiLuce), fonte(12, 700), TESTO_NOTTE, c.x, c.y + 22, 0.5)
    scrivi('Notte', fonte(10), alfa(TESTO_NOTTE, 0.7), c.x, c.y + 38, 0.5)

    // Anello della luna e transiti.
    anello(alfa(bordo, 0.5), 0, 360)
    g.luna.forEach(([da, a]) => anello(luna, angolo(da - g.inizio), (a - da) / 240_000))
    g.eventi.forEach((e) => {
      const riempimento = e.tipo === 'LUNA_TRANSITO_SUP' ? LUNA_CHIARA : e.tipo === 'LUNA_TRANSITO_INF' ? LUNA_SCURA : null
      if (!riempimento) return
      const p = punto(rLuna, angolo(e.t - g.inizio))
      x.beginPath(); x.arc(p.x, p.y, 7, 0, Math.PI * 2); x.fillStyle = carta; x.fill()
      x.beginPath(); x.arc(p.x, p.y, 5, 0, Math.PI * 2); x.fillStyle = riempimento; x.fill()
      x.strokeStyle = luna; x.lineWidth = 1.8; x.stroke()
    })

    // Alba e tramonto ai lati, mezzogiorno in alto.
    const etichetta = (t: number | undefined, nome: string, luce?: number) => {
      if (t == null) return
      const a = angolo(t - g.inizio)
      const p = punto(rLuna + 10, a)
      const allinea = p.x < c.x ? 1 : 0
      const y = p.y - 20
      const q1 = punto(r, a)
      const q2 = punto(rLuna + 6, a)
      x.beginPath(); x.moveTo(q1.x, q1.y); x.lineTo(q2.x, q2.y); x.strokeStyle = alfa(testo, 0.5); x.lineWidth = 1; x.stroke()
      scrivi(nome, fonte(10), testo, p.x, y, allinea)
      scrivi(formato.ora(t), fonte(13, 700), forte, p.x, y + 12, allinea)
      if (luce != null) scrivi(`luce ${formato.ora(luce)}`, fonte(10), testo, p.x, y + 29, allinea)
    }
    const primaLuce = g.chiaro[0]?.[0]
    const ultimaLuce = g.chiaro[g.chiaro.length - 1]?.[1]
    etichetta(g.primo('ALBA'), 'Alba', primaLuce != null && primaLuce > g.inizio ? primaLuce : undefined)
    etichetta(g.primo('TRAMONTO'), 'Tramonto', ultimaLuce != null && ultimaLuce < g.inizio + GIORNO_MS ? ultimaLuce : undefined)
    scrivi(`Mezzogiorno ${formato.ora(g.mezzogiorno)}`, fonte(10), testo, c.x, 2, 0.5)

    // Fase lunare al centro.
    const rl = 17
    x.beginPath(); x.arc(c.x, c.y, rl, 0, Math.PI * 2); x.fillStyle = LUNA_SCURA; x.fill()
    const k = Math.cos(2 * Math.PI * g.fase)
    const crescente = g.fase <= 0.5
    x.beginPath()
    for (let i = 0; i <= 48; i++) {
      const yy = -rl + (2 * rl * i) / 48
      const ww = Math.sqrt(Math.max(rl * rl - yy * yy, 0))
      const xx = crescente ? ww : -ww
      if (i === 0) x.moveTo(c.x + xx, c.y + yy); else x.lineTo(c.x + xx, c.y + yy)
    }
    for (let i = 48; i >= 0; i--) {
      const yy = -rl + (2 * rl * i) / 48
      const ww = Math.sqrt(Math.max(rl * rl - yy * yy, 0))
      x.lineTo(c.x + (crescente ? k * ww : -k * ww), c.y + yy)
    }
    x.closePath(); x.fillStyle = LUNA_CHIARA; x.fill()
    x.beginPath(); x.arc(c.x, c.y, rl, 0, Math.PI * 2); x.strokeStyle = alfa(colore('--testo-2'), 0.5); x.lineWidth = 1; x.stroke()

    // Lancetta.
    const da = punto(21, angoloSel)
    const a = punto(rLuna + sLuna, angoloSel)
    x.beginPath(); x.moveTo(da.x, da.y); x.lineTo(a.x, a.y)
    x.strokeStyle = alfa(forte, 0.85); x.lineWidth = 2; x.lineCap = 'round'; x.stroke()
    const punta = punto(r - 2, angoloSel)
    if (soleSu) {
      for (let i = 0; i < 8; i++) {
        const an = i * 45 * RAD
        x.beginPath()
        x.moveTo(punta.x + Math.cos(an) * 8, punta.y + Math.sin(an) * 8)
        x.lineTo(punta.x + Math.cos(an) * 11, punta.y + Math.sin(an) * 11)
        x.strokeStyle = SOLE; x.lineWidth = 1.8; x.stroke()
      }
      x.beginPath(); x.arc(punta.x, punta.y, 6, 0, Math.PI * 2); x.fillStyle = SOLE; x.fill()
    } else {
      x.beginPath(); x.arc(punta.x, punta.y, 5, 0, Math.PI * 2); x.fillStyle = carta; x.fill()
      x.beginPath(); x.arc(punta.x, punta.y, 3.5, 0, Math.PI * 2); x.fillStyle = forte; x.fill()
    }
  }, [g, angoloSel, soleSu])
  return <canvas ref={ref} height={236} style={{ width: '100%', display: 'block' }}
    aria-label={`Quadrante di sole e luna. Alba ${g.ora('ALBA')}, tramonto ${g.ora('TRAMONTO')}, ora scelta ${formato.ora(selezionata)}`} />
}
