// Reazioni e commenti alle catture del gruppo (tabelle "reazioni" e "commenti", supabase/commenti.sql),
// e il pallino delle novità (commenti degli altri, reazioni degli altri alle proprie catture):
// quali si sono già viste lo ricorda il telefono, e il server per gli altri dispositivi (letture.ts).
// Finché l'app è aperta si ricontrolla ogni 30 secondi.
//
// Come per le catture (copiaGruppo.ts) il telefono ne tiene una copia e al server chiede solo quelle
// nuove e quelle cancellate dall'ultimo controllo (supabase/novita.sql).

import { useEffect, useState } from 'preact/hooks'
import { leggiCopia, scriviCopia } from './archivio'
import { MARGINE_MS, TROPPO_VECCHIA_MS, mancaSulServer, ricalcolaNuove, tutteLePagine } from './copiaGruppo'
import { aggiornaLetture, apertaAltrove, dimenticaLetture, segnaApertaSulServer } from './letture'
import { supabase } from './supabase'

export const REAZIONI = ['🔥', '👏', '😍', '😂', '😮', '🎣'] as const

export interface Commento {
  id: string
  catturaId: string
  profiloId: string
  nome: string
  avatarPath: string | null
  testo: string
  creato: number
}

/**
 * Per ogni cattura: le reazioni (chi → emoji, e quando) e i commenti (solo chi e quando, il testo si
 * legge aprendola). [mie] sono le proprie catture tra queste.
 */
export interface Interazioni {
  reazioni: Map<string, Map<string, string>>
  quandoReazioni: Map<string, { profiloId: string; creata: number }[]>
  commenti: Map<string, { profiloId: string; creato: number }[]>
  mie: Set<string>
}

export const nessunaInterazione = (): Interazioni => ({ reazioni: new Map(), quandoReazioni: new Map(), commenti: new Map(), mie: new Set() })

interface CopiaInterazioni {
  v: number
  utente: string
  gruppo: string
  /** cattura → persona → [emoji, quando] */
  reazioni: Record<string, Record<string, [string, number]>>
  /** cattura → id del commento → [persona, quando] */
  commenti: Record<string, Record<string, [string, number]>>
  mie: string[]
  /** Le ore (del server) più recenti viste per reazioni, commenti e cancellazioni. */
  cursori: { r: number | null; c: number | null; x: number | null }
  sincronizzata: number
}

const VERSIONE = 1
let copia: CopiaInterazioni | null = null
/** false se il server non ha ancora novita.sql: si rilegge tutto ogni volta, come prima. */
let serverConNovita = true
const chiaveCopia = (utente: string, gruppo: string) => `interazioni:${utente}:${gruppo}`

type RigaReazione = { cattura_id: string; profilo_id: string; emoji: string; creata: string; catture: unknown }
type RigaCommento = { id: string; cattura_id: string; profilo_id: string; creato: string; catture: unknown }
type RigaCancellata = { tabella: string; chiave: string; cattura_id: string; quando: string }

/**
 * Allinea la copia di reazioni e commenti visibili (il server filtra da solo per gruppo).
 * "catture(profilo_id)" arriva solo per le proprie catture: le altre il server non le fa leggere direttamente.
 */
async function allineaInterazioni(utente: string, gruppo: string): Promise<CopiaInterazioni> {
  if (copia?.utente !== utente || copia.gruppo !== gruppo) {
    const salvata = await leggiCopia<CopiaInterazioni>(chiaveCopia(utente, gruppo))
    copia = salvata?.v === VERSIONE ? salvata : null
    if (copia) { ultime = interazioniDa(copia); avvisa() }
  }
  const ora = Date.now()
  let c = copia
  const tutto = !c || !serverConNovita || ora - c.sincronizzata > TROPPO_VECCHIA_MS
  if (!c || tutto) {
    c = { v: VERSIONE, utente, gruppo, reazioni: {}, commenti: {}, mie: [], cursori: { r: null, c: null, x: null }, sincronizzata: ora }
  }
  const dal = (t: number | null) => (t == null ? null : new Date(t - MARGINE_MS).toISOString())
  const [r, k, x] = await Promise.all([
    tutteLePagine<RigaReazione>((da, a) => {
      let q = supabase.from('reazioni').select('cattura_id,profilo_id,emoji,creata,catture(profilo_id)')
      if (!tutto && c.cursori.r != null) q = q.gte('creata', dal(c.cursori.r)!)
      return q.order('cattura_id').order('profilo_id').range(da, a) as never
    }),
    tutteLePagine<RigaCommento>((da, a) => {
      let q = supabase.from('commenti').select('id,cattura_id,profilo_id,creato,catture(profilo_id)')
      if (!tutto && c.cursori.c != null) q = q.gte('creato', dal(c.cursori.c)!)
      return q.order('id').range(da, a) as never
    }),
    // Cancellazioni: servono solo se non si è appena riletto tutto.
    tutto && !serverConNovita ? Promise.resolve([] as RigaCancellata[]) : tutteLePagine<RigaCancellata>((da, a) => {
      let q = supabase.from('cancellate').select('tabella,chiave,cattura_id,quando').eq('gruppo_id', gruppo)
      if (c.cursori.x != null) q = q.gte('quando', dal(c.cursori.x)!)
      return q.order('quando').range(da, a) as never
    }).catch((e) => {
      if (!mancaSulServer(e)) throw e
      serverConNovita = false
      return [] as RigaCancellata[]
    }),
  ])
  const mie = new Set(c.mie)
  for (const t of x) {
    if (t.tabella === 'catture') {
      delete c.reazioni[t.cattura_id]
      delete c.commenti[t.cattura_id]
      mie.delete(t.cattura_id)
    } else if (t.tabella === 'commenti') {
      delete c.commenti[t.cattura_id]?.[t.chiave]
    } else if (t.tabella === 'reazioni') {
      delete c.reazioni[t.cattura_id]?.[t.chiave.split('/')[1]]
    }
    c.cursori.x = Math.max(c.cursori.x ?? 0, Date.parse(t.quando))
  }
  for (const y of r) {
    const quando = Date.parse(y.creata)
    ;(c.reazioni[y.cattura_id] ??= {})[y.profilo_id] = [y.emoji, quando]
    if (y.catture) mie.add(y.cattura_id)
    c.cursori.r = Math.max(c.cursori.r ?? 0, quando)
  }
  for (const y of k) {
    const quando = Date.parse(y.creato)
    ;(c.commenti[y.cattura_id] ??= {})[y.id] = [y.profilo_id, quando]
    if (y.catture) mie.add(y.cattura_id)
    c.cursori.c = Math.max(c.cursori.c ?? 0, quando)
  }
  // Dopo una lettura completa le cancellazioni si cercano da lì in avanti.
  if (c.cursori.x == null) c.cursori.x = Math.max(c.cursori.r ?? 0, c.cursori.c ?? 0) || null
  c.mie = [...mie]
  const cambiata = tutto || r.length > 0 || k.length > 0 || x.length > 0
  const daSalvare = cambiata || ora - c.sincronizzata > 86_400_000
  c.sincronizzata = ora
  copia = c
  if (daSalvare) await scriviCopia(chiaveCopia(utente, gruppo), c)
  return c
}

function interazioniDa(c: CopiaInterazioni): Interazioni {
  const esito = nessunaInterazione()
  for (const [cattura, persone] of Object.entries(c.reazioni)) {
    const l = Object.entries(persone)
    if (l.length === 0) continue
    esito.reazioni.set(cattura, new Map(l.map(([p, [e]]) => [p, e])))
    esito.quandoReazioni.set(cattura, l.map(([p, [, t]]) => ({ profiloId: p, creata: t })))
  }
  for (const [cattura, commenti] of Object.entries(c.commenti)) {
    const l = Object.values(commenti).map(([p, t]) => ({ profiloId: p, creato: t })).sort((a, b) => a.creato - b.creato)
    if (l.length) esito.commenti.set(cattura, l)
  }
  c.mie.forEach((id) => esito.mie.add(id))
  return esito
}

/** Le reazioni di una cattura raggruppate: [emoji, quante], dalla più usata. */
export function riassuntoReazioni(r: Map<string, string> | undefined): [string, number][] {
  if (!r) return []
  const conti = new Map<string, number>()
  r.forEach((e) => conti.set(e, (conti.get(e) ?? 0) + 1))
  return REAZIONI.filter((e) => conti.has(e)).map((e) => [e, conti.get(e)!] as [string, number]).sort((a, b) => b[1] - a[1])
}

export async function commentiDi(catturaId: string): Promise<Commento[]> {
  const { data, error } = await supabase.from('commenti').select('id,cattura_id,profilo_id,testo,creato')
    .eq('cattura_id', catturaId).order('creato')
  if (error) throw error
  const ids = [...new Set((data ?? []).map((x) => x.profilo_id))]
  const profili = new Map<string, { nome: string; avatar_path: string | null }>()
  if (ids.length) {
    const p = await supabase.from('profili').select('id,nome,avatar_path').in('id', ids)
    if (p.error) throw p.error
    p.data.forEach((x) => profili.set(x.id, x))
  }
  return (data ?? []).map((x) => ({
    id: x.id, catturaId: x.cattura_id, profiloId: x.profilo_id, testo: x.testo, creato: Date.parse(x.creato),
    nome: profili.get(x.profilo_id)?.nome ?? '?', avatarPath: profili.get(x.profilo_id)?.avatar_path ?? null,
  }))
}

export async function scriviCommento(catturaId: string, testo: string) {
  const { error } = await supabase.from('commenti').insert({ cattura_id: catturaId, testo: testo.trim().slice(0, 500) })
  if (error) throw error
}

export async function eliminaCommento(id: string) {
  const { error } = await supabase.from('commenti').delete().eq('id', id)
  if (error) throw error
}

/** Mette la reazione (una a testa: sostituisce quella di prima) o la toglie con null. */
export async function reagisci(catturaId: string, io: string, emoji: string | null) {
  const { error } = emoji
    ? await supabase.from('reazioni').upsert({ cattura_id: catturaId, profilo_id: io, emoji }, { onConflict: 'cattura_id,profilo_id' })
    : await supabase.from('reazioni').delete().eq('cattura_id', catturaId).eq('profilo_id', io)
  if (error) throw error
}

// ------------------------------------------------------------------ novità

const CHIAVE = 'hookgang-commenti-visti'
interface Visti { base: number; visti: Record<string, number> }

function leggiVisti(): Visti {
  try {
    const v = JSON.parse(localStorage.getItem(CHIAVE) ?? '') as Visti
    if (typeof v.base === 'number' && v.visti) return v
  } catch { /* primo avvio */ }
  // Al primo avvio i commenti già scritti non contano come nuovi.
  const v = { base: Date.now(), visti: {} }
  localStorage.setItem(CHIAVE, JSON.stringify(v))
  return v
}

/**
 * Le catture con novità dall'ultima volta che le si è aperte (qui o su un altro dispositivo): commenti
 * degli altri (su qualsiasi cattura) e reazioni degli altri (solo sulle proprie catture).
 */
export function conNovita(i: Interazioni, io: string): Set<string> {
  const v = leggiVisti()
  const nuove = new Set<string>()
  const visto = (id: string) => Math.max(v.base, v.visti[id] ?? 0, apertaAltrove(io, id))
  i.commenti.forEach((l, id) => {
    if (l.some((c) => c.profiloId !== io && c.creato > visto(id))) nuove.add(id)
  })
  i.quandoReazioni.forEach((l, id) => {
    if (i.mie.has(id) && l.some((r) => r.profiloId !== io && r.creata > visto(id))) nuove.add(id)
  })
  return nuove
}

/** Da quando i commenti di questa cattura contano come nuovi. */
export function vistoIl(catturaId: string): number {
  const v = leggiVisti()
  return Math.max(v.base, v.visti[catturaId] ?? 0, attivo ? apertaAltrove(attivo.utente, catturaId) : 0)
}

/** Le reazioni di una cattura: chi → emoji. */
export async function reazioniDi(catturaId: string): Promise<Map<string, string>> {
  const { data, error } = await supabase.from('reazioni').select('profilo_id,emoji').eq('cattura_id', catturaId)
  if (error) throw error
  return new Map((data ?? []).map((x) => [x.profilo_id, x.emoji]))
}

/**
 * Aperta la cattura: le sue novità non sono più nuove, anche sugli altri dispositivi.
 * [letti]: i commenti appena letti dal server, che le interazioni in memoria potrebbero non avere ancora.
 */
export function segnaVisti(catturaId: string, letti: { profiloId: string; creato: number }[] = []) {
  const v = leggiVisti()
  v.visti[catturaId] = Date.now()
  localStorage.setItem(CHIAVE, JSON.stringify(v))
  if (attivo) {
    const io = attivo.utente
    const tempi = [
      ...letti, ...(ultime?.commenti.get(catturaId) ?? []),
    ].filter((c) => c.profiloId !== io).map((c) => c.creato)
    ;(ultime?.quandoReazioni.get(catturaId) ?? []).forEach((r) => { if (r.profiloId !== io) tempi.push(r.creata) })
    segnaApertaSulServer(io, catturaId, Math.max(0, ...tempi))
  }
  avvisa()
}

// Reazioni e commenti per tutta l'app: chi li mostra si iscrive qui e viene avvisato quando
// arrivano dal server o quando una cattura viene aperta (il pallino si spegne).
let ultime: Interazioni | null = null
const ascoltatori = new Set<() => void>()
const avvisa = () => ascoltatori.forEach((f) => f())

/** Utente e gruppo di cui si seguono le novità (li imposta controllaNovita). */
let attivo: { utente: string; gruppo: string } | null = null
export const seguiInterazioni = (utente: string, gruppo: string) => { attivo = { utente, gruppo } }

/**
 * Chiede al server le reazioni e i commenti nuovi, e le catture viste sugli altri dispositivi. Un giro
 * alla volta: se ce n'è già uno si aspetta che finisca e se ne fa un altro (per esempio subito dopo
 * aver messo una reazione).
 */
let inCorso: Promise<void> | null = null
export function aggiornaInterazioni(): Promise<void> {
  if (!attivo) return Promise.resolve()
  if (inCorso) return inCorso.then(aggiornaInterazioni)
  const { utente, gruppo } = attivo
  const letture = aggiornaLetture(utente).then((cambiate) => {
    if (!cambiate) return
    ricalcolaNuove()
    avvisa()
  })
  inCorso = Promise.all([
    allineaInterazioni(utente, gruppo)
      .then((c) => { ultime = interazioniDa(c); avvisa() })
      // Niente rete o commenti.sql non eseguito: si riprova al prossimo giro.
      .catch(() => {}),
    letture,
  ])
    .then(() => {})
    .finally(() => { inCorso = null })
  return inCorso
}

/** Uscendo dall'account. */
export function dimenticaInterazioni() {
  attivo = null
  copia = null
  ultime = null
  dimenticaLetture()
  avvisa()
}

export const CONTROLLO_MS = 30_000

/** Le ultime reazioni e commenti letti, e le catture con novità; si aggiorna da solo. */
export function useInterazioni(io: string | null): { social: Interazioni | null; novita: Set<string> } {
  const [, setGiro] = useState(0)
  useEffect(() => {
    const f = () => setGiro((n) => n + 1)
    ascoltatori.add(f)
    return () => { ascoltatori.delete(f) }
  }, [])
  return { social: ultime, novita: ultime && io ? conNovita(ultime, io) : new Set() }
}
