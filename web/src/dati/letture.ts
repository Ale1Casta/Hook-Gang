// Catture già viste, uguali su app e web app (tabella "letture", supabase/letture.sql).
//
// Ogni dispositivo ricorda da sé quali catture ha visto e aperto (copiaGruppo.ts per il pallino blu,
// social.ts per il rosso); qui si aggiunge quello che si è fatto sugli altri: una riga per cattura vista,
// con l'ultima volta che la si è aperta (ora del server). Così aprire una cattura sul telefono spegne il
// pallino anche qui, e viceversa. Al server si chiedono solo le righe cambiate dall'ultimo controllo.
// Senza letture.sql sul server non succede niente: ogni dispositivo ricorda per conto suo, come prima.

import { MARGINE_MS, mancaSulServer, tutteLePagine } from './copiaGruppo'
import { supabase } from './supabase'

interface Letture {
  v: number
  utente: string
  /** La "aggiornata" più recente letta dal server (ms). */
  cursore: number | null
  /** cattura → ultima apertura (ora del server, ms); 0 se è stata solo vista. */
  aperte: Record<string, number>
}

const VERSIONE = 1
const PREFISSO = 'hookgang-letture:'
let stato: Letture | null = null
/** false se il server non ha ancora letture.sql. */
let serverConLetture = true
/** Aperture già mandate: fino a quale commento o reazione degli altri (ora del server) coprono. */
const mandate = new Map<string, number>()

function letture(utente: string): Letture {
  if (stato?.utente === utente) return stato
  try {
    const s = JSON.parse(localStorage.getItem(PREFISSO + utente) ?? '') as Letture
    if (s.v === VERSIONE && s.utente === utente && s.aperte) return (stato = s)
  } catch { /* prima volta */ }
  return (stato = { v: VERSIONE, utente, cursore: null, aperte: {} })
}

/** Vista su qualsiasi dispositivo: niente pallino blu. */
export const vistaAltrove = (utente: string, id: string) => id in letture(utente).aperte

/** L'ultima volta che è stata aperta, su qualsiasi dispositivo (ora del server); 0 se mai. */
export const apertaAltrove = (utente: string, id: string) => letture(utente).aperte[id] ?? 0

/** Chiede al server le righe cambiate dall'ultimo controllo; true se è cambiato qualcosa. */
export async function aggiornaLetture(utente: string): Promise<boolean> {
  if (!serverConLetture) return false
  const s = letture(utente)
  const dal = s.cursore == null ? null : new Date(s.cursore - MARGINE_MS).toISOString()
  let righe: { cattura_id: string; aperta: string | null; aggiornata: string }[]
  try {
    righe = await tutteLePagine((da, a) => {
      let q = supabase.from('letture').select('cattura_id,aperta,aggiornata').eq('profilo_id', utente)
      if (dal) q = q.gte('aggiornata', dal)
      return q.order('aggiornata').order('cattura_id').range(da, a) as never
    })
  } catch (e) {
    if (mancaSulServer(e)) serverConLetture = false
    return false
  }
  // Usciti dall'account nel frattempo: queste righe non servono più.
  if (stato !== s || righe.length === 0) return false
  let cambiate = false
  for (const r of righe) {
    const aperta = Math.max(s.aperte[r.cattura_id] ?? 0, r.aperta ? Date.parse(r.aperta) : 0)
    if (s.aperte[r.cattura_id] !== aperta) { s.aperte[r.cattura_id] = aperta; cambiate = true }
    s.cursore = Math.max(s.cursore ?? 0, Date.parse(r.aggiornata))
  }
  localStorage.setItem(PREFISSO + utente, JSON.stringify(s))
  return cambiate
}

/** Catture nuove viste qui (mostrate in Classifica › Catture o aperte): lo sanno anche gli altri dispositivi. */
export function segnaVisteSulServer(utente: string, ids: string[]) {
  const daMandare = ids.filter((id) => !vistaAltrove(utente, id))
  if (!serverConLetture || daMandare.length === 0) return
  supabase.from('letture')
    .upsert(daMandare.map((id) => ({ profilo_id: utente, cattura_id: id })), { onConflict: 'profilo_id,cattura_id', ignoreDuplicates: true })
    .then(({ error }) => { if (error && mancaSulServer(error)) serverConLetture = false })
}

/**
 * Aperta una cattura qui: si dice al server fin dove si è letto, ma solo se ci sono commenti o reazioni
 * degli altri ([ultimo]: il più recente, ora del server) dopo l'ultima apertura che conosce.
 * L'ora la mette il server.
 */
export function segnaApertaSulServer(utente: string, id: string, ultimo: number) {
  if (!serverConLetture || ultimo <= Math.max(apertaAltrove(utente, id), mandate.get(id) ?? 0)) return
  mandate.set(id, ultimo)
  supabase.from('letture')
    .upsert({ profilo_id: utente, cattura_id: id, aperta: new Date().toISOString() }, { onConflict: 'profilo_id,cattura_id' })
    .then(({ error }) => {
      if (!error) return
      mandate.delete(id)
      if (mancaSulServer(error)) serverConLetture = false
    })
}

/** Uscendo dall'account: via da memoria e dal browser. */
export function dimenticaLetture() {
  stato = null
  mandate.clear()
  Object.keys(localStorage).filter((k) => k.startsWith(PREFISSO)).forEach((k) => localStorage.removeItem(k))
}
