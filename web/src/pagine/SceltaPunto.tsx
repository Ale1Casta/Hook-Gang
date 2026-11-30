import L from 'leaflet'
import { useEffect, useRef, useState } from 'preact/hooks'
import { iconaSegnaposto, nuovaMappa } from '../mappa'
import { Icona } from '../ui'

interface Luogo { nome: string; dettaglio: string; lat: number; lon: number }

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

/** Mappa a tutto schermo per dire dove si è pescato: ricerca per nome o tocco sulla mappa. */
export function SceltaPunto({ iniziale, onScegli, onChiudi }: {
  iniziale?: { lat: number; lon: number }
  onScegli: (p: { lat: number; lon: number; nome?: string }) => void
  onChiudi: () => void
}) {
  const el = useRef<HTMLDivElement>(null)
  const mappa = useRef<L.Map | undefined>(undefined)
  const segno = useRef<L.Marker | undefined>(undefined)
  const [punto, setPunto] = useState<{ lat: number; lon: number; nome?: string } | undefined>(iniziale)
  const [testo, setTesto] = useState('')
  const [risultati, setRisultati] = useState<Luogo[]>([])

  const metti = (p: { lat: number; lon: number; nome?: string }, vola = false) => {
    setPunto(p)
    if (!mappa.current) return
    if (!segno.current) segno.current = L.marker([p.lat, p.lon], { icon: iconaSegnaposto() }).addTo(mappa.current)
    else segno.current.setLatLng([p.lat, p.lon])
    if (vola) mappa.current.flyTo([p.lat, p.lon], 14, { duration: 0.6 })
  }

  useEffect(() => {
    const m = nuovaMappa(el.current!, true)
    mappa.current = m
    m.setView(iniziale ? [iniziale.lat, iniziale.lon] : [42, 12.5], iniziale ? 13 : 5.5)
    if (iniziale) metti(iniziale)
    m.on('click', (e: L.LeafletMouseEvent) => { setRisultati([]); metti({ lat: e.latlng.lat, lon: e.latlng.lng }) })
    return () => m.remove()
  }, [])

  useEffect(() => {
    if (testo.trim().length < 2) { setRisultati([]); return }
    const t = setTimeout(() => cerca(testo.trim(), punto).then(setRisultati).catch(() => setRisultati([])), 400)
    return () => clearTimeout(t)
  }, [testo])

  return (
    <div class="mappa-intera">
      <div ref={el} style={{ position: 'absolute', inset: '0' }} />
      <div class="sopra colonna" style={{ gap: '8px' }}>
        <div class="riga vetro" style={{ padding: '4px', borderRadius: '999px', background: 'var(--vetro-pieno)' }}>
          <button class="tondo" style={{ border: '0', background: 'transparent' }} aria-label="Chiudi" onClick={onChiudi}><Icona nome="indietro" /></button>
          <input class="cresce" style={{ border: '0', background: 'transparent', outline: 'none', fontSize: '17px', height: '42px' }}
            placeholder="Cerca un porto, una spiaggia…" value={testo} onInput={(e) => setTesto(e.currentTarget.value)} />
        </div>
        {risultati.length > 0 && (
          <div class="suggerimenti">
            {risultati.map((r) => (
              <button key={`${r.lat},${r.lon}`} onClick={() => { setRisultati([]); setTesto(''); metti({ lat: r.lat, lon: r.lon, nome: r.nome }, true) }}>
                <div style={{ fontWeight: 600 }}>{r.nome}</div>
                <div class="piccolo tenue">{r.dettaglio}</div>
              </button>
            ))}
          </div>
        )}
      </div>
      <div class="sotto colonna" style={{ gap: '10px' }}>
        <div class="dialogo colonna" style={{ maxWidth: 'none', padding: '16px', gap: '10px' }}>
          <div style={{ fontWeight: 600 }}>{punto ? (punto.nome ?? 'Punto sulla mappa') : 'Tocca la mappa dove hai pescato'}</div>
          {punto && <div class="piccolo tenue">{punto.lat.toFixed(4)}, {punto.lon.toFixed(4)}</div>}
          <button class="bottone" disabled={!punto} onClick={() => punto && onScegli(punto)}>Usa questo punto</button>
        </div>
      </div>
    </div>
  )
}
