// Classifica, frecce e numeri di un periodo qualsiasi (un mese, un anno o sempre), calcolati
// dalle catture del gruppo. Stesse regole della vista classifica_gruppo sul server e di
// shared/.../gruppo/Statistiche.kt nell'app Android.

import { nomeSpecie } from './catalogo'
import type { CatturaGruppo, Periodo, Posto } from './gruppo'

/** Il periodo scelto: un mese preciso, un anno preciso o sempre. `mese` va da 0 (gennaio) a 11. */
export type Selezione =
  | { periodo: 'mese'; anno: number; mese: number }
  | { periodo: 'anno'; anno: number }
  | { periodo: 'sempre' }

export const MESI = ['Gennaio', 'Febbraio', 'Marzo', 'Aprile', 'Maggio', 'Giugno', 'Luglio', 'Agosto', 'Settembre', 'Ottobre', 'Novembre', 'Dicembre']

/** Il periodo in corso del tipo indicato. */
export function attuale(periodo: Periodo, oggi = new Date()): Selezione {
  if (periodo === 'mese') return { periodo, anno: oggi.getFullYear(), mese: oggi.getMonth() }
  if (periodo === 'anno') return { periodo, anno: oggi.getFullYear() }
  return { periodo }
}

/** Inizio (compreso) e fine (esclusa) in millisecondi, ora locale. */
export function intervallo(s: Selezione): [number, number] {
  if (s.periodo === 'mese') return [new Date(s.anno, s.mese, 1).getTime(), new Date(s.anno, s.mese + 1, 1).getTime()]
  if (s.periodo === 'anno') return [new Date(s.anno, 0, 1).getTime(), new Date(s.anno + 1, 0, 1).getTime()]
  return [-Infinity, Infinity]
}

export const titolo = (s: Selezione) =>
  s.periodo === 'mese' ? `${MESI[s.mese]} ${s.anno}` : s.periodo === 'anno' ? `${s.anno}` : 'Sempre'

/** Il mese o l'anno prima (-1) o dopo (+1). */
export function sposta(s: Selezione, passo: number): Selezione {
  if (s.periodo === 'mese') {
    const d = new Date(s.anno, s.mese + passo, 1)
    return { periodo: 'mese', anno: d.getFullYear(), mese: d.getMonth() }
  }
  if (s.periodo === 'anno') return { periodo: 'anno', anno: s.anno + passo }
  return s
}

/** Vero se il periodo è finito (si può fare il riepilogo). */
export const concluso = (s: Selezione, adesso = Date.now()) => s.periodo !== 'sempre' && intervallo(s)[1] <= adesso

/** Vero se il periodo contiene adesso (non si può andare avanti). */
export const inCorso = (s: Selezione, adesso = Date.now()) => {
  const [da, a] = intervallo(s)
  return da <= adesso && adesso < a
}

export const dentro = (c: CatturaGruppo, s: Selezione) => {
  const [da, a] = intervallo(s)
  return c.dataOra >= da && c.dataOra < a
}

/**
 * Classifica del periodo: tutti i membri, anche chi non ha preso niente. Pesci (rilasciati compresi),
 * poi chi ha preso l'ultimo pesce più di recente, poi il nome. [senza]: cattura da non contare.
 */
export function classificaDi(membri: Posto[], catture: CatturaGruppo[], s: Selezione, senza?: string): Posto[] {
  const conti = new Map(membri.map((m) => [m.profilo_id, { totale: 0, uscite: 0, ultima: null as number | null }]))
  for (const c of catture) {
    const m = conti.get(c.profiloId)
    if (!m || c.id === senza || !dentro(c, s)) continue
    m.totale += c.numero
    if (c.numero > 0) {
      m.uscite++
      m.ultima = Math.max(m.ultima ?? -Infinity, c.dataOra)
    }
  }
  return membri
    .map((p) => {
      const m = conti.get(p.profilo_id)!
      return { ...p, totale: m.totale, uscite: m.uscite, ultima_cattura: m.ultima == null ? null : new Date(m.ultima).toISOString() }
    })
    .sort((a, b) => b.totale - a.totale
      || (b.ultima_cattura ? Date.parse(b.ultima_cattura) : -Infinity) - (a.ultima_cattura ? Date.parse(a.ultima_cattura) : -Infinity)
      || a.nome.localeCompare(b.nome, 'it'))
}

/** Posizione con gli ex aequo allo stesso posto. */
export const posizioneIn = (posti: Posto[], id: string) => {
  const p = posti.find((x) => x.profilo_id === id)
  return p ? 1 + posti.filter((x) => x.totale > p.totale).length : 0
}

/**
 * Chi è salito (+1) o sceso (-1) con l'ultima cattura registrata nel periodo; gli altri 0.
 * Si confronta la classifica di adesso con quella di prima di quella cattura.
 */
export function movimenti(membri: Posto[], catture: CatturaGruppo[], s: Selezione): Map<string, number> {
  const ultima = catture
    .filter((c) => c.numero > 0 && dentro(c, s) && membri.some((m) => m.profilo_id === c.profiloId))
    .reduce<CatturaGruppo | null>((u, c) => (!u || c.creata > u.creata ? c : u), null)
  const esito = new Map<string, number>()
  if (!ultima) return esito
  const ora = classificaDi(membri, catture, s)
  const prima = classificaDi(membri, catture, s, ultima.id)
  for (const p of ora) {
    const d = posizioneIn(prima, p.profilo_id) - posizioneIn(ora, p.profilo_id)
    esito.set(p.profilo_id, Math.sign(d))
  }
  return esito
}

export interface Barra { etichetta: string; valore: number }

export interface Numeri {
  pesci: number
  catture: number
  specie: number
  attivi: number
  membri: number
  rilasciati: number
  /** Pesci per settimana del mese, per mese dell'anno, o per anno. */
  barre: Barra[]
  titoloBarre: string
  /** Le specie più prese, per numero di pesci. */
  specieTop: Barra[]
}

const chiaveSpecie = (c: CatturaGruppo) => c.specieId ?? `?${(c.specieLibera ?? '').trim().toLowerCase()}`

export function numeri(membri: Posto[], catture: CatturaGruppo[], s: Selezione): Numeri {
  const ids = new Set(membri.map((m) => m.profilo_id))
  const lista = catture.filter((c) => c.numero > 0 && ids.has(c.profiloId) && dentro(c, s))
  const perSpecie = new Map<string, { nome: string; n: number }>()
  for (const c of lista) {
    const k = chiaveSpecie(c)
    const v = perSpecie.get(k) ?? { nome: nomeSpecie(c.specieId, c.specieLibera), n: 0 }
    v.n += c.numero
    perSpecie.set(k, v)
  }
  let barre: Barra[]
  let titoloBarre: string
  if (s.periodo === 'mese') {
    const giorni = new Date(s.anno, s.mese + 1, 0).getDate()
    const tagli = [[1, 7], [8, 14], [15, 21], [22, 28], [29, giorni]].filter(([da]) => da <= giorni)
    barre = tagli.map(([da, a]) => ({
      etichetta: da === a ? `${da}` : `${da}–${a}`,
      valore: lista.filter((c) => { const g = new Date(c.dataOra).getDate(); return g >= da && g <= a }).reduce((t, c) => t + c.numero, 0),
    }))
    titoloBarre = 'Pesci per settimana'
  } else if (s.periodo === 'anno') {
    barre = MESI.map((m, i) => ({
      etichetta: m[0],
      valore: lista.filter((c) => new Date(c.dataOra).getMonth() === i).reduce((t, c) => t + c.numero, 0),
    }))
    titoloBarre = 'Pesci per mese'
  } else {
    const anni = lista.map((c) => new Date(c.dataOra).getFullYear())
    const primo = anni.length ? Math.min(...anni) : new Date().getFullYear()
    const ultimo = Math.max(primo, new Date().getFullYear())
    barre = Array.from({ length: ultimo - primo + 1 }, (_, i) => primo + i).map((a) => ({
      etichetta: `${a}`,
      valore: lista.filter((c) => new Date(c.dataOra).getFullYear() === a).reduce((t, c) => t + c.numero, 0),
    }))
    titoloBarre = 'Pesci per anno'
  }
  return {
    pesci: lista.reduce((t, c) => t + c.numero, 0),
    catture: lista.length,
    specie: perSpecie.size,
    attivi: new Set(lista.map((c) => c.profiloId)).size,
    membri: membri.length,
    rilasciati: lista.reduce((t, c) => t + Math.min(c.rilasciati, c.numero), 0),
    barre,
    titoloBarre,
    specieTop: [...perSpecie.values()].sort((a, b) => b.n - a.n || a.nome.localeCompare(b.nome, 'it')).slice(0, 5)
      .map((v) => ({ etichetta: v.nome, valore: v.n })),
  }
}

/** Le specie diverse prese da una persona nel periodo. */
export const specieDi = (catture: CatturaGruppo[], profilo: string, s: Selezione) =>
  new Set(catture.filter((c) => c.numero > 0 && c.profiloId === profilo && dentro(c, s)).map(chiaveSpecie)).size
