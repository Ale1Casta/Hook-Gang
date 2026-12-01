/** Spot salvati: come su Android restano solo su questo telefono. */
export interface Spot { id: string; nome: string; lat: number; lon: number }

const CHIAVE = 'spot'

export function tuttiGliSpot(): Spot[] {
  try {
    return (JSON.parse(localStorage.getItem(CHIAVE) ?? '[]') as Spot[]).sort((a, b) => a.nome.localeCompare(b.nome, 'it'))
  } catch {
    return []
  }
}

export function salvaSpot(nome: string, lat: number, lon: number): Spot {
  const s: Spot = { id: crypto.randomUUID(), nome: nome.trim(), lat, lon }
  localStorage.setItem(CHIAVE, JSON.stringify([...tuttiGliSpot(), s]))
  return s
}

export function eliminaSpot(id: string) {
  localStorage.setItem(CHIAVE, JSON.stringify(tuttiGliSpot().filter((s) => s.id !== id)))
}
