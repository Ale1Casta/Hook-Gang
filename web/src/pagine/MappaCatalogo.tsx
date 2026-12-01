import L from 'leaflet'
import type { ComponentChildren } from 'preact'
import { useEffect, useMemo, useRef, useState } from 'preact/hooks'
import { nomeSpecie } from '../dati/catalogo'
import { mieCatture } from '../dati/catture'
import { leggiCatture, type CatturaGruppo, type StatoGruppo } from '../dati/gruppo'
import {
  COLORI, FILTRI_INIZIALI, chiave, filtra, raggruppa, tipoDi,
  type FiltriMappa, type Luogo, type PeriodoMappa, type PuntoMappa, type TipoPunto,
} from '../dati/luoghi'
import { eliminaSpot, rinominaSpot, salvaSpot, sincronizzaSpot, tuttiGliSpot } from '../dati/spot'
import { messaggio } from '../dati/supabase'
import { iconaSegnaposto, nuovaMappa } from '../mappa'
import { Icona, Selettore, formato, useIndietro } from '../ui'
import { memoriaCatture } from './Classifica'

const colore = (t: TipoPunto | null) => (t ? COLORI[t] : COLORI.spot)

function puntoDa(c: CatturaGruppo, mio: boolean): PuntoMappa {
  return {
    id: c.id, lat: c.lat!, lon: c.lon!,
    tipo: mio && !c.posizioneCondivisa ? 'privata' : c.numero === 0 ? 'vuota' : 'cattura',
    mio, dataOra: c.dataOra, numero: c.numero,
    titolo: nomeSpecie(c.specieId, c.specieLibera, c.numero), persona: c.nome,
  }
}

const cerchio = (c: string, testo: string | null, lato: number) => L.divIcon({
  className: '',
  iconSize: [lato, lato],
  iconAnchor: [lato / 2, lato / 2],
  html: `<div style="width:${lato}px;height:${lato}px;border-radius:50%;background:${c};border:2px solid #fff;box-sizing:border-box;
    box-shadow:0 1px 3px rgba(0,0,0,.35);display:grid;place-items:center;color:#fff;font:700 ${testo && testo.length > 2 ? 11 : 13}px system-ui">
    ${testo ?? '<span style="width:7px;height:7px;border-radius:50%;background:#fff"></span>'}</div>`,
})

function iconaSpot(n: number) {
  const base = iconaSegnaposto(COLORI.spot, 40)
  if (!n) return base
  return L.divIcon({
    className: '', iconSize: [40, 40], iconAnchor: [20, 40],
    html: `<div style="position:relative">${(base.options as L.DivIconOptions).html}
      <span style="position:absolute;top:-2px;right:-4px;min-width:18px;height:18px;padding:0 4px;box-sizing:border-box;border-radius:9px;background:${COLORI.cattura};
      border:1.5px solid #fff;color:#fff;font:700 10px/15px system-ui;text-align:center">${n > 99 ? '99+' : n}</span></div>`,
  })
}

/**
 * La mappa del Catalogo (MappaCatalogo.kt): le posizioni condivise del gruppo, le proprie (anche private)
 * e gli spot, raggruppate per posto. In basso a destra la tendina dei filtri.
 */
export function MappaCatalogo({ stato }: { stato: StatoGruppo }) {
  const el = useRef<HTMLDivElement>(null)
  const posto = useRef<HTMLDivElement>(null)
  const [riquadro, setRiquadro] = useState({ top: 200, left: 16, width: 343 })
  const mappa = useRef<L.Map | null>(null)
  const strato = useRef<L.LayerGroup | null>(null)
  const [punti, setPunti] = useState<PuntoMappa[]>([])
  const [spot, setSpot] = useState(tuttiGliSpot)
  const [filtri, setFiltri] = useState<FiltriMappa>(FILTRI_INIZIALI)
  const [scelto, setScelto] = useState<string | null>(null)
  const [tendina, setTendina] = useState(false)
  const [nuovo, setNuovo] = useState<{ lat: number; lon: number } | null>(null)
  const [rinomina, setRinomina] = useState<{ id: string; nome: string } | null>(null)
  const [errore, setErrore] = useState<string | null>(null)
  const [zoom, setZoom] = useState(0)

  const nel = stato.tipo === 'nelGruppo' ? stato : null

  // Dati: le proprie catture complete e le posizioni condivise dei compagni.
  useEffect(() => {
    if (!nel) return
    Promise.all([
      mieCatture(nel.gruppo.id),
      leggiCatture((q) => q.eq('gruppo_id', nel.gruppo.id).neq('profilo_id', nel.io).eq('posizione_condivisa', true).not('lat', 'is', null)),
    ]).then(([mie, altrui]) => {
      ;[...mie, ...altrui].forEach((c) => memoriaCatture.set(c.id, c))
      setPunti([
        ...mie.filter((c) => c.lat != null && c.lon != null).map((c) => puntoDa(c, true)),
        ...altrui.filter((c) => c.lat != null && c.lon != null).map((c) => puntoDa(c, false)),
      ])
    }).catch((e) => setErrore(messaggio(e)))
    sincronizzaSpot().then(() => setSpot(tuttiGliSpot())).catch(() => {})
  }, [nel?.gruppo.id])

  // Dove sta la finestra: subito sotto il selettore, larga quanto la pagina. Si rimisura se lo schermo cambia.
  useEffect(() => {
    const misura = () => {
      const r = posto.current?.getBoundingClientRect()
      if (r) setRiquadro({ top: Math.round(r.top + scrollY), left: Math.round(r.left), width: Math.round(r.width) })
    }
    misura()
    const ro = new ResizeObserver(misura)
    ro.observe(document.documentElement)
    addEventListener('resize', misura)
    // Sulla mappa il dito la sposta: niente "tira giù per ricaricare" né rimbalzi della pagina.
    const prima = document.documentElement.style.overscrollBehavior
    document.documentElement.style.overscrollBehavior = 'none'
    document.body.style.overscrollBehavior = 'none'
    return () => {
      ro.disconnect()
      removeEventListener('resize', misura)
      document.documentElement.style.overscrollBehavior = prima
      document.body.style.overscrollBehavior = ''
    }
  }, [])

  const luoghi = useMemo(
    () => raggruppa(filtra(punti, filtri), filtri.spot ? spot : []),
    [punti, spot, filtri],
  )
  const selezionato = luoghi.find((l) => chiave(l) === scelto)

  // Mappa centrata sulla propria posizione; senza GPS sull'Italia, poi su tutti i punti.
  useEffect(() => {
    if (!el.current) return
    const m = nuovaMappa(el.current, true, 'topleft')
    m.setView([42, 12.5], 5.5)
    strato.current = L.layerGroup().addTo(m)
    mappa.current = m
    let centrata = false
    navigator.geolocation?.getCurrentPosition(
      (p) => { centrata = true; m.setView([p.coords.latitude, p.coords.longitude], 13) },
      () => {},
      { enableHighAccuracy: false, timeout: 8000, maximumAge: 600_000 },
    )
    m.on('zoomend', () => setZoom(m.getZoom()))
    m.on('click', () => setScelto(null))
    // Tocco lungo (o clic destro): nuovo spot lì.
    m.on('contextmenu', (e: L.LeafletMouseEvent) => setNuovo({ lat: e.latlng.lat, lon: e.latlng.lng }))
    ;(m as unknown as { _centrata: () => boolean })._centrata = () => centrata
    // La finestra cambia misura (ricarica, rotazione, barra del browser): la mappa si adegua.
    const ro = new ResizeObserver(() => m.invalidateSize())
    ro.observe(el.current)
    return () => { ro.disconnect(); m.remove() }
  }, [])

  // Senza GPS: inquadra tutti i posti la prima volta che arrivano.
  const inquadrata = useRef(false)
  useEffect(() => {
    const m = mappa.current
    if (!m || inquadrata.current || luoghi.length === 0) return
    inquadrata.current = true
    setTimeout(() => {
      if ((m as unknown as { _centrata: () => boolean })._centrata()) return
      m.fitBounds(L.latLngBounds(luoghi.map((l) => [l.lat, l.lon] as [number, number])), { padding: [40, 40], maxZoom: 14 })
    }, 1500)
  }, [luoghi.length])

  // Segnaposto: i posti vicini sullo schermo (meno di 48 px) diventano un cerchio con il numero.
  useEffect(() => {
    const m = mappa.current
    const s = strato.current
    if (!m || !s) return
    s.clearLayers()
    const gruppi: { pt: L.Point; luoghi: Luogo[] }[] = []
    for (const l of luoghi) {
      const pt = m.latLngToLayerPoint([l.lat, l.lon])
      const g = gruppi.find((x) => x.pt.distanceTo(pt) < 48)
      if (g) g.luoghi.push(l)
      else gruppi.push({ pt, luoghi: [l] })
    }
    for (const g of gruppi) {
      if (g.luoghi.length === 1) {
        const l = g.luoghi[0]
        const n = l.punti.length
        const icona = l.spot ? iconaSpot(n) : cerchio(colore(tipoDi(l.punti)), n > 1 ? String(n) : null, 26)
        L.marker([l.lat, l.lon], { icon: icona }).on('click', (e) => { L.DomEvent.stop(e); setScelto(chiave(l)) }).addTo(s)
      } else {
        const tutti = g.luoghi.flatMap((l) => l.punti)
        const lat = g.luoghi.reduce((t, l) => t + l.lat, 0) / g.luoghi.length
        const lon = g.luoghi.reduce((t, l) => t + l.lon, 0) / g.luoghi.length
        L.marker([lat, lon], { icon: cerchio(colore(tipoDi(tutti)), String(Math.max(tutti.length, g.luoghi.length)), 36) })
          .on('click', (e) => {
            L.DomEvent.stop(e)
            const b = L.latLngBounds(g.luoghi.map((l) => [l.lat, l.lon] as [number, number]))
            if (b.getNorthEast().equals(b.getSouthWest())) setScelto(chiave(g.luoghi[0]))
            else m.fitBounds(b.pad(0.3))
          })
          .addTo(s)
      }
    }
  }, [luoghi, zoom])

  const apri = (p: PuntoMappa) => { location.hash = `#/catalogo/cattura/${p.id}` }
  const cambia = (p: Partial<FiltriMappa>) => setFiltri((f) => ({ ...f, ...p }))

  return (
    <>
    {/* Segnaposto nella pagina: dice dove comincia la finestra e quanto è larga. */}
    <div ref={posto} style={{ height: '1px' }} />
    {/* La finestra è fissata allo schermo come la barra in basso, e finisce 10 px sopra di lei:
        così resta della misura giusta anche dopo aver ricaricato la pagina (Chrome su Android). */}
    <div style={{
      position: 'fixed', top: `${riquadro.top}px`, left: `${riquadro.left}px`, width: `${riquadro.width}px`,
      bottom: 'calc(env(safe-area-inset-bottom) + 86px)',
      borderRadius: '24px', overflow: 'hidden', border: '1px solid var(--vetro-bordo)', boxSizing: 'border-box', zIndex: 5,
    }}>
      {/* Il riquadro della mappa c'è sempre, anche mentre l'accesso è in caricamento (ricaricando la pagina). */}
      <div ref={el} style={{ position: 'absolute', inset: '0' }} />
      {!nel && stato.tipo !== 'caricamento' && (
        <div class="piccolo" style={{ position: 'absolute', top: '10px', left: '10px', right: '10px', zIndex: 500, padding: '8px', borderRadius: '12px', background: 'var(--vetro-pieno)' }}>
          Entra nel gruppo dalla Classifica per vedere le catture sulla mappa.
        </div>
      )}
      {errore && <div class="piccolo" style={{ position: 'absolute', top: '10px', left: '10px', right: '10px', zIndex: 500, padding: '8px', borderRadius: '12px', background: 'var(--vetro-pieno)', color: 'var(--errore)' }}>{errore}</div>}

      {selezionato ? (
        <SchedaLuogo luogo={selezionato} onChiudi={() => setScelto(null)} onApri={apri}
          onRinomina={() => selezionato.spot && setRinomina({ id: selezionato.spot.id, nome: selezionato.spot.nome })}
          onElimina={() => {
            if (selezionato.spot && confirm(`Eliminare lo spot "${selezionato.spot.nome}"? Le catture fatte lì restano.`)) {
              eliminaSpot(selezionato.spot.id); setSpot(tuttiGliSpot()); setScelto(null)
            }
          }}
          onSalvaSpot={() => setNuovo({ lat: selezionato.lat, lon: selezionato.lon })} />
      ) : (
        <button class="tondo" aria-label="Cosa mostrare sulla mappa" onClick={() => setTendina(true)}
          style={{ position: 'absolute', right: '12px', bottom: '12px', zIndex: 500, width: '56px', height: '56px', border: '0', background: 'var(--verde)', color: 'var(--su-verde)', boxShadow: 'var(--ombra)' }}>
          <Icona nome="filtri" />
        </button>
      )}

    </div>
    {/* Tendina e dialoghi fuori dal riquadro fisso: così coprono anche la barra in basso. */}
      {tendina && (
        <Tendina onChiudi={() => setTendina(false)}>
            <b style={{ fontSize: '18px', marginBottom: '6px' }}>Cosa mostrare</b>
            <RigaFiltro c={COLORI.cattura} titolo="Pubbliche con catture" sotto="Posizioni condivise dal gruppo, anche le tue" attivo={filtri.conCatture} onCambia={(v) => cambia({ conCatture: v })} />
            <RigaFiltro c={COLORI.vuota} titolo="Pubbliche senza catture" sotto="Uscite a vuoto condivise" attivo={filtri.senzaCatture} onCambia={(v) => cambia({ senzaCatture: v })} />
            <RigaFiltro c={COLORI.privata} titolo="Mie private" sotto="Le tue catture con la posizione non condivisa" attivo={filtri.private} onCambia={(v) => cambia({ private: v })} />
            <RigaFiltro c={COLORI.spot} titolo="Spot" sotto="I tuoi posti salvati" attivo={filtri.spot} onCambia={(v) => cambia({ spot: v })} />
            <div style={{ borderTop: '1px solid var(--contorno)', margin: '6px 0' }} />
            <RigaFiltro c={null} titolo="Solo le mie" sotto="Delle posizioni pubbliche, solo le tue" attivo={filtri.soloMie} onCambia={(v) => cambia({ soloMie: v })} />
            <div style={{ marginTop: '8px' }}>
              <Selettore<PeriodoMappa> voci={[['sempre', 'Sempre'], ['anno', "Quest'anno"], ['mese', 'Questo mese']]} scelta={filtri.periodo} onScegli={(v) => cambia({ periodo: v })} />
            </div>
            <span class="piccolo tenue" style={{ marginTop: '8px' }}>Tieni premuto sulla mappa per salvare uno spot. Le catture entro 50 m da uno spot finiscono nel suo segnaposto.</span>
        </Tendina>
      )}

      {(nuovo || rinomina) && (
        <DialogoNome titolo={rinomina ? 'Rinomina spot' : 'Nuovo spot'} iniziale={rinomina?.nome ?? ''}
          onChiudi={() => { setNuovo(null); setRinomina(null) }}
          onSalva={(nome) => {
            if (rinomina) rinominaSpot(rinomina.id, nome)
            else if (nuovo) salvaSpot(nome, nuovo.lat, nuovo.lon)
            setSpot(tuttiGliSpot()); setNuovo(null); setRinomina(null)
          }} />
      )}
    </>
  )
}

/** Tendina dal basso; "Indietro" la chiude. */
function Tendina({ onChiudi, children }: { onChiudi: () => void; children: ComponentChildren }) {
  const chiudi = useIndietro(onChiudi)
  return (
    <div class="dialogo-fondo" style={{ zIndex: 2000, placeItems: 'end center', padding: '0' }} onClick={chiudi}>
      <div class="dialogo colonna" style={{ maxWidth: '640px', borderRadius: '28px 28px 0 0', paddingBottom: 'calc(env(safe-area-inset-bottom) + 20px)', gap: '4px' }} onClick={(e) => e.stopPropagation()}>
        {children}
      </div>
    </div>
  )
}

function Puntino({ c }: { c: string | null }) {
  return <span style={{ width: '12px', height: '12px', borderRadius: '50%', flex: 'none', background: c ?? 'transparent' }} />
}

function RigaFiltro({ c, titolo, sotto, attivo, onCambia }: { c: string | null; titolo: string; sotto: string; attivo: boolean; onCambia: (v: boolean) => void }) {
  return (
    <label class="interruttore" style={{ justifyContent: 'space-between' }}>
      <Puntino c={c} />
      <div class="cresce"><div>{titolo}</div><div class="piccolo tenue">{sotto}</div></div>
      <input type="checkbox" checked={attivo} onChange={(e) => onCambia(e.currentTarget.checked)} />
    </label>
  )
}

function SchedaLuogo({ luogo, onChiudi, onApri, onRinomina, onElimina, onSalvaSpot }: {
  luogo: Luogo; onChiudi: () => void; onApri: (p: PuntoMappa) => void; onRinomina: () => void; onElimina: () => void; onSalvaSpot: () => void
}) {
  const pesci = luogo.punti.reduce((t, p) => t + p.numero, 0)
  const titolo = luogo.spot?.nome ?? (luogo.punti.length === 1 ? luogo.punti[0].titolo : `${luogo.punti.length} uscite qui`)
  const sotto = luogo.punti.length === 0 ? 'Spot · nessuna cattura qui'
    : [luogo.spot ? 'Spot' : null, luogo.punti.length === 1 ? '1 uscita' : `${luogo.punti.length} uscite`, formato.pesci(pesci)].filter(Boolean).join(' · ')
  return (
    <div class="colonna" style={{ position: 'absolute', left: '10px', right: '10px', bottom: '10px', zIndex: 500, padding: '8px 6px 6px 14px', gap: '2px', borderRadius: '20px', background: 'var(--fondo)', boxShadow: 'var(--ombra)' }}>
      <div class="riga" style={{ gap: '10px' }}>
        <Puntino c={colore(luogo.spot ? null : tipoDi(luogo.punti))} />
        <div class="cresce" style={{ minWidth: '0' }}>
          <div class="taglia" style={{ fontWeight: 600, fontSize: '17px' }}>{titolo}</div>
          <div class="piccolo tenue">{sotto}</div>
        </div>
        <button class="tondo" style={{ border: '0', background: 'transparent' }} aria-label="Chiudi" onClick={onChiudi}><Icona nome="chiudi" dimensione={20} /></button>
      </div>
      {luogo.punti.length > 0 && (
        <div style={{ maxHeight: '200px', overflowY: 'auto', paddingRight: '8px' }}>
          {luogo.punti.map((p) => (
            <button key={p.id} class="riga" style={{ width: '100%', gap: '10px', padding: '8px 0', border: '0', background: 'transparent', textAlign: 'left', color: 'inherit', cursor: 'pointer' }} onClick={() => onApri(p)}>
              <Puntino c={COLORI[p.tipo]} />
              <div class="cresce" style={{ minWidth: '0' }}>
                <div class="taglia">{p.numero > 1 ? `${p.numero} × ${p.titolo}` : p.titolo}</div>
                <div class="piccolo tenue">{p.persona} · {formato.giorno(p.dataOra)}</div>
              </div>
            </button>
          ))}
        </div>
      )}
      <div class="riga" style={{ justifyContent: 'flex-end', gap: '4px' }}>
        {luogo.spot ? (
          <>
            <button class="bottone testo" style={{ width: 'auto' }} onClick={onRinomina}>Rinomina</button>
            <button class="bottone testo" style={{ width: 'auto' }} onClick={onElimina}>Elimina spot</button>
          </>
        ) : <button class="bottone testo" style={{ width: 'auto' }} onClick={onSalvaSpot}>Salva come spot</button>}
      </div>
    </div>
  )
}

function DialogoNome({ titolo, iniziale, onChiudi, onSalva }: { titolo: string; iniziale: string; onChiudi: () => void; onSalva: (nome: string) => void }) {
  const [nome, setNome] = useState(iniziale)
  const campo = useRef<HTMLInputElement>(null)
  useEffect(() => { campo.current?.focus() }, [])
  return (
    <div class="dialogo-fondo" style={{ zIndex: 2000 }} onClick={onChiudi}>
      <form class="dialogo colonna" onClick={(e) => e.stopPropagation()} onSubmit={(e) => { e.preventDefault(); if (nome.trim()) onSalva(nome) }}>
        <b style={{ fontSize: '18px' }}>{titolo}</b>
        <input ref={campo} class="campo" placeholder="Es. Diga Barcola" value={nome} onInput={(e) => setNome(e.currentTarget.value)} />
        <button class="bottone" disabled={!nome.trim()}>Salva</button>
        <button type="button" class="bottone testo" onClick={onChiudi}>Annulla</button>
      </form>
    </div>
  )
}
