import L from 'leaflet'
import { useEffect, useLayoutEffect, useMemo, useRef, useState } from 'preact/hooks'
import { aggiornaPesi, calcolaIndice, livello, MALUS, momentiMigliori, TESTO_MOTIVO, type Finestra, type VoceIndice } from '../dati/indice'
import { haMare, previsione, statoMarea, tendenzaPressione, type OraMeteo, type PrevisioneMeteo } from '../dati/meteo'
import { episodioForte, mareAgitato, precedenti, sullaCosta, TESTO_COSTA, tipoCosta, titoloEpisodio, type Episodio, type Precedenti } from '../dati/condizioni'
import { emojiTempo, descrizioneTempo, pioggiaTesto, tempoDelGiorno } from '../dati/tempo'
import { eliminaSpot, salvaSpot, tuttiGliSpot, type Spot } from '../dati/spot'
import { coloreIndice, GraficoIndice, GraficoOrario, testoIndice, type Segno } from '../grafici'
import { iconaSegnaposto, nuovaMappa } from '../mappa'
import { SoleELuna } from '../orologio'
import { Icona, formato } from '../ui'
import { SceltaPunto } from './SceltaPunto'

/** Il posto di cui si guarda il meteo (LuogoScelto in MeteoViewModel.kt). */
type Luogo =
  | { tipo: 'attuale' }
  | { tipo: 'spot'; spot: Spot }
  | { tipo: 'punto'; nome: string; lat: number; lon: number }

const nomeLuogo = (l: Luogo) => (l.tipo === 'attuale' ? 'Posizione attuale' : l.tipo === 'spot' ? l.spot.nome : l.nome)

/** Ricorda il luogo scelto tra un'apertura e l'altra. */
function luogoSalvato(): Luogo {
  try {
    const l = JSON.parse(localStorage.getItem('meteo-luogo') ?? 'null') as Luogo | null
    if (l?.tipo === 'spot') return tuttiGliSpot().some((s) => s.id === l.spot.id) ? l : { tipo: 'attuale' }
    return l ?? { tipo: 'attuale' }
  } catch {
    return { tipo: 'attuale' }
  }
}

type Problema = 'senzaPermesso' | 'senzaPosizione' | null

const sezione = (s: string) => s[0].toUpperCase() + s.slice(1)
const n0 = (v: number) => v.toLocaleString('it-IT', { maximumFractionDigits: 0 })
const n1 = (v: number) => v.toLocaleString('it-IT', { minimumFractionDigits: 1, maximumFractionDigits: 1 })
const segno = (v: number) => `${v > 0 ? '+' : ''}${v.toLocaleString('it-IT', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`

/** Direzione di provenienza del vento in otto settori, con il nome tradizionale. */
export function nomeVento(gradi: number): string {
  const nomi = ['N · Tramontana', 'NE · Grecale', 'E · Levante', 'SE · Scirocco', 'S · Ostro', 'SO · Libeccio', 'O · Ponente', 'NO · Maestrale']
  return nomi[Math.floor((((gradi % 360) + 360 + 22) % 360) / 45)]
}

/** Scheda Meteo, copia di MeteoScreen.kt. */
export function Meteo() {
  const [luogo, setLuogo] = useState<Luogo>(luogoSalvato)
  const [spot, setSpot] = useState<Spot[]>(tuttiGliSpot)
  const [coord, setCoord] = useState<{ lat: number; lon: number } | null>(null)
  const [p, setP] = useState<PrevisioneMeteo | null>(null)
  const [indice, setIndice] = useState<VoceIndice[]>([])
  const [caricamento, setCaricamento] = useState(true)
  const [vecchia, setVecchia] = useState(false)
  const [errore, setErrore] = useState<string | null>(null)
  const [problema, setProblema] = useState<Problema>(null)
  const [mappaGrande, setMappaGrande] = useState(false)
  const giro = useRef(0)

  const carica = async (forza = false, l: Luogo = luogo) => {
    const mio = ++giro.current
    setCaricamento(true); setErrore(null); setProblema(null)
    let lat: number, lon: number
    if (l.tipo === 'spot') ({ lat, lon } = l.spot)
    else if (l.tipo === 'punto') ({ lat, lon } = l)
    else {
      const pos = await new Promise<GeolocationPosition | GeolocationPositionError>((ok) =>
        navigator.geolocation ? navigator.geolocation.getCurrentPosition(ok, ok, { timeout: 15000, maximumAge: 300000 }) : ok({ code: 2 } as GeolocationPositionError))
      if (mio !== giro.current) return
      if (!('coords' in pos)) {
        setCaricamento(false)
        setProblema(pos.code === 1 ? 'senzaPermesso' : 'senzaPosizione')
        return
      }
      lat = pos.coords.latitude; lon = pos.coords.longitude
    }
    setCoord({ lat, lon })
    const esito = await previsione(lat, lon, forza)
    if (mio !== giro.current) return
    setP(esito.previsione)
    setIndice(esito.previsione ? calcolaIndice(esito.previsione) : [])
    setVecchia(esito.vecchia)
    setErrore(esito.errore)
    setCaricamento(false)
  }

  const scegli = (l: Luogo) => {
    localStorage.setItem('meteo-luogo', JSON.stringify(l))
    setLuogo(l)
    setP(null)
    setIndice([])
    carica(false, l)
  }

  useEffect(() => {
    carica()
    // Pesi nuovi da GitHub: l'indice si ricalcola.
    aggiornaPesi().then((cambiati) => { if (cambiati) setP((x) => { if (x) setIndice(calcolaIndice(x)); return x }) })
  }, [])

  return (
    <main class="pagina">
      <header class="testata">
        <h1>Meteo</h1>
        {caricamento ? <div class="giro" style={{ margin: '0 9px', width: '24px', height: '24px' }} />
          : <button class="tondo" aria-label="Aggiorna" onClick={() => carica(true)}><Icona nome="aggiorna" /></button>}
      </header>

      <div class="colonna" style={{ gap: '16px' }}>
        <MappaLuogo luogo={luogo} coord={coord} spot={spot} problema={problema}
          onScegli={scegli}
          onMappaGrande={() => setMappaGrande(true)}
          onSpotCambiati={() => setSpot(tuttiGliSpot())} />

        {problema === 'senzaPermesso' ? (
          <Avviso testo="Per il meteo della posizione attuale serve il permesso di posizione. In alternativa scegli un luogo sulla mappa o uno spot salvato." pulsante="Consenti posizione" onClick={() => carica()} />
        ) : problema === 'senzaPosizione' ? (
          <Avviso testo="Non riesco a trovare la posizione. Controlla che il GPS sia acceso." pulsante="Riprova" onClick={() => carica()} />
        ) : !p && caricamento ? (
          <div class="giro" />
        ) : !p ? (
          <Avviso testo={errore ?? 'Meteo non disponibile'} pulsante="Riprova" onClick={() => carica(true)} />
        ) : (
          <Pianificazione p={p} indice={indice} offline={vecchia || errore != null} />
        )}
      </div>

      {mappaGrande && (
        <SceltaPunto
          iniziale={coord ? { lat: coord.lat, lon: coord.lon, nome: nomeLuogo(luogo), spot: luogo.tipo === 'spot' ? luogo.spot : undefined, attuale: luogo.tipo === 'attuale' } : undefined}
          suggerimento="Tocca la mappa dove vuoi pescare" testoConferma="Vedi meteo" testoSalva="Salva e vedi meteo"
          onChiudi={() => setMappaGrande(false)}
          onScegli={(q) => {
            setMappaGrande(false)
            setSpot(tuttiGliSpot())
            scegli(q.spot ? { tipo: 'spot', spot: q.spot } : q.attuale ? { tipo: 'attuale' } : { tipo: 'punto', nome: q.nome ?? 'Punto sulla mappa', lat: q.lat, lon: q.lon })
          }} />
      )}
    </main>
  )
}

// ------------------------------------------------------------------ mappa in alto (MappaLuogo.kt)

function MappaLuogo({ luogo, coord, spot, problema, onScegli, onMappaGrande, onSpotCambiati }: {
  luogo: Luogo; coord: { lat: number; lon: number } | null; spot: Spot[]; problema: Problema
  onScegli: (l: Luogo) => void; onMappaGrande: () => void; onSpotCambiati: () => void
}) {
  const el = useRef<HTMLDivElement>(null)
  const mappa = useRef<L.Map | undefined>(undefined)
  const segno = useRef<L.Marker | undefined>(undefined)
  const strato = useRef<L.LayerGroup | undefined>(undefined)
  const ultimoCentro = useRef<string>('')
  const [dialogo, setDialogo] = useState(false)
  const scegliRef = useRef(onScegli)
  scegliRef.current = onScegli

  useEffect(() => {
    const m = nuovaMappa(el.current!, true, 'topright')
    m.setView([42, 12.5], 5.5)
    strato.current = L.layerGroup().addTo(m)
    // Tieni premuto sulla mappa: meteo di quel punto.
    m.on('contextmenu', (e: L.LeafletMouseEvent) => {
      navigator.vibrate?.(20)
      scegliRef.current({ tipo: 'punto', nome: 'Punto sulla mappa', lat: e.latlng.lat, lon: e.latlng.lng })
    })
    mappa.current = m
    return () => m.remove()
  }, [])

  // Spot salvati, toccabili.
  useEffect(() => {
    strato.current?.clearLayers()
    spot.forEach((s) => L.marker([s.lat, s.lon], { icon: iconaSegnaposto('#B5542A', 30), title: s.nome })
      .on('click', () => scegliRef.current({ tipo: 'spot', spot: s })).addTo(strato.current!))
  }, [spot])

  // Segnaposto del luogo scelto; si ricentra solo quando cambia luogo.
  useEffect(() => {
    const m = mappa.current
    if (!m || !coord) return
    if (!segno.current) segno.current = L.marker([coord.lat, coord.lon], { icon: iconaSegnaposto('#2E7D74', 40), zIndexOffset: 1000 }).addTo(m)
    else segno.current.setLatLng([coord.lat, coord.lon])
    const chiave = `${coord.lat.toFixed(4)},${coord.lon.toFixed(4)}`
    if (ultimoCentro.current !== chiave) {
      if (ultimoCentro.current) m.flyTo([coord.lat, coord.lon], 12, { duration: 0.6 })
      else m.setView([coord.lat, coord.lon], 12)
      ultimoCentro.current = chiave
    }
  }, [coord?.lat, coord?.lon])

  const punto = luogo.tipo === 'punto' ? luogo : null
  return (
    <div class="colonna" style={{ gap: '8px' }}>
      <div class="vetro" style={{ height: '240px', padding: '0', overflow: 'hidden', position: 'relative' }}>
        <div ref={el} style={{ position: 'absolute', inset: '0' }} />
        <div style={{ position: 'absolute', top: '10px', left: '10px', zIndex: 1000, maxWidth: 'calc(100% - 20px)' }}>
          <TendinaLuoghi luogo={luogo} spot={spot} coord={coord} onScegli={onScegli} onSpotCambiati={onSpotCambiati} />
        </div>
        <div style={{ position: 'absolute', bottom: '10px', left: '10px', zIndex: 1000 }}>
          <PulsanteMappa icona="cerca" descrizione="Cerca e apri la mappa grande" onClick={onMappaGrande} />
        </div>
        <div class="colonna" style={{ position: 'absolute', bottom: '10px', right: '10px', zIndex: 1000, gap: '8px', alignItems: 'center' }}>
          {coord && luogo.tipo !== 'attuale' && (
            <PulsanteMappa icona="posto" descrizione="Torna al luogo scelto" onClick={() => mappa.current?.flyTo([coord.lat, coord.lon], 12, { duration: 0.6 })} />
          )}
          <PulsanteMappa icona="mirino" descrizione="Meteo della posizione attuale" onClick={() => {
            // Se la posizione non era stata trovata (o manca il permesso), il bottone riprova.
            if (luogo.tipo === 'attuale' && !problema && coord) mappa.current?.flyTo([coord.lat, coord.lon], 12, { duration: 0.6 })
            else onScegli({ tipo: 'attuale' })
          }} />
        </div>
      </div>
      {punto && (
        <div class="riga">
          <span class="cresce tenue" style={{ paddingLeft: '4px' }}>Punto non salvato</span>
          <button class="bottone tonale" style={{ width: 'auto', height: '40px', padding: '0 16px' }} onClick={() => setDialogo(true)}>
            <Icona nome="segnalibro" dimensione={18} /> Salva spot
          </button>
        </div>
      )}
      {dialogo && punto && (
        <DialogoNuovoSpot iniziale={punto.nome !== 'Punto sulla mappa' ? punto.nome : ''} onChiudi={() => setDialogo(false)}
          onSalva={(nome) => {
            const s = salvaSpot(nome, punto.lat, punto.lon)
            setDialogo(false)
            onSpotCambiati()
            onScegli({ tipo: 'spot', spot: s })
          }} />
      )}
    </div>
  )
}

function PulsanteMappa({ icona, descrizione, onClick }: { icona: string; descrizione: string; onClick: () => void }) {
  return (
    <button aria-label={descrizione} onClick={onClick} style={{
      width: '42px', height: '42px', borderRadius: '50%', border: '0', display: 'grid', placeItems: 'center', cursor: 'pointer',
      padding: '0', margin: '0', boxSizing: 'border-box', flex: 'none', appearance: 'none', WebkitAppearance: 'none',
      background: 'var(--vetro-pieno)', color: 'var(--verde)', boxShadow: '0 2px 6px rgba(0,0,0,.25)',
    }}><Icona nome={icona} dimensione={22} /></button>
  )
}

/** Il nome del luogo sulla mappa: toccandolo si apre l'elenco degli spot e delle altre scelte. */
function TendinaLuoghi({ luogo, spot, coord, onScegli, onSpotCambiati }: {
  luogo: Luogo; spot: Spot[]; coord: { lat: number; lon: number } | null; onScegli: (l: Luogo) => void; onSpotCambiati: () => void
}) {
  const [aperta, setAperta] = useState(false)
  return (
    <div style={{ position: 'relative' }}>
      <button onClick={() => setAperta((v) => !v)} class="riga" style={{
        display: 'flex', gap: '8px', padding: '8px 6px 8px 12px', borderRadius: '999px', border: '0', cursor: 'pointer',
        background: 'var(--vetro-pieno)', boxShadow: '0 2px 6px rgba(0,0,0,.25)', maxWidth: '100%',
      }}>
        <span style={{ color: 'var(--verde)' }}><Icona nome={luogo.tipo === 'attuale' ? 'mirino' : luogo.tipo === 'spot' ? 'segnalibro' : 'posto'} dimensione={18} /></span>
        <span class="taglia" style={{ fontWeight: 500, fontSize: '14px', maxWidth: '200px' }}>{nomeLuogo(luogo)}</span>
        <Icona nome="giu" dimensione={20} />
      </button>
      {aperta && (
        <div class="suggerimenti" style={{ position: 'absolute', top: '46px', left: '0', minWidth: '250px', boxShadow: 'var(--ombra)' }}>
          <div class="piccolo tenue" style={{ padding: '8px 16px 6px' }}>{spot.length === 0 ? 'Nessuno spot salvato' : 'I tuoi spot'}</div>
          {spot.map((s) => (
            <div key={s.id} class="riga" style={{ borderBottom: '1px solid var(--contorno)' }}>
              <button class="cresce riga" style={{ display: 'flex', border: '0' }} onClick={() => { setAperta(false); onScegli({ tipo: 'spot', spot: s }) }}>
                <span style={{ color: 'var(--arancio)' }}><Icona nome="segnalibro" dimensione={20} /></span> {s.nome}
              </button>
              <button aria-label={`Elimina ${s.nome}`} style={{ border: '0', width: '48px' }} onClick={() => {
                eliminaSpot(s.id); onSpotCambiati()
                if (luogo.tipo === 'spot' && luogo.spot.id === s.id) onScegli({ tipo: 'attuale' })
              }}><Icona nome="cestino" dimensione={20} /></button>
            </div>
          ))}
          {coord && (
            <button class="riga" style={{ display: 'flex' }} onClick={() => { setAperta(false); window.open(`https://www.windy.com/?${coord.lat.toFixed(4)},${coord.lon.toFixed(4)},11`, '_blank') }}>
              <Icona nome="esterno" dimensione={20} /> Apri in Windy
            </button>
          )}
          <div class="piccolo tenue" style={{ padding: '8px 16px 10px' }}>Suggerimento: tieni premuto sulla mappa<br />per vedere il meteo di quel punto.</div>
        </div>
      )}
    </div>
  )
}

function DialogoNuovoSpot({ iniziale, onChiudi, onSalva }: { iniziale: string; onChiudi: () => void; onSalva: (nome: string) => void }) {
  const [nome, setNome] = useState(iniziale)
  const campo = useRef<HTMLInputElement>(null)
  useEffect(() => { campo.current?.focus() }, [])
  return (
    <div class="dialogo-fondo" style={{ zIndex: 2000 }} onClick={onChiudi}>
      <form class="dialogo colonna" onClick={(e) => e.stopPropagation()} onSubmit={(e) => { e.preventDefault(); if (nome.trim()) onSalva(nome) }}>
        <b style={{ fontSize: '18px' }}>Nuovo spot</b>
        <input ref={campo} class="campo" placeholder="Es. Diga Barcola" value={nome} onInput={(e) => setNome(e.currentTarget.value)} />
        <button class="bottone" disabled={!nome.trim()}>Salva</button>
        <button type="button" class="bottone testo" onClick={onChiudi}>Annulla</button>
      </form>
    </div>
  )
}

// ------------------------------------------------------------------ pianificazione

interface Giorno { chiave: string; data: Date; ore: OraMeteo[]; indice: VoceIndice[]; massimo: number; migliori: Finestra[] }

const giornoLocale = (ms: number) => { const d = new Date(ms); return `${d.getFullYear()}-${d.getMonth()}-${d.getDate()}` }
const nomeGiornoBreve = new Intl.DateTimeFormat('it-IT', { weekday: 'short', day: 'numeric' })

function Pianificazione({ p, indice, offline }: { p: PrevisioneMeteo; indice: VoceIndice[]; offline: boolean }) {
  const adessoSec = Date.now() / 1000
  const oggi = new Date(); oggi.setHours(0, 0, 0, 0)
  const domani = new Date(oggi); domani.setDate(oggi.getDate() + 1)
  const ieri = new Date(oggi); ieri.setDate(oggi.getDate() - 1)
  // Si possono scegliere anche i 7 giorni passati.
  const primo = new Date(oggi); primo.setDate(oggi.getDate() - 7)

  const giorni = useMemo<Giorno[]>(() => {
    const perOra = new Map(indice.map((v) => [v.t, v]))
    const mappa = new Map<string, OraMeteo[]>()
    p.ore.forEach((o) => {
      if (o.t * 1000 < primo.getTime()) return
      const k = giornoLocale(o.t * 1000)
      mappa.set(k, [...(mappa.get(k) ?? []), o])
    })
    const lista = [...mappa.entries()].map(([chiave, ore]) => {
      const ind = ore.flatMap((o) => (perOra.has(o.t) ? [perOra.get(o.t)!] : []))
      const d = new Date(ore[0].t * 1000); d.setHours(0, 0, 0, 0)
      return { chiave, data: d, ore, indice: ind, massimo: Math.max(0, ...ind.map((v) => v.valore)), migliori: momentiMigliori(ind) }
    }).filter((g) => g.ore.length >= 12)
    return [...lista.filter((g) => g.data < oggi), ...lista.filter((g) => g.data >= oggi).slice(0, 7)]
  }, [p, indice])
  // Si parte da oggi: i giorni passati sono a sinistra, da scorrere.
  const indiceOggi = Math.max(0, giorni.findIndex((gg) => gg.data.getTime() === oggi.getTime()))

  const [giornoScelto, setGiornoScelto] = useState(indiceOggi)
  useEffect(() => setGiornoScelto(indiceOggi), [p.lat, p.lon])
  const fila = useRef<HTMLDivElement>(null)
  useLayoutEffect(() => {
    const f = fila.current
    const casella = f?.children[indiceOggi] as HTMLElement | undefined
    if (f && casella) f.scrollLeft = casella.offsetLeft - f.offsetLeft - 16
  }, [p.lat, p.lon, giorni.length > 0])
  const g = giorni[Math.min(giornoScelto, giorni.length - 1)]

  const oraIniziale = (gg: Giorno) => {
    if (!gg) return 0
    if (gg.data.getTime() === oggi.getTime()) return Math.max(0, gg.ore.map((o) => o.t <= adessoSec).lastIndexOf(true))
    const m = [...gg.migliori].sort((a, b) => b.picco - a.picco)[0]
    const i = m ? gg.ore.findIndex((o) => o.t === m.da) : -1
    return i >= 0 ? i : 6
  }
  const [oraScelta, setOraScelta] = useState(() => oraIniziale(g))
  useEffect(() => setOraScelta(oraIniziale(g)), [g?.chiave, p])

  if (!g || !giorni.some((gg) => gg.data >= oggi)) return <Avviso testo="La previsione salvata è scaduta. Collegati a internet per aggiornarla." />

  const sel = Math.min(Math.max(oraScelta, 0), g.ore.length - 1)
  const o = g.ore[sel]
  const v = g.indice[sel]
  const maree = p.maree.filter((m) => g.ore[0].t <= m.t && m.t < g.ore[g.ore.length - 1].t + 3600)
  const episodio = episodioForte(p, adessoSec)
  // Pioggia e mare dei giorni prima: oggi fino ad adesso, gli altri giorni fino alla mezzanotte.
  const eOggi = g.data.getTime() === oggi.getTime()
  const prima = precedenti(p, eOggi ? Math.floor(adessoSec / 3600) * 3600 : g.ore[0].t)
  const nome = (d: Date) => d.getTime() === oggi.getTime() ? 'Oggi' : d.getTime() === domani.getTime() ? 'Domani' : d.getTime() === ieri.getTime() ? 'Ieri' : sezione(nomeGiornoBreve.format(d))

  return (
    <>
      {offline && (
        <div class="riga piccolo tenue" style={{ gap: '6px' }}>
          <Icona nome="nuvola" dimensione={16} /> Offline · dati delle {formato.ora(p.scaricata)} del {new Date(p.scaricata).toLocaleDateString('it-IT')}
        </div>
      )}

      {/* Mare mosso o vento forte in arrivo (o in corso): dipende da adesso, non dal giorno scelto. */}
      {episodio && <AvvisoForte e={episodio} oggi={oggi} />}

      {/* Giorni con il loro indice massimo, tutte le caselle uguali. */}
      <div ref={fila} style={{ display: 'flex', gap: '8px', overflowX: 'auto', margin: '0 -16px', padding: '0 16px', scrollbarWidth: 'none' }}>
        {giorni.map((gg, i) => {
          const vento = Math.max(...gg.ore.map((x) => x.ventoKn ?? -1))
          return (
            <button key={gg.chiave} class="vetro" onClick={() => setGiornoScelto(i)} style={{
              width: '78px', flex: 'none', padding: '10px 0', borderRadius: '18px', textAlign: 'center',
              background: i === giornoScelto ? 'var(--verde-tenue)' : undefined, color: i === giornoScelto ? 'var(--su-verde-tenue)' : undefined,
            }}>
              <div style={{ fontWeight: 500, fontSize: '14px' }}>{nome(gg.data)}</div>
              <div style={{ width: '36px', height: '36px', borderRadius: '50%', margin: '6px auto 4px', display: 'grid', placeItems: 'center', fontWeight: 700, fontSize: '14px', background: coloreIndice(gg.massimo), color: testoIndice(gg.massimo) }}>{gg.massimo}</div>
              <div class="piccolo tenue" style={{ fontSize: '11px', whiteSpace: 'nowrap' }}>{[emojiTempo(tempoDelGiorno(gg.ore)), vento >= 0 ? `${n0(vento)} kn` : null].filter(Boolean).join(' ')}</div>
            </button>
          )
        })}
      </div>

      <MomentiMigliori g={g} onScegli={(f) => setOraScelta(Math.max(0, g.ore.findIndex((x) => x.t === f.da)))} />

      <div class="colonna" style={{ gap: '4px' }}>
        <div class="riga">
          <span class="cresce" style={{ fontWeight: 500, fontSize: '15px' }}>Indice di attività</span>
          <span style={{ fontWeight: 600, fontSize: '15px', color: 'var(--secondario)' }}>{v ? `${formato.ora(v.t * 1000)} · ${v.valore}/100` : ''}</span>
        </div>
        <GraficoIndice voci={g.indice} selezionata={sel} onSeleziona={setOraScelta} />
        {v && v.motivi.length > 0 && <span class="piccolo tenue">{sezione(v.motivi.map((m) => TESTO_MOTIVO[m]).join(' · '))}</span>}
      </div>

      {prima && <GiorniPrima c={prima} oggi={eOggi} />}

      <Riepilogo p={p} o={o} adesso={g.data.getTime() === oggi.getTime() && o.t <= adessoSec && adessoSec - o.t < 3600} />

      <SoleELuna inizio={g.ore[0].t * 1000} lat={p.lat} lon={p.lon} selezionata={o.t * 1000} />

      {maree.length > 0 && (
        <div class="colonna" style={{ gap: '6px' }}>
          <span style={{ fontWeight: 500, fontSize: '15px' }}>Maree</span>
          <div class="riga" style={{ gap: '8px', flexWrap: 'wrap' }}>
            {maree.map((m) => (
              <button key={m.t} class="chip" onClick={() => setOraScelta(Math.max(0, g.ore.map((x) => x.t <= m.t).lastIndexOf(true)))}>
                {m.tipo === 'ALTA' ? 'Alta' : 'Bassa'} {formato.ora(m.t * 1000)} ({segno(m.livello)} m)
              </button>
            ))}
          </div>
        </div>
      )}

      <Grafici ore={g.ore} maree={maree} mare={haMare(p)} sel={sel} onSel={setOraScelta} />

      <p class="piccolo tenue" style={{ margin: '0' }}>
        L'indice segue la teoria solunare: il valore del giorno dipende dalla fase lunare (alto vicino a luna nuova e piena, basso ai quarti), le ore migliori sono quelle con luna al transito o al sorgere e tramonto, alba, tramonto e cambio di marea; pressione in calo, onde e vento tolgono punti. Non è una legge scientifica: è un aiuto per scegliere giorno e ora. I pesi si regolano nel file config/indice.json del progetto.
      </p>
      <p class="piccolo tenue" style={{ margin: '0' }}>
        Dati meteo e mare Open-Meteo. Il livello del mare include marea e pressione su una griglia di circa 8 km: va bene per scegliere l'ora, non per la navigazione.
        {!haMare(p) && ' Qui non ci sono dati marini (punto sulla terraferma): scegli un punto in mare vicino alla costa.'}
      </p>
    </>
  )
}

function MomentiMigliori({ g, onScegli }: { g: Giorno; onScegli: (f: Finestra) => void }) {
  return (
    <div class="vetro scheda colonna" style={{ gap: '10px', background: 'var(--secondario-tenue)', color: 'var(--su-secondario-tenue)' }}>
      <div>
        <div style={{ fontWeight: 500, fontSize: '15px' }}>Momenti migliori · {formato.giornoLungo(g.ore[0].t * 1000)}</div>
        <div>Attività del giorno: {livello(g.massimo)} ({g.massimo}/100)</div>
      </div>
      {g.migliori.length === 0 && <span>Giornata debole: nessuna fascia sopra la media.</span>}
      {g.migliori.map((f) => {
        const positivi = f.motivi.filter((m) => !MALUS.includes(m))
        const negativi = f.motivi.filter((m) => MALUS.includes(m))
        return (
          <button key={f.da} class="riga" onClick={() => onScegli(f)} style={{ display: 'flex', border: '0', background: 'transparent', color: 'inherit', textAlign: 'left', padding: '4px 0', cursor: 'pointer' }}>
            <span style={{ width: '40px', height: '40px', borderRadius: '50%', flex: 'none', display: 'grid', placeItems: 'center', fontWeight: 700, background: coloreIndice(f.picco), color: testoIndice(f.picco) }}>{f.picco}</span>
            <span class="colonna" style={{ gap: '0' }}>
              <span style={{ fontSize: '17px', fontWeight: 600 }}>{formato.ora(f.da * 1000)} – {formato.ora(f.a * 1000)}</span>
              {positivi.length > 0 && <span class="piccolo">{sezione(positivi.map((m) => TESTO_MOTIVO[m]).join(', '))}</span>}
              {negativi.length > 0 && <span class="piccolo" style={{ color: 'var(--errore)' }}>Attenzione: {negativi.map((m) => TESTO_MOTIVO[m]).join(', ')}</span>}
            </span>
          </button>
        )
      })}
    </div>
  )
}

function Grafici({ ore, maree, mare, sel, onSel }: { ore: OraMeteo[]; maree: PrevisioneMeteo['maree']; mare: boolean; sel: number; onSel: (i: number) => void }) {
  const segni: Segno[] = maree.map((m) => ({ indice: Math.max(0, ore.map((o) => o.t <= m.t).lastIndexOf(true)), etichetta: m.tipo === 'ALTA' ? 'A' : 'B' }))
  return (
    <>
      <GraficoOrario titolo="Vento (nodi)" ore={ore} valore={(o) => o.ventoKn} formato={(v) => `${n0(v)} kn`} coloreVar="--verde" selezionata={sel} onSeleziona={onSel}
        secondario={(o) => o.raffiche} etichettaSecondario="raffiche" daZero />
      <GraficoOrario titolo="Probabilità di pioggia" ore={ore} valore={(o) => o.probPioggia ?? null} formato={(v) => `${n0(v)}%`} coloreVar="--verde" selezionata={sel} onSeleziona={onSel} daZero />
      {mare && <GraficoOrario titolo="Onde (m)" ore={ore} valore={(o) => o.onde} formato={(v) => `${n1(v)} m`} coloreVar="--secondario" selezionata={sel} onSeleziona={onSel} daZero />}
      {mare && <GraficoOrario titolo="Marea (livello del mare)" ore={ore} valore={(o) => o.livelloMare} formato={(v) => `${segno(v)} m`} coloreVar="--arancio" selezionata={sel} onSeleziona={onSel}
        segni={segni} formatoAsse={(v) => (v === 0 ? '0 m' : `${v > 0 ? '+' : ''}${n1(v)} m`)} />}
      <GraficoOrario titolo="Pressione (hPa)" ore={ore} valore={(o) => o.pressione} formato={(v) => `${n0(v)} hPa`} coloreVar="--testo-2" selezionata={sel} onSeleziona={onSel} />
      {mare && <GraficoOrario titolo="Temperatura dell'acqua" ore={ore} valore={(o) => o.tempAcqua} formato={(v) => `${n1(v)} °C`} coloreVar="--secondario" selezionata={sel} onSeleziona={onSel} />}
      <GraficoOrario titolo="Temperatura dell'aria" ore={ore} valore={(o) => o.tempAria} formato={(v) => `${n0(v)} °C`} coloreVar="--arancio" selezionata={sel} onSeleziona={onSel} />
    </>
  )
}

const nomeGiornoLungo = new Intl.DateTimeFormat('it-IT', { weekday: 'long', day: 'numeric' })

/** "oggi alle 15", "domani alle 9", "sabato 12 alle 9". */
function quando(tSec: number, oggi: Date): string {
  const d = new Date(tSec * 1000)
  const g0 = new Date(d); g0.setHours(0, 0, 0, 0)
  const giorni = Math.round((g0.getTime() - oggi.getTime()) / 86400000)
  const giorno = giorni === 0 ? 'oggi' : giorni === 1 ? 'domani' : nomeGiornoLungo.format(d)
  return `${giorno} alle ${d.getHours()}`
}

function AvvisoForte({ e, oggi }: { e: Episodio; oggi: Date }) {
  const forteForte = mareAgitato(e) || (e.ventoMax ?? 0) >= 28
  const fine = quando(e.a + 3600, oggi)
  const inizio = quando(e.da, oggi)
  const [giornoDa, oraDa] = inizio.split(' alle ')
  const [giornoA, oraA] = fine.split(' alle ')
  const periodo = e.inCorso && e.oltre ? 'In corso, per tutti i giorni della previsione'
    : e.inCorso ? `In corso, fino a ${fine}`
      : e.oltre ? `Da ${inizio} in poi`
        : giornoDa === giornoA ? `${sezione(giornoDa)} dalle ${oraDa} alle ${oraA}`
          : `Da ${inizio} a ${fine}`
  const valori = [e.ondeMax != null ? `onde fino a ${n1(e.ondeMax)} m` : null,
    e.ventoMax != null ? `vento fino a ${n0(e.ventoMax)} kn${e.raffiche != null ? ` (raffiche ${n0(e.raffiche)})` : ''}` : null].filter(Boolean).join(' · ')
  return (
    <div class={`avviso-scheda ${forteForte ? 'regole' : 'attenzione'}`}>
      <strong>{titoloEpisodio(e)}</strong>
      <span>{periodo}</span>
      {valori && <span style={{ fontSize: '13px' }}>{sezione(valori)}</span>}
    </div>
  )
}

function GiorniPrima({ c, oggi }: { c: Precedenti; oggi: boolean }) {
  const parti = [c.pioggiaMm != null ? (c.pioggiaMm < 0.5 ? 'niente pioggia' : `pioggia ${n0(c.pioggiaMm)} mm`) : null,
    c.ondeMax != null ? `onde fino a ${n1(c.ondeMax)} m` : null, c.ventoMax != null ? `vento fino a ${n0(c.ventoMax)} kn` : null]
  return (
    <div class="vetro scheda colonna" style={{ gap: '4px' }}>
      <span style={{ fontWeight: 500, fontSize: '15px' }}>{oggi ? 'Ultimi 3 giorni' : 'Nei 3 giorni prima'}</span>
      <span>{sezione(parti.filter(Boolean).join(' · '))}</span>
      <span class="piccolo" style={{ color: c.torbida ? 'var(--arancio)' : 'var(--testo-2)' }}>
        {c.torbida ? 'Acqua probabilmente torbida sottocosta: meglio esche visibili o odorose' : 'Acqua probabilmente limpida'}
      </span>
    </div>
  )
}

function Riepilogo({ p, o, adesso }: { p: PrevisioneMeteo; o: OraMeteo; adesso: boolean }) {
  const ms = o.t * 1000
  const tendenza = tendenzaPressione(p, o.t)
  const marea = statoMarea(p, o.t)
  return (
    <div class="vetro scheda colonna" style={{ gap: '12px', background: 'var(--verde-tenue)', color: 'var(--su-verde-tenue)' }}>
      <span style={{ fontWeight: 500 }}>{adesso ? 'Adesso' : `${formato.giornoLungo(ms)}, ${formato.ora(ms)}`}</span>
      {/* Tipo di tempo: riga sempre presente, così la scheda non cambia altezza. */}
      <div class="riga">
        <span style={{ fontSize: '30px', width: '36px', textAlign: 'center', lineHeight: 1 }} aria-hidden="true">{emojiTempo(o.codiceTempo, o.diGiorno ?? true) ?? '—'}</span>
        <div>
          <div style={{ fontSize: '17px', fontWeight: 600 }}>{descrizioneTempo(o.codiceTempo) ?? '—'}</div>
          <div>{pioggiaTesto(o) ?? 'Pioggia: —'}</div>
        </div>
      </div>
      <div class="riga">
        {/* La freccia indica dove va il vento: direzione di provenienza + 180°. */}
        <svg viewBox="0 0 24 24" width="36" height="36" style={{ transform: `rotate(${((o.direzioneVento ?? 0) + 180) % 360}deg)` }} aria-hidden="true">
          <path d="M12 2L4.5 20.3l.7.7L12 18l6.8 3l.7-.7z" fill="currentColor" />
        </svg>
        <div>
          <div style={{ fontSize: '28px', fontWeight: 650 }}>{o.ventoKn != null ? `${n0(o.ventoKn)} nodi` : '—'}</div>
          <div>{[o.direzioneVento != null ? nomeVento(o.direzioneVento) : null, o.raffiche != null ? `raffiche ${n0(o.raffiche)}` : null].filter(Boolean).join(' · ')}</div>
          {/* Vicino alla costa: il vento arriva da terra o dal mare? Riga sempre presente. */}
          {sullaCosta(p.mare) && <div>{(() => { const t = tipoCosta(p.mare, o.direzioneVento); return t ? TESTO_COSTA[t] : '—' })()}</div>}
        </div>
      </div>
      <div class="riga" style={{ alignItems: 'flex-start' }}>
        <Valore etichetta="Onde" valore={o.onde != null ? `${n1(o.onde)} m${o.periodoOnde != null ? ` · ${n0(o.periodoOnde)} s` : ''}` : null} />
        <Valore etichetta="Acqua" valore={o.tempAcqua != null ? `${n1(o.tempAcqua)} °C` : null} />
      </div>
      <div class="riga" style={{ alignItems: 'flex-start' }}>
        <Valore etichetta="Pressione" valore={o.pressione != null ? `${n0(o.pressione)} hPa${tendenza != null ? ` (${tendenza >= 0 ? '+' : ''}${n1(tendenza)} in 3 h)` : ''}` : null} />
        <Valore etichetta="Aria" valore={o.tempAria != null ? `${n0(o.tempAria)} °C` : null} />
      </div>
      {marea && <Valore etichetta="Marea" valore={`${marea.crescente ? 'Crescente' : 'Calante'}: ${marea.prossima.tipo === 'ALTA' ? 'alta' : 'bassa'} alle ${formato.ora(marea.prossima.t * 1000)}`} />}
    </div>
  )
}

function Valore({ etichetta, valore }: { etichetta: string; valore: string | null }) {
  return (
    <div class="cresce">
      <div style={{ fontSize: '13px', fontWeight: 500 }}>{etichetta}</div>
      <div style={{ fontSize: '17px', fontWeight: 600 }}>{valore ?? '—'}</div>
    </div>
  )
}

function Avviso({ testo, pulsante, onClick }: { testo: string; pulsante?: string; onClick?: () => void }) {
  return (
    <div class="vetro scheda colonna centro" style={{ alignItems: 'center', padding: '20px' }}>
      <span style={{ color: 'var(--verde)' }}><Icona nome="vento" dimensione={40} /></span>
      <span>{testo}</span>
      {pulsante && <button class="bottone" style={{ width: 'auto', padding: '0 24px' }} onClick={onClick}>{pulsante}</button>}
    </div>
  )
}
