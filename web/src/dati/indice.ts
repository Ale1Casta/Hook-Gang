import { CATALOGO_URL } from '../config'
import { eventi, faseLunare, type EventoAstro, type TipoAstro } from './astro'
import { oraVicina, tendenzaPressione, type EventoMarea, type PrevisioneMeteo } from './meteo'

/** Pesi dell'indice: config/indice.json su GitHub (gli stessi dell'app Android, vedi PesiIndice). */
export interface PesiIndice {
  versione: number
  faseMassimo: number
  faseMinimo: number
  esponenteFase: number
  bonusMarea: number
  oraMinima: number
  pesoTransito: number
  durataTransitoMin: number
  pesoSorgere: number
  durataSorgereMin: number
  pesoAlba: number
  durataAlbaMin: number
  pesoMarea: number
  durataMareaMin: number
  malusPressione: number
  sogliaCaloPressione: number
  malusOnde: number
  sogliaOndeM: number
  ondeMassimeM: number
  malusVento: number
  sogliaVentoKn: number
  ventoMassimoKn: number
}

const PREDEFINITI: PesiIndice = {
  versione: 2, faseMassimo: 95, faseMinimo: 25, esponenteFase: 1.5, bonusMarea: 8, oraMinima: 0.4,
  pesoTransito: 0.9, durataTransitoMin: 120, pesoSorgere: 0.6, durataSorgereMin: 60, pesoAlba: 0.6, durataAlbaMin: 120,
  pesoMarea: 0.5, durataMareaMin: 120,
  malusPressione: 15, sogliaCaloPressione: -3, malusOnde: 20, sogliaOndeM: 1.5, ondeMassimeM: 2.5,
  malusVento: 15, sogliaVentoKn: 18, ventoMassimoKn: 30,
}

/** Pesi salvati: quelli della formula vecchia (versione 1) non valgono più. */
const validi = (o: Partial<PesiIndice>) => ((o.versione ?? 0) >= 2 ? { ...PREDEFINITI, ...o } : PREDEFINITI)

let pesi: PesiIndice = (() => {
  try { return validi(JSON.parse(localStorage.getItem('pesi-indice') ?? '{}')) } catch { return PREDEFINITI }
})()
export const pesiAttuali = () => pesi

/** Scarica i pesi aggiornati da GitHub (come PesiRepository). */
export async function aggiornaPesi(): Promise<boolean> {
  try {
    const r = await fetch(CATALOGO_URL.replace('/catalogo/', '/config/') + 'indice.json', { cache: 'no-cache' })
    if (!r.ok) return false
    const testo = await r.text()
    const nuovi = validi(JSON.parse(testo))
    const cambiati = JSON.stringify(nuovi) !== JSON.stringify(pesi)
    pesi = nuovi
    localStorage.setItem('pesi-indice', testo)
    return cambiati
  } catch {
    return false
  }
}

export type Motivo = 'TRANSITO_LUNA' | 'SORGERE_LUNA' | 'LUNA_NUOVA_PIENA' | 'ALBA_TRAMONTO' | 'CAMBIO_MAREA' | 'PRESSIONE_IN_CALO' | 'MARE_MOSSO' | 'VENTO_FORTE'

export const TESTO_MOTIVO: Record<Motivo, string> = {
  TRANSITO_LUNA: 'luna al transito',
  SORGERE_LUNA: 'sorgere o tramonto della luna',
  LUNA_NUOVA_PIENA: 'vicino a luna nuova o piena',
  ALBA_TRAMONTO: 'alba o tramonto',
  CAMBIO_MAREA: 'cambio di marea',
  PRESSIONE_IN_CALO: 'pressione in forte calo',
  MARE_MOSSO: 'mare mosso',
  VENTO_FORTE: 'vento forte',
}
export const MALUS: Motivo[] = ['PRESSIONE_IN_CALO', 'MARE_MOSSO', 'VENTO_FORTE']

/** Indice di un'ora (t in secondi, inizio dell'ora) da 0 a 100. */
export interface VoceIndice { t: number; valore: number; motivi: Motivo[] }
/** Una fascia buona per pescare: da [da] ad [a] escluso, in secondi. */
export interface Finestra { da: number; a: number; picco: number; motivi: Motivo[] }

/** 1 entro metà della durata dall'evento, poi scende a 0 in un'altra metà. */
function forma(distanzaMin: number, durataMin: number): number {
  const meta = durataMin / 2
  if (distanzaMin <= meta) return 1
  if (distanzaMin >= 2 * meta) return 0
  return 1 - (distanzaMin - meta) / meta
}

const limita = (v: number, a: number, b: number) => Math.min(b, Math.max(a, v))

const MESE_LUNARE = 29.530588

/** "molto alta", "alta", "media" o "bassa". */
export const livello = (v: number) => (v >= 80 ? 'molto alta' : v >= 60 ? 'alta' : v >= 40 ? 'media' : 'bassa')

/** Giorni che mancano (o sono passati) alla luna nuova o piena più vicina. */
export function giorniDaSizigia(ms: number): number {
  const f = faseLunare(ms)
  return Math.min(f, Math.abs(f - 0.5), 1 - f) * MESE_LUNARE
}

/** Valore del giorno dalla sola fase lunare. */
export function valoreFase(ms: number, w: PesiIndice = pesi): number {
  const quarto = MESE_LUNARE / 4
  const d = Math.min(giorniDaSizigia(ms), quarto)
  const forma = Math.pow((1 + Math.cos((Math.PI * d) / quarto)) / 2, w.esponenteFase)
  return w.faseMinimo + (w.faseMassimo - w.faseMinimo) * forma
}

/**
 * Indice di attività del pesce, copia di IndiceAttivita.kt: il valore del giorno viene dalla fase
 * lunare (più l'ampiezza della marea), le ore ne prendono una parte secondo i periodi favorevoli.
 */
export function calcolaIndice(p: PrevisioneMeteo, w: PesiIndice = pesi): VoceIndice[] {
  if (p.ore.length === 0) return []
  const margine = 4 * 3600_000
  const ev = eventi(p.ore[0].t * 1000 - margine, p.ore[p.ore.length - 1].t * 1000 + margine, p.lat, p.lon)

  const chiaveGiorno = (tSec: number) => Math.floor((tSec + p.utcOffsetSec) / 86_400)
  const ampiezze = p.maree.slice(1).map((b, i) => ({ t: b.t, a: Math.abs(b.livello - p.maree[i].livello) }))
  const media = ampiezze.length ? ampiezze.reduce((s, x) => s + x.a, 0) / ampiezze.length : 0
  const giorni = new Map<number, number>()
  const giorno = (tSec: number) => {
    const k = chiaveGiorno(tSec)
    let v = giorni.get(k)
    if (v == null) {
      v = valoreFase((k * 86_400 - p.utcOffsetSec + 12 * 3600) * 1000, w)
      const delGiorno = ampiezze.filter((x) => chiaveGiorno(x.t) === k).map((x) => x.a)
      if (media > 0.02 && delGiorno.length) v += w.bonusMarea * limita((Math.max(...delGiorno) / media - 1) / 0.5, -1, 1)
      v = limita(v, 0, 100)
      giorni.set(k, v)
    }
    return v
  }
  return p.ore.map((o) => voce(o.t, giorno(o.t), p, ev, p.maree, w))
}

function voce(tSec: number, valoreGiorno: number, p: PrevisioneMeteo, ev: EventoAstro[], maree: EventoMarea[], w: PesiIndice): VoceIndice {
  const centroMs = tSec * 1000 + 30 * 60_000
  const motivi: Motivo[] = []
  const vicinanza = (tipi: TipoAstro[], durataMin: number) =>
    Math.max(0, ...ev.filter((e) => tipi.includes(e.tipo)).map((e) => forma(Math.abs(e.t - centroMs) / 60_000, durataMin)))

  const transito = vicinanza(['LUNA_TRANSITO_SUP', 'LUNA_TRANSITO_INF'], w.durataTransitoMin)
  const sorgere = vicinanza(['LUNA_SORGE', 'LUNA_TRAMONTA'], w.durataSorgereMin)
  const sole = vicinanza(['ALBA', 'TRAMONTO'], w.durataAlbaMin)
  const marea = Math.max(0, ...maree.map((m) => forma(Math.abs(m.t * 1000 - centroMs) / 60_000, w.durataMareaMin)))
  if (transito >= 0.5) motivi.push('TRANSITO_LUNA')
  else if (sorgere >= 0.5) motivi.push('SORGERE_LUNA')
  if ((transito >= 0.5 || sorgere >= 0.5) && giorniDaSizigia(centroMs) <= 2.5) motivi.push('LUNA_NUOVA_PIENA')
  if (sole >= 0.5) motivi.push('ALBA_TRAMONTO')
  if (marea >= 0.5) motivi.push('CAMBIO_MAREA')

  // I periodi favorevoli si combinano: insieme si avvicinano al valore pieno del giorno senza superarlo.
  const favorevole = 1 - (1 - w.pesoTransito * transito) * (1 - w.pesoSorgere * sorgere) * (1 - w.pesoAlba * sole) * (1 - w.pesoMarea * marea)
  let punti = valoreGiorno * (w.oraMinima + (1 - w.oraMinima) * favorevole)

  const ora = oraVicina(p, tSec)
  const calo = tendenzaPressione(p, tSec)
  if (calo != null && calo <= w.sogliaCaloPressione) {
    punti -= w.malusPressione * limita(0.5 + (w.sogliaCaloPressione - calo) / 3, 0, 1)
    motivi.push('PRESSIONE_IN_CALO')
  }
  if (ora?.onde != null && ora.onde >= w.sogliaOndeM) {
    punti -= w.malusOnde * limita((ora.onde - w.sogliaOndeM) / (w.ondeMassimeM - w.sogliaOndeM), 0.3, 1)
    motivi.push('MARE_MOSSO')
  }
  if (ora?.ventoKn != null && ora.ventoKn >= w.sogliaVentoKn) {
    punti -= w.malusVento * limita((ora.ventoKn - w.sogliaVentoKn) / (w.ventoMassimoKn - w.sogliaVentoKn), 0.3, 1)
    motivi.push('VENTO_FORTE')
  }
  return { t: tSec, valore: limita(Math.round(punti), 0, 100), motivi }
}

/** I momenti migliori di un giorno: fasce consecutive vicine al massimo, al massimo [quante], in ordine di orario. */
export function momentiMigliori(voci: VoceIndice[], quante = 3): Finestra[] {
  if (voci.length === 0) return []
  const massimo = Math.max(...voci.map((v) => v.valore))
  // Le ore che arrivano all'80% del massimo del giorno.
  const soglia = Math.max(Math.round(massimo * 0.8), 25)
  if (massimo < 25) return []
  const fasce: VoceIndice[][] = []
  let corrente: VoceIndice[] = []
  for (const v of voci) {
    const contigua = corrente.length > 0 && v.t - corrente[corrente.length - 1].t <= 3600
    if (v.valore >= soglia && (corrente.length === 0 || contigua)) corrente.push(v)
    else {
      if (corrente.length) fasce.push(corrente)
      corrente = v.valore >= soglia ? [v] : []
    }
  }
  if (corrente.length) fasce.push(corrente)
  const positivi: Motivo[] = ['TRANSITO_LUNA', 'SORGERE_LUNA', 'LUNA_NUOVA_PIENA', 'ALBA_TRAMONTO', 'CAMBIO_MAREA']
  return fasce
    .map((f) => ({
      da: f[0].t,
      a: f[f.length - 1].t + 3600,
      picco: Math.max(...f.map((v) => v.valore)),
      motivi: [...new Set(f.flatMap((v) => v.motivi))].sort((x, y) => (positivi.includes(x) ? 0 : 1) - (positivi.includes(y) ? 0 : 1)),
    }))
    .sort((a, b) => b.picco - a.picco)
    .slice(0, quante)
    .sort((a, b) => a.da - b.da)
}
