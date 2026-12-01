import { SPECIE_SCONOSCIUTA, normalizzaNome } from './catalogo'
import { leggiCatture, type CatturaGruppo } from './gruppo'
import { supabase } from './supabase'

/** Come DaSchedare.kt: le catture del gruppo con una specie non ancora in catalogo, raggruppate per nome. */
export interface Voce { nome: string; sconosciuta: boolean; catture: CatturaGruppo[] }

/** true se questo account cura il catalogo (tabella curatori_catalogo): vede le specie da schedare. */
export async function curoIlCatalogo(): Promise<boolean> {
  const { data, error } = await supabase.from('curatori_catalogo').select('profilo_id')
  return !error && (data?.length ?? 0) > 0
}

export const daSchedare = (gruppo: string) =>
  leggiCatture((q) => q.eq('gruppo_id', gruppo).is('specie_id', null).gt('numero', 0).order('data_ora', { ascending: false }))

export const persone = (v: Voce) => [...new Set(v.catture.map((c) => c.nome))]
export const ultima = (v: Voce) => Math.max(...v.catture.map((c) => c.dataOra))
export const conFoto = (v: Voce) => v.catture.filter((c) => c.urlFoto)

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

/**
 * Manda il testo con le foto: sul telefono dal pannello di condivisione; altrimenti copia il testo
 * negli appunti. Restituisce come è andata, per dirlo a chi l'ha toccato.
 */
export async function manda(voci: Voce[], gruppo: string): Promise<'condiviso' | 'copiato' | 'annullato'> {
  const nomi = new Map<string, string>()
  const file: File[] = []
  for (const [i, v] of voci.entries()) {
    for (const [j, c] of conFoto(v).entries()) {
      try {
        const blob = await (await fetch(c.urlFoto!)).blob()
        const nome = `${i + 1}-${j + 1}.jpg`
        file.push(new File([blob], nome, { type: 'image/jpeg' }))
        nomi.set(c.id, nome)
      } catch { /* foto non scaricabile: il testo la segna come assente */ }
    }
  }
  const t = testo(voci, gruppo, (c) => nomi.get(c.id))
  await navigator.clipboard?.writeText(t).catch(() => {})
  // L'elenco va anche come file (il primo): alcune app ignorano il testo quando ci sono foto.
  file.unshift(new File([t], 'specie-da-schedare.txt', { type: 'text/plain' }))
  const dati: ShareData = file.length && navigator.canShare?.({ files: file }) ? { text: t, files: file } : { text: t }
  if (navigator.share) {
    try { await navigator.share(dati); return 'condiviso' } catch (e) { if ((e as Error).name === 'AbortError') return 'annullato' }
  }
  return 'copiato'
}
