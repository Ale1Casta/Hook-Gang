import L from 'leaflet'
import 'leaflet/dist/leaflet.css'
import { useEffect, useRef } from 'preact/hooks'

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

export function nuovaMappa(el: HTMLElement, interattiva = true) {
  const mappa = L.map(el, {
    zoomControl: false,
    attributionControl: true,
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
  mappa.attributionControl.setPrefix(false)
  return mappa
}

/** Anteprima del punto: toccandola si apre la mappa completa (in un'altra app di mappe). */
export function AnteprimaPunto({ lat, lon, titolo }: { lat: number; lon: number; titolo: string }) {
  const el = useRef<HTMLDivElement>(null)
  useEffect(() => {
    if (!el.current) return
    const mappa = nuovaMappa(el.current, true)
    mappa.setView([lat, lon], 14)
    L.marker([lat, lon], { icon: iconaSegnaposto() }).addTo(mappa)
    return () => mappa.remove()
  }, [lat, lon])
  return (
    <div class="vetro" style={{ overflow: 'hidden', padding: '0px' }}>
      <div ref={el} style={{ height: '220px' }} aria-label={`Mappa: ${titolo}`} />
    </div>
  )
}
