import { nomeSpecie } from './catalogo'
import { privatiDi } from './catture'
import type { CatturaGruppo } from './gruppo'
import { supabase } from './supabase'

/* ---------- Uscite ("Sono a pesca"): sul server, con una copia qui per quando manca la rete ---------- */

export interface Uscita {
  id: string
  inizio: number
  /** null finché è in corso. */
  fine: number | null
  luogo: string
  lat: number | null
  lon: number | null
  tecnica: string
  esca: string
  modificata: number
  /** Da mandare al server. */
  daInviare?: boolean
}

const CHIAVE_USCITE = 'uscite'
/** Dopo tante ore senza "Fine uscita" si chiede se era finita. */
export const USCITA_DIMENTICATA_MS = 12 * 3600_000

export function usciteLocali(): Uscita[] {
  try { return JSON.parse(localStorage.getItem(CHIAVE_USCITE) ?? '[]') } catch { return [] }
}
const scriviUscite = (l: Uscita[]) =>
  localStorage.setItem(CHIAVE_USCITE, JSON.stringify([...l].sort((a, b) => b.inizio - a.inizio).slice(0, 1000)))

/** L'uscita aperta più recente. */
export const uscitaInCorso = (l = usciteLocali()) => l.filter((u) => u.fine == null).sort((a, b) => b.inizio - a.inizio)[0] ?? null

/** Nuova uscita o modifica (fine, tecnica, esca): si salva qui e parte verso il server. */
export function salvaUscita(u: Uscita): Uscita[] {
  const l = [...usciteLocali().filter((x) => x.id !== u.id), { ...u, modificata: Date.now(), daInviare: true }]
  scriviUscite(l)
  sincronizzaUscite().catch(() => {})
  return usciteLocali()
}

const iso = (ms: number | null) => (ms == null ? null : new Date(ms).toISOString())
let sincronizzazione: Promise<Uscita[]> | null = null

/** Unisce le uscite del server e quelle di qui (vince la modifica più recente) e manda quelle nuove. */
export function sincronizzaUscite(): Promise<Uscita[]> {
  sincronizzazione ??= (async () => {
    try {
      const { data: s } = await supabase.auth.getSession()
      const io = s.session?.user.id
      if (!io) return usciteLocali()
      const { data, error } = await supabase.from('uscite').select('*').order('inizio', { ascending: false }).limit(1000)
      if (error) throw error
      const qui = new Map(usciteLocali().map((u) => [u.id, u]))
      for (const r of data ?? []) {
        const server: Uscita = {
          id: r.id, inizio: Date.parse(r.inizio), fine: r.fine ? Date.parse(r.fine) : null, luogo: r.luogo ?? '',
          lat: r.lat, lon: r.lon, tecnica: r.tecnica ?? '', esca: r.esca ?? '', modificata: Date.parse(r.modificata),
        }
        const locale = qui.get(server.id)
        if (!locale || (!locale.daInviare && server.modificata >= locale.modificata) || server.modificata > locale.modificata) qui.set(server.id, server)
      }
      const daMandare = [...qui.values()].filter((u) => u.daInviare)
      if (daMandare.length) {
        const { error: e } = await supabase.from('uscite').upsert(daMandare.map((u) => ({
          id: u.id, profilo_id: io, inizio: iso(u.inizio), fine: iso(u.fine), luogo: u.luogo || null, lat: u.lat, lon: u.lon,
          tecnica: u.tecnica || null, esca: u.esca || null, modificata: iso(u.modificata),
        })))
        if (e) throw e
        daMandare.forEach((u) => qui.set(u.id, { ...u, daInviare: false }))
      }
      scriviUscite([...qui.values()])
      return usciteLocali()
    } finally {
      sincronizzazione = null
    }
  })()
  return sincronizzazione
}

/** L'uscita (chiusa o in corso) in cui cade una cattura con pesci. */
export const uscitaDi = (c: CatturaGruppo, uscite: Uscita[]) =>
  c.numero > 0 ? uscite.find((u) => c.dataOra >= u.inizio - 60_000 && c.dataOra <= (u.fine ?? u.inizio + USCITA_DIMENTICATA_MS)) : undefined

/** Le catture (con pesci) registrate durante l'uscita. */
export const catturaUscita = (u: Uscita, catture: CatturaGruppo[], fine = Infinity) =>
  catture.filter((c) => c.numero > 0 && c.dataOra >= u.inizio - 60_000 && c.dataOra <= fine)

/** Fine di un'uscita dimenticata: l'ultima cattura, o tre ore dopo l'inizio. */
export function fineProbabile(u: Uscita, catture: CatturaGruppo[]) {
  const ultime = catturaUscita(u, catture, u.inizio + USCITA_DIMENTICATA_MS).map((c) => c.dataOra)
  return Math.max(u.inizio + 3 * 3600_000, ...ultime)
}

export function durata(ms: number) {
  const min = Math.max(0, Math.round(ms / 60_000))
  if (min < 60) return `${min} min`
  const h = Math.floor(min / 60)
  return min % 60 ? `${h} h ${min % 60}` : `${h} h`
}

/** Tecnica ed esca dell'ultima cattura, per proporle a inizio uscita. */
export function ultimiDettagli(catture: CatturaGruppo[]) {
  const c = [...catture].sort((a, b) => b.dataOra - a.dataOra)
  return { tecnica: c.find((x) => x.tecnica)?.tecnica ?? '', esca: c.find((x) => x.esca)?.esca ?? '' }
}

/* ---------- Uscite = giorni di pesca ---------- */

export const inizioGiorno = (ms: number) => { const d = new Date(ms); d.setHours(0, 0, 0, 0); return d.getTime() }

export interface GiornoPesca {
  giorno: number
  catture: CatturaGruppo[]
  pesci: number
  /** Meteo della prima voce che ce l'ha. */
  meteo: Record<string, unknown> | null
}

export function giorniDiPesca(catture: CatturaGruppo[]): GiornoPesca[] {
  const m = new Map<number, GiornoPesca>()
  catture.forEach((c) => {
    const k = inizioGiorno(c.dataOra)
    const g = m.get(k) ?? { giorno: k, catture: [], pesci: 0, meteo: null }
    g.catture.push(c)
    g.pesci += c.numero
    if (!g.meteo && c.meteo) g.meteo = c.meteo
    m.set(k, g)
  })
  return [...m.values()].sort((a, b) => b.giorno - a.giorno)
}

/* ---------- Ricerca e filtri ---------- */

export type Periodo = 'mese' | 'tre' | 'anno'
export const PERIODI: [Periodo, string][] = [['mese', 'Questo mese'], ['tre', 'Ultimi 3 mesi'], ['anno', "Quest'anno"]]

export interface FiltriDiario {
  periodo: Periodo | null
  /** Inizio del giorno scelto nel calendario (vince sul periodo). */
  giorno: number | null
  specie: string[]
  luoghi: string[]
  tecniche: string[]
  esche: string[]
  foto: boolean
}
export const NESSUN_FILTRO: FiltriDiario = { periodo: null, giorno: null, specie: [], luoghi: [], tecniche: [], esche: [], foto: false }

export const chiaveSpecie = (c: CatturaGruppo) => c.specieId ?? (c.specieLibera ?? '?').trim().toLowerCase()
export const luogoDi = (c: CatturaGruppo) => (c.luogo ?? privatiDi(c.id).luogo ?? '').trim()
const normale = (s: string | null | undefined) => (s ?? '').trim()

export function quantiFiltri(f: FiltriDiario) {
  return (f.periodo || f.giorno != null ? 1 : 0) + f.specie.length + f.luoghi.length + f.tecniche.length + f.esche.length + (f.foto ? 1 : 0)
}

function inizioPeriodo(p: Periodo, adesso = new Date()) {
  const d = new Date(adesso.getFullYear(), adesso.getMonth(), 1)
  if (p === 'tre') d.setMonth(d.getMonth() - 2)
  if (p === 'anno') d.setMonth(0)
  return d.getTime()
}

/** Tutti i filtri tranne il periodo e il giorno: il calendario li usa per colorare i giorni. */
export function senzaDate(catture: CatturaGruppo[], f: FiltriDiario, ricerca: string) {
  const t = ricerca.trim().toLowerCase()
  return catture.filter((c) =>
    (!f.specie.length || (c.numero > 0 && f.specie.includes(chiaveSpecie(c))))
    && (!f.luoghi.length || f.luoghi.includes(luogoDi(c)))
    && (!f.tecniche.length || f.tecniche.includes(normale(c.tecnica)))
    && (!f.esche.length || f.esche.includes(normale(c.esca)))
    && (!f.foto || !!c.fotoPath)
    && (!t || [nomeSpecie(c.specieId, c.specieLibera, c.numero), luogoDi(c), c.esca, c.tecnica, c.note ?? privatiDi(c.id).note]
      .some((x) => x?.toLowerCase().includes(t))))
}

export function filtra(catture: CatturaGruppo[], f: FiltriDiario, ricerca: string) {
  const da = f.giorno ?? (f.periodo ? inizioPeriodo(f.periodo) : -Infinity)
  const a = f.giorno != null ? f.giorno + 86_400_000 : Infinity
  return senzaDate(catture, f, ricerca).filter((c) => c.dataOra >= da && c.dataOra < a)
}

/** Le voci di un filtro, le più usate per prime. */
export function vociPiuUsate(catture: CatturaGruppo[], valore: (c: CatturaGruppo) => string, quante = 10) {
  const conti = new Map<string, number>()
  catture.forEach((c) => { const v = valore(c); if (v) conti.set(v, (conti.get(v) ?? 0) + 1) })
  return [...conti.entries()].sort((a, b) => b[1] - a[1]).slice(0, quante).map(([v]) => v)
}

/* ---------- Record personali ---------- */

export interface RecordPersonale { pesoKg: number | null; lunghezzaCm: number | null }

/** Peso solo dei pesci registrati da soli (con più pesci il peso è il totale); lunghezza da tutte. */
export function recordDi(catture: CatturaGruppo[], chiave: string, esclusa?: string): RecordPersonale {
  let pesoKg: number | null = null
  let lunghezzaCm: number | null = null
  catture.forEach((c) => {
    if (c.id === esclusa || c.numero === 0 || chiaveSpecie(c) !== chiave) return
    if (c.numero === 1 && c.pesoKg != null) pesoKg = Math.max(pesoKg ?? 0, c.pesoKg)
    if (c.lunghezzaCm != null) lunghezzaCm = Math.max(lunghezzaCm ?? 0, c.lunghezzaCm)
  })
  return { pesoKg, lunghezzaCm }
}

/* ---------- Condizioni: quanti pesci per uscita con mare, vento, luna… ---------- */

export interface Voce { etichetta: string; uscite: number; pesci: number; valore: number }
export interface Sezione { titolo: string; misura: 'media' | 'quota'; voci: Voce[] }

const num = (m: Record<string, unknown> | null, k: string) => (typeof m?.[k] === 'number' ? (m[k] as number) : null)

type Fascia = (m: Record<string, unknown>) => string | null
const FASCE: [string, string[], Fascia][] = [
  ['Mare', ['Calmo', 'Poco mosso', 'Mosso', 'Agitato'], (m) => {
    const o = num(m, 'onde'); if (o == null) return null
    return o < 0.3 ? 'Calmo' : o < 0.8 ? 'Poco mosso' : o < 1.5 ? 'Mosso' : 'Agitato'
  }],
  ['Vento', ['Debole', 'Moderato', 'Forte'], (m) => {
    const v = num(m, 'ventoKn'); if (v == null) return null
    return v < 6 ? 'Debole' : v < 14 ? 'Moderato' : 'Forte'
  }],
  ['Pressione', ['In calo', 'Stabile', 'In salita'], (m) => {
    const p = num(m, 'tendenzaPressione'); if (p == null) return null
    return p <= -1 ? 'In calo' : p >= 1 ? 'In salita' : 'Stabile'
  }],
  ['Marea', ['Crescente', 'Calante'], (m) => (typeof m.mareaCrescente === 'boolean' ? (m.mareaCrescente ? 'Crescente' : 'Calante') : null)],
  ['Luna', ['Nuova', 'Crescente', 'Piena', 'Calante'], (m) => {
    const f = num(m, 'faseLunare'); if (f == null) return null
    return f < 0.07 || f > 0.93 ? 'Nuova' : f < 0.43 ? 'Crescente' : f <= 0.57 ? 'Piena' : 'Calante'
  }],
  ['Temperatura dell\'acqua', ['Sotto i 14°', '14–18°', '18–22°', 'Sopra i 22°'], (m) => {
    const t = num(m, 'tempAcqua'); if (t == null) return null
    return t < 14 ? 'Sotto i 14°' : t < 18 ? '14–18°' : t < 22 ? '18–22°' : 'Sopra i 22°'
  }],
]

const ORE: [string, (h: number) => boolean][] = [
  ['Alba (5–8)', (h) => h >= 5 && h < 8], ['Mattina (8–12)', (h) => h >= 8 && h < 12], ['Pomeriggio (12–17)', (h) => h >= 12 && h < 17],
  ['Sera (17–21)', (h) => h >= 17 && h < 21], ['Notte (21–5)', (h) => h >= 21 || h < 5],
]

export function condizioni(catture: CatturaGruppo[]) {
  const giorni = giorniDiPesca(catture)
  const conMeteo = giorni.filter((g) => g.meteo)
  const sezioni: Sezione[] = FASCE.map(([titolo, ordine, fascia]) => {
    const voci = ordine.map((etichetta) => {
      const qui = conMeteo.filter((g) => fascia(g.meteo!) === etichetta)
      const pesci = qui.reduce((s, g) => s + g.pesci, 0)
      return { etichetta, uscite: qui.length, pesci, valore: qui.length ? pesci / qui.length : 0 }
    }).filter((v) => v.uscite > 0)
    return { titolo, misura: 'media' as const, voci }
  }).filter((s) => s.voci.length > 1)
  // Ora del giorno: quota dei pesci presi in ogni fascia (le uscite durano più fasce).
  const pesciTot = catture.reduce((s, c) => s + c.numero, 0)
  const ore = ORE.map(([etichetta, dentro]) => {
    const pesci = catture.filter((c) => c.numero > 0 && dentro(new Date(c.dataOra).getHours())).reduce((s, c) => s + c.numero, 0)
    return { etichetta, uscite: 0, pesci, valore: pesciTot ? pesci / pesciTot : 0 }
  }).filter((v) => v.pesci > 0)
  if (ore.length > 1) sezioni.push({ titolo: 'Ora del giorno', misura: 'quota', voci: ore })
  return {
    uscite: giorni.length,
    aVuoto: giorni.filter((g) => g.pesci === 0).length,
    conMeteo: conMeteo.length,
    pesci: pesciTot,
    sezioni,
  }
}
