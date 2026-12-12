import { supabase } from './supabase'

export interface Gruppo { id: string; nome: string; codice_invito: string }

export type StatoGruppo =
  | { tipo: 'caricamento' }
  | { tipo: 'ospite' }
  | { tipo: 'senzaNome'; email?: string }
  | { tipo: 'senzaGruppo'; nome: string }
  | { tipo: 'nelGruppo'; io: string; nome: string; gruppo: Gruppo; avatarPath?: string; urlAvatar?: string }
  | { tipo: 'errore'; messaggio: string }

export type Periodo = 'mese' | 'anno' | 'sempre'

export interface Posto {
  profilo_id: string
  nome: string
  totale: number
  uscite: number
  ultima_cattura: string | null
  avatar_path: string | null
  urlAvatar?: string
}

/**
 * Una cattura dalla vista "catture_visibili": le proprie complete, quelle degli altri
 * solo con quello che l'autore ha scelto di condividere.
 */
export interface CatturaGruppo {
  id: string
  profiloId: string
  nome: string
  specieId: string | null
  specieLibera: string | null
  numero: number
  rilasciati: number
  lunghezzaCm: number | null
  /** Peso in kg (di tutti i pesci della cattura), se scritto. */
  pesoKg: number | null
  dataOra: number
  /** Quando è stata registrata (per le frecce della classifica). */
  creata: number
  /** Quando è arrivata al server la prima volta (pallino delle catture nuove); senza novita.sql = creata. */
  arrivata: number
  /** Ultima modifica sul server (novita.sql): cambia anche il link della foto, se la foto è stata sostituita. */
  aggiornata: number
  lat: number | null
  lon: number | null
  tecnica: string | null
  esca: string | null
  meteo: Record<string, unknown> | null
  urlAvatar?: string
  /** Percorso della foto sul server (per le proprie anche se non condivisa); il link si chiede con linkFotoCattura. */
  fotoPath: string | null
  fotoCondivisa: boolean
  posizioneCondivisa: boolean
  /** Solo nelle proprie. */
  luogo: string | null
  note: string | null
}

/** Foto e posizione condivise: le altre contano nelle statistiche ma non si mostrano nel calendario. */
export const condivisa = (c: CatturaGruppo) => (c.fotoCondivisa && !!c.fotoPath) || (c.posizioneCondivisa && c.lat != null)

/** Legge profilo e gruppo dell'utente. */
export async function leggiStato(): Promise<StatoGruppo> {
  const { data: s } = await supabase.auth.getSession()
  const utente = s.session?.user
  if (!utente) return { tipo: 'ospite' }
  const profilo = await supabase.from('profili').select('nome,avatar_path').eq('id', utente.id).maybeSingle()
  if (profilo.error) throw profilo.error
  if (!profilo.data) return { tipo: 'senzaNome', email: utente.email }
  const membro = await supabase
    .from('membri_gruppo')
    .select('ruolo,entrato,gruppi(id,nome,codice_invito)')
    .eq('profilo_id', utente.id)
    .order('entrato', { ascending: false })
    .limit(1)
    .maybeSingle()
  if (membro.error) throw membro.error
  const gruppo = membro.data?.gruppi as unknown as Gruppo | null
  if (!gruppo) return { tipo: 'senzaGruppo', nome: profilo.data.nome }
  const avatarPath = profilo.data.avatar_path ?? undefined
  const urlAvatar = avatarPath ? (await linkAvatar([avatarPath]))[avatarPath] : undefined
  return { tipo: 'nelGruppo', io: utente.id, nome: profilo.data.nome, gruppo, avatarPath, urlAvatar }
}

export async function inviaCodice(email: string) {
  const { error } = await supabase.auth.signInWithOtp({ email: email.trim(), options: { shouldCreateUser: true } })
  if (error) throw error
}

export async function verificaCodice(email: string, codice: string) {
  const { error } = await supabase.auth.verifyOtp({ email: email.trim(), token: codice.replace(/\D/g, ''), type: 'email' })
  if (error) throw error
}

export async function esci() {
  await supabase.auth.signOut()
}

export async function salvaNome(nome: string) {
  const { data } = await supabase.auth.getUser()
  if (!data.user) throw new Error("Serve rifare l'accesso")
  const { error } = await supabase.from('profili').upsert({ id: data.user.id, nome: nome.trim().slice(0, 40) })
  if (error) throw error
}

export async function creaGruppo(nome: string) {
  const { error } = await supabase.rpc('crea_gruppo', { nome: nome.trim() })
  if (error) throw error
}

export async function entraNelGruppo(codice: string) {
  const { error } = await supabase.rpc('entra_nel_gruppo', { codice: codice.trim() })
  if (error) throw error
}

export async function classifica(gruppo: string, periodo: Periodo): Promise<Posto[]> {
  const { data, error } = await supabase
    .from('classifica_gruppo')
    .select('profilo_id,nome,totale,uscite,ultima_cattura,avatar_path')
    .eq('gruppo_id', gruppo)
    .eq('periodo', periodo)
    .order('totale', { ascending: false })
    .order('ultima_cattura', { ascending: false, nullsFirst: false })
    .order('nome')
  if (error) throw error
  const posti = (data ?? []) as Posto[]
  const link = await linkAvatar(posti.map((p) => p.avatar_path).filter((p): p is string => !!p))
  return posti.map((p) => ({ ...p, urlAvatar: p.avatar_path ? link[p.avatar_path] : undefined }))
}

/** Posizione in classifica, con gli ex aequo allo stesso posto. */
export const posizione = (posti: Posto[], p: Posto) => 1 + posti.filter((x) => x.totale > p.totale).length

/** Le colonne di una cattura nella vista catture_visibili (senza novita.sql mancano arrivata e aggiornata). */
export const COLONNE_CATTURA = 'id,profilo_id,specie_id,specie_libera,numero,rilasciati,lunghezza_cm,peso_kg,data_ora,creata,foto_path,foto_condivisa,lat,lon,posizione_condivisa,tecnica,esca,meteo,luogo,note'
export const COLONNE_NOVITA = `${COLONNE_CATTURA},arrivata,aggiornata`

/** Una riga della vista catture_visibili, senza nome e foto profilo dell'autore (li aggiunge chi la mostra). */
export type RigaCattura = Omit<CatturaGruppo, 'nome' | 'urlAvatar'>

// eslint-disable-next-line @typescript-eslint/no-explicit-any
export function rigaCattura(r: Record<string, any>): RigaCattura {
  const creata = r.creata ? Date.parse(r.creata) : Date.parse(r.data_ora)
  return {
    id: r.id,
    profiloId: r.profilo_id,
    specieId: r.specie_id,
    specieLibera: r.specie_libera,
    numero: r.numero,
    rilasciati: r.rilasciati,
    lunghezzaCm: r.lunghezza_cm,
    pesoKg: r.peso_kg ?? null,
    dataOra: Date.parse(r.data_ora),
    creata,
    arrivata: r.arrivata ? Date.parse(r.arrivata) : creata,
    aggiornata: r.aggiornata ? Date.parse(r.aggiornata) : 0,
    lat: r.lat,
    lon: r.lon,
    tecnica: r.tecnica,
    esca: r.esca,
    meteo: r.meteo,
    fotoPath: r.foto_path,
    fotoCondivisa: !!r.foto_condivisa,
    posizioneCondivisa: !!r.posizione_condivisa,
    luogo: r.luogo ?? null,
    note: r.note ?? null,
  }
}

/** Link temporanei (un'ora) alle foto di un archivio privato. */
async function linkFoto(bucket: string, percorsi: string[]): Promise<Record<string, string>> {
  if (percorsi.length === 0) return {}
  const { data, error } = await supabase.storage.from(bucket).createSignedUrls(percorsi, 3600)
  if (error || !data) return {}
  return Object.fromEntries(data.flatMap((d) => (d.path && d.signedUrl ? [[d.path, d.signedUrl] as [string, string]] : [])))
}

/**
 * Link alle foto delle catture: si chiedono solo per le foto che si mostrano davvero, tutte insieme
 * (una richiesta per giro), e si tengono 50 minuti (valgono un'ora). Se la cattura cambia (foto
 * sostituita, stesso percorso) cambia "aggiornata" e il link si richiede.
 */
export type FotoDi = Pick<CatturaGruppo, 'fotoPath' | 'aggiornata'>
const cacheFoto = new Map<string, { url: string; scade: number }>()
const fotoInAttesa = new Map<string, { percorso: string; risposte: ((u: string | undefined) => void)[] }>()
let giroFoto: ReturnType<typeof setTimeout> | null = null
const chiaveFoto = (c: FotoDi) => `${c.fotoPath}#${c.aggiornata}`

/** Il link già pronto, se c'è (per mostrare la foto subito, senza sfarfallio). */
export function linkInMemoria(c: FotoDi): string | undefined {
  if (!c.fotoPath) return undefined
  const m = cacheFoto.get(chiaveFoto(c))
  return m && m.scade > Date.now() ? m.url : undefined
}

export function linkFotoCattura(c: FotoDi): Promise<string | undefined> {
  if (!c.fotoPath) return Promise.resolve(undefined)
  const pronto = linkInMemoria(c)
  if (pronto) return Promise.resolve(pronto)
  const k = chiaveFoto(c)
  return new Promise((ok) => {
    const attesa = fotoInAttesa.get(k) ?? { percorso: c.fotoPath!, risposte: [] }
    attesa.risposte.push(ok)
    fotoInAttesa.set(k, attesa)
    giroFoto ??= setTimeout(firmaFotoInAttesa, 0)
  })
}

async function firmaFotoInAttesa() {
  giroFoto = null
  const richieste = [...fotoInAttesa.entries()]
  fotoInAttesa.clear()
  const link = await linkFoto('foto', [...new Set(richieste.map(([, a]) => a.percorso))])
  const scade = Date.now() + 50 * 60_000
  for (const [k, a] of richieste) {
    const url = link[a.percorso]
    if (url) cacheFoto.set(k, { url, scade })
    a.risposte.forEach((f) => f(url))
  }
}

/** Le foto profilo cambiano nome a ogni modifica: il link si tiene in memoria per 50 minuti. */
const cacheAvatar = new Map<string, { url: string; scade: number }>()
export async function linkAvatar(percorsi: string[]): Promise<Record<string, string>> {
  const ora = Date.now()
  const mancanti = percorsi.filter((p) => (cacheAvatar.get(p)?.scade ?? 0) < ora)
  if (mancanti.length) {
    const nuovi = await linkFoto('avatar', mancanti)
    for (const [p, url] of Object.entries(nuovi)) cacheAvatar.set(p, { url, scade: ora + 50 * 60_000 })
  }
  return Object.fromEntries(percorsi.flatMap((p) => (cacheAvatar.has(p) ? [[p, cacheAvatar.get(p)!.url]] : [])))
}

/** Carica la nuova foto profilo e toglie quella vecchia (nome nuovo a ogni cambio, come su Android). */
export async function cambiaAvatar(jpeg: Blob, vecchio?: string) {
  const { data } = await supabase.auth.getSession()
  const id = data.session?.user.id
  if (!id) throw new Error("Serve rifare l'accesso")
  const percorso = `${id}/${Date.now()}.jpg`
  const su = await supabase.storage.from('avatar').upload(percorso, jpeg, { upsert: true, contentType: 'image/jpeg' })
  if (su.error) throw su.error
  const { error } = await supabase.from('profili').update({ avatar_path: percorso }).eq('id', id)
  if (error) throw error
  if (vecchio && vecchio !== percorso) await supabase.storage.from('avatar').remove([vecchio])
}
