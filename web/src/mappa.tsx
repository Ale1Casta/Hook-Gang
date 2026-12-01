import L from 'leaflet'
import 'leaflet/dist/leaflet.css'
import { useEffect, useRef, useState } from 'preact/hooks'
import { useIndietro } from './ui'

/** Segnaposto a goccia nel verde dell'app, come su Android. */
export function iconaSegnaposto(colore = '#2E7D74', lato = 40) {
  return L.divIcon({
    className: '',
    iconSize: [lato, lato],
    iconAnchor: [lato / 2, lato],
    html: `<svg viewBox="0 0 24 24" width="${lato}" height="${lato}" style="filter:drop-shadow(0 1px 1.5px rgba(0,0,0,.35))">
      <path d="M12 2C8.13 2 5 5.13 5 9c0 5.25 7 13 7 13s7-7.75 7-13c0-3.87-3.13-7-7-7z" fill="${colore}" stroke="#fff" stroke-width="1.4"/>
      <circle cx="12" cy="9" r="2.6" fill="#fff"/></svg>`,
  })
}

/** [attribuzione]: angolo della scritta © OpenStreetMap, lontano dai bottoni della mappa. */
export function nuovaMappa(el: HTMLElement, interattiva = true, attribuzione: L.ControlPosition = 'bottomright') {
  const mappa = L.map(el, {
    zoomControl: false,
    attributionControl: false,
    dragging: interattiva,
    touchZoom: interattiva,
    scrollWheelZoom: interattiva,
    doubleClickZoom: interattiva,
    boxZoom: false,
    keyboard: false,
  })
  L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
    maxZoom: 19,
    attribution: '© OpenStreetMap',
  }).addTo(mappa)
  L.control.attribution({ position: attribuzione, prefix: false }).addTo(mappa)
  return mappa
}

const coordinate = (lat: number, lon: number) =>
  `${Math.abs(lat).toFixed(4).replace('.', ',')}° ${lat >= 0 ? 'N' : 'S'} · ${Math.abs(lon).toFixed(4).replace('.', ',')}° ${lon >= 0 ? 'E' : 'O'}`

/**
 * Anteprima del punto dentro una pagina (AnteprimaPunto su Android): la mappa è ferma,
 * toccandola si apre a tutto schermo.
 */
export function AnteprimaPunto({ lat, lon, titolo }: { lat: number; lon: number; titolo: string }) {
  const el = useRef<HTMLDivElement>(null)
  const [aperta, setAperta] = useState(false)
  useEffect(() => {
    if (!el.current) return
    const mappa = nuovaMappa(el.current, false, 'bottomleft')
    mappa.setView([lat, lon], 14)
    L.marker([lat, lon], { icon: iconaSegnaposto(), interactive: false }).addTo(mappa)
    return () => mappa.remove()
  }, [lat, lon])
  return (
    <>
      <div class="vetro" style={{ overflow: 'hidden', padding: '0', position: 'relative', height: '180px', borderRadius: '16px' }}>
        <div ref={el} style={{ position: 'absolute', inset: '0', pointerEvents: 'none' }} aria-label={`Mappa: ${titolo}`} />
        {/* Strato sopra la mappa: prende il tocco, così la pagina continua a scorrere. */}
        <button aria-label="Apri la mappa" onClick={() => setAperta(true)}
          style={{ position: 'absolute', inset: '0', border: '0', background: 'transparent', cursor: 'pointer', zIndex: 500 }} />
        <span style={{
          position: 'absolute', right: '10px', bottom: '10px', zIndex: 501, width: '40px', height: '40px', borderRadius: '50%',
          display: 'grid', placeItems: 'center', background: 'var(--vetro-pieno)', boxShadow: '0 2px 6px rgba(0,0,0,.25)', pointerEvents: 'none',
        }}>
          <svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
            <path d="M14 4h6v6M20 4l-7 7M10 20H4v-6M4 20l7-7" />
          </svg>
        </span>
      </div>
      {aperta && <MappaPunto lat={lat} lon={lon} titolo={titolo} onIndietro={() => setAperta(false)} />}
    </>
  )
}

/** Mappa a tutto schermo con il punto di una cattura (MappaPuntoScreen su Android). */
export function MappaPunto({ lat, lon, titolo, onIndietro }: { lat: number; lon: number; titolo: string; onIndietro: () => void }) {
  const chiudi = useIndietro(onIndietro)
  const el = useRef<HTMLDivElement>(null)
  const mappa = useRef<L.Map | undefined>(undefined)
  useEffect(() => {
    const m = nuovaMappa(el.current!, true, 'bottomleft')
    m.setView([lat, lon], 15)
    L.marker([lat, lon], { icon: iconaSegnaposto() }).addTo(m)
    mappa.current = m
    return () => m.remove()
  }, [lat, lon])
  return (
    <div class="mappa-intera">
      <div ref={el} style={{ position: 'absolute', inset: '0' }} />
      <div class="sopra">
        <div class="riga" style={{ padding: '4px', borderRadius: '28px', background: 'var(--vetro-pieno)', boxShadow: 'var(--ombra)' }}>
          <button class="tondo" style={{ border: '0', background: 'transparent' }} aria-label="Indietro" onClick={chiudi}>
            <svg viewBox="0 0 24 24" width="24" height="24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M15 5l-7 7l7 7" /></svg>
          </button>
          <div class="cresce" style={{ minWidth: '0' }}>
            <div class="taglia" style={{ fontWeight: 600 }}>{titolo}</div>
            <div class="piccolo tenue">{coordinate(lat, lon)}</div>
          </div>
          {/* Per le indicazioni stradali: Apple Mappe, Google Maps o un'altra app di mappe. */}
          <a class="tondo" style={{ border: '0', background: 'transparent', color: 'inherit' }} aria-label="Apri in un'altra app"
            href={/iPhone|iPad|Macintosh/.test(navigator.userAgent) ? `https://maps.apple.com/?ll=${lat},${lon}&q=${encodeURIComponent(titolo)}` : `geo:${lat},${lon}?q=${lat},${lon}(${encodeURIComponent(titolo)})`}
            target="_blank" rel="noopener">
            <svg viewBox="0 0 24 24" width="22" height="22" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M14 4h6v6M20 4l-9 9M18 14v5a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V7a1 1 0 0 1 1-1h5" /></svg>
          </a>
        </div>
      </div>
      <button aria-label="Centra sul punto" onClick={() => mappa.current?.flyTo([lat, lon], 15, { duration: 0.6 })} style={{
        position: 'absolute', right: '16px', bottom: 'calc(env(safe-area-inset-bottom) + 16px)', zIndex: 1000,
        width: '48px', height: '48px', borderRadius: '50%', border: '0', display: 'grid', placeItems: 'center',
        background: 'var(--vetro-pieno)', color: 'var(--testo)', boxShadow: 'var(--ombra)', cursor: 'pointer',
      }}>
        <svg viewBox="0 0 24 24" width="24" height="24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M12 9a3 3 0 1 1 0 6a3 3 0 0 1 0-6zM4 8V4h4M16 4h4v4M20 16v4h-4M8 20H4v-4" /></svg>
      </button>
    </div>
  )
}
