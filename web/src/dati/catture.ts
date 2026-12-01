import { leggiCatture, type CatturaGruppo } from './gruppo'
import { condizioniPerCattura } from './meteo'
import { supabase } from './supabase'

/**
 * Le catture registrate dalla web app. Vanno direttamente al server del gruppo, con la stessa
 * privacy dell'app Android: posizione, meteo, tecnica ed esca solo con "Condividi posizione",
 * la foto solo con "Condividi foto". Luogo e note restano solo su questo telefono.
 */
export interface Bozza {
  id?: string
  specieId: string | null
  specieLibera: string | null
  numero: number
  rilasciati: boolean
  lunghezzaCm: number | null
  dataOra: number
  tecnica: string
  esca: string
  luogo: string
  note: string
  lat: number | null
  lon: number | null
  posizioneCondivisa: boolean
  /** Foto nuova da caricare (già compressa), oppure quella che c'era. */
  foto: Blob | null
  urlFotoAttuale?: string
  fotoCondivisa: boolean
}

/** Luogo e note: solo sul telefono, per id della cattura. */
const CHIAVE_PRIVATI = 'catture-private'
type Privati = Record<string, { luogo?: string; note?: string }>
const leggiPrivati = (): Privati => { try { return JSON.parse(localStorage.getItem(CHIAVE_PRIVATI) ?? '{}') } catch { return {} } }
export const privatiDi = (id: string) => leggiPrivati()[id] ?? {}
/** Nomi dei posti usati di recente, per proporli nel modulo (gli ultimi salvati per primi). */
export const luoghiRecenti = (quanti = 6) =>
  [...new Set(Object.values(leggiPrivati()).reverse().map((v) => v.luogo).filter((l): l is string => !!l))].slice(0, quanti)
function salvaPrivati(id: string, v: { luogo?: string; note?: string } | null) {
  const tutti = leggiPrivati()
  delete tutti[id]
  if (v && (v.luogo || v.note)) tutti[id] = v
  localStorage.setItem(CHIAVE_PRIVATI, JSON.stringify(tutti))
}

async function io() {
  const { data } = await supabase.auth.getSession()
  const u = data.session?.user
  if (!u) throw new Error("Serve rifare l'accesso")
  return u.id
}

/** Tutte le proprie catture arrivate al gruppo (anche quelle mandate dall'app Android). */
export async function mieCatture(gruppo: string): Promise<CatturaGruppo[]> {
  const utente = await io()
  return leggiCatture((q) => q.eq('gruppo_id', gruppo).eq('profilo_id', utente).order('data_ora', { ascending: false }))
}

/** Salva (nuova o modificata) e restituisce l'id. Senza rete resta in coda e parte alla prossima apertura. */
export async function salvaCattura(b: Bozza, gruppo: string): Promise<string> {
  const utente = await io()
  const id = b.id ?? crypto.randomUUID()
  salvaPrivati(id, { luogo: b.luogo.trim() || undefined, note: b.note.trim() || undefined })
  try {
    await invia(b, id, utente, gruppo)
  } catch (e) {
    if (!navigator.onLine || /fetch|network/i.test(String((e as Error)?.message))) {
      await mettiInCoda({ ...b, id }, gruppo)
      return id
    }
    throw e
  }
  return id
}

async function invia(b: Bozza, id: string, utente: string, gruppo: string) {
  const percorso = `${gruppo}/${utente}/${id}.jpg`
  const posizione = b.posizioneCondivisa && b.lat != null && b.lon != null
  let fotoPath: string | null = null
  if (b.fotoCondivisa && b.foto) {
    const { error } = await supabase.storage.from('foto').upload(percorso, b.foto, { upsert: true, contentType: 'image/jpeg' })
    if (error) throw error
    fotoPath = percorso
  } else if (b.fotoCondivisa && b.urlFotoAttuale) {
    fotoPath = percorso
  } else if (b.id) {
    // Foto tolta o non più condivisa: via anche dal server.
    await supabase.storage.from('foto').remove([percorso])
  }
  // Meteo del punto e dell'ora della cattura, come su Android (solo con la posizione condivisa).
  const meteo = posizione ? await condizioniPerCattura(b.lat!, b.lon!, b.dataOra).catch(() => null) : null
  // 0 = uscita senza catture: niente specie, misura né rilasci.
  const numero = Math.min(999, Math.max(0, Math.round(b.numero)))
  const vuota = numero === 0
  const { error } = await supabase.from('catture').upsert({
    id,
    profilo_id: utente,
    gruppo_id: gruppo,
    specie_id: vuota ? null : b.specieId,
    specie_libera: vuota || b.specieId ? null : (b.specieLibera?.trim() || '?'),
    numero,
    rilasciati: b.rilasciati && !vuota ? numero : 0,
    lunghezza_cm: vuota ? null : b.lunghezzaCm,
    data_ora: new Date(b.dataOra).toISOString(),
    tecnica: posizione ? b.tecnica.trim() || null : null,
    esca: posizione ? b.esca.trim() || null : null,
    foto_path: fotoPath,
    foto_condivisa: fotoPath != null,
    lat: posizione ? b.lat : null,
    lon: posizione ? b.lon : null,
    posizione_condivisa: posizione,
    meteo,
  })
  if (error) throw error
}

export async function eliminaCattura(id: string, gruppo: string) {
  const utente = await io()
  const { error } = await supabase.from('catture').delete().eq('id', id)
  if (error) throw error
  await supabase.storage.from('foto').remove([`${gruppo}/${utente}/${id}.jpg`])
  salvaPrivati(id, null)
}

// ------------------------------------------------------------------ coda senza rete

/** Catture salvate senza rete: in IndexedDB perché la foto non sta nel localStorage. */
function db(): Promise<IDBDatabase> {
  return new Promise((ok, ko) => {
    const r = indexedDB.open('hookgang', 1)
    r.onupgradeneeded = () => r.result.createObjectStore('coda', { keyPath: 'bozza.id' })
    r.onsuccess = () => ok(r.result)
    r.onerror = () => ko(r.error)
  })
}

async function mettiInCoda(bozza: Bozza, gruppo: string) {
  const d = await db()
  await new Promise<void>((ok, ko) => {
    const t = d.transaction('coda', 'readwrite')
    t.objectStore('coda').put({ bozza, gruppo })
    t.oncomplete = () => ok()
    t.onerror = () => ko(t.error)
  })
}

export async function inCoda(): Promise<{ bozza: Bozza; gruppo: string }[]> {
  const d = await db()
  return new Promise((ok, ko) => {
    const r = d.transaction('coda').objectStore('coda').getAll()
    r.onsuccess = () => ok(r.result)
    r.onerror = () => ko(r.error)
  })
}

/** Manda le catture rimaste in coda. Restituisce quante ne ha mandate. */
export async function svuotaCoda(): Promise<number> {
  const lista = await inCoda()
  if (lista.length === 0) return 0
  const utente = await io()
  const d = await db()
  let mandate = 0
  for (const { bozza, gruppo } of lista) {
    try {
      await invia(bozza, bozza.id!, utente, gruppo)
      await new Promise<void>((ok) => {
        const t = d.transaction('coda', 'readwrite')
        t.objectStore('coda').delete(bozza.id!)
        t.oncomplete = () => ok()
      })
      mandate++
    } catch {
      break
    }
  }
  return mandate
}

// ------------------------------------------------------------------ foto

/** Comprime una foto come su Android: lato lungo 1600 px, JPEG intorno ai 220 KB. */
export async function comprimiFoto(file: File, lato = 1600, obiettivo = 220 * 1024): Promise<Blob> {
  const img = await createImageBitmap(file, { imageOrientation: 'from-image' } as ImageBitmapOptions)
  const scala = Math.min(1, lato / Math.max(img.width, img.height))
  const tela = document.createElement('canvas')
  tela.width = Math.round(img.width * scala)
  tela.height = Math.round(img.height * scala)
  tela.getContext('2d')!.drawImage(img, 0, 0, tela.width, tela.height)
  let qualita = 0.85
  for (;;) {
    const blob = await new Promise<Blob>((ok) => tela.toBlob((b) => ok(b!), 'image/jpeg', qualita))
    if (blob.size <= obiettivo || qualita <= 0.5) return blob
    qualita -= 0.1
  }
}

/** Foto profilo: ritaglio quadrato al centro, 512 x 512. */
export async function comprimiAvatar(file: File): Promise<Blob> {
  const img = await createImageBitmap(file, { imageOrientation: 'from-image' } as ImageBitmapOptions)
  const l = Math.min(img.width, img.height)
  const tela = document.createElement('canvas')
  tela.width = tela.height = 512
  tela.getContext('2d')!.drawImage(img, (img.width - l) / 2, (img.height - l) / 2, l, l, 0, 0, 512, 512)
  return new Promise((ok) => tela.toBlob((b) => ok(b!), 'image/jpeg', 0.85))
}
