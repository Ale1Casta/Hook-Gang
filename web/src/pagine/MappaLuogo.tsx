import L from 'leaflet'
import { useEffect, useRef, useState } from 'preact/hooks'
import { eliminaSpot, salvaSpot, type Spot } from '../dati/spot'
import { iconaSegnaposto, nuovaMappa } from '../mappa'
import { Icona } from '../ui'

/** Il posto di cui si guarda il meteo (LuogoScelto in MeteoViewModel.kt). */
export type Luogo =
  | { tipo: 'attuale' }
  | { tipo: 'spot'; spot: Spot }
  | { tipo: 'punto'; nome: string; lat: number; lon: number }

export const nomeLuogo = (l: Luogo) => (l.tipo === 'attuale' ? 'Posizione attuale' : l.tipo === 'spot' ? l.spot.nome : l.nome)

export type Problema = 'senzaPermesso' | 'senzaPosizione' | null

// ------------------------------------------------------------------ mappa in alto (MappaLuogo.kt)

export function MappaLuogo({ luogo, coord, spot, problema, onScegli, onMappaGrande, onSpotCambiati }: {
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
