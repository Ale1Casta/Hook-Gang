import type { Specie } from './catalogo'
import type { CatturaGruppo } from './gruppo'

/**
 * Peso delle catture, come Peso.kt dell'app Android: stima dalla misura (relazione lunghezza-peso
 * di FishBase nella scheda della specie), limite di 5 kg per uscita e record del pesce più grande.
 */

/** Limite giornaliero per la pesca sportiva in mare (DPR 1639/1968, art. 142). */
export const LIMITE_KG = 5
/** Un'uscita: le registrazioni dello stesso giorno entro 5 ore dalla prima. */
export const SESSIONE_MS = 5 * 60 * 60 * 1000

/** Peso stimato in kg di un pesce lungo `cm`. */
export function pesoStimatoKg(s: Specie | null | undefined, cm: number | null | undefined): number | null {
  const r = s?.pesoLunghezza
  if (!r || !cm || cm <= 0) return null
  return (r.a * Math.pow(cm, r.b)) / 1000
}

function pesoTipicoKg(s: Specie): [number, number] | null {
  const t = s.tagliaComuneCm ?? []
  if (!t.length) return null
  const min = pesoStimatoKg(s, t[0])
  const max = pesoStimatoKg(s, t[t.length - 1])
  return min != null && max != null ? [min, max] : null
}

const virgola = (v: number, decimali: number) =>
  v.toLocaleString('it-IT', { maximumFractionDigits: decimali, useGrouping: false })

/** Peso leggibile e arrotondato: "80 g", "0,35 kg", "1,2 kg", "12 kg". */
export function testoPeso(kg: number, conUnita = true): string {
  if (kg < 0.1) return `${virgola(Math.round((kg * 1000) / 5) * 5, 0)} g`
  const v = virgola(kg, kg < 1 ? 2 : kg < 10 ? 1 : 0)
  return conUnita ? `${v} kg` : v
}

/** Peso scritto dall'utente, fino a due decimali: "1,25 kg". */
export const pesoScritto = (kg: number) => `${virgola(kg, 2)} kg`

/** "circa 0,2–0,6 kg (max ~4,5 kg)": per la scheda della specie. */
export function pesoTipicoTesto(s: Specie): string | null {
  const t = pesoTipicoKg(s)
  if (!t) return null
  const max = s.tagliaMaxCm ? pesoStimatoKg(s, s.tagliaMaxCm) : null
  return `circa ${testoPeso(t[0], false)}–${testoPeso(t[1])}` + (max != null ? ` (max ~${testoPeso(max)})` : '')
}

/** Peso stimato dalla misura: "circa 0,14 kg (stima dalla misura)", o con più pesci "almeno … in tutto". */
export function stimaTesto(s: Specie | null | undefined, cm: number | null | undefined, numero: number): string | null {
  const kg = pesoStimatoKg(s, cm)
  if (kg == null) return null
  return numero > 1 ? `almeno ${testoPeso(kg * numero)} in tutto (stima dalla misura)` : `circa ${testoPeso(kg)} (stima dalla misura)`
}

export interface VocePeso {
  dataOra: number
  numero: number
  rilasciati: boolean
  pesoKg: number | null
  lunghezzaCm: number | null
  specie: Specie | null | undefined
  corrente?: boolean
}

/** Pesce tenuto in kg: 0 se liberato; peso vero, se no stima dalla misura, se no dalla taglia comune. */
function tenutoKg(v: VocePeso): number | null {
  if (v.rilasciati || v.numero <= 0) return 0
  if (v.pesoKg != null) return v.pesoKg
  if (!v.specie) return null
  const stima = pesoStimatoKg(v.specie, v.lunghezzaCm)
  if (stima != null) return stima * v.numero
  const t = pesoTipicoKg(v.specie)
  return t ? ((t[0] + t[1]) / 2) * v.numero : null
}

const giorno = (t: number) => new Date(t).toDateString()

/** Uscite: dalla prima registrazione, quelle dello stesso giorno entro 5 ore. */
export function uscite(voci: VocePeso[]): VocePeso[][] {
  const risultato: VocePeso[][] = []
  let inizio = 0
  for (const v of [...voci].sort((a, b) => a.dataOra - b.dataOra)) {
    const ultima = risultato[risultato.length - 1]
    if (!ultima || giorno(v.dataOra) !== giorno(inizio) || v.dataOra - inizio >= SESSIONE_MS) {
      risultato.push([v])
      inizio = v.dataOra
    } else ultima.push(v)
  }
  return risultato
}

/** Avviso se con la registrazione corrente il pesce tenuto nell'uscita supera i 5 kg (non per un pesce solo). */
export function avvisoLimite(voci: VocePeso[]): string | null {
  const uscita = uscite(voci).find((u) => u.some((v) => v.corrente))
  if (!uscita) return null
  const tenute = uscita.filter((v) => !v.rilasciati && v.numero > 0)
  if (tenute.reduce((n, v) => n + v.numero, 0) <= 1) return null
  const totale = tenute.reduce((s, v) => s + (tenutoKg(v) ?? 0), 0)
  if (totale <= LIMITE_KG) return null
  const stimato = tenute.some((v) => v.pesoKg == null)
  return `In questa uscita hai tenuto ${stimato ? 'circa ' : ''}${testoPeso(totale)} di pesce` +
    (stimato ? ' (stima dalle misure)' : '') +
    `. Per la pesca sportiva il limite è ${testoPeso(LIMITE_KG)} al giorno a persona, salvo un singolo pesce più pesante.`
}

export interface Record {
  cattura: CatturaGruppo
  kg: number
  stimato: boolean
}

/** Il pesce più grande dal momento `da` (null = sempre): solo catture di un pesce solo. */
export function piuGrande(catture: CatturaGruppo[], specie: (id: string) => Specie | undefined, da: number | null): Record | null {
  const r = catture
    .filter((c) => c.numero === 1 && (da == null || c.dataOra >= da))
    .map((c): Record | null => {
      if (c.pesoKg != null) return { cattura: c, kg: c.pesoKg, stimato: false }
      const s = c.specieId ? specie(c.specieId) : undefined
      const kg = pesoStimatoKg(s, c.lunghezzaCm)
      return kg != null ? { cattura: c, kg, stimato: true } : null
    })
    .filter((x): x is Record => x != null)
    .sort((a, b) => b.kg - a.kg || a.cattura.dataOra - b.cattura.dataOra)
  return r[0] ?? null
}
