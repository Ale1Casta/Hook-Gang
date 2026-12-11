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
  urlFoto?: string
  lat: number | null
  lon: number | null
  tecnica: string | null
  esca: string | null
  meteo: Record<string, unknown> | null
  urlAvatar?: string
  /** Percorso della foto sul server (per le proprie anche se non condivisa). */
  fotoPath: string | null
  fotoCondivisa: boolean
  posizioneCondivisa: boolean
  /** Solo nelle proprie. */
  luogo: string | null
  note: string | null
}

/** Foto e posizione condivise: le altre contano nelle statistiche ma non si mostrano nel calendario. */
export const condivisa = (c: CatturaGruppo) => (c.fotoCondivisa && !!c.urlFoto) || (c.posizioneCondivisa && c.lat != null)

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

export const bacheca = (gruppo: string, quante = 30) =>
  leggiCatture((q) => q.eq('gruppo_id', gruppo).gt('numero', 0).order('data_ora', { ascending: false }).limit(quante))

/** Catture di un pesce solo con peso o misura, per il record del pesce più grande. */
export const catturePesate = (gruppo: string) =>
  leggiCatture((q) => q.eq('gruppo_id', gruppo).eq('numero', 1).or('peso_kg.not.is.null,lunghezza_cm.not.is.null').order('data_ora'))

/** Tutte le catture del gruppo (anche le uscite senza pesci): classifica, numeri e riepiloghi di ogni periodo. */
export const tutteLeCatture = (gruppo: string) =>
  leggiCatture((q) => q.eq('gruppo_id', gruppo).order('data_ora', { ascending: false }))

export const catturePersona = (gruppo: string, profilo: string) =>
  leggiCatture((q) => q.eq('gruppo_id', gruppo).eq('profilo_id', profilo).order('data_ora', { ascending: false }))

export type Query = ReturnType<ReturnType<typeof supabase.from>['select']>

export async function leggiCatture(filtro: (q: Query) => Query): Promise<CatturaGruppo[]> {
  const q = supabase
    .from('catture_visibili')
    .select('id,profilo_id,specie_id,specie_libera,numero,rilasciati,lunghezza_cm,peso_kg,data_ora,creata,foto_path,foto_condivisa,lat,lon,posizione_condivisa,tecnica,esca,meteo,luogo,note')
  const { data, error } = await filtro(q as Query)
  if (error) throw error
  const righe = (data ?? []) as unknown as Array<Record<string, any>>
  const ids = [...new Set(righe.map((r) => r.profilo_id as string))]
  const profili = new Map<string, { nome: string; avatar_path: string | null }>()
  if (ids.length) {
    const p = await supabase.from('profili').select('id,nome,avatar_path').in('id', ids)
    if (p.error) throw p.error
    p.data.forEach((x) => profili.set(x.id, x))
  }
  const foto = await linkFoto('foto', righe.map((r) => r.foto_path).filter(Boolean))
  const avatar = await linkAvatar([...new Set([...profili.values()].map((p) => p.avatar_path).filter(Boolean) as string[])])
  return righe.map((r) => ({
    id: r.id,
    profiloId: r.profilo_id,
    nome: profili.get(r.profilo_id)?.nome ?? '?',
    specieId: r.specie_id,
    specieLibera: r.specie_libera,
    numero: r.numero,
    rilasciati: r.rilasciati,
    lunghezzaCm: r.lunghezza_cm,
    pesoKg: r.peso_kg ?? null,
    dataOra: Date.parse(r.data_ora),
    creata: r.creata ? Date.parse(r.creata) : Date.parse(r.data_ora),
    urlFoto: r.foto_path ? foto[r.foto_path] : undefined,
    lat: r.lat,
    lon: r.lon,
    tecnica: r.tecnica,
    esca: r.esca,
    meteo: r.meteo,
    urlAvatar: profili.get(r.profilo_id)?.avatar_path ? avatar[profili.get(r.profilo_id)!.avatar_path!] : undefined,
    fotoPath: r.foto_path,
    fotoCondivisa: !!r.foto_condivisa,
    posizioneCondivisa: !!r.posizione_condivisa,
    luogo: r.luogo ?? null,
    note: r.note ?? null,
  }))
}

/** Link temporanei (un'ora) alle foto di un archivio privato. */
async function linkFoto(bucket: string, percorsi: string[]): Promise<Record<string, string>> {
  if (percorsi.length === 0) return {}
  const { data, error } = await supabase.storage.from(bucket).createSignedUrls(percorsi, 3600)
  if (error || !data) return {}
  return Object.fromEntries(data.flatMap((d) => (d.path && d.signedUrl ? [[d.path, d.signedUrl] as [string, string]] : [])))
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
