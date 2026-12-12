import { useEffect, useState } from 'preact/hooks'
import { nomeSpecie, specieDa, urlFoto } from '../dati/catalogo'
import { inCoda, mieCatture, privatiDi, salvaCattura, svuotaCoda } from '../dati/catture'
import {
  catturaUscita, chiaveSpecie, filtra, giorniDiPesca, NESSUN_FILTRO, quantiFiltri, recordDi, salvaUscita, senzaDate, sincronizzaUscite,
  uscitaDi, uscitaInCorso, usciteLocali, USCITA_DIMENTICATA_MS, type FiltriDiario, type Uscita,
} from '../dati/diario'
import { salvaCsv } from '../dati/esporta'
import type { CatturaGruppo, StatoGruppo } from '../dati/gruppo'
import { messaggio } from '../dati/supabase'
import { Avviso, FotoCattura, Giro, Icona, Selettore, Testata, formato } from '../ui'
import { CondizioniDiario } from './CondizioniDiario'
import { FiltriScelti, RicercaDiario, TendinaDiario } from './FiltriDiario'
import { BarraUscita, FineUscita, InizioUscita } from './Uscita'
import { useInterazioni } from '../dati/social'

const giornoBreve = new Intl.DateTimeFormat('it-IT', { day: 'numeric', month: 'short', year: 'numeric' })

/** Il diario, come nell'app Android: catture per giorno, totali per specie e condizioni migliori. */
export function Diario({ stato }: { stato: StatoGruppo }) {
  const [catture, setCatture] = useState<CatturaGruppo[] | null>(null)
  const [inAttesa, setInAttesa] = useState(0)
  const [errore, setErrore] = useState<string | null>(null)
  const [vista, setVista] = useState<Vista>(() => (sessionStorage.getItem('diario-vista') as Vista | null) ?? 'catture')
  const [ricerca, setRicerca] = useState('')
  const [filtri, setFiltri] = useState<FiltriDiario>(() => {
    try { return { ...NESSUN_FILTRO, ...JSON.parse(sessionStorage.getItem('diario-filtri') ?? '') } } catch { return NESSUN_FILTRO }
  })
  const [tendina, setTendina] = useState(false)
  const [uscite, setUscite] = useState(usciteLocali)
  const uscita = uscitaInCorso(uscite)
  const [foglio, setFoglio] = useState<'inizio' | 'fine' | null>(null)
  const [salvo, setSalvo] = useState(false)
  const [avviso, setAvviso] = useState(() => { const a = sessionStorage.getItem('diario-avviso'); sessionStorage.removeItem('diario-avviso'); return a })
  const gruppo = stato.tipo === 'nelGruppo' ? stato.gruppo.id : null
  // Pallino sulle proprie catture con commenti o reazioni nuovi.
  const { novita } = useInterazioni(stato.tipo === 'nelGruppo' ? stato.io : null)

  const carica = async () => {
    if (!gruppo) return
    setErrore(null)
    try {
      await svuotaCoda()
      setInAttesa((await inCoda()).length)
      setCatture(await mieCatture(gruppo))
    } catch (e) {
      setInAttesa((await inCoda().catch(() => [])).length)
      setErrore(messaggio(e))
    }
  }
  useEffect(() => { carica() }, [gruppo])
  // Le uscite arrivano dal server: quelle fatte sull'app compaiono anche qui.
  useEffect(() => { if (gruppo) sincronizzaUscite().then(setUscite).catch(() => {}) }, [gruppo])
  // Uscita lasciata aperta da ore: si chiede se era finita (una volta per apertura).
  useEffect(() => {
    if (catture && uscita && Date.now() - uscita.inizio > USCITA_DIMENTICATA_MS && sessionStorage.getItem('uscita-chiesta') !== uscita.id) {
      sessionStorage.setItem('uscita-chiesta', uscita.id)
      setFoglio('fine')
    }
  }, [catture, uscita?.id])

  const cambiaVista = (v: Vista) => { setVista(v); sessionStorage.setItem('diario-vista', v) }
  const cambiaFiltri = (f: FiltriDiario) => { setFiltri(f); sessionStorage.setItem('diario-filtri', JSON.stringify(f)) }
  const inizia = (u: Uscita) => { setUscite(salvaUscita(u)); setFoglio(null) }
  async function chiudiUscita(fine: number) {
    if (!uscita || !gruppo || !catture) return
    setSalvo(true)
    try {
      // Nessun pesce: l'uscita si registra senza catture, con posto e meteo dell'inizio.
      if (catturaUscita(uscita, catture, fine).length === 0) {
        await salvaCattura({
          specieId: null, specieLibera: null, numero: 0, rilasciati: false, lunghezzaCm: null, pesoKg: null, dataOra: uscita.inizio,
          tecnica: uscita.tecnica, esca: uscita.esca, luogo: uscita.luogo, note: '', lat: uscita.lat, lon: uscita.lon,
          posizioneCondivisa: false, foto: null, fotoCondivisa: false,
        }, gruppo)
      }
      setUscite(salvaUscita({ ...uscita, fine }))
      setFoglio(null)
      carica()
    } catch (e) {
      setErrore(messaggio(e))
      setFoglio(null)
    } finally {
      setSalvo(false)
    }
  }

  if (stato.tipo === 'caricamento') return <main class="pagina"><Giro /></main>
  if (!gruppo) {
    return (
      <main class="pagina">
        <Testata titolo="Diario" />
        <div class="vetro scheda colonna centro">
          <div class="icona-grande"><Icona nome="diario" /></div>
          <span>Per registrare le catture entra prima nel gruppo.</span>
          <a class="bottone" href="#/classifica" style={{ textDecoration: 'none' }}>Vai alla Classifica</a>
        </div>
      </main>
    )
  }

  const base = catture ? senzaDate(catture, filtri, ricerca) : []
  const visibili = catture ? filtra(catture, filtri, ricerca) : []
  const quanti = quantiFiltri(filtri)
  const filtrato = quanti > 0 || !!ricerca.trim()

  return (
    <main class="pagina" style={{ paddingBottom: `calc(env(safe-area-inset-bottom) + ${uscita ? 250 : 170}px)` }}>
      <Testata titolo="Diario">
        {catture && catture.length > 0 && (
          <button class="tondo" aria-label="Esporta in CSV" onClick={() => salvaCsv(catture)}><Icona nome="scarica" /></button>
        )}
      </Testata>
      <div class="colonna" style={{ gap: '8px' }}>
        <Selettore voci={[['catture', 'Catture'], ['specie', 'Per specie'], ['condizioni', 'Condizioni']]} scelta={vista} onScegli={cambiaVista} />
        {avviso && (
          <button class="vetro scheda riga" style={{ background: 'var(--verde-tenue)', color: 'var(--su-verde-tenue)', padding: '12px 14px' }} onClick={() => setAvviso(null)}>
            <span style={{ fontSize: '26px' }}>🏆</span>
            <b class="cresce">{avviso}</b>
            <Icona nome="chiudi" dimensione={18} />
          </button>
        )}
        {inAttesa > 0 && <Avviso testo={`${inAttesa === 1 ? '1 cattura aspetta' : `${inAttesa} catture aspettano`} la connessione: partono appena c'è rete. Tocca per riprovare.`} onTocco={carica} />}
        {errore && <Avviso testo={`${errore} · tocca per riprovare`} onTocco={carica} />}
        {!catture && !errore && <Giro />}
        {catture?.length === 0 && (
          <div class="centro colonna" style={{ padding: '32px' }}>
            <div class="icona-grande"><Icona nome="diario" /></div>
            <b>Il diario è vuoto</b>
            <span class="tenue">Registra la prima cattura con il bottone qui sotto, o tocca "Sono a pesca" quando arrivi al posto.</span>
          </div>
        )}
        {catture && catture.length > 0 && (
          <div style={{ marginTop: '4px' }}>
            <RicercaDiario ricerca={ricerca} onRicerca={setRicerca} quanti={quanti} aperta={tendina} onApri={() => setTendina(!tendina)} />
            {tendina && (
              <TendinaDiario catture={catture} base={base} filtri={filtri} onFiltri={cambiaFiltri} risultati={visibili.length} onChiudi={() => setTendina(false)} />
            )}
            {!tendina && quanti > 0 && <div style={{ marginTop: '10px' }}><FiltriScelti catture={catture} filtri={filtri} onFiltri={cambiaFiltri} /></div>}
          </div>
        )}
        {catture && catture.length > 0 && filtrato && visibili.length === 0 && (
          <div class="centro colonna" style={{ padding: '24px' }}>
            <span class="tenue">Nessuna cattura con questi filtri.</span>
            <button class="bottone tonale" onClick={() => { cambiaFiltri(NESSUN_FILTRO); setRicerca('') }}>Togli i filtri</button>
          </div>
        )}
        {visibili.length > 0 && vista === 'catture' && (
          <PerGiorno catture={visibili} uscite={uscite} novita={novita} />
        )}
        {visibili.length > 0 && vista === 'specie' && <PerSpecie catture={visibili} tutte={catture!} />}
        {visibili.length > 0 && vista === 'condizioni' && <CondizioniDiario catture={visibili} />}
      </div>
      {uscita && catture ? (
        <BarraUscita uscita={uscita} catture={catture} onFine={() => setFoglio('fine')} />
      ) : (
        <>
          <button class="fab fab-sinistra" aria-label="Sono a pesca" onClick={() => setFoglio('inizio')}>
            <Icona nome="amo" /><span class="lungo">Sono a pesca</span><span class="corto">A pesca</span>
          </button>
          <a class="fab fab-destra" aria-label="Nuova cattura" href="#/diario/nuova">
            <Icona nome="piu" /><span class="lungo">Nuova cattura</span><span class="corto">Cattura</span>
          </a>
        </>
      )}
      {foglio === 'inizio' && <InizioUscita catture={catture ?? []} onInizia={inizia} onChiudi={() => setFoglio(null)} />}
      {foglio === 'fine' && uscita && catture && (
        <FineUscita uscita={uscita} catture={catture} salvo={salvo} onRiprendi={() => setFoglio(null)} onChiudi={chiudiUscita} />
      )}
    </main>
  )
}

type Vista = 'catture' | 'specie' | 'condizioni'

function PerGiorno({ catture, uscite, novita }: { catture: CatturaGruppo[]; uscite: Uscita[]; novita: Set<string> }) {
  const giorni: { chiave: string; voci: CatturaGruppo[] }[] = []
  catture.forEach((c) => {
    const k = new Date(c.dataOra).toDateString()
    const g = giorni[giorni.length - 1]
    if (g?.chiave === k) g.voci.push(c)
    else giorni.push({ chiave: k, voci: [c] })
  })
  return (
    <>
      {giorni.map((g) => {
        // Le catture fatte con "Sono a pesca" stanno insieme in un riquadro dell'uscita.
        const blocchi: { uscita?: Uscita; voci: CatturaGruppo[] }[] = []
        g.voci.forEach((c) => {
          const u = uscitaDi(c, uscite)
          const ultimo = blocchi[blocchi.length - 1]
          if (u && ultimo?.uscita === u) ultimo.voci.push(c)
          else blocchi.push({ uscita: u, voci: [c] })
        })
        return (
          <div key={g.chiave} class="colonna" style={{ gap: '8px' }}>
            <div class="riga" style={{ padding: '12px 2px 2px' }}>
              <span class="cresce" style={{ color: 'var(--verde)', fontWeight: 600, fontSize: '15px' }}>{formato.giornoLungo(g.voci[0].dataOra)}</span>
              <span class="piccolo tenue">{formato.pesci(g.voci.reduce((s, c) => s + c.numero, 0))}</span>
            </div>
            {blocchi.map((b) => b.uscita ? (
              <div key={`u${b.uscita.id}`} class="riquadro-uscita colonna">
                <div class="riga" style={{ gap: '8px', padding: '2px 4px' }}>
                  <span style={{ color: 'var(--verde)', display: 'grid' }}><Icona nome="amo" dimensione={18} /></span>
                  <span class="cresce taglia" style={{ fontWeight: 600, fontSize: '14px' }}>
                    {b.uscita.fine == null ? 'Uscita in corso' : 'Uscita'}{b.uscita.luogo ? ` · ${b.uscita.luogo}` : ''}
                  </span>
                  <span class="piccolo tenue" style={{ whiteSpace: 'nowrap' }}>
                    {formato.ora(b.uscita.inizio)}{b.uscita.fine == null ? '' : `–${formato.ora(b.uscita.fine)}`} · {formato.pesci(b.voci.reduce((s, c) => s + c.numero, 0))}
                  </span>
                </div>
                {b.voci.map((c) => <Riga key={c.id} c={c} nuova={novita.has(c.id)} />)}
              </div>
            ) : b.voci.map((c) => <Riga key={c.id} c={c} nuova={novita.has(c.id)} />))}
          </div>
        )
      })}
    </>
  )
}

const Etichetta = ({ testo }: { testo: string }) => (
  <span class="piccolo" style={{ padding: '2px 8px', borderRadius: '999px', background: 'var(--verde-tenue)', color: 'var(--su-verde-tenue)' }}>{testo}</span>
)

function Riga({ c, nuova }: { c: CatturaGruppo; nuova: boolean }) {
  const specie = specieDa(c.specieId)
  const nome = nomeSpecie(c.specieId, c.specieLibera, c.numero)
  const vuota = c.numero === 0
  const luogo = privatiDi(c.id).luogo
  const miniatura = urlFoto(specie)
  return (
    <a class="vetro riga" href={`#/diario/cattura/${c.id}`} style={{ padding: '10px' }}>
      <div style={{ width: '72px', height: '56px', borderRadius: '8px', overflow: 'hidden', background: 'var(--vetro-pieno)', display: 'grid', placeItems: 'center', flex: 'none', color: 'var(--testo-2)' }}>
        {c.fotoPath ? <FotoCattura c={c} alt="" loading="lazy" style={{ width: '100%', height: '100%', objectFit: 'cover' }} />
          : miniatura ? <img src={miniatura} alt="" loading="lazy" style={{ width: '100%', height: '100%', objectFit: 'cover' }} /> : <Icona nome={vuota ? 'vuoto' : 'pesce'} />}
      </div>
      <div class="cresce">
        <div class="riga" style={{ gap: 0 }}>
          <span class="taglia" style={{ fontWeight: 600, fontSize: '17px' }}>{nome}</span>
          {nuova && <span class="pallino" aria-label="commenti o reazioni nuovi" />}
        </div>
        <div class="piccolo tenue taglia">{[formato.ora(c.dataOra), luogo, c.esca].filter(Boolean).join(' · ')}</div>
        {((!specie && !vuota) || c.rilasciati > 0) && (
          <div class="riga" style={{ gap: '6px', marginTop: '4px' }}>
            {!specie && !vuota && <Etichetta testo="Da schedare" />}
            {c.rilasciati > 0 && <Etichetta testo="Rilasciati" />}
          </div>
        )}
      </div>
      {!vuota && <span style={{ fontSize: '20px', fontWeight: 600, color: 'var(--verde)', paddingLeft: '8px' }}>× {c.numero}</span>}
    </a>
  )
}

function PerSpecie({ catture: elenco, tutte }: { catture: CatturaGruppo[]; tutte: CatturaGruppo[] }) {
  // Le uscite senza catture non hanno specie.
  const catture = elenco.filter((c) => c.numero > 0)
  const gruppi = new Map<string, { c: CatturaGruppo; voci: CatturaGruppo[]; pesci: number; ultima: number }>()
  catture.forEach((c) => {
    const k = chiaveSpecie(c)
    const v = gruppi.get(k) ?? { c, voci: [], pesci: 0, ultima: 0 }
    v.voci.push(c)
    v.pesci += c.numero
    v.ultima = Math.max(v.ultima, c.dataOra)
    gruppi.set(k, v)
  })
  const totale = catture.reduce((s, c) => s + c.numero, 0)
  const uscite = giorniDiPesca(elenco).length
  return (
    <div style={{ paddingTop: '8px' }}>
      <p class="tenue" style={{ margin: '0 2px 8px' }}>{formato.pesci(totale)} in {uscite === 1 ? '1 uscita' : `${uscite} uscite`}, {gruppi.size} specie</p>
      {[...gruppi.entries()].sort(([, a], [, b]) => b.pesci - a.pesci || b.ultima - a.ultima).map(([k, g]) => {
        const specie = specieDa(g.c.specieId)
        // Il record è sempre su tutto il diario, anche con i filtri.
        const r = recordDi(tutte, k)
        const record = [r.pesoKg != null ? `${formato.numero(r.pesoKg)} kg` : '', r.lunghezzaCm != null ? `${formato.numero(r.lunghezzaCm)} cm` : ''].filter(Boolean).join(' · ')
        const giorni = giorniDiPesca(g.voci).length
        return (
          <a key={k} class="riga" href={specie ? `#/diario/specie/${specie.id}` : undefined}
            style={{ padding: '12px 2px', borderBottom: '1px solid var(--contorno)', color: 'inherit', textDecoration: 'none' }}>
            <div class="cresce">
              <div class="riga" style={{ gap: '8px', flexWrap: 'wrap', rowGap: '4px' }}>
                <span style={{ fontWeight: 600, fontSize: '17px' }}>{nomeSpecie(g.c.specieId, g.c.specieLibera)}</span>
                {!specie && <Etichetta testo="Da schedare" />}
                {record && <span class="etichetta-record">🏆 {record}</span>}
              </div>
              <div class="piccolo tenue">{giorni === 1 ? '1 uscita' : `${giorni} uscite`} · ultima {giornoBreve.format(g.ultima)}</div>
            </div>
            <span style={{ fontSize: '24px', fontWeight: 600, color: 'var(--verde)' }}>{g.pesci}</span>
            <span style={{ color: specie ? 'var(--testo-2)' : 'transparent' }}><Icona nome="avanti" dimensione={20} /></span>
          </a>
        )
      })}
    </div>
  )
}
