import { supabase } from './supabase'

/**
 * Spot salvati. Hanno una copia sul server visibile solo a chi li ha salvati (tabella "spot"),
 * così sono gli stessi sull'app Android e su ogni telefono; qui se ne tiene una copia per
 * usarli anche senza rete.
 */
export interface Spot { id: string; nome: string; lat: number; lon: number }

interface SpotLocale extends Spot { inviato?: boolean }

const CHIAVE = 'spot'
const CHIAVE_ELIMINATI = 'spot-eliminati'

const leggi = <T,>(chiave: string, vuoto: T): T => { try { return JSON.parse(localStorage.getItem(chiave) ?? '') as T } catch { return vuoto } }
const scrivi = (chiave: string, v: unknown) => localStorage.setItem(chiave, JSON.stringify(v))
const locali = () => leggi<SpotLocale[]>(CHIAVE, [])

export function tuttiGliSpot(): Spot[] {
  return locali().map(({ id, nome, lat, lon }) => ({ id, nome, lat, lon })).sort((a, b) => a.nome.localeCompare(b.nome, 'it'))
}

export function salvaSpot(nome: string, lat: number, lon: number): Spot {
  const s: SpotLocale = { id: crypto.randomUUID(), nome: nome.trim(), lat, lon }
  scrivi(CHIAVE, [...locali(), s])
  sincronizzaSpot().catch(() => {})
  return s
}

export function rinominaSpot(id: string, nome: string) {
  scrivi(CHIAVE, locali().map((s) => (s.id === id ? { ...s, nome: nome.trim(), inviato: false } : s)))
  sincronizzaSpot().catch(() => {})
}

export function eliminaSpot(id: string) {
  const s = locali().find((x) => x.id === id)
  scrivi(CHIAVE, locali().filter((x) => x.id !== id))
  if (s?.inviato) scrivi(CHIAVE_ELIMINATI, [...leggi<string[]>(CHIAVE_ELIMINATI, []), id])
  sincronizzaSpot().catch(() => {})
}

let inCorso: Promise<void> | null = null

/**
 * Allinea gli spot con il server: cancella quelli tolti qui, manda quelli nuovi
 * (anche quelli salvati prima della copia di sicurezza) e scarica quelli salvati altrove.
 */
export function sincronizzaSpot(): Promise<void> {
  inCorso ??= (async () => {
    const { data } = await supabase.auth.getSession()
    const io = data.session?.user.id
    if (!io) return
    const eliminati = leggi<string[]>(CHIAVE_ELIMINATI, [])
    if (eliminati.length) {
      const { error } = await supabase.from('spot').delete().in('id', eliminati)
      if (error) throw error
      scrivi(CHIAVE_ELIMINATI, [])
    }
    const daMandare = locali().filter((s) => !s.inviato)
    if (daMandare.length) {
      const adesso = new Date().toISOString()
      const { error } = await supabase.from('spot').upsert(
        daMandare.map((s) => ({ id: s.id, profilo_id: io, nome: s.nome, lat: s.lat, lon: s.lon, modificato: adesso })),
      )
      if (error) throw error
    }
    const { data: server, error } = await supabase.from('spot').select('id,nome,lat,lon').eq('profilo_id', io)
    if (error) throw error
    const mandati = new Set(daMandare.map((s) => s.id))
    // Quelli salvati qui mentre si sincronizzava restano in attesa del prossimo giro.
    const nuoviQui = locali().filter((s) => !s.inviato && !mandati.has(s.id))
    scrivi(CHIAVE, [...(server as Spot[]).map((s) => ({ ...s, inviato: true })), ...nuoviQui])
  })().finally(() => { inCorso = null })
  return inCorso
}
