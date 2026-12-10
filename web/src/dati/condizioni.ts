import type { OraMeteo, PrevisioneMeteo } from './meteo'

/*
 * Aggiunte alla previsione (come Condizioni.kt dell'app Android): com'era il mare nei giorni prima,
 * l'avviso di vento o mare forte e se il vento arriva da terra o dal mare.
 */

// ------------------------------------------------------------------ giorni prima

export interface Precedenti { pioggiaMm: number | null; ondeMax: number | null; ventoMax: number | null; torbida: boolean }

const PIOGGIA_TORBIDA_MM = 10
const ONDE_TORBIDA_M = 1.5

const massimo = (xs: (number | null | undefined)[]) => {
  const v = xs.filter((x): x is number => x != null)
  return v.length ? Math.max(...v) : null
}

/** Condizioni nelle [ore] prima di [daSec]; null se mancano quasi tutti i dati. */
export function precedenti(p: PrevisioneMeteo, daSec: number, ore = 72): Precedenti | null {
  const finestra = p.ore.filter((o) => o.t >= daSec - ore * 3600 && o.t < daSec)
  if (finestra.length < ore / 2) return null
  const piogge = finestra.map((o) => o.pioggiaMm).filter((x): x is number => x != null)
  const pioggiaMm = piogge.length ? piogge.reduce((a, b) => a + b, 0) : null
  const ondeMax = massimo(finestra.map((o) => o.onde))
  const ventoMax = massimo(finestra.map((o) => o.ventoKn))
  if (pioggiaMm == null && ondeMax == null && ventoMax == null) return null
  return { pioggiaMm, ondeMax, ventoMax, torbida: (pioggiaMm ?? 0) >= PIOGGIA_TORBIDA_MM || (ondeMax ?? 0) >= ONDE_TORBIDA_M }
}

// ------------------------------------------------------------------ vento o mare forte

const ONDE_MOSSO_M = 1.25
const ONDE_AGITATO_M = 2.5
const VENTO_FORTE_KN = 22
const RAFFICHE_FORTI_KN = 30

export interface Episodio {
  da: number
  /** Ultima ora del periodo (inclusa). */
  a: number
  ondeMax: number | null
  ventoMax: number | null
  raffiche: number | null
  inCorso: boolean
  oltre: boolean
}

const forte = (o: OraMeteo) =>
  (o.onde ?? 0) >= ONDE_MOSSO_M || (o.ventoKn ?? 0) >= VENTO_FORTE_KN || (o.raffiche ?? 0) >= RAFFICHE_FORTI_KN

export const mareAgitato = (e: Episodio) => (e.ondeMax ?? 0) >= ONDE_AGITATO_M

export function titoloEpisodio(e: Episodio): string {
  const mare = mareAgitato(e) ? 'Mare agitato' : (e.ondeMax ?? 0) >= ONDE_MOSSO_M ? 'Mare mosso' : null
  const vento = (e.ventoMax ?? 0) >= VENTO_FORTE_KN || (e.raffiche ?? 0) >= RAFFICHE_FORTI_KN
  return mare && vento ? `${mare} e vento forte` : mare ?? 'Vento forte'
}

/**
 * Il primo periodo di mare mosso o vento forte da adesso alle prossime [entroOre] ore (o già in corso).
 * Un'ora sola (per esempio una raffica) non basta: servono almeno due ore, salvo mare agitato.
 */
export function episodioForte(p: PrevisioneMeteo, adessoSec: number, entroOre = 72): Episodio | null {
  const future = p.ore.filter((o) => o.t > adessoSec - 3600)
  let da = 0
  for (;;) {
    let inizio = -1
    for (let i = da; i < future.length; i++) if (forte(future[i])) { inizio = i; break }
    if (inizio < 0 || future[inizio].t > adessoSec + entroOre * 3600) return null
    let fine = inizio
    // Un'ora tranquilla in mezzo non spezza il periodo.
    for (;;) {
      let prossima = -1
      for (let i = fine + 1; i < Math.min(fine + 3, future.length); i++) if (forte(future[i])) { prossima = i; break }
      if (prossima < 0) break
      fine = prossima
    }
    const tratto = future.slice(inizio, fine + 1)
    if (tratto.filter(forte).length >= 2 || tratto.some((o) => (o.onde ?? 0) >= ONDE_AGITATO_M)) {
      return creaEpisodio(tratto, adessoSec, fine === future.length - 1)
    }
    da = fine + 1
  }
}

function creaEpisodio(tratto: OraMeteo[], adessoSec: number, oltre: boolean): Episodio {
  return {
    da: tratto[0].t,
    a: tratto[tratto.length - 1].t,
    ondeMax: massimo(tratto.map((o) => o.onde)),
    ventoMax: massimo(tratto.map((o) => o.ventoKn)),
    raffiche: massimo(tratto.map((o) => o.raffiche)),
    inCorso: tratto[0].t <= adessoSec,
    oltre,
  }
}

// ------------------------------------------------------------------ vento da terra o dal mare

const DIREZIONI = 16
const DISTANZE_KM = [0.4, 1, 2]

export type VentoCosta = 'DA_TERRA' | 'DAL_MARE' | 'LUNGO_COSTA'
export const TESTO_COSTA: Record<VentoCosta, string> = {
  DA_TERRA: 'Da terra: sottocosta mare più calmo',
  DAL_MARE: 'Dal mare: onda e risacca sottocosta',
  LUNGO_COSTA: 'Lungo la costa',
}

/** Punti in cui chiedere l'altitudine: 16 direzioni × 3 distanze, in ordine. */
export function puntiCosta(lat: number, lon: number): [number, number][] {
  const kmLon = 111.32 * Math.cos((lat * Math.PI) / 180)
  const punti: [number, number][] = []
  for (let k = 0; k < DIREZIONI; k++) {
    const a = (k * 2 * Math.PI) / DIREZIONI
    for (const d of DISTANZE_KM) punti.push([lat + (d / 111.32) * Math.cos(a), lon + (d / kmLon) * Math.sin(a)])
  }
  return punti
}

/** Dalle altitudini (0 m = mare) alla quota di mare per direzione. */
export function mareDaAltitudini(quote: (number | null)[]): number[] | null {
  if (quote.length !== DIREZIONI * DISTANZE_KM.length) return null
  return Array.from({ length: DIREZIONI }, (_, k) => {
    const v = quote.slice(k * DISTANZE_KM.length, (k + 1) * DISTANZE_KM.length).filter((x): x is number => x != null)
    return v.length ? v.filter((x) => x <= 0).length / v.length : 0
  })
}

/** Il punto è vicino alla costa (c'è sia mare sia terra attorno). */
export const sullaCosta = (mare: number[] | null | undefined): mare is number[] =>
  !!mare && mare.length === DIREZIONI && !mare.every((x) => x >= 0.67) && !mare.every((x) => x <= 0.33)

export function tipoCosta(mare: number[] | null | undefined, gradi: number | null): VentoCosta | null {
  if (!sullaCosta(mare) || gradi == null) return null
  const k = Math.round((((gradi % 360) + 360) % 360) / (360 / DIREZIONI)) % DIREZIONI
  const v = 0.5 * mare[k] + 0.25 * mare[(k + 1) % DIREZIONI] + 0.25 * mare[(k + DIREZIONI - 1) % DIREZIONI]
  return v >= 0.67 ? 'DAL_MARE' : v <= 0.33 ? 'DA_TERRA' : 'LUNGO_COSTA'
}
