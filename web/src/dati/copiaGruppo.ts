// Le catture del gruppo, con una copia su questo telefono (IndexedDB).
//
// All'apertura si mostra subito la copia salvata; dal server si chiede solo quello che è cambiato
// dall'ultima volta ("aggiornata" dopo l'ultimo controllo) e quello che è stato cancellato (tabella
// "cancellate"), supabase/novita.sql. La prima volta, dopo un mese senza aprire l'app o se il server
// non ha ancora novita.sql, si scarica tutto come prima.
//
// Qui si decide anche il pallino blu delle catture nuove degli altri: nuova = arrivata al server dopo
// l'ultima volta che si sono guardate le catture, e non ancora vista (qui o su un altro dispositivo,
// letture.ts).

import { useEffect, useState } from 'preact/hooks'
import { leggiCopia, scriviCopia, svuotaCopie } from './archivio'
import {
  COLONNE_CATTURA, COLONNE_NOVITA, linkAvatar, rigaCattura, type CatturaGruppo, type RigaCattura,
} from './gruppo'
import { segnaVisteSulServer, vistaAltrove } from './letture'
import { messaggio, supabase } from './supabase'

const VERSIONE = 1
/** Si richiede un po' di passato in più: una cattura salvata mentre si leggeva non va persa. */
export const MARGINE_MS = 2 * 60_000
/** Il server tiene le cancellazioni per 60 giorni: dopo 30 senza controlli si riscarica tutto. */
export const TROPPO_VECCHIA_MS = 30 * 86_400_000
const PROFILI_MS = 10 * 60_000
const PAGINA = 1000

interface Copia {
  v: number
  utente: string
  gruppo: string
  catture: Record<string, RigaCattura>
  profili: Record<string, { nome: string; avatarPath: string | null }>
  /** Le "aggiornata" e "quando" più recenti viste (ora del server, ms). */
  cursore: number | null
  cursoreCancellate: number | null
  /** Ultimo controllo riuscito (ora del telefono). */
  sincronizzata: number
  /** Pallino blu: le catture arrivate fino a [base] sono già viste, dopo solo quelle in [viste]. */
  base: number
  viste: string[]
}

let copia: Copia | null = null
let elenco: CatturaGruppo[] = []
let perId = new Map<string, CatturaGruppo>()
let nuove = new Set<string>()
let urlAvatar: Record<string, string> = {}
let profiliLetti = 0
/** false se il server non ha ancora novita.sql: si scarica tutto ogni volta, come prima. */
let serverConNovita = true

/** Il server ha novita.sql (finché non si scopre il contrario). */
export const serverHaNovita = () => serverConNovita

const ascoltatori = new Set<() => void>()
const avvisa = () => ascoltatori.forEach((f) => f())
const chiave = (utente: string, gruppo: string) => `catture:${utente}:${gruppo}`
const iso = (ms: number) => new Date(ms).toISOString()

/** Colonna o tabella che il server non ha ancora (novita.sql non eseguito). */
export const mancaSulServer = (e: unknown) =>
  ['42703', '42P01', 'PGRST200', 'PGRST204', 'PGRST205'].includes((e as { code?: string })?.code ?? '')

/** Legge tutte le pagine di una richiesta (il server ne dà al massimo 1000 righe alla volta). */
export async function tutteLePagine<T>(
  pagina: (da: number, a: number) => PromiseLike<{ data: T[] | null; error: unknown }>,
): Promise<T[]> {
  const righe: T[] = []
  for (let da = 0; ; da += PAGINA) {
    const { data, error } = await pagina(da, da + PAGINA - 1)
    if (error) throw error
    righe.push(...(data ?? []))
    if (!data || data.length < PAGINA) return righe
  }
}

function ricostruisci() {
  const c = copia
  if (!c) { elenco = []; perId = new Map(); nuove = new Set(); return }
  elenco = Object.values(c.catture)
    .map((r) => {
      const p = c.profili[r.profiloId]
      return { ...r, nome: p?.nome ?? '?', urlAvatar: p?.avatarPath ? urlAvatar[p.avatarPath] : undefined }
    })
    .sort((a, b) => b.dataOra - a.dataOra)
  perId = new Map(elenco.map((x) => [x.id, x]))
  const viste = new Set(c.viste)
  nuove = new Set(elenco.filter((x) => èNuovaPer(c, x) && !viste.has(x.id) && !vistaAltrove(c.utente, x.id)).map((x) => x.id))
}

/** Cambiate le catture viste sugli altri dispositivi: si ricalcolano le nuove. */
export function ricalcolaNuove() {
  ricostruisci()
  avvisa()
}

/** Di un altro, con dei pesci, arrivata dopo la base: può essere nuova (se non è già stata vista). */
const èNuovaPer = (c: Copia, x: RigaCattura) => x.profiloId !== c.utente && x.numero > 0 && x.arrivata > c.base

let inCorso: { chiave: string; promessa: Promise<CatturaGruppo[]> } | null = null

/**
 * Allinea la copia con il server e restituisce tutte le catture del gruppo (dalla più recente).
 * Più chiamate insieme fanno un solo giro.
 */
export function sincronizzaGruppo(utente: string, gruppo: string): Promise<CatturaGruppo[]> {
  const k = chiave(utente, gruppo)
  if (inCorso?.chiave === k) return inCorso.promessa
  const promessa = allinea(utente, gruppo).finally(() => { if (inCorso?.promessa === promessa) inCorso = null })
  inCorso = { chiave: k, promessa }
  return promessa
}

async function allinea(utente: string, gruppo: string): Promise<CatturaGruppo[]> {
  // La copia salvata si mostra subito, prima di sentire il server.
  if (copia?.utente !== utente || copia.gruppo !== gruppo) {
    const salvata = await leggiCopia<Copia>(chiave(utente, gruppo))
    copia = salvata?.v === VERSIONE ? salvata : null
    profiliLetti = 0
    ricostruisci()
    if (copia) avvisa()
  }
  const ora = Date.now()
  const prima = copia
  let cambiata = false
  if (!prima || !serverConNovita || ora - prima.sincronizzata > TROPPO_VECCHIA_MS) {
    copia = await scaricaTutto(utente, gruppo, prima, ora)
    cambiata = true
  } else {
    try {
      cambiata = await scaricaNovita(prima)
    } catch (e) {
      if (!mancaSulServer(e)) throw e
      serverConNovita = false
      copia = await scaricaTutto(utente, gruppo, prima, ora)
      cambiata = true
    }
  }
  const c = copia!
  if (await aggiornaProfili(c, ora)) cambiata = true
  const percorsi = [...new Set(Object.values(c.profili).map((p) => p.avatarPath).filter((p): p is string => !!p))]
  urlAvatar = await linkAvatar(percorsi).catch(() => urlAvatar)
  // Si salva quando cambia qualcosa (e almeno una volta al giorno, per l'ora dell'ultimo controllo).
  if (cambiata || ora - (prima?.sincronizzata ?? 0) > 86_400_000) {
    c.sincronizzata = ora
    await scriviCopia(chiave(utente, gruppo), c)
  } else {
    c.sincronizzata = ora
  }
  ricostruisci()
  avvisa()
  return elenco
}

async function scaricaTutto(utente: string, gruppo: string, prima: Copia | null, ora: number): Promise<Copia> {
  const pagine = (colonne: string) => tutteLePagine<Record<string, unknown>>((da, a) =>
    supabase.from('catture_visibili').select(colonne).eq('gruppo_id', gruppo).order('id').range(da, a) as never)
  let righe: Record<string, unknown>[]
  try {
    righe = serverConNovita ? await pagine(COLONNE_NOVITA) : await pagine(COLONNE_CATTURA)
  } catch (e) {
    if (!mancaSulServer(e)) throw e
    serverConNovita = false
    righe = await pagine(COLONNE_CATTURA)
  }
  const catture: Record<string, RigaCattura> = {}
  for (const r of righe) { const x = rigaCattura(r); catture[x.id] = x }
  const valori = Object.values(catture)
  const cursore = serverConNovita && valori.length ? Math.max(...valori.map((x) => x.aggiornata)) : null
  return {
    v: VERSIONE,
    utente,
    gruppo,
    catture,
    profili: prima?.profili ?? {},
    cursore,
    cursoreCancellate: cursore,
    sincronizzata: ora,
    // La prima volta niente pallini: quello che c'è già è già visto.
    base: prima?.base ?? (valori.length ? Math.max(...valori.map((x) => x.arrivata)) : 0),
    viste: prima?.viste ?? [],
  }
}

/** Solo il cambiato e il cancellato dall'ultimo controllo. Restituisce true se è cambiato qualcosa. */
async function scaricaNovita(c: Copia): Promise<boolean> {
  const dal = (t: number | null) => (t == null ? null : iso(t - MARGINE_MS))
  const daCatture = dal(c.cursore)
  const daCancellate = dal(c.cursoreCancellate ?? c.cursore)
  const [righe, tolte] = await Promise.all([
    tutteLePagine<Record<string, unknown>>((da, a) => {
      let q = supabase.from('catture_visibili').select(COLONNE_NOVITA).eq('gruppo_id', c.gruppo)
      if (daCatture) q = q.gte('aggiornata', daCatture)
      return q.order('id').range(da, a) as never
    }),
    tutteLePagine<{ chiave: string; quando: string }>((da, a) => {
      let q = supabase.from('cancellate').select('chiave,quando').eq('gruppo_id', c.gruppo).eq('tabella', 'catture')
      if (daCancellate) q = q.gte('quando', daCancellate)
      return q.order('quando').range(da, a) as never
    }),
  ])
  let cambiata = false
  // Prima le cancellazioni, poi le righe: una cattura che c'è adesso nella risposta c'è davvero.
  for (const t of tolte) {
    if (c.catture[t.chiave]) { delete c.catture[t.chiave]; cambiata = true }
    c.cursoreCancellate = Math.max(c.cursoreCancellate ?? 0, Date.parse(t.quando))
  }
  for (const r of righe) {
    const x = rigaCattura(r)
    const vecchia = c.catture[x.id]
    if (!vecchia || vecchia.aggiornata !== x.aggiornata) cambiata = true
    c.catture[x.id] = x
    c.cursore = Math.max(c.cursore ?? 0, x.aggiornata)
  }
  if (c.cursoreCancellate == null) c.cursoreCancellate = c.cursore
  return cambiata
}

/** Nomi e foto profilo degli autori: i nuovi subito, tutti ogni 10 minuti. */
async function aggiornaProfili(c: Copia, ora: number): Promise<boolean> {
  const ids = [...new Set(Object.values(c.catture).map((x) => x.profiloId))]
  const mancanti = ids.filter((id) => !c.profili[id])
  const daLeggere = ora - profiliLetti > PROFILI_MS ? ids : mancanti
  if (daLeggere.length === 0) return false
  const { data, error } = await supabase.from('profili').select('id,nome,avatar_path').in('id', daLeggere)
  if (error) return false
  profiliLetti = daLeggere === ids ? ora : profiliLetti
  let cambiata = false
  for (const p of data ?? []) {
    const vecchio = c.profili[p.id]
    if (vecchio?.nome !== p.nome || vecchio?.avatarPath !== (p.avatar_path ?? null)) cambiata = true
    c.profili[p.id] = { nome: p.nome, avatarPath: p.avatar_path ?? null }
  }
  return cambiata
}

// ------------------------------------------------------------------ pallino blu

/**
 * Catture viste (mostrate in Classifica › Catture o aperte): il pallino blu si spegne. Le viste in fila
 * dalla base in poi spostano la base, così l'elenco delle viste resta corto.
 */
export function segnaCattureViste(ids: string[]) {
  const c = copia
  if (!c) return
  const daSegnare = ids.filter((id) => nuove.has(id))
  if (daSegnare.length === 0) return
  segnaVisteSulServer(c.utente, daSegnare)
  const viste = new Set([...c.viste, ...daSegnare])
  const dopo = Object.values(c.catture).filter((x) => x.arrivata > c.base).sort((a, b) => a.arrivata - b.arrivata)
  let base = c.base
  for (let i = 0; i < dopo.length; i++) {
    const x = dopo[i]
    if (èNuovaPer(c, x) && !viste.has(x.id) && !vistaAltrove(c.utente, x.id)) break
    // Due catture arrivate nello stesso istante: la base si sposta solo se sono viste tutte e due.
    if (i + 1 < dopo.length && dopo[i + 1].arrivata === x.arrivata) continue
    base = x.arrivata
  }
  c.base = base
  c.viste = [...viste].filter((id) => (c.catture[id]?.arrivata ?? 0) > base)
  scriviCopia(chiave(c.utente, c.gruppo), c)
  ricostruisci()
  avvisa()
}

// ------------------------------------------------------------------ per le schermate

/** Una cattura già in memoria (per aprire il dettaglio senza scaricare niente). */
export const catturaInMemoria = (id: string | undefined): CatturaGruppo | undefined => (id ? perId.get(id) : undefined)

/** Le catture del gruppo in memoria e le nuove; si aggiorna da solo. [nel] null: nessun gruppo. */
export function useCopiaGruppo(nel: { io: string; gruppo: { id: string } } | null): { catture: CatturaGruppo[] | null; nuove: Set<string> } {
  const [, setGiro] = useState(0)
  useEffect(() => {
    const f = () => setGiro((n) => n + 1)
    ascoltatori.add(f)
    return () => { ascoltatori.delete(f) }
  }, [])
  const pronta = !!nel && copia?.utente === nel.io && copia.gruppo === nel.gruppo.id
  return { catture: pronta ? elenco : null, nuove: pronta ? nuove : new Set() }
}

/** Come useCopiaGruppo, e in più all'apertura chiede le novità al server. */
export function useCattureGruppo(nel: { io: string; gruppo: { id: string } } | null) {
  const dati = useCopiaGruppo(nel)
  const [errore, setErrore] = useState<string | null>(null)
  const ricarica = () => {
    if (!nel) return
    setErrore(null)
    sincronizzaGruppo(nel.io, nel.gruppo.id).catch((e) => setErrore(messaggio(e)))
  }
  useEffect(ricarica, [nel?.io, nel?.gruppo.id])
  return { ...dati, errore, ricarica }
}

/** Uscendo dall'account: via la copia, dalla memoria e dal telefono. */
export async function dimenticaGruppo() {
  copia = null
  inCorso = null
  urlAvatar = {}
  ricostruisci()
  avvisa()
  await svuotaCopie()
}
