// Reazioni e commenti alle catture del gruppo (tabelle "reazioni" e "commenti", supabase/commenti.sql),
// e il pallino delle novità (commenti degli altri, reazioni degli altri alle proprie catture):
// quali si sono già viste lo ricorda il telefono. Finché l'app è aperta si ricontrolla ogni 30 secondi.

import { useEffect, useState } from 'preact/hooks'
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

/**
 * Tutte le reazioni e i commenti che l'utente può vedere (il server filtra da solo per gruppo).
 * "catture(profilo_id)" arriva solo per le proprie catture: le altre il server non le fa leggere direttamente.
 */
export async function leggiInterazioni(): Promise<Interazioni> {
  const [r, c] = await Promise.all([
    supabase.from('reazioni').select('cattura_id,profilo_id,emoji,creata,catture(profilo_id)'),
    supabase.from('commenti').select('cattura_id,profilo_id,creato,catture(profilo_id)').order('creato'),
  ])
  if (r.error) throw r.error
  if (c.error) throw c.error
  const esito = nessunaInterazione()
  for (const x of r.data ?? []) {
    const m = esito.reazioni.get(x.cattura_id) ?? new Map<string, string>()
    m.set(x.profilo_id, x.emoji)
    esito.reazioni.set(x.cattura_id, m)
    const q = esito.quandoReazioni.get(x.cattura_id) ?? []
    q.push({ profiloId: x.profilo_id, creata: Date.parse(x.creata) })
    esito.quandoReazioni.set(x.cattura_id, q)
    if (x.catture) esito.mie.add(x.cattura_id)
  }
  for (const x of c.data ?? []) {
    const l = esito.commenti.get(x.cattura_id) ?? []
    l.push({ profiloId: x.profilo_id, creato: Date.parse(x.creato) })
    esito.commenti.set(x.cattura_id, l)
    if (x.catture) esito.mie.add(x.cattura_id)
  }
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
 * Le catture con novità dall'ultima volta che le si è aperte: commenti degli altri (su qualsiasi
 * cattura) e reazioni degli altri (solo sulle proprie catture).
 */
export function conNovita(i: Interazioni, io: string): Set<string> {
  const v = leggiVisti()
  const nuove = new Set<string>()
  const visto = (id: string) => Math.max(v.base, v.visti[id] ?? 0)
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
  return Math.max(v.base, v.visti[catturaId] ?? 0)
}

/** Le reazioni di una cattura: chi → emoji. */
export async function reazioniDi(catturaId: string): Promise<Map<string, string>> {
  const { data, error } = await supabase.from('reazioni').select('profilo_id,emoji').eq('cattura_id', catturaId)
  if (error) throw error
  return new Map((data ?? []).map((x) => [x.profilo_id, x.emoji]))
}

/** Aperta la cattura: le sue novità non sono più nuove. */
export function segnaVisti(catturaId: string) {
  const v = leggiVisti()
  v.visti[catturaId] = Date.now()
  localStorage.setItem(CHIAVE, JSON.stringify(v))
  avvisa()
}

// Reazioni e commenti per tutta l'app: chi li mostra si iscrive qui e viene avvisato quando
// arrivano dal server o quando una cattura viene aperta (il pallino si spegne).
let ultime: Interazioni | null = null
const ascoltatori = new Set<() => void>()
const avvisa = () => ascoltatori.forEach((f) => f())

/** Rilegge reazioni e commenti dal server. Senza commenti.sql eseguito restano null. */
export async function aggiornaInterazioni() {
  try {
    ultime = await leggiInterazioni()
    avvisa()
  } catch { /* niente rete o tabelle mancanti: si riprova al prossimo giro */ }
}

export const CONTROLLO_MS = 30_000

/** Ricontrolla subito e poi ogni 30 secondi finché l'app è aperta e in primo piano. */
export function controllaInterazioni(): () => void {
  aggiornaInterazioni()
  const giro = setInterval(() => { if (document.visibilityState === 'visible') aggiornaInterazioni() }, CONTROLLO_MS)
  const visibile = () => { if (document.visibilityState === 'visible') aggiornaInterazioni() }
  document.addEventListener('visibilitychange', visibile)
  return () => { clearInterval(giro); document.removeEventListener('visibilitychange', visibile) }
}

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
