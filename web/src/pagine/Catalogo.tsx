import { useEffect, useState } from 'preact/hooks'
import { mieCatture, privatiDi } from '../dati/catture'
import {
  altriNomi, caricaCatalogo, cercaSpecie, misuraMinimaTesto, origineCatalogo, specieDa, tagliaComuneTesto, tutteLeSpecie, urlFoto,
  versioneCatalogo, type Aggiornamento, type Specie,
} from '../dati/catalogo'
import { leggiCatture, type CatturaGruppo, type StatoGruppo } from '../dati/gruppo'
import { Giro, Icona, Selettore } from '../ui'
import { pesoScritto, pesoTipicoTesto } from '../dati/peso'
import { MappaCatalogo } from './MappaCatalogo'
import { conFoto, curoIlCatalogo, daSchedare, nomeZip, scarica, persone, raggruppa, ultima, type Voce } from '../dati/schedare'
import { messaggio } from '../dati/supabase'
import { memoriaCatture } from './Classifica'

// ------------------------------------------------------------------ pezzi comuni (Componenti.kt)

/** Piccola etichetta colorata (misura minima, "in stagione"…). */
export function Etichetta({ testo, evidenza, stagione }: { testo: string; evidenza?: boolean; stagione?: boolean }) {
  const [sfondo, colore] = evidenza ? ['var(--arancio-tenue)', 'var(--su-arancio-tenue)']
    : stagione ? ['var(--verde-tenue)', 'var(--su-verde-tenue)'] : ['var(--vetro-pieno)', 'var(--testo-2)']
  return <span style={{ fontSize: '11px', fontWeight: 500, padding: '3px 8px', borderRadius: '6px', background: sfondo, color: colore }}>{testo}</span>
}

function Pillole({ voci }: { voci: string[] }) {
  return (
    <div class="riga" style={{ gap: '8px', flexWrap: 'wrap' }}>
      {voci.map((v) => <span key={v} style={{ padding: '6px 12px', borderRadius: '999px', background: 'var(--verde-tenue)', color: 'var(--su-verde-tenue)', fontSize: '14px', fontWeight: 500 }}>{v}</span>)}
    </div>
  )
}

const INIZIALI_MESI = ['G', 'F', 'M', 'A', 'M', 'G', 'L', 'A', 'S', 'O', 'N', 'D']

/** Striscia dei 12 mesi: pieni quelli migliori, bordato il mese in corso. */
function StrisciaMesi({ migliori }: { migliori: number[] }) {
  const corrente = new Date().getMonth() + 1
  return (
    <div style={{ display: 'grid', gridTemplateColumns: 'repeat(12, 1fr)', gap: '4px' }}>
      {INIZIALI_MESI.map((m, i) => {
        const buono = migliori.includes(i + 1)
        const ora = corrente === i + 1
        return (
          <div key={i} style={{
            aspectRatio: '1', borderRadius: '6px', display: 'grid', placeItems: 'center', fontSize: '12px',
            background: buono ? 'var(--secondario)' : 'var(--vetro-pieno)', color: buono ? 'var(--su-secondario)' : 'var(--testo-2)',
            boxShadow: ora ? 'inset 0 0 0 2px var(--arancio)' : undefined, fontWeight: ora ? 700 : 400,
          }}>{m}</div>
        )
      })}
    </div>
  )
}

function ElencoPuntato({ voci }: { voci: string[] }) {
  return (
    <div class="colonna" style={{ gap: '6px' }}>
      {voci.map((v) => <div key={v} class="riga" style={{ alignItems: 'flex-start', gap: '8px' }}><span style={{ color: 'var(--verde)' }}>•</span><span>{v}</span></div>)}
    </div>
  )
}

function FotoSpecie({ s, stile }: { s: Specie; stile: Record<string, string> }) {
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
  useEffect(() => {
    if (!gruppo) return
    curoIlCatalogo().then((si) => { if (si) return daSchedare(gruppo).then((l) => setNDaSchedare(raggruppa(l).length)) }).catch(() => {})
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

// ------------------------------------------------------------------ da schedare (DaSchedareScreen.kt)

export function DaSchedare({ stato }: { stato: StatoGruppo }) {
  const [voci, setVoci] = useState<Voce[] | null>(null)
  const [errore, setErrore] = useState<string | null>(null)
  const [invio, setInvio] = useState<string | null>(null)
  const [occupato, setOccupato] = useState(false)
  const [curatore, setCuratore] = useState<boolean | null>(null)
  const gruppo = stato.tipo === 'nelGruppo' ? stato.gruppo : null
  useEffect(() => {
    if (!gruppo) return
    curoIlCatalogo().then((si) => {
      setCuratore(si)
      if (si) return daSchedare(gruppo.id).then((l) => setVoci(raggruppa(l)))
    }).catch((e) => setErrore(messaggio(e)))
  }, [gruppo?.id])
  const giorno = (ms: number) => new Date(ms).toLocaleDateString('it-IT', { day: 'numeric', month: 'short' })
  const invia = async () => {
    if (!voci || !gruppo) return
    setOccupato(true)
    try {
      const n = await scarica(voci, gruppo.nome)
      setInvio(`Scaricato ${nomeZip()}: l'elenco e ${n === 1 ? '1 foto' : `${n} foto`}.`)
    } catch (e) {
      setInvio(`Non riesco a preparare il file: ${messaggio(e)}`)
    } finally {
      setOccupato(false)
    }
  }
  return (
    <main class="pagina" style={{ paddingBottom: 'calc(env(safe-area-inset-bottom) + 170px)' }}>
      <header class="testata">
        <button class="tondo" aria-label="Indietro" onClick={() => (history.length > 1 ? history.back() : (location.hash = '#/catalogo'))}><Icona nome="indietro" /></button>
        <h1 style={{ fontSize: '22px' }}>Da schedare</h1>
      </header>
      <p class="tenue" style={{ margin: '0 4px 12px' }}>Specie scritte a mano o sconosciute nelle catture del gruppo. Scaricale (elenco e foto in un file ZIP) per aggiornare il catalogo: quando arrivano le schede nuove, le catture si collegano da sole.</p>
      {!gruppo && <p class="tenue">Entra nel gruppo dalla Classifica per vedere le specie da schedare.</p>}
      {errore && <p style={{ color: 'var(--errore)' }}>{errore}</p>}
      {curatore === false && <p class="tenue">L'elenco delle specie da schedare lo vede solo chi cura il catalogo.</p>}
      {gruppo && curatore !== false && !voci && !errore && <Giro />}
      {voci?.length === 0 && <p class="tenue">Nessuna specie da schedare: tutte le catture hanno la loro scheda.</p>}
      {invio && <p class="piccolo tenue">{invio}</p>}
      <div class="colonna" style={{ gap: '10px' }}>
        {voci?.map((v) => {
          const pesci = v.catture.reduce((t, c) => t + c.numero, 0)
          const foto = conFoto(v)
          return (
            <div key={v.catture[0].id} class="vetro colonna" style={{ padding: '14px', gap: '8px' }}>
              <div>
                <div style={{ fontWeight: 600, fontSize: '17px' }}>{v.nome}</div>
                <div class="piccolo tenue">{[v.catture.length === 1 ? '1 cattura' : `${v.catture.length} catture`, pesci === 1 ? '1 pesce' : `${pesci} pesci`, persone(v).join(', '), `ultima ${giorno(ultima(v))}`].join(' · ')}</div>
              </div>
              {foto.length === 0 && v.sconosciuta && <span class="piccolo" style={{ color: 'var(--errore)' }}>Senza foto: non si può riconoscere.</span>}
              {foto.length > 0 && (
                <div class="riga" style={{ gap: '8px', overflowX: 'auto' }}>
                  {foto.map((c) => {
                    const lato = v.sconosciuta ? '160px' : '96px'
                    return <img key={c.id} src={c.urlFoto} alt={v.nome} style={{ width: lato, height: lato, objectFit: 'cover', borderRadius: '12px', flex: 'none' }} />
                  })}
                </div>
              )}
            </div>
          )
        })}
      </div>
      {!!voci?.length && (
        <button class="bottone tasto-sospeso" style={{ bottom: 'calc(env(safe-area-inset-bottom) + 96px)' }} disabled={occupato} onClick={invia}>
          {occupato ? 'Preparo…' : 'Scarica per il catalogo'}
        </button>
      )}
    </main>
  )
}

// ------------------------------------------------------------------ scheda (SchedaSpecieScreen.kt)

export function SchedaSpecie({ id, stato }: { id?: string; stato: StatoGruppo }) {
  const s = specieDa(id)
  return (
    <main class="pagina" style={{ paddingTop: '0' }}>
      <header class="testata" style={{ paddingTop: 'calc(env(safe-area-inset-top) + 12px)' }}>
        <button class="tondo" aria-label="Indietro" onClick={() => (history.length > 1 ? history.back() : (location.hash = '#/catalogo'))}><Icona nome="indietro" /></button>
        <h1 style={{ fontSize: '22px' }} class="taglia">{s?.nome ?? 'Specie'}</h1>
      </header>
      {!s ? <p class="tenue centro" style={{ padding: '32px' }}>Questa specie non è nel catalogo.</p> : (
        <div class="colonna" style={{ gap: '16px' }}>
          <FotoSpecie s={s} stile={{ width: '100%', aspectRatio: '16 / 10', borderRadius: '24px', objectFit: 'contain' }} />
          <div>
            <div style={{ fontSize: '28px', fontWeight: 650, letterSpacing: '-0.5px' }}>{s.nome}</div>
            {s.scientifico && <div class="tenue" style={{ fontSize: '17px', fontStyle: 'italic' }}>{s.scientifico}</div>}
            {altriNomi(s).length > 0 && <div class="tenue" style={{ fontSize: '15px', marginTop: '2px' }}>Detta anche: {altriNomi(s).join(', ')}</div>}
            {s.descrizione && <p style={{ margin: '8px 0 0', fontSize: '17px' }}>{s.descrizione}</p>}
          </div>

          {(s.protetta || s.regole) && <div class="avviso-scheda regole">
            <strong>{s.protetta ? 'Specie protetta' : 'Regole'}</strong>
            <span>{s.regole ?? 'Non si può tenere: va liberata subito.'}</span>
          </div>}
          {s.attenzione && <div class="avviso-scheda attenzione">
            <strong>Attenzione</strong>
            <span>{s.attenzione}</span>
          </div>}

          <div class="vetro scheda">
            <div class="riga" style={{ alignItems: 'flex-start' }}>
              <Dato etichetta="Misura minima" valore={misuraMinimaTesto(s)} evidenza={s.misuraMinimaCm != null || !!s.protetta} />
              <Dato etichetta="Taglia comune" valore={tagliaComuneTesto(s) ?? '—'} />
            </div>
            {pesoTipicoTesto(s) && <><hr class="divisore" /><Dato etichetta="Peso tipico" valore={pesoTipicoTesto(s)!} /></>}
            {s.habitat && <><hr class="divisore" /><Dato etichetta="Habitat" valore={s.habitat} /></>}
            {s.riproduzione && <><hr class="divisore" /><Dato etichetta="Riproduzione" valore={s.riproduzione} /></>}
          </div>

          {(s.mesiMigliori?.length || s.periodo) && (
            <Sezione titolo="Periodo migliore">
              {!!s.mesiMigliori?.length && <StrisciaMesi migliori={s.mesiMigliori} />}
              {s.periodo && <span>{s.periodo}</span>}
            </Sezione>
          )}
          {!!s.riconoscimento?.length && <Sezione titolo="Come riconoscerla"><ElencoPuntato voci={s.riconoscimento} /></Sezione>}
          {!!s.confusione?.length && <Sezione titolo="Da non confondere con"><Confusione voci={s.confusione} s={s} /></Sezione>}
          {(!!s.tecniche?.length || !!s.consigli?.length) && (
            <Sezione titolo="Tecniche di pesca">
              {!!s.tecniche?.length && <Pillole voci={s.tecniche} />}
              {!!s.consigli?.length && <ElencoPuntato voci={s.consigli} />}
            </Sezione>
          )}
          {!!s.esche?.length && <Sezione titolo="Esche"><Pillole voci={s.esche} /></Sezione>}
          {s.cucina && <Sezione titolo="In cucina"><span>{s.cucina}</span></Sezione>}
          <CattureSpecie specieId={s.id} stato={stato} />
          <CattureGruppoSpecie specieId={s.id} stato={stato} />
          <FotoGruppoSpecie specieId={s.id} stato={stato} />
        </div>
      )}
    </main>
  )
}

/** "Da non confondere con": le specie che sono nel catalogo si aprono toccandole. */
function Confusione({ voci, s }: { voci: string[]; s: Specie }) {
  const tutte = tutteLeSpecie()
  return (
    <div class="vetro" style={{ padding: '0', overflow: 'hidden' }}>
      {voci.map((v, i) => {
        const altra = specieCitata(v, tutte, s.id)
        const due = v.indexOf(':')
        const testo = due > 0 ? <span class="cresce"><b>{v.slice(0, due)}</b>{v.slice(due)}</span> : <span class="cresce">{v}</span>
        const stile = { padding: '10px 12px', gap: '12px', borderTop: i > 0 ? '1px solid var(--contorno)' : undefined }
        return altra ? (
          <a key={v} class="riga" href={`#/catalogo/specie/${altra.id}`} style={{ ...stile, color: 'inherit', textDecoration: 'none' }}>
            <FotoSpecie s={altra} stile={{ width: '56px', height: '40px', borderRadius: '8px', flex: 'none' }} />
            {testo}
            <span class="tenue" style={{ flex: 'none' }}><Icona nome="avanti" dimensione={18} /></span>
          </a>
        ) : (
          <div key={v} class="riga" style={{ ...stile, alignItems: 'flex-start' }}>
            <span style={{ color: 'var(--verde)', width: '56px', textAlign: 'center', flex: 'none' }}>•</span>
            {testo}
          </div>
        )
      })}
    </div>
  )
}

/** In fondo alla scheda: le foto delle catture del gruppo di questa specie (le proprie e quelle condivise). */
function FotoGruppoSpecie({ specieId, stato }: { specieId: string; stato: StatoGruppo }) {
  const [catture, setCatture] = useState<CatturaGruppo[]>([])
  useEffect(() => {
    if (stato.tipo !== 'nelGruppo') return
    leggiCatture((q) => q.eq('gruppo_id', stato.gruppo.id).eq('specie_id', specieId).not('foto_path', 'is', null).order('data_ora', { ascending: false }).limit(60))
      .then((l) => {
        l.forEach((c) => memoriaCatture.set(c.id, c))
        setCatture(l.filter((c) => c.urlFoto && (c.fotoCondivisa || c.profiloId === stato.io)))
      })
      .catch(() => setCatture([]))
  }, [specieId, stato.tipo])
  if (stato.tipo !== 'nelGruppo' || catture.length === 0) return null
  return (
    <Sezione titolo="Foto del gruppo">
      <div class="galleria">
        {catture.map((c) => {
          const mia = c.profiloId === stato.io
          return (
            <a key={c.id} class="foto-galleria" href={mia ? `#/diario/cattura/${c.id}` : `#/catalogo/cattura/${c.id}`}>
              <img src={c.urlFoto} alt="" loading="lazy" />
              <span>{mia ? 'Tu' : c.nome} · {new Date(c.dataOra).toLocaleDateString('it-IT', { day: 'numeric', month: 'short' })}</span>
            </a>
          )
        })}
      </div>
    </Sezione>
  )
}

function Sezione({ titolo, children }: { titolo: string; children: preact.ComponentChildren }) {
  return (
    <section class="colonna" style={{ gap: '10px' }}>
      <div style={{ fontSize: '17px', fontWeight: 600, color: 'var(--verde)' }}>{titolo}</div>
      {children}
    </section>
  )
}

function Dato({ etichetta, valore, evidenza }: { etichetta: string; valore: string; evidenza?: boolean }) {
  return (
    <div class="cresce">
      <div class="piccolo tenue">{etichetta}</div>
      <div style={{ marginTop: '2px', fontSize: '17px', color: evidenza ? 'var(--arancio)' : undefined }}>{valore}</div>
    </div>
  )
}

/**
 * Tabella "Catture del gruppo" della scheda specie (CattureGruppoSpecie.kt): chi, quando, quanti, misura.
 * Una riga apre la cattura con i soli dati che il suo autore ha condiviso.
 */
function CattureGruppoSpecie({ specieId, stato }: { specieId: string; stato: StatoGruppo }) {
  const [catture, setCatture] = useState<CatturaGruppo[] | null>(null)
  useEffect(() => {
    if (stato.tipo !== 'nelGruppo') return
    leggiCatture((q) => q.eq('gruppo_id', stato.gruppo.id).eq('specie_id', specieId).neq('profilo_id', stato.io).gt('numero', 0).order('data_ora', { ascending: false }))
      .then((l) => { l.forEach((c) => memoriaCatture.set(c.id, c)); setCatture(l) })
      .catch(() => setCatture([]))
  }, [specieId, stato.tipo])
  if (stato.tipo !== 'nelGruppo') return null
  const colonne = { gridTemplateColumns: '1.1fr 1.1fr 0.45fr 0.8fr', display: 'grid', gap: '6px', padding: '10px 12px' }
  return (
    <Sezione titolo="Catture del gruppo">
      {catture === null ? <Giro /> : catture.length === 0 ? (
        <span class="tenue">Nessun compagno di gruppo ha ancora preso questa specie.</span>
      ) : (
        <div class="vetro" style={{ padding: '0', overflow: 'hidden' }}>
          <div style={{ ...colonne, fontWeight: 600, fontSize: '14px' }}><span>Data</span><span>Chi</span><span>N.</span><span>Misura</span></div>
          {catture.map((c) => (
            <a key={c.id} href={`#/catalogo/cattura/${c.id}`} style={{ ...colonne, borderTop: '1px solid var(--contorno)', color: 'inherit', textDecoration: 'none', fontSize: '14px' }}>
              <span>{new Date(c.dataOra).toLocaleDateString('it-IT')}</span><span class="taglia">{c.nome}</span><span>{c.numero}</span>
              <span>{[c.lunghezzaCm != null ? `${String(c.lunghezzaCm).replace('.', ',')} cm` : null, c.pesoKg != null ? pesoScritto(c.pesoKg) : null].filter(Boolean).join(' · ') || '—'}</span>
            </a>
          ))}
          <div style={{ ...colonne, borderTop: '1px solid var(--contorno)', fontWeight: 600, fontSize: '14px' }}>
            <span>Totale</span><span /><span>{catture.reduce((t, c) => t + c.numero, 0)}</span><span />
          </div>
        </div>
      )}
    </Sezione>
  )
}

/** Tabella "Le tue catture" della scheda specie: data, numero, luogo, note (CattureSpecie.kt). */
function CattureSpecie({ specieId, stato }: { specieId: string; stato: StatoGruppo }) {
  const [catture, setCatture] = useState<CatturaGruppo[] | null>(null)
  useEffect(() => {
    if (stato.tipo !== 'nelGruppo') { setCatture([]); return }
    mieCatture(stato.gruppo.id)
      .then((l) => { l.forEach((c) => memoriaCatture.set(c.id, c)); setCatture(l.filter((c) => c.specieId === specieId)) })
      .catch(() => setCatture([]))
  }, [specieId, stato.tipo])
  const colonne = { gridTemplateColumns: '1.1fr 0.45fr 1.1fr 1fr', display: 'grid', gap: '6px', padding: '10px 12px' }
  return (
    <Sezione titolo="Le tue catture">
      {catture === null ? <Giro /> : catture.length === 0 ? (
        <span class="tenue">Nessuna cattura nel diario per questa specie.</span>
      ) : (
        <div class="vetro" style={{ padding: '0', overflow: 'hidden' }}>
          <div style={{ ...colonne, fontWeight: 600, fontSize: '14px' }}><span>Data</span><span>N.</span><span>Luogo</span><span>Note</span></div>
          {catture.map((c) => {
            const p = privatiDi(c.id)
            return (
              <a key={c.id} href={`#/diario/cattura/${c.id}`} style={{ ...colonne, borderTop: '1px solid var(--contorno)', color: 'inherit', textDecoration: 'none', fontSize: '14px' }}>
                <span>{new Date(c.dataOra).toLocaleDateString('it-IT')}</span><span>{c.numero}</span>
                <span class="taglia">{p.luogo ?? '—'}</span><span class="taglia">{p.note ?? ''}</span>
              </a>
            )
          })}
          <div style={{ ...colonne, borderTop: '1px solid var(--contorno)', fontWeight: 600, fontSize: '14px' }}>
            <span>Totale</span><span>{catture.reduce((t, c) => t + c.numero, 0)}</span><span /><span />
          </div>
        </div>
      )}
    </Sezione>
  )
}

