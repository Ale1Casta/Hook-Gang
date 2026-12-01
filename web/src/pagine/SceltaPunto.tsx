import L from 'leaflet'
import { useEffect, useRef, useState } from 'preact/hooks'
import { salvaSpot, tuttiGliSpot, type Spot } from '../dati/spot'
import { iconaSegnaposto, nuovaMappa } from '../mappa'
import { Icona, useIndietro } from '../ui'

interface Luogo { nome: string; dettaglio: string; lat: number; lon: number }

/** Il punto scelto: da un tocco, dalla ricerca, da uno spot salvato o dal GPS. */
export interface Scelta { lat: number; lon: number; nome?: string; spot?: Spot; attuale?: boolean }

/** Ricerca con Photon (OpenStreetMap): trova anche porticcioli, moli e spiagge, come su Android. */
async function cerca(testo: string, vicino?: { lat: number; lon: number }): Promise<Luogo[]> {
  const u = new URL('https://photon.komoot.io/api/')
  u.searchParams.set('q', testo)
  u.searchParams.set('limit', '8')
  if (vicino) { u.searchParams.set('lat', String(vicino.lat)); u.searchParams.set('lon', String(vicino.lon)) }
  const r = await fetch(u)
  if (!r.ok) throw new Error('Ricerca non disponibile')
  const j = await r.json()
  return (j.features ?? []).map((f: any) => ({
    nome: f.properties.name ?? '?',
    dettaglio: [f.properties.city ?? f.properties.county, f.properties.state, f.properties.country].filter(Boolean).join(', '),
    lat: f.geometry.coordinates[1],
    lon: f.geometry.coordinates[0],
  }))
}

const coordinate = (lat: number, lon: number) =>
  `${Math.abs(lat).toFixed(4).replace('.', ',')}° ${lat >= 0 ? 'N' : 'S'} · ${Math.abs(lon).toFixed(4).replace('.', ',')}° ${lon >= 0 ? 'E' : 'O'}`

/**
 * Mappa a tutto schermo per dire dove si è pescato (come la mappa grande dell'app Android):
 * ricerca per nome, tocco sulla mappa, spot salvati, posizione attuale; il punto si può salvare come spot.
 */
export function SceltaPunto({ iniziale, onScegli, onChiudi, suggerimento = 'Tocca la mappa dove hai pescato', testoConferma = 'Usa questo punto', testoSalva = 'Salva e usa' }: {
  iniziale?: Scelta
  onScegli: (p: Scelta) => void
  onChiudi: () => void
  suggerimento?: string
  testoConferma?: string
  testoSalva?: string
}) {
  const chiudi = useIndietro(onChiudi)
  const el = useRef<HTMLDivElement>(null)
  const mappa = useRef<L.Map | undefined>(undefined)
  const segno = useRef<L.Marker | undefined>(undefined)
  const [punto, setPunto] = useState<Scelta | undefined>(iniziale)
  const [testo, setTesto] = useState('')
  const [risultati, setRisultati] = useState<Luogo[]>([])
  const [dialogo, setDialogo] = useState(false)
  const [cercoGps, setCercoGps] = useState(false)

  const metti = (p: Scelta, zoom?: number) => {
    setPunto(p)
    if (!mappa.current) return
    if (!segno.current) segno.current = L.marker([p.lat, p.lon], { icon: iconaSegnaposto('#2E7D74', 46), zIndexOffset: 1000 }).addTo(mappa.current)
    else segno.current.setLatLng([p.lat, p.lon])
    if (zoom) mappa.current.flyTo([p.lat, p.lon], zoom, { duration: 0.6 })
  }

  useEffect(() => {
    const m = nuovaMappa(el.current!, true)
    mappa.current = m
    m.setView(iniziale ? [iniziale.lat, iniziale.lon] : [42, 12.5], iniziale ? 13 : 5.5)
    // Spot salvati: segnaposto più piccoli nel colore secondario, toccabili.
    tuttiGliSpot().forEach((s) => {
      L.marker([s.lat, s.lon], { icon: iconaSegnaposto('#B5542A', 32), title: s.nome }).addTo(m)
        .on('click', () => { setRisultati([]); metti({ lat: s.lat, lon: s.lon, nome: s.nome, spot: s }, 14) })
    })
    if (iniziale) metti(iniziale)
    m.on('click', (e: L.LeafletMouseEvent) => { setRisultati([]); metti({ lat: e.latlng.lat, lon: e.latlng.lng }) })
    return () => m.remove()
  }, [])

  useEffect(() => {
    if (testo.trim().length < 2) { setRisultati([]); return }
    const t = setTimeout(() => cerca(testo.trim(), punto).then(setRisultati).catch(() => setRisultati([])), 400)
    return () => clearTimeout(t)
  }, [testo])

  const qui = () => {
    if (!navigator.geolocation) return
    setCercoGps(true)
    navigator.geolocation.getCurrentPosition(
      (p) => { metti({ lat: p.coords.latitude, lon: p.coords.longitude, nome: 'Posizione attuale', attuale: true }, 13); setCercoGps(false) },
      () => setCercoGps(false),
      { enableHighAccuracy: true, timeout: 15000, maximumAge: 60000 },
    )
  }

  return (
    <div class="mappa-intera">
      <div ref={el} style={{ position: 'absolute', inset: '0' }} />
      <div class="sopra colonna" style={{ gap: '8px' }}>
        <div class="riga" style={{ padding: '4px', borderRadius: '999px', background: 'var(--vetro-pieno)', boxShadow: 'var(--ombra)' }}>
          <button class="tondo" style={{ border: '0', background: 'transparent' }} aria-label="Indietro" onClick={chiudi}><Icona nome="indietro" /></button>
          <input class="cresce" style={{ border: '0', background: 'transparent', outline: 'none', fontSize: '17px', height: '42px' }}
            placeholder="Cerca una località o un porto" value={testo} onInput={(e) => setTesto(e.currentTarget.value)} />
          {testo && <button class="tondo" style={{ border: '0', background: 'transparent' }} aria-label="Cancella" onClick={() => setTesto('')}><Icona nome="chiudi" dimensione={20} /></button>}
        </div>
        {risultati.length > 0 && (
          <div class="suggerimenti">
            {risultati.map((r) => (
              <button key={`${r.lat},${r.lon}`} onClick={() => { setRisultati([]); setTesto(''); metti({ lat: r.lat, lon: r.lon, nome: r.nome }, 13) }}>
                <div style={{ fontWeight: 600 }}>{r.nome}</div>
                <div class="piccolo tenue">{r.dettaglio}</div>
              </button>
            ))}
          </div>
        )}
      </div>

      <div class="sotto colonna" style={{ gap: '10px', alignItems: 'flex-end' }}>
        <button class="tondo" aria-label="Vai alla mia posizione" onClick={qui}
          style={{ width: '56px', height: '56px', background: 'var(--vetro-pieno)', color: 'var(--verde)', boxShadow: 'var(--ombra)' }}>
          {cercoGps ? <div class="giro" style={{ margin: '0', width: '22px', height: '22px' }} /> : <Icona nome="mirino" />}
        </button>
        <div class="dialogo colonna" style={{ maxWidth: 'none', padding: '16px 18px', gap: '12px', width: '100%' }}>
          <div class="riga">
            <div class="avatar" style={{ width: '44px', height: '44px', background: punto ? 'var(--verde-tenue)' : 'var(--vetro)', color: punto ? 'var(--su-verde-tenue)' : 'var(--testo-2)' }}>
              <Icona nome={punto?.attuale ? 'mirino' : punto?.spot ? 'segnalibro' : 'posto'} />
            </div>
            <div class="cresce">
              <div class="taglia" style={{ fontWeight: 600, fontSize: '17px' }}>{punto ? (punto.nome ?? 'Punto sulla mappa') : 'Nessun punto scelto'}</div>
              <div class="piccolo tenue">{punto ? coordinate(punto.lat, punto.lon) + (punto.spot ? ' · spot salvato' : '') : suggerimento}</div>
            </div>
          </div>
          <div class="riga" style={{ gap: '10px' }}>
            <button class="bottone tonale" disabled={!punto || !!punto.spot} onClick={() => setDialogo(true)}>
              <Icona nome="segnalibro" /> {punto?.spot ? 'Spot salvato' : 'Salva spot'}
            </button>
            <button class="bottone" disabled={!punto} onClick={() => punto && onScegli(punto)}>{testoConferma}</button>
          </div>
        </div>
      </div>

      {dialogo && punto && (
        <DialogoSpot testo={testoSalva} iniziale={punto.attuale ? '' : punto.nome ?? ''} onChiudi={() => setDialogo(false)}
          onSalva={(nome) => { const s = salvaSpot(nome, punto.lat, punto.lon); setDialogo(false); onScegli({ ...punto, nome: s.nome, spot: s }) }} />
      )}
    </div>
  )
}

function DialogoSpot({ testo, iniziale, onChiudi, onSalva }: { testo: string; iniziale: string; onChiudi: () => void; onSalva: (nome: string) => void }) {
  const [nome, setNome] = useState(iniziale)
  const campo = useRef<HTMLInputElement>(null)
  useEffect(() => { campo.current?.focus() }, [])
  return (
    <div class="dialogo-fondo" style={{ zIndex: 2000 }} onClick={onChiudi}>
      <form class="dialogo colonna" onClick={(e) => e.stopPropagation()} onSubmit={(e) => { e.preventDefault(); if (nome.trim()) onSalva(nome) }}>
        <b style={{ fontSize: '18px' }}>Nuovo spot</b>
        <input ref={campo} class="campo" placeholder="Es. Diga Barcola" value={nome} onInput={(e) => setNome(e.currentTarget.value)} />
        <button class="bottone" disabled={!nome.trim()}>{testo}</button>
        <button type="button" class="bottone testo" onClick={onChiudi}>Annulla</button>
      </form>
    </div>
  )
}
