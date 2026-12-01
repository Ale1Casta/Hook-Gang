/**
 * Sole e luna calcolati sul telefono, senza rete: copia di shared/.../astro/Astro.kt.
 * Formule semplificate di posizione (le stesse di SunCalc): precisione di qualche minuto.
 */
export type TipoAstro = 'ALBA' | 'TRAMONTO' | 'LUNA_SORGE' | 'LUNA_TRAMONTA' | 'LUNA_TRANSITO_SUP' | 'LUNA_TRANSITO_INF'

/** Un evento di sole o luna. Tempo in millisecondi. */
export interface EventoAstro { t: number; tipo: TipoAstro }

const PI = Math.PI
const RAD = PI / 180
const GIORNO_MS = 86_400_000
const J1970 = 2440588
const J2000 = 2451545
const OBLIQUITA = RAD * 23.4397
const H0_SOLE = -0.833 * RAD
const H0_LUNA = 0.133 * RAD
const PASSO_MS = 5 * 60 * 1000

const giorni = (ms: number) => ms / GIORNO_MS - 0.5 + J1970 - J2000
const ascensioneRetta = (l: number, b: number) => Math.atan2(Math.sin(l) * Math.cos(OBLIQUITA) - Math.tan(b) * Math.sin(OBLIQUITA), Math.cos(l))
const declinazione = (l: number, b: number) => Math.asin(Math.sin(b) * Math.cos(OBLIQUITA) + Math.cos(b) * Math.sin(OBLIQUITA) * Math.sin(l))
const tempoSidereo = (d: number, lw: number) => RAD * (280.16 + 360.9856235 * d) - lw

interface Coordinate { ra: number; dec: number; longitudineEclittica: number }

function sole(d: number): Coordinate {
  const m = RAD * (357.5291 + 0.98560028 * d)
  const c = RAD * (1.9148 * Math.sin(m) + 0.02 * Math.sin(2 * m) + 0.0003 * Math.sin(3 * m))
  const l = m + c + RAD * 102.9372 + PI
  return { ra: ascensioneRetta(l, 0), dec: declinazione(l, 0), longitudineEclittica: l }
}

function luna(d: number): Coordinate {
  const l0 = RAD * (218.316 + 13.176396 * d)
  const m = RAD * (134.963 + 13.064993 * d)
  const f = RAD * (93.272 + 13.22935 * d)
  const l = l0 + RAD * 6.289 * Math.sin(m)
  const b = RAD * 5.128 * Math.sin(f)
  return { ra: ascensioneRetta(l, b), dec: declinazione(l, b), longitudineEclittica: l }
}

/** Angolo orario in (-π, π] e altezza sull'orizzonte (radianti). */
function angoloOrario(ms: number, lat: number, lon: number, corpo: (d: number) => Coordinate): [number, number] {
  const d = giorni(ms)
  const c = corpo(d)
  let h = tempoSidereo(d, RAD * -lon) - c.ra
  h = (((h + PI) % (2 * PI)) + 2 * PI) % (2 * PI) - PI
  const phi = RAD * lat
  const altezza = Math.asin(Math.sin(phi) * Math.sin(c.dec) + Math.cos(phi) * Math.cos(c.dec) * Math.cos(h))
  return [h, altezza]
}

export const altezzaSole = (ms: number, lat: number, lon: number) => angoloOrario(ms, lat, lon, sole)[1] / RAD
export const altezzaLuna = (ms: number, lat: number, lon: number) => angoloOrario(ms, lat, lon, luna)[1] / RAD

/** Fase lunare da 0 a 1: 0 nuova, 0,25 primo quarto, 0,5 piena, 0,75 ultimo quarto. */
export function faseLunare(ms: number): number {
  const d = giorni(ms)
  const e = luna(d).longitudineEclittica - sole(d).longitudineEclittica
  return (((e / (2 * PI)) % 1) + 1) % 1
}

/** Frazione illuminata del disco lunare, da 0 a 1. */
export const illuminazione = (ms: number) => (1 - Math.cos(2 * PI * faseLunare(ms))) / 2

function attraversa(t1: number, t2: number, v1: number, v2: number): [number, boolean] | null {
  if (v1 === v2 || (v1 < 0) === (v2 < 0)) return null
  const f = v1 / (v1 - v2)
  return [t1 + Math.floor(f * (t2 - t1)), v2 > v1]
}

/** Alba, tramonto, sorgere, tramonto e transiti della luna tra [da] e [a] (millisecondi), in ordine. */
export function eventi(da: number, a: number, lat: number, lon: number): EventoAstro[] {
  const r: EventoAstro[] = []
  let t = da
  let precSole = angoloOrario(t, lat, lon, sole)
  let precLuna = angoloOrario(t, lat, lon, luna)
  while (t < a) {
    const t2 = t + PASSO_MS
    const sole2 = angoloOrario(t2, lat, lon, sole)
    const luna2 = angoloOrario(t2, lat, lon, luna)
    const s = attraversa(t, t2, precSole[1] - H0_SOLE, sole2[1] - H0_SOLE)
    if (s) r.push({ t: s[0], tipo: s[1] ? 'ALBA' : 'TRAMONTO' })
    const l = attraversa(t, t2, precLuna[1] - H0_LUNA, luna2[1] - H0_LUNA)
    if (l) r.push({ t: l[0], tipo: l[1] ? 'LUNA_SORGE' : 'LUNA_TRAMONTA' })
    const h1 = precLuna[0]
    const h2 = luna2[0]
    if (Math.abs(h2 - h1) < PI) {
      const x = attraversa(t, t2, h1, h2)
      if (x && x[1]) r.push({ t: x[0], tipo: 'LUNA_TRANSITO_SUP' })
    } else if (h1 > 0 && h2 < 0) {
      const f = (PI - h1) / ((PI - h1) + (h2 + PI))
      r.push({ t: t + Math.floor(f * PASSO_MS), tipo: 'LUNA_TRANSITO_INF' })
    }
    precSole = sole2
    precLuna = luna2
    t = t2
  }
  return r.filter((e) => e.t >= da && e.t < a).sort((x, y) => x.t - y.t)
}

export function nomeFase(f: number): string {
  if (f < 0.03 || f >= 0.97) return 'Luna nuova'
  if (f < 0.22) return 'Luna crescente'
  if (f < 0.28) return 'Primo quarto'
  if (f < 0.47) return 'Gibbosa crescente'
  if (f < 0.53) return 'Luna piena'
  if (f < 0.72) return 'Gibbosa calante'
  if (f < 0.78) return 'Ultimo quarto'
  return 'Luna calante'
}
