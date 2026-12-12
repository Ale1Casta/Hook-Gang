import { Fragment } from 'preact'
import { useState } from 'preact/hooks'
import { nomeSpecie } from '../dati/catalogo'
import {
  chiaveSpecie, giorniDiPesca, inizioGiorno, luogoDi, NESSUN_FILTRO, PERIODI, quantiFiltri, vociPiuUsate, type FiltriDiario,
} from '../dati/diario'
import type { CatturaGruppo } from '../dati/gruppo'
import { Icona, formato } from '../ui'

const meseAnno = new Intl.DateTimeFormat('it-IT', { month: 'long', year: 'numeric' })
const giornoCorto = new Intl.DateTimeFormat('it-IT', { day: 'numeric', month: 'short' })

/** Barra di ricerca con il bottone dei filtri, come nel catalogo. */
export function RicercaDiario({ ricerca, onRicerca, quanti, aperta, onApri }: {
  ricerca: string; onRicerca: (t: string) => void; quanti: number; aperta: boolean; onApri: () => void
}) {
  return (
    <div class="riga vetro" style={{ borderRadius: '28px', padding: '0 6px 0 16px', height: '54px' }}>
      <span class="tenue"><Icona nome="cerca" /></span>
      <input class="cresce" style={{ border: '0', background: 'transparent', outline: 'none', fontSize: '17px', height: '50px' }}
        placeholder="Cerca specie, posto, esca, note" value={ricerca} onInput={(e) => onRicerca(e.currentTarget.value)} />
      {ricerca && <button class="tondo" style={{ border: '0', background: 'transparent' }} aria-label="Cancella ricerca" onClick={() => onRicerca('')}><Icona nome="chiudi" dimensione={20} /></button>}
      <button class={`tondo bottone-filtri ${aperta ? 'aperta' : ''}`} aria-label="Filtri e calendario" aria-expanded={aperta} onClick={onApri}>
        <Icona nome="filtri" />
        {quanti > 0 && <span class="conto-filtri">{quanti}</span>}
      </button>
    </div>
  )
}

type Lista = 'specie' | 'luoghi' | 'tecniche' | 'esche'

/** Tendina: periodo, calendario dei giorni di pesca, specie, posti, tecniche ed esche. */
export function TendinaDiario({ catture, base, filtri, onFiltri, risultati, onChiudi }: {
  /** Tutte le proprie catture (per le voci dei filtri). */
  catture: CatturaGruppo[]
  /** Le catture con tutti i filtri tranne periodo e giorno (per colorare il calendario). */
  base: CatturaGruppo[]
  filtri: FiltriDiario; onFiltri: (f: FiltriDiario) => void; risultati: number; onChiudi: () => void
}) {
  const conPesci = catture.filter((c) => c.numero > 0)
  const liste: [Lista, string, string[], (v: string) => string][] = [
    ['specie', 'Specie', vociPiuUsate(conPesci, chiaveSpecie), (k) => {
      const c = conPesci.find((x) => chiaveSpecie(x) === k)
      return c ? nomeSpecie(c.specieId, c.specieLibera) : k
    }],
    ['luoghi', 'Posto', vociPiuUsate(catture, luogoDi), (v) => v],
    ['tecniche', 'Tecnica', vociPiuUsate(catture, (c) => (c.tecnica ?? '').trim()), (v) => v],
    ['esche', 'Esca', vociPiuUsate(catture, (c) => (c.esca ?? '').trim()), (v) => v],
  ]
  const tocca = (l: Lista, v: string) =>
    onFiltri({ ...filtri, [l]: filtri[l].includes(v) ? filtri[l].filter((x) => x !== v) : [...filtri[l], v] })

  return (
    <div class="vetro tendina-filtri">
      <div class="piccolo tenue">Periodo</div>
      <div class="filtri">
        {PERIODI.map(([p, testo]) => {
          const attivo = filtri.giorno == null && filtri.periodo === p
          return <button key={p} class={`filtro ${attivo ? 'attivo' : ''}`} aria-pressed={attivo}
            onClick={() => onFiltri({ ...filtri, giorno: null, periodo: attivo ? null : p })}>{testo}</button>
        })}
      </div>
      <Calendario catture={base} giorno={filtri.giorno}
        onGiorno={(g) => onFiltri({ ...filtri, giorno: g, periodo: g == null ? filtri.periodo : null })} />
      {liste.filter(([, , voci]) => voci.length > 0).map(([l, titolo, voci, nome]) => (
        <Fragment key={l}>
          <div class="piccolo tenue">{titolo}</div>
          <div class="filtri">
            {voci.map((v) => (
              <button key={v} class={`filtro ${filtri[l].includes(v) ? 'attivo' : ''}`} aria-pressed={filtri[l].includes(v)} onClick={() => tocca(l, v)}>{nome(v)}</button>
            ))}
          </div>
        </Fragment>
      ))}
      {catture.some((c) => c.fotoPath) && (
        <div class="filtri">
          <button class={`filtro ${filtri.foto ? 'attivo' : ''}`} aria-pressed={filtri.foto} onClick={() => onFiltri({ ...filtri, foto: !filtri.foto })}>
            Solo con foto
          </button>
        </div>
      )}
      <div class="riga" style={{ gap: '10px', marginTop: '4px' }}>
        {quantiFiltri(filtri) > 0 && <button class="bottone testo" style={{ flex: '1 1 0' }} onClick={() => onFiltri(NESSUN_FILTRO)}>Togli i filtri</button>}
        <button class="bottone" style={{ flex: '1 1 0', whiteSpace: 'nowrap' }} onClick={onChiudi}>
          {risultati === 1 ? 'Mostra 1 voce' : `Mostra ${risultati} voci`}
        </button>
      </div>
    </div>
  )
}

/** A tendina chiusa: i filtri scelti, ognuno con la ✕ per toglierlo. */
export function FiltriScelti({ catture, filtri, onFiltri }: { catture: CatturaGruppo[]; filtri: FiltriDiario; onFiltri: (f: FiltriDiario) => void }) {
  const voci: [string, FiltriDiario][] = []
  if (filtri.giorno != null) voci.push([giornoCorto.format(filtri.giorno), { ...filtri, giorno: null }])
  else if (filtri.periodo) voci.push([PERIODI.find(([p]) => p === filtri.periodo)![1], { ...filtri, periodo: null }])
  filtri.specie.forEach((k) => {
    const c = catture.find((x) => x.numero > 0 && chiaveSpecie(x) === k)
    voci.push([c ? nomeSpecie(c.specieId, c.specieLibera) : k, { ...filtri, specie: filtri.specie.filter((x) => x !== k) }])
  })
  ;(['luoghi', 'tecniche', 'esche'] as const).forEach((l) =>
    filtri[l].forEach((v) => voci.push([v, { ...filtri, [l]: filtri[l].filter((x) => x !== v) }])))
  if (filtri.foto) voci.push(['Solo con foto', { ...filtri, foto: false }])
  if (!voci.length) return null
  return (
    <div class="filtri">
      {voci.map(([testo, senza]) => (
        <button key={testo} class="filtro attivo togli-uno" aria-label={`Togli ${testo}`} onClick={() => onFiltri(senza)}>{testo} <Icona nome="chiudi" dimensione={14} /></button>
      ))}
    </div>
  )
}

/** Il mese a griglia: più verde = più pesci, tratteggio = uscita a vuoto. Toccando un giorno si vedono le sue catture. */
function Calendario({ catture, giorno, onGiorno }: { catture: CatturaGruppo[]; giorno: number | null; onGiorno: (g: number | null) => void }) {
  const [mese, setMese] = useState(() => { const d = new Date(giorno ?? Date.now()); return new Date(d.getFullYear(), d.getMonth(), 1).getTime() })
  const d0 = new Date(mese)
  const fineMese = new Date(d0.getFullYear(), d0.getMonth() + 1, 1).getTime()
  const giorni = new Map(giorniDiPesca(catture.filter((c) => c.dataOra >= mese && c.dataOra < fineMese)).map((g) => [g.giorno, g]))
  const nGiorni = new Date(d0.getFullYear(), d0.getMonth() + 1, 0).getDate()
  const vuoti = (d0.getDay() + 6) % 7
  const pesci = [...giorni.values()].reduce((s, g) => s + g.pesci, 0)
  const aVuoto = [...giorni.values()].filter((g) => g.pesci === 0).length
  const oggi = inizioGiorno(Date.now())
  const sposta = (n: number) => setMese(new Date(d0.getFullYear(), d0.getMonth() + n, 1).getTime())
  const titolo = meseAnno.format(mese)

  return (
    <div class="calendario">
      <div class="riga" style={{ gap: '4px' }}>
        <button class="tondo" style={{ border: '0', background: 'transparent', width: '36px', height: '36px' }} aria-label="Mese prima" onClick={() => sposta(-1)}><Icona nome="indietro" dimensione={20} /></button>
        <div class="cresce centro">
          <div style={{ fontWeight: 600 }}>{titolo[0].toUpperCase() + titolo.slice(1)}</div>
          <div class="piccolo tenue">
            {giorni.size === 0 ? 'Nessuna uscita' : [giorni.size === 1 ? '1 uscita' : `${giorni.size} uscite`, formato.pesci(pesci), aVuoto ? `${aVuoto} a vuoto` : ''].filter(Boolean).join(' · ')}
          </div>
        </div>
        <button class="tondo" style={{ border: '0', background: 'transparent', width: '36px', height: '36px', visibility: fineMese > oggi ? 'hidden' : 'visible' }}
          aria-label="Mese dopo" onClick={() => sposta(1)}><Icona nome="avanti" dimensione={20} /></button>
      </div>
      <div class="griglia-mese">
        {['L', 'M', 'M', 'G', 'V', 'S', 'D'].map((g, i) => <span key={`t${i}`} class="piccolo tenue">{g}</span>)}
        {Array.from({ length: vuoti }, (_, i) => <span key={`v${i}`} />)}
        {Array.from({ length: nGiorni }, (_, i) => {
          const g = new Date(d0.getFullYear(), d0.getMonth(), i + 1).getTime()
          const p = giorni.get(g)
          const livello = !p ? '' : p.pesci === 0 ? 'vuoto' : p.pesci <= 2 ? 'l1' : p.pesci <= 5 ? 'l2' : 'l3'
          const scelto = giorno === g
          return (
            <button key={g} class={`giorno-mese ${livello} ${scelto ? 'scelto' : ''} ${g === oggi ? 'oggi' : ''}`} disabled={!p}
              aria-label={p ? `${i + 1}: ${p.pesci === 0 ? 'uscita a vuoto' : formato.pesci(p.pesci)}` : undefined}
              aria-pressed={scelto} onClick={() => onGiorno(scelto ? null : g)}>{i + 1}</button>
          )
        })}
      </div>
      <div class="piccolo tenue centro" style={{ marginTop: '4px' }}>Più verde = più pesci · tratteggio = a vuoto · tocca un giorno</div>
    </div>
  )
}
