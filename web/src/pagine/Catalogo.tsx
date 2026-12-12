import { useEffect, useState } from 'preact/hooks'
import { mieCatture } from '../dati/catture'
import {
  caricaCatalogo, cercaSpecie, origineCatalogo, tutteLeSpecie, urlFoto, versioneCatalogo, type Aggiornamento, type Specie,
} from '../dati/catalogo'
import { type StatoGruppo } from '../dati/gruppo'
import { Giro, Icona, Selettore } from '../ui'
import { MappaCatalogo } from './MappaCatalogo'
import { curoIlCatalogo, daSchedare, raggruppa } from '../dati/schedare'

// ------------------------------------------------------------------ pezzi comuni (Componenti.kt)

/** Piccola etichetta colorata (misura minima, "in stagione"…). */
export function Etichetta({ testo, evidenza, stagione }: { testo: string; evidenza?: boolean; stagione?: boolean }) {
  const [sfondo, colore] = evidenza ? ['var(--arancio-tenue)', 'var(--su-arancio-tenue)']
    : stagione ? ['var(--verde-tenue)', 'var(--su-verde-tenue)'] : ['var(--vetro-pieno)', 'var(--testo-2)']
  return <span style={{ fontSize: '11px', fontWeight: 500, padding: '3px 8px', borderRadius: '6px', background: sfondo, color: colore }}>{testo}</span>
}

export function FotoSpecie({ s, stile }: { s: Specie; stile: Record<string, string> }) {
  const u = urlFoto(s)
  return (
    <div style={{ ...stile, background: 'var(--vetro-pieno)', display: 'grid', placeItems: 'center', overflow: 'hidden', color: 'var(--testo-2)' }}>
      {u ? <img src={u} alt={s.nome} style={{ width: '100%', height: '100%', objectFit: stile.objectFit ?? 'cover' }} /> : <Icona nome="amo" />}
    </div>
  )
}

// ------------------------------------------------------------------ elenco (CatalogoScreen.kt)

type Filtro = 'stagione' | 'presa' | 'maiPresa' | 'minima'
const FILTRI: [Filtro, string][] = [['stagione', 'In stagione'], ['presa', 'Già presa'], ['maiPresa', 'Mai presa'], ['minima', 'Con misura minima']]

/** Le tecniche del catalogo, dalla più usata. */
function tecnicheDi(tutte: Specie[]) {
  const conto = new Map<string, number>()
  tutte.forEach((s) => s.tecniche?.forEach((t) => conto.set(t, (conto.get(t) ?? 0) + 1)))
  return [...conto].sort((a, b) => b[1] - a[1] || a[0].localeCompare(b[0])).map(([t]) => t)
}

/**
 * La specie del catalogo di cui parla una voce di "Da non confondere con": il nome prima dei due punti
 * ("Occhiata: ...", "Ombrina e corvina: ...") oppure il nome scientifico tra parentesi.
 */
export function specieCitata(voce: string, tutte: Specie[], esclusa: string): Specie | undefined {
  const testa = voce.split(':')[0].toLowerCase()
  const parti = testa.replace(/\([^)]*\)/g, '').split(/,| e /).map((p) => p.trim())
  const altre = tutte.filter((s) => s.id !== esclusa)
  const esatta = altre.find((s) => parti.includes(s.nome.toLowerCase()) || (!!s.scientifico && testa.includes(s.scientifico.toLowerCase())))
  if (esatta) return esatta
  // Un nome generico di una parola ("Sarago", "Pagello") vale se nel catalogo c'è una sola specie che comincia così.
  for (const p of parti.filter((x) => x && !x.includes(' '))) {
    const simili = altre.filter((s) => s.nome.toLowerCase().startsWith(p + ' '))
    if (simili.length === 1) return simili[0]
  }
  return undefined
}

export function Catalogo({ stato: statoGruppo }: { stato: StatoGruppo }) {
  const [ricerca, setRicerca] = useState('')
  const [sezione, setSezione] = useState<'specie' | 'mappa'>(() => (sessionStorage.getItem('catalogo-sezione') as 'mappa') ?? 'specie')
  const scegli = (v: 'specie' | 'mappa') => { setSezione(v); sessionStorage.setItem('catalogo-sezione', v) }
  const [nDaSchedare, setNDaSchedare] = useState(0)
  const gruppo = statoGruppo.tipo === 'nelGruppo' ? statoGruppo.gruppo.id : null
  const io = statoGruppo.tipo === 'nelGruppo' ? statoGruppo.io : null
  useEffect(() => {
    if (!gruppo || !io) return
    curoIlCatalogo().then((si) => { if (si) return daSchedare(io, gruppo).then((l) => setNDaSchedare(raggruppa(l).length)) }).catch(() => {})
  }, [gruppo])
  const [agg, setAgg] = useState<Aggiornamento>({ tipo: 'maiControllato' })
  const [, setGiro] = useState(0)
  const aggiorna = async () => {
    setAgg({ tipo: 'inCorso' })
    setAgg(await caricaCatalogo())
    setGiro((n) => n + 1)
  }
  useEffect(() => { aggiorna() }, [])

  // Filtri rapidi: si combinano tra loro e restano finché non si chiude la scheda del browser.
  const [filtri, setFiltri] = useState<{ f: Filtro[]; t: string | null }>(() => {
    try { return JSON.parse(sessionStorage.getItem('catalogo-filtri') ?? '') } catch { return { f: [], t: null } }
  })
  const [tendina, setTendina] = useState(false)
  const cambiaFiltri = (n: { f: Filtro[]; t: string | null }) => {
    setFiltri(n)
    sessionStorage.setItem('catalogo-filtri', JSON.stringify(n))
  }
  const tocca = (x: Filtro) => {
    const opposto: Partial<Record<Filtro, Filtro>> = { presa: 'maiPresa', maiPresa: 'presa' }
    const f = filtri.f.includes(x) ? filtri.f.filter((y) => y !== x) : [...filtri.f.filter((y) => y !== opposto[x]), x]
    cambiaFiltri({ ...filtri, f })
  }
  // Le specie che ho già preso (dal diario arrivato al server).
  const [prese, setPrese] = useState<Set<string> | null>(null)
  useEffect(() => {
    if (!gruppo) return
    mieCatture(gruppo).then((l) => setPrese(new Set(l.filter((c) => c.numero > 0 && c.specieId).map((c) => c.specieId!)))).catch(() => {})
  }, [gruppo])

  const tutte = tutteLeSpecie()
  const cercate = cercaSpecie(tutte, ricerca)
  const versione = versioneCatalogo()
  const stato = agg.tipo === 'aggiornato' ? 'aggiornato ora da GitHub' : agg.tipo === 'giaAggiornato' ? 'aggiornato'
    : agg.tipo === 'errore' ? `offline · ${agg.messaggio.toLowerCase()}` : agg.tipo === 'inCorso' ? 'controllo aggiornamenti…'
    : origineCatalogo() === 'cache' ? 'copia salvata' : ''
  const mese = new Date().getMonth() + 1
  const tecniche = tecnicheDi(tutte)
  const risultati = cercate.filter((s) =>
    (!filtri.f.includes('stagione') || !!s.mesiMigliori?.includes(mese))
    && (!filtri.f.includes('minima') || s.misuraMinimaCm != null || !!s.protetta)
    && (!filtri.f.includes('presa') || !!prese?.has(s.id))
    && (!filtri.f.includes('maiPresa') || (!!prese && !prese.has(s.id)))
    && (!filtri.t || !!s.tecniche?.some((t) => t === filtri.t || t.startsWith(filtri.t + ' '))))
  const quanti = filtri.f.length + (filtri.t ? 1 : 0)
  const filtrato = quanti > 0

  return (
    <main class="pagina">
      <header class="testata">
        <h1>Catalogo</h1>
        {sezione === 'specie' && (agg.tipo === 'inCorso' ? <div class="giro" style={{ margin: '0 9px', width: '24px', height: '24px' }} />
          : <button class="tondo" aria-label="Controlla aggiornamenti" onClick={aggiorna}><Icona nome="aggiorna" /></button>)}
      </header>
      <div style={{ marginBottom: '10px' }}>
        <Selettore<'specie' | 'mappa'> voci={[['specie', 'Specie'], ['mappa', 'Mappa']]} scelta={sezione} onScegli={scegli} />
      </div>
      {sezione === 'mappa' ? <MappaCatalogo stato={statoGruppo} /> : <>
      <div class="riga vetro" style={{ borderRadius: '28px', padding: '0 6px 0 16px', height: '54px' }}>
        <span class="tenue"><Icona nome="cerca" /></span>
        <input class="cresce" style={{ border: '0', background: 'transparent', outline: 'none', fontSize: '17px', height: '50px' }}
          placeholder="Cerca per nome, tecnica o esca" value={ricerca} onInput={(e) => setRicerca(e.currentTarget.value)} />
        {ricerca && <button class="tondo" style={{ border: '0', background: 'transparent' }} aria-label="Cancella ricerca" onClick={() => setRicerca('')}><Icona nome="chiudi" dimensione={20} /></button>}
        {tutte.length > 0 && (
          <button class={`tondo bottone-filtri ${tendina ? 'aperta' : ''}`} aria-label="Filtri" aria-expanded={tendina} onClick={() => setTendina(!tendina)}>
            <Icona nome="filtri" />
            {quanti > 0 && <span class="conto-filtri">{quanti}</span>}
          </button>
        )}
      </div>
      {tutte.length > 0 && tendina && (
        <div class="vetro tendina-filtri">
          <div class="piccolo tenue">Mostra solo</div>
          <div class="filtri">
            {FILTRI.filter(([f]) => prese || (f !== 'presa' && f !== 'maiPresa')).map(([f, testo]) => (
              <button key={f} class={`filtro ${filtri.f.includes(f) ? 'attivo' : ''}`} aria-pressed={filtri.f.includes(f)} onClick={() => tocca(f)}>{testo}</button>
            ))}
          </div>
          <div class="piccolo tenue">Tecnica</div>
          <div class="filtri">
            {tecniche.map((t) => (
              <button key={t} class={`filtro ${filtri.t === t ? 'attivo' : ''}`} aria-pressed={filtri.t === t}
                onClick={() => cambiaFiltri({ ...filtri, t: filtri.t === t ? null : t })}>{t}</button>
            ))}
          </div>
          <div class="riga" style={{ gap: '10px', marginTop: '4px' }}>
            {filtrato && <button class="bottone testo" style={{ flex: '1 1 0' }} onClick={() => cambiaFiltri({ f: [], t: null })}>Togli i filtri</button>}
            <button class="bottone" style={{ flex: '1 1 0', whiteSpace: 'nowrap' }} onClick={() => setTendina(false)}>
              {risultati.length === 1 ? 'Mostra 1 specie' : `Mostra ${risultati.length} specie`}
            </button>
          </div>
        </div>
      )}
      {/* A tendina chiusa restano in vista i filtri scelti: la ✕ toglie quello. */}
      {tutte.length > 0 && !tendina && filtrato && (
        <div class="filtri" style={{ marginTop: '10px' }}>
          {FILTRI.filter(([f]) => filtri.f.includes(f)).map(([f, testo]) => (
            <button key={f} class="filtro attivo togli-uno" aria-label={`Togli ${testo}`} onClick={() => tocca(f)}>{testo} <Icona nome="chiudi" dimensione={14} /></button>
          ))}
          {filtri.t && <button class="filtro attivo togli-uno" aria-label={`Togli ${filtri.t}`} onClick={() => cambiaFiltri({ ...filtri, t: null })}>{filtri.t} <Icona nome="chiudi" dimensione={14} /></button>}
        </div>
      )}
      <div class="riga piccolo tenue taglia" style={{ padding: '8px 4px', gap: '6px' }}>
        <Icona nome={agg.tipo === 'errore' || agg.tipo === 'maiControllato' ? 'nuvola' : 'nuvolaOk'} dimensione={16} />
        <span class="taglia">{[versione ? `Versione ${versione}` : 'Nessun catalogo', filtrato ? `${risultati.length} di ${tutte.length} specie` : `${tutte.length} specie`, stato].filter(Boolean).join(' · ')}</span>
      </div>
      {tutte.length === 0 && agg.tipo === 'inCorso' && <Giro />}
      {tutte.length === 0 && agg.tipo !== 'inCorso' && <p class="tenue" style={{ padding: '16px' }}>Il catalogo è vuoto. Tocca l'icona in alto per scaricarlo da GitHub.</p>}
      {tutte.length > 0 && cercate.length === 0 && <p class="tenue" style={{ padding: '16px' }}>Nessuna specie trovata per "{ricerca}".</p>}
      {cercate.length > 0 && risultati.length === 0 && (
        <div class="colonna centro" style={{ padding: '16px', gap: '10px', alignItems: 'center' }}>
          <span class="tenue">Nessuna specie con questi filtri.</span>
          <button class="bottone tonale" onClick={() => cambiaFiltri({ f: [], t: null })}>Togli i filtri</button>
        </div>
      )}
      <div class="colonna" style={{ gap: '10px' }}>
        {!ricerca && !filtrato && nDaSchedare > 0 && (
          <a class="vetro riga" href="#/catalogo/da-schedare" style={{ padding: '14px', gap: '12px', background: 'var(--verde-tenue)', color: 'var(--su-verde-tenue)' }}>
            <Icona nome="domanda" />
            <div class="cresce">
              <div style={{ fontWeight: 600 }}>{nDaSchedare === 1 ? '1 specie da schedare' : `${nDaSchedare} specie da schedare`}</div>
              <div class="piccolo">Catture del gruppo senza scheda nel catalogo</div>
            </div>
            <Icona nome="avanti" dimensione={20} />
          </a>
        )}
        {risultati.map((s) => (
          <a key={s.id} class="vetro riga" href={`#/catalogo/specie/${s.id}`} style={{ padding: '10px', gap: '14px' }}>
            <FotoSpecie s={s} stile={{ width: '104px', height: '72px', borderRadius: '10px', flex: 'none' }} />
            <div class="cresce">
              <div class="taglia" style={{ fontWeight: 600, fontSize: '17px' }}>{s.nome}</div>
              <div class="tenue taglia" style={{ fontStyle: 'italic' }}>{s.scientifico}</div>
              <div class="riga" style={{ gap: '6px', marginTop: '6px' }}>
                <Etichetta testo={s.protetta ? 'Protetta' : s.misuraMinimaCm != null ? `Min ${s.misuraMinimaCm} cm` : 'Nessuna minima'} evidenza={s.misuraMinimaCm != null || !!s.protetta} />
                {s.mesiMigliori?.includes(mese) && <Etichetta testo="In stagione" stagione />}
              </div>
            </div>
          </a>
        ))}
      </div>
      </>}
    </main>
  )
}
