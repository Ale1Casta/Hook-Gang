import { faseLunare } from './astro'
import { mareDaAltitudini, puntiCosta } from './condizioni'
import { calcolaIndice, pesiAttuali } from './indice'

/**
 * Meteo e mare da Open-Meteo, come shared/.../meteo (OpenMeteoClient, Meteo, MeteoRepository).
 * Tempi delle ore in secondi (UTC).
 */
export interface OraMeteo {
  t: number
  tempAria: number | null
  ventoKn: number | null
  direzioneVento: number | null
  raffiche: number | null
  pressione: number | null
  onde: number | null
  direzioneOnde: number | null
  periodoOnde: number | null
  tempAcqua: number | null
  /** Livello del mare in metri, marea più effetto della pressione. */
  livelloMare: number | null
  /** Codice WMO del tempo (vedi tempo.ts). Manca nelle previsioni salvate prima di questa versione. */
  codiceTempo?: number | null
  /** Pioggia nell'ora, in mm. */
  pioggiaMm?: number | null
  /** Probabilità di pioggia, 0–100. */
  probPioggia?: number | null
  diGiorno?: boolean | null
}

export type TipoMarea = 'ALTA' | 'BASSA'
export interface EventoMarea { t: number; tipo: TipoMarea; livello: number }

export interface PrevisioneMeteo {
  lat: number
  lon: number
  utcOffsetSec: number
  ore: OraMeteo[]
  maree: EventoMarea[]
  /** Quando è stata scaricata, in millisecondi. */
  scaricata: number
  /** Quota di mare nelle 16 direzioni attorno (vedi condizioni.ts); manca se non si è potuto saperlo. */
  mare?: number[] | null
}

export const haMare = (p: PrevisioneMeteo) => p.ore.some((o) => o.onde != null || o.livelloMare != null)

/** L'ora di previsione più vicina all'istante (secondi), se entro 90 minuti. */
export function oraVicina(p: PrevisioneMeteo, tSec: number): OraMeteo | undefined {
  let migliore: OraMeteo | undefined
  for (const o of p.ore) if (!migliore || Math.abs(o.t - tSec) < Math.abs(migliore.t - tSec)) migliore = o
  return migliore && Math.abs(migliore.t - tSec) <= 90 * 60 ? migliore : undefined
}

/** Variazione di pressione nelle ore precedenti (hPa). */
export function tendenzaPressione(p: PrevisioneMeteo, tSec: number, ore = 3): number | null {
  const adesso = oraVicina(p, tSec)?.pressione
  const prima = oraVicina(p, tSec - ore * 3600)?.pressione
  return adesso != null && prima != null ? adesso - prima : null
}

export function statoMarea(p: PrevisioneMeteo, tSec: number) {
  const prossima = p.maree.find((m) => m.t > tSec)
  if (!prossima) return null
  const precedenti = p.maree.filter((m) => m.t <= tSec)
  return { crescente: prossima.tipo === 'ALTA', prossima, precedente: precedenti[precedenti.length - 1] }
}

/** Alta e bassa marea nella serie oraria (oscillazioni sotto [ampiezzaMinima] metri ignorate). */
export function trovaMaree(ore: OraMeteo[], ampiezzaMinima = 0.05): EventoMarea[] {
  const punti = ore.flatMap((o) => (o.livelloMare != null ? [[o.t, o.livelloMare] as [number, number]] : []))
  if (punti.length < 3) return []
  const estremi: EventoMarea[] = []
  let direzione = 0
  for (let i = 1; i < punti.length; i++) {
    const diff = punti[i][1] - punti[i - 1][1]
    const nuova = diff > 0 ? 1 : diff < 0 ? -1 : 0
    if (nuova === 0) continue
    if (direzione !== 0 && nuova !== direzione) {
      let j = i - 1
      while (j > 0 && punti[j - 1][1] === punti[j][1]) j--
      const [t, livello] = punti[Math.floor((j + i - 1) / 2)]
      estremi.push({ t, tipo: direzione > 0 ? 'ALTA' : 'BASSA', livello })
    }
    direzione = nuova
  }
  while (estremi.length >= 2) {
    let i = 0
    for (let k = 1; k < estremi.length - 1; k++) {
      if (Math.abs(estremi[k].livello - estremi[k + 1].livello) < Math.abs(estremi[i].livello - estremi[i + 1].livello)) i = k
    }
    if (Math.abs(estremi[i].livello - estremi[i + 1].livello) >= ampiezzaMinima) break
    if (i === 0) estremi.splice(0, 1)
    else if (i === estremi.length - 2) estremi.splice(estremi.length - 1, 1)
    else estremi.splice(i, 2)
  }
  return estremi
}

const VARIABILI_METEO = 'temperature_2m,wind_speed_10m,wind_direction_10m,wind_gusts_10m,pressure_msl,weather_code,precipitation,precipitation_probability,is_day'
const VARIABILI_MARE = 'wave_height,wave_direction,wave_period,sea_surface_temperature,sea_level_height_msl'

async function richiesta(url: string, lat: number, lon: number, passati: number, futuri: number, variabili: string) {
  const u = new URL(url)
  Object.entries({
    latitude: lat, longitude: lon, hourly: variabili, wind_speed_unit: 'kn', timeformat: 'unixtime',
    timezone: 'auto', past_days: passati, forecast_days: futuri,
  }).forEach(([k, v]) => u.searchParams.set(k, String(v)))
  const r = await fetch(u)
  if (!r.ok) throw new Error(`Open-Meteo ha risposto ${r.status}`)
  return r.json()
}

/** Scarica e unisce meteo e mare (il mare è facoltativo: sulla terraferma non c'è). */
/** Altitudine di 48 punti attorno (0 m = mare): da che parte c'è il mare. */
async function mareAttorno(lat: number, lon: number): Promise<number[] | null> {
  const punti = puntiCosta(lat, lon)
  const u = new URL('https://api.open-meteo.com/v1/elevation')
  u.searchParams.set('latitude', punti.map((x) => x[0].toFixed(5)).join(','))
  u.searchParams.set('longitude', punti.map((x) => x[1].toFixed(5)).join(','))
  const r = await fetch(u)
  if (!r.ok) return null
  return mareDaAltitudini((await r.json()).elevation ?? [])
}

export async function scarica(lat: number, lon: number, passati = 0, futuri = 3, conCosta = false): Promise<PrevisioneMeteo> {
  const [meteo, mare, costa] = await Promise.all([
    richiesta('https://api.open-meteo.com/v1/forecast', lat, lon, passati, futuri, VARIABILI_METEO),
    richiesta('https://marine-api.open-meteo.com/v1/marine', lat, lon, passati, futuri, VARIABILI_MARE).catch(() => null),
    conCosta ? mareAttorno(lat, lon).catch(() => null) : Promise.resolve(null),
  ])
  const m = meteo.hourly
  const s = mare?.hourly
  const indiceMare = new Map<number, number>((s?.time ?? []).map((t: number, i: number) => [t, i]))
  const v = (o: any, nome: string, i: number | undefined): number | null => (i == null ? null : o?.[nome]?.[i] ?? null)
  const ore: OraMeteo[] = (m.time as number[]).map((t, i) => {
    const j = indiceMare.get(t)
    const dirV = v(m, 'wind_direction_10m', i)
    const dirO = v(s, 'wave_direction', j)
    return {
      t,
      tempAria: v(m, 'temperature_2m', i),
      ventoKn: v(m, 'wind_speed_10m', i),
      direzioneVento: dirV == null ? null : Math.trunc(dirV),
      raffiche: v(m, 'wind_gusts_10m', i),
      pressione: v(m, 'pressure_msl', i),
      onde: v(s, 'wave_height', j),
      direzioneOnde: dirO == null ? null : Math.trunc(dirO),
      periodoOnde: v(s, 'wave_period', j),
      tempAcqua: v(s, 'sea_surface_temperature', j),
      livelloMare: v(s, 'sea_level_height_msl', j),
      codiceTempo: v(m, 'weather_code', i),
      pioggiaMm: v(m, 'precipitation', i),
      probPioggia: v(m, 'precipitation_probability', i),
      diGiorno: v(m, 'is_day', i) == null ? null : v(m, 'is_day', i)! > 0.5,
    }
  })
  return { lat, lon, utcOffsetSec: meteo.utc_offset_seconds ?? 0, ore, maree: trovaMaree(ore), scaricata: Date.now(), mare: costa }
}

// ------------------------------------------------------------------ archivio (MeteoRepository)

const CHIAVE = 'previsioni'
const VALIDITA_MS = 30 * 60 * 1000
const GIORNI_PREVISIONE = 7
const MAX_SALVATE = 5

/** Stesso punto se a meno di circa 1 km. */
export const vicino = (lat1: number, lon1: number, lat2: number, lon2: number) => Math.abs(lat1 - lat2) < 0.01 && Math.abs(lon1 - lon2) < 0.013

const leggiRecenti = (): PrevisioneMeteo[] => { try { return JSON.parse(localStorage.getItem(CHIAVE) ?? '[]') } catch { return [] } }

export interface EsitoMeteo { previsione: PrevisioneMeteo | null; vecchia: boolean; errore: string | null }

/** Previsione del punto: riusa quella di meno di 30 minuti, altrimenti scarica; senza rete l'ultima salvata. */
export async function previsione(lat: number, lon: number, forza = false): Promise<EsitoMeteo> {
  const lista = leggiRecenti()
  const salvata = lista.find((p) => vicino(p.lat, p.lon, lat, lon))
  if (!forza && salvata && Date.now() - salvata.scaricata < VALIDITA_MS) return { previsione: salvata, vecchia: false, errore: null }
  try {
    // Dieci giorni indietro: i 7 che si possono scegliere più i 3 "giorni prima" del più vecchio.
    const nuova = await scarica(lat, lon, 10, GIORNI_PREVISIONE, true)
    const aggiornata = [nuova, ...lista.filter((p) => !vicino(p.lat, p.lon, lat, lon))].slice(0, MAX_SALVATE)
    try { localStorage.setItem(CHIAVE, JSON.stringify(aggiornata)) } catch { /* memoria piena: pazienza */ }
    return { previsione: nuova, vecchia: false, errore: null }
  } catch {
    return { previsione: salvata ?? null, vecchia: !!salvata, errore: 'Meteo non aggiornato: controlla la connessione' }
  }
}

/** Fotografia delle condizioni nel punto e nell'ora di una cattura (come MeteoCattura su Android). */
export async function condizioniPerCattura(lat: number, lon: number, dataOraMs: number): Promise<Record<string, unknown> | null> {
  const ora = Date.now()
  const GIORNO = 86_400_000
  const giorniFa = Math.ceil((ora - dataOraMs) / GIORNO)
  if (giorniFa > 92 || dataOraMs - ora > 15 * GIORNO) return null
  const p = await scarica(lat, lon, Math.min(92, Math.max(1, giorniFa + 1)),
    dataOraMs > ora ? Math.ceil((dataOraMs - ora) / GIORNO) + 1 : 1)
  const tSec = Math.round(dataOraMs / 1000)
  const o = oraVicina(p, tSec)
  if (!o) return null
  const marea = statoMarea(p, tSec)
  const indice = calcolaIndice(p, pesiAttuali()).filter((v) => v.t <= tSec).pop()
  const togliNull = (x: Record<string, unknown>) => Object.fromEntries(Object.entries(x).filter(([, v]) => v != null))
  return togliNull({
    oraRiferimento: o.t,
    ventoKn: o.ventoKn, raffiche: o.raffiche, direzioneVento: o.direzioneVento,
    pressione: o.pressione, tendenzaPressione: tendenzaPressione(p, tSec), tempAria: o.tempAria,
    onde: o.onde, periodoOnde: o.periodoOnde, direzioneOnde: o.direzioneOnde, tempAcqua: o.tempAcqua,
    livelloMare: o.livelloMare, mareaCrescente: marea?.crescente,
    prossimaMarea: marea ? { t: marea.prossima.t, tipo: marea.prossima.tipo, livello: marea.prossima.livello } : null,
    faseLunare: faseLunare(dataOraMs), indiceAttivita: indice?.valore,
  })
}
