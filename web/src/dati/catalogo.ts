import { CATALOGO_URL } from '../config'

export interface Specie {
  id: string
  nome: string
  scientifico?: string
  foto?: string
  descrizione?: string
  riconoscimento?: string[]
  confusione?: string[]
  tagliaComuneCm?: number[]
  tagliaMaxCm?: number
  misuraMinimaCm?: number | null
  habitat?: string
  periodo?: string
  mesiMigliori?: number[]
  tecniche?: string[]
  consigli?: string[]
  esche?: string[]
  cucina?: string
}

const CHIAVE = 'catalogo'
let specie: Specie[] = leggiCache()

function leggiCache(): Specie[] {
  try {
    return JSON.parse(localStorage.getItem(CHIAVE) ?? 'null')?.specie ?? []
  } catch {
    return []
  }
}

/** Scarica il catalogo da GitHub (lo stesso dell'app Android) e lo tiene per l'uso senza rete. */
export async function caricaCatalogo(): Promise<Specie[]> {
  try {
    const r = await fetch(CATALOGO_URL + 'specie.json', { cache: 'no-cache' })
    if (r.ok) {
      const testo = await r.text()
      specie = JSON.parse(testo).specie ?? []
      localStorage.setItem(CHIAVE, testo)
    }
  } catch {
    // Senza rete resta la copia salvata.
  }
  return specie
}

export const tutteLeSpecie = () => specie
export const specieDa = (id?: string | null) => (id ? specie.find((s) => s.id === id) : undefined)
export const urlFoto = (s?: Specie) => (s?.foto ? CATALOGO_URL + s.foto : undefined)
export const nomeSpecie = (id?: string | null, libera?: string | null) =>
  specieDa(id)?.nome ?? libera ?? 'Specie da schedare'
