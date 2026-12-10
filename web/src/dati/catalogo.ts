import { CATALOGO_URL } from '../config'

export interface Specie {
  id: string
  nome: string
  scientifico?: string
  foto?: string
  descrizione?: string
  riconoscimento?: string[]
  confusione?: string[]
  tagliaComuneCm?: number[]
  tagliaMaxCm?: number | null
  /** Relazione lunghezza-peso di FishBase: peso (g) = a × lunghezza (cm) ^ b. */
  pesoLunghezza?: { a: number; b: number } | null
  misuraMinimaCm?: number | null
  /** Specie protetta: non si può tenere, va liberata. */
  protetta?: boolean
  /** Regole speciali oltre la misura minima (protezione, limiti di numero, fermi). */
  regole?: string | null
  /** Pericoli quando la si maneggia o la si mangia e cosa fare. */
  attenzione?: string | null
  habitat?: string
  periodo?: string
  mesiMigliori?: number[]
  riproduzione?: string
  tecniche?: string[]
  consigli?: string[]
  esche?: string[]
  cucina?: string
  /** Altri nomi con cui la si scrive nel diario: le catture così si collegano da sole. */
  alias?: string[]
  /** Identificativi delle catture "da schedare" riconosciute dalla foto come questa specie. */
  catture?: string[]
}

/** Nome usato per "Non so la specie" (come SPECIE_SCONOSCIUTA dell'app Android). */
export const SPECIE_SCONOSCIUTA = 'Specie sconosciuta'

export const normalizzaNome = (n: string) => n.trim().toLowerCase().split(/\s+/).join(' ')

/** La specie a cui collegare una cattura da schedare: riconosciuta dalla foto, o con lo stesso nome o nome alternativo. */
export function specieDaSchedare(uuid: string, nomeLibero?: string | null): Specie | undefined {
  const perFoto = specie.find((s) => s.catture?.includes(uuid))
  if (perFoto || !nomeLibero?.trim() || nomeLibero === SPECIE_SCONOSCIUTA) return perFoto
  const n = normalizzaNome(nomeLibero)
  return specie.find((s) => normalizzaNome(s.nome) === n || (s.alias ?? []).some((a) => normalizzaNome(a) === n))
}

/** Come StatoAggiornamento dell'app Android. */
export type Aggiornamento =
  | { tipo: 'maiControllato' }
  | { tipo: 'inCorso' }
  | { tipo: 'aggiornato' }
  | { tipo: 'giaAggiornato' }
  | { tipo: 'errore'; messaggio: string }

const CHIAVE = 'catalogo'
let specie: Specie[] = []
let versione: number | null = null
let origine: 'nessuna' | 'cache' = 'nessuna'
leggiCache()

function leggiCache() {
  try {
    const j = JSON.parse(localStorage.getItem(CHIAVE) ?? 'null')
    if (j) { specie = j.specie ?? []; versione = j.versione ?? null; origine = 'cache' }
  } catch { /* copia rovinata: si riscarica */ }
}

/**
 * Scarica il catalogo da GitHub (lo stesso dell'app Android) se la versione è cambiata,
 * e lo tiene per l'uso senza rete.
 */
export async function caricaCatalogo(): Promise<Aggiornamento> {
  try {
    const v = await fetch(CATALOGO_URL + 'versione.json', { cache: 'no-cache' })
    if (!v.ok) throw new Error(`HTTP ${v.status}`)
    const remota = (await v.json()).versione
    if (remota === versione && specie.length) return { tipo: 'giaAggiornato' }
    const r = await fetch(CATALOGO_URL + 'specie.json', { cache: 'no-cache' })
    if (!r.ok) throw new Error(`HTTP ${r.status}`)
    const testo = await r.text()
    const j = JSON.parse(testo)
    specie = j.specie ?? []
    versione = j.versione ?? remota
    origine = 'cache'
    localStorage.setItem(CHIAVE, testo)
    return { tipo: 'aggiornato' }
  } catch {
    return { tipo: 'errore', messaggio: 'Nessuna connessione' }
  }
}

export const tutteLeSpecie = () => specie
export const versioneCatalogo = () => versione
export const origineCatalogo = () => origine
export const specieDa = (id?: string | null) => (id ? specie.find((s) => s.id === id) : undefined)
export const urlFoto = (s?: Specie) => (s?.foto ? CATALOGO_URL + s.foto : undefined)
/** Nome della specie; con numero 0 è un'uscita senza catture. */
export const nomeSpecie = (id?: string | null, libera?: string | null, numero?: number) =>
  numero === 0 ? 'Uscita senza catture' : specieDa(id)?.nome ?? libera ?? 'Specie da schedare'

/** Nomi alternativi da mostrare: senza i plurali (tordi, branzini) e i doppioni del nome (come altriNomi di Android). */
export function altriNomi(s: Specie): string[] {
  const radice = (t: string) => t.toLowerCase().trim().split(' ').filter(Boolean).map((p) => p.slice(0, -1)).join(' ')
  const visti = new Set([radice(s.nome)])
  return (s.alias ?? []).filter((a) => { const r = radice(a); if (visti.has(r)) return false; visti.add(r); return true })
}

export const misuraMinimaTesto = (s: Specie) =>
  s.protetta ? 'Protetta: si libera' : s.misuraMinimaCm != null ? `${s.misuraMinimaCm} cm` : 'Nessuna'

/** Messaggio se la specie è protetta e la cattura non è segnata come rilasciata (come avvisoProtetta di Android). */
export const avvisoProtetta = (s: Specie | null | undefined, rilasciati: boolean) =>
  s?.protetta && !rilasciati ? `${s.nome} è una specie protetta: non si può tenere, va liberata subito. Segna la cattura come rilasciata.` : null
export function tagliaComuneTesto(s: Specie): string | null {
  const t = s.tagliaComuneCm ?? []
  if (t.length >= 2) return `${t[0]}–${t[1]} cm` + (s.tagliaMaxCm ? ` (max ~${s.tagliaMaxCm} cm)` : '')
  if (t.length === 1) return `${t[0]} cm`
  return null
}

/** Ignora maiuscole e accenti, come la ricerca dell'app Android. */
export const normalizza = (s: string) =>
  s.toLowerCase().normalize('NFD').replace(/[̀-ͯ]/g, '').replace(/['’\-(),.]/g, ' ').replace(/\s+/g, ' ').trim()

/**
 * Filtra per nome comune, scientifico, tecnica o esca; più parole devono comparire tutte.
 * Prima i risultati che corrispondono nel nome (stessa regola di RicercaSpecie.kt).
 */
export function cercaSpecie(lista: Specie[], testo: string): Specie[] {
  const parole = normalizza(testo).split(' ').filter(Boolean)
  const perNome = (a: Specie, b: Specie) => normalizza(a.nome).localeCompare(normalizza(b.nome))
  if (parole.length === 0) return [...lista].sort(perNome)
  return lista
    .flatMap((s) => {
      const nome = normalizza(`${s.nome} ${s.scientifico ?? ''}`)
      const tutto = `${nome} ${normalizza([...(s.tecniche ?? []), ...(s.esche ?? []), ...(s.confusione ?? [])].join(' '))}`
      if (!parole.every((p) => tutto.includes(p))) return []
      return [{ punteggio: parole.every((p) => nome.includes(p)) ? 0 : 1, s }]
    })
    .sort((a, b) => a.punteggio - b.punteggio || perNome(a.s, b.s))
    .map((x) => x.s)
}
