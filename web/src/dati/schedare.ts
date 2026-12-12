import { SPECIE_SCONOSCIUTA, normalizzaNome, specieDaSchedare } from './catalogo'
import { linkFotoCattura, type CatturaGruppo } from './gruppo'
import { sincronizzaGruppo } from './copiaGruppo'
import { supabase } from './supabase'

/** Come DaSchedare.kt: le catture del gruppo con una specie non ancora in catalogo, raggruppate per nome. */
export interface Voce { nome: string; sconosciuta: boolean; catture: CatturaGruppo[] }

/** true se questo account cura il catalogo (tabella curatori_catalogo): vede le specie da schedare. */
export async function curoIlCatalogo(): Promise<boolean> {
  const { data, error } = await supabase.from('curatori_catalogo').select('profilo_id')
  return !error && (data?.length ?? 0) > 0
}

/**
 * Le catture del gruppo ancora da schedare. Quelle che il catalogo ora riconosce si collegano subito alla
 * scheda per tutto il gruppo (funzione collega_da_schedare, solo per chi cura il catalogo) e non compaiono.
 */
export async function daSchedare(utente: string, gruppo: string): Promise<CatturaGruppo[]> {
  const tutte = (await sincronizzaGruppo(utente, gruppo)).filter((c) => !c.specieId && c.numero > 0)
  const coppie = tutte.flatMap((c) => {
    const s = specieDaSchedare(c.id, c.specieLibera)
    return s ? [{ id: c.id, specie_id: s.id }] : []
  })
  if (coppie.length === 0) return tutte
  const { data, error } = await supabase.rpc('collega_da_schedare', { collegamenti: coppie })
  if (error || !data) return tutte
  const collegate = new Set(coppie.map((c) => c.id))
  return tutte.filter((c) => !collegate.has(c.id))
}

export const persone = (v: Voce) => [...new Set(v.catture.map((c) => c.nome))]
export const ultima = (v: Voce) => Math.max(...v.catture.map((c) => c.dataOra))
export const conFoto = (v: Voce) => v.catture.filter((c) => c.fotoPath)

/** Ogni "Specie sconosciuta" fa gruppo a sé: ognuna è un pesce diverso da riconoscere dalla foto. */
export function raggruppa(catture: CatturaGruppo[]): Voce[] {
  const perNome = new Map<string, CatturaGruppo[]>()
  const singole: Voce[] = []
  catture.forEach((c) => {
    if (!c.specieLibera?.trim() || c.specieLibera === SPECIE_SCONOSCIUTA) {
      singole.push({ nome: SPECIE_SCONOSCIUTA, sconosciuta: true, catture: [c] })
    } else {
      const k = normalizzaNome(c.specieLibera)
      perNome.set(k, [...(perNome.get(k) ?? []), c])
    }
  })
  const voci = [...perNome.values()].map((l) => {
    // Il nome scritto più spesso, con le maiuscole di chi l'ha scritto.
    const conti = new Map<string, number>()
    l.forEach((c) => conti.set(c.specieLibera!.trim(), (conti.get(c.specieLibera!.trim()) ?? 0) + 1))
    const nome = [...conti.entries()].sort((a, b) => b[1] - a[1])[0][0]
    return { nome, sconosciuta: false, catture: [...l].sort((a, b) => b.dataOra - a.dataOra) }
  })
  return [...voci, ...singole].sort((a, b) => ultima(b) - ultima(a))
}

const data = (ms: number) => new Date(ms).toLocaleDateString('it-IT', { day: '2-digit', month: '2-digit', year: 'numeric' })

/** Lo stesso testo dell'app Android, da mandare per aggiornare il catalogo. */
export function testo(voci: Voce[], gruppo: string, nomeFoto: (c: CatturaGruppo) => string | undefined): string {
  const righe = ['Hook Gang · specie da schedare', `Gruppo: ${gruppo} · ${data(Date.now())}`, '']
  voci.forEach((v, i) => {
    const pesci = v.catture.reduce((s, c) => s + c.numero, 0)
    righe.push(
      `${i + 1}. ${v.sconosciuta ? 'Specie sconosciuta (da riconoscere dalla foto)' : `"${v.nome}"`}` +
        ` · ${v.catture.length} ${v.catture.length === 1 ? 'cattura' : 'catture'}, ${pesci === 1 ? '1 pesce' : `${pesci} pesci`}` +
        ` · ${persone(v).join(', ')} · ultima ${data(ultima(v))}`,
    )
    righe.push(`   catture: ${v.catture.map((c) => c.id).join(', ')}`)
    const foto = v.catture.map(nomeFoto).filter(Boolean)
    righe.push(`   foto: ${foto.length ? foto.join(', ') : 'nessuna'}`)
  })
  return righe.join('\n') + '\n'
}

/** Nome del file scaricato: hook-gang-da-schedare-AAAA-MM-GG.zip */
export const nomeZip = () => `hook-gang-da-schedare-${new Date().toISOString().slice(0, 10)}.zip`

/**
 * Scarica un unico file ZIP con l'elenco (specie-da-schedare.txt) e le foto numerate come nel testo.
 * Restituisce quante foto ci sono dentro.
 */
export async function scarica(voci: Voce[], gruppo: string): Promise<number> {
  const nomi = new Map<string, string>()
  const file: { nome: string; dati: Uint8Array }[] = []
  for (const [i, v] of voci.entries()) {
    for (const [j, c] of conFoto(v).entries()) {
      try {
        const dati = new Uint8Array(await (await fetch((await linkFotoCattura(c))!)).arrayBuffer())
        const nome = `${i + 1}-${j + 1}.jpg`
        file.push({ nome, dati })
        nomi.set(c.id, nome)
      } catch { /* foto non scaricabile: il testo la segna come assente */ }
    }
  }
  const t = testo(voci, gruppo, (c) => nomi.get(c.id))
  file.unshift({ nome: 'specie-da-schedare.txt', dati: new TextEncoder().encode(t) })
  const url = URL.createObjectURL(zip(file))
  const a = document.createElement('a')
  a.href = url
  a.download = nomeZip()
  document.body.appendChild(a)
  a.click()
  a.remove()
  setTimeout(() => URL.revokeObjectURL(url), 10_000)
  return file.length - 1
}

// ------------------------------------------------------------------ ZIP senza compressione (le foto lo sono già)

const TABELLA_CRC = Array.from({ length: 256 }, (_, n) => {
  let c = n
  for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1
  return c >>> 0
})
function crc32(b: Uint8Array): number {
  let c = 0xffffffff
  for (let i = 0; i < b.length; i++) c = TABELLA_CRC[(c ^ b[i]) & 0xff] ^ (c >>> 8)
  return (c ^ 0xffffffff) >>> 0
}

export function zip(file: { nome: string; dati: Uint8Array }[]): Blob {
  const parti: BlobPart[] = []
  const centrale: Uint8Array[] = []
  const daUnire = (): BlobPart[] => centrale.map((r) => r as BlobPart)
  const ora = new Date()
  const orario = (ora.getHours() << 11) | (ora.getMinutes() << 5) | (ora.getSeconds() >> 1)
  const giorno = ((ora.getFullYear() - 1980) << 9) | ((ora.getMonth() + 1) << 5) | ora.getDate()
  let posizione = 0
  for (const f of file) {
    const nome = new TextEncoder().encode(f.nome)
    const crc = crc32(f.dati)
    const locale = new DataView(new ArrayBuffer(30))
    locale.setUint32(0, 0x04034b50, true)
    locale.setUint16(4, 20, true)
    locale.setUint16(6, 0x0800, true) // nomi in UTF-8
    locale.setUint16(8, 0, true) // nessuna compressione
    locale.setUint16(10, orario, true)
    locale.setUint16(12, giorno, true)
    locale.setUint32(14, crc, true)
    locale.setUint32(18, f.dati.length, true)
    locale.setUint32(22, f.dati.length, true)
    locale.setUint16(26, nome.length, true)
    parti.push(locale.buffer, nome as BlobPart, f.dati as BlobPart)
    const voce = new DataView(new ArrayBuffer(46))
    voce.setUint32(0, 0x02014b50, true)
    voce.setUint16(4, 20, true)
    voce.setUint16(6, 20, true)
    voce.setUint16(8, 0x0800, true)
    voce.setUint16(12, orario, true)
    voce.setUint16(14, giorno, true)
    voce.setUint32(16, crc, true)
    voce.setUint32(20, f.dati.length, true)
    voce.setUint32(24, f.dati.length, true)
    voce.setUint16(28, nome.length, true)
    voce.setUint32(42, posizione, true)
    const riga = new Uint8Array(46 + nome.length)
    riga.set(new Uint8Array(voce.buffer))
    riga.set(nome, 46)
    centrale.push(riga)
    posizione += 30 + nome.length + f.dati.length
  }
  const dimensione = centrale.reduce((t, r) => t + r.length, 0)
  const fine = new DataView(new ArrayBuffer(22))
  fine.setUint32(0, 0x06054b50, true)
  fine.setUint16(8, file.length, true)
  fine.setUint16(10, file.length, true)
  fine.setUint32(12, dimensione, true)
  fine.setUint32(16, posizione, true)
  return new Blob([...parti, ...daUnire(), fine.buffer], { type: "application/zip" })
}
