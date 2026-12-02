import { nomeFase } from './astro'
import { specieDa } from './catalogo'
import { privatiDi } from './catture'
import type { CatturaGruppo } from './gruppo'

/** Stesse colonne e stesse regole di EsportaCsv.kt dell'app Android. */
const COLONNE = [
  'Data', 'Ora', 'Specie', 'Nome scientifico', 'Da schedare', 'Numero', 'Rilasciati', 'Lunghezza (cm)', 'Peso (kg)',
  'Luogo', 'Latitudine', 'Longitudine', 'Tecnica', 'Esca', 'Note', 'Foto', 'Posizione condivisa',
  'Vento (nodi)', 'Raffiche (nodi)', 'Direzione vento (°)', 'Onde (m)', 'Periodo onde (s)',
  'Pressione (hPa)', 'Pressione in 3 ore (hPa)', 'Acqua (°C)', 'Aria (°C)', 'Marea', 'Prossima marea',
  'Luna', 'Indice di attività',
]

/** Racchiude tra virgolette i campi con ";", virgolette o a capo. */
const campo = (t: string) => (/[;"\r\n]/.test(t) ? `"${t.replace(/"/g, '""')}"` : t)

/** Numero con la virgola e al più [decimali] cifre, senza zeri inutili. */
function numero(v: unknown, decimali: number): string {
  if (typeof v !== 'number') return ''
  const f = Math.pow(10, decimali)
  const a = Math.round(Math.abs(v) * f)
  const intera = Math.floor(a / f)
  const resto = String(a % f).padStart(decimali, '0').replace(/0+$/, '')
  return `${v < 0 && a !== 0 ? '-' : ''}${intera}${resto ? ',' + resto : ''}`
}

const data = (ms: number) => new Date(ms).toLocaleDateString('it-IT', { day: '2-digit', month: '2-digit', year: 'numeric' })
const ora = (ms: number) => new Date(ms).toLocaleTimeString('it-IT', { hour: '2-digit', minute: '2-digit' })

export function creaCsv(catture: CatturaGruppo[]): string {
  const righe = [COLONNE]
  ;[...catture].sort((a, b) => a.dataOra - b.dataOra).forEach((c) => {
    const s = specieDa(c.specieId)
    const p = privatiDi(c.id)
    const m = (c.meteo ?? {}) as Record<string, any>
    righe.push([
      data(c.dataOra), ora(c.dataOra),
      c.numero === 0 ? 'Nessuna cattura' : s?.nome ?? c.specieLibera ?? c.specieId ?? '', s?.scientifico ?? '', s || c.numero === 0 ? '' : 'sì',
      String(c.numero), c.rilasciati > 0 ? 'sì' : '', numero(c.lunghezzaCm, 1), numero(c.pesoKg, 2),
      c.luogo ?? p.luogo ?? '', numero(c.lat, 6), numero(c.lon, 6), c.tecnica ?? '', c.esca ?? '', c.note ?? p.note ?? '',
      c.fotoPath ? (c.fotoCondivisa ? 'condivisa' : 'privata') : '', c.posizioneCondivisa && c.lat != null ? 'sì' : '',
      numero(m.ventoKn, 0), numero(m.raffiche, 0), m.direzioneVento != null ? String(m.direzioneVento) : '',
      numero(m.onde, 1), numero(m.periodoOnde, 0), numero(m.pressione, 0), numero(m.tendenzaPressione, 1),
      numero(m.tempAcqua, 1), numero(m.tempAria, 0),
      m.mareaCrescente === true ? 'crescente' : m.mareaCrescente === false ? 'calante' : '',
      m.prossimaMarea ? `${m.prossimaMarea.tipo === 'ALTA' ? 'alta' : 'bassa'} ${ora(m.prossimaMarea.t * 1000)}` : '',
      typeof m.faseLunare === 'number' ? nomeFase(m.faseLunare) : '',
      m.indiceAttivita != null ? String(m.indiceAttivita) : '',
    ])
  })
  return righe.map((r) => r.map(campo).join(';')).join('\r\n') + '\r\n'
}

/**
 * Salva il CSV (UTF-8 con BOM, per gli accenti in Excel). Su iPhone apre il pannello di condivisione,
 * da cui si salva in File o lo si manda; su Android e da computer lo scarica.
 */
export async function salvaCsv(catture: CatturaGruppo[]): Promise<void> {
  const nome = `hook-gang-diario-${new Date().toISOString().slice(0, 10)}.csv`
  const file = new File(['﻿' + creaCsv(catture)], nome, { type: 'text/csv' })
  // Su iPhone il pannello di condivisione è l'unico modo per salvare in File; su Android si scarica in Download.
  if (!/Android/i.test(navigator.userAgent) && navigator.canShare?.({ files: [file] })) {
    try { await navigator.share({ files: [file], title: nome }); return } catch (e) { if ((e as Error).name === 'AbortError') return }
  }
  const url = URL.createObjectURL(file)
  const a = document.createElement('a')
  a.href = url
  a.download = nome
  document.body.appendChild(a)
  a.click()
  a.remove()
  setTimeout(() => URL.revokeObjectURL(url), 10_000)
}
