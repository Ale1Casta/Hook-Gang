import { createClient } from '@supabase/supabase-js'
import { SUPABASE_KEY, SUPABASE_URL } from '../config'

/** Client Supabase: la sessione resta salvata nel telefono e si rinnova da sola. */
export const supabase = createClient(SUPABASE_URL, SUPABASE_KEY, {
  auth: { persistSession: true, autoRefreshToken: true, detectSessionInUrl: false },
})

/** Messaggio in italiano per un errore di Supabase, come nell'app Android. */
export function messaggio(e: unknown): string {
  const o = (e ?? {}) as { message?: string; code?: string; status?: number }
  const msg = o.message ?? ''
  const basso = msg.toLowerCase()
  const secondi = /after (\d+) seconds?/.exec(msg)?.[1]
  if (secondi) return `Aspetta ${secondi} secondi prima di chiedere un altro codice`
  if (o.code === 'otp_expired' || basso.includes('expired') || (basso.includes('invalid') && basso.includes('token'))) return 'Codice sbagliato o scaduto'
  if (o.code === 'over_email_send_rate_limit' || basso.includes('rate limit') || o.status === 429) return 'Troppe richieste: riprova tra qualche minuto'
  if (basso.includes('email') && basso.includes('invalid')) return 'Indirizzo email non valido'
  if (o.code === '42501') return "Il database non dà i permessi all'app"
  if (o.code === 'P0001' && msg) return msg
  if (basso.includes('failed to fetch') || basso.includes('network')) return 'Nessuna connessione al server'
  return msg || 'Errore del server'
}
