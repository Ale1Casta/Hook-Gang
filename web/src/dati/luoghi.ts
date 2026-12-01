/** Come MappaLuoghi.kt: punti della mappa del Catalogo, filtri e raggruppamento per posto. */

export type TipoPunto = 'cattura' | 'vuota' | 'privata'
const ORDINE: TipoPunto[] = ['cattura', 'vuota', 'privata']

export interface PuntoMappa {
  id: string
  lat: number
  lon: number
  tipo: TipoPunto
  mio: boolean
  dataOra: number
  numero: number
  titolo: string
  persona: string
}

export interface SpotMappa { id: string; nome: string; lat: number; lon: number }

export interface Luogo { lat: number; lon: number; spot: SpotMappa | null; punti: PuntoMappa[] }

export type PeriodoMappa = 'sempre' | 'anno' | 'mese'

export interface FiltriMappa {
  conCatture: boolean
  senzaCatture: boolean
  private: boolean
  spot: boolean
  soloMie: boolean
  periodo: PeriodoMappa
}

export const FILTRI_INIZIALI: FiltriMappa = { conCatture: true, senzaCatture: true, private: true, spot: true, soloMie: false, periodo: 'sempre' }

/** Colori dei segnaposto, uguali all'app Android. */
export const COLORI = { cattura: '#2E7D74', vuota: '#7A8A86', privata: '#2F6FB5', spot: '#B5542A' }

/** Il tipo più importante tra i punti: con catture, poi senza, poi private. Null per uno spot vuoto. */
export const tipoDi = (punti: PuntoMappa[]): TipoPunto | null =>
  punti.length ? ORDINE[Math.min(...punti.map((p) => ORDINE.indexOf(p.tipo)))] : null

export const chiave = (l: Luogo) => (l.spot ? `s${l.spot.id}` : `p${l.punti[0].id}`)

export function distanzaM(lat1: number, lon1: number, lat2: number, lon2: number): number {
  const r = 6_371_000
  const f1 = (lat1 * Math.PI) / 180
  const f2 = (lat2 * Math.PI) / 180
  const df = ((lat2 - lat1) * Math.PI) / 180
  const dl = ((lon2 - lon1) * Math.PI) / 180
  const a = Math.sin(df / 2) ** 2 + Math.cos(f1) * Math.cos(f2) * Math.sin(dl / 2) ** 2
  return 2 * r * Math.asin(Math.sqrt(Math.min(1, Math.max(0, a))))
}

export function inizioPeriodo(p: PeriodoMappa): number | null {
  const oggi = new Date()
  if (p === 'anno') return new Date(oggi.getFullYear(), 0, 1).getTime()
  if (p === 'mese') return new Date(oggi.getFullYear(), oggi.getMonth(), 1).getTime()
  return null
}

export function filtra(punti: PuntoMappa[], f: FiltriMappa): PuntoMappa[] {
  const da = inizioPeriodo(f.periodo)
  return punti.filter((p) => {
    const tipoOk = p.tipo === 'cattura' ? f.conCatture : p.tipo === 'vuota' ? f.senzaCatture : f.private
    const chiOk = p.tipo === 'privata' || !f.soloMie || p.mio
    return tipoOk && chiOk && (da == null || p.dataOra >= da)
  })
}

/** Ogni punto va allo spot più vicino entro 50 m; gli altri si uniscono al primo gruppo entro 50 m. */
export function raggruppa(punti: PuntoMappa[], spot: SpotMappa[], raggio = 50): Luogo[] {
  const perSpot = new Map<string, PuntoMappa[]>(spot.map((s) => [s.id, []]))
  const liberi: { centro: PuntoMappa; punti: PuntoMappa[] }[] = []
  for (const p of [...punti].sort((a, b) => b.dataOra - a.dataOra)) {
    let vicino: SpotMappa | null = null
    let minimo = raggio
    for (const s of spot) {
      const d = distanzaM(p.lat, p.lon, s.lat, s.lon)
      if (d <= minimo) { minimo = d; vicino = s }
    }
    if (vicino) { perSpot.get(vicino.id)!.push(p); continue }
    const g = liberi.find((x) => distanzaM(p.lat, p.lon, x.centro.lat, x.centro.lon) <= raggio)
    if (g) g.punti.push(p)
    else liberi.push({ centro: p, punti: [p] })
  }
  return [
    ...spot.map((s) => ({ lat: s.lat, lon: s.lon, spot: s, punti: perSpot.get(s.id)! })),
    ...liberi.map((g) => ({ lat: g.centro.lat, lon: g.centro.lon, spot: null, punti: g.punti })),
  ]
}
