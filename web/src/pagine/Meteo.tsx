import { useEffect, useRef, useState } from 'preact/hooks'
import { aggiornaPesi, calcolaIndice, type VoceIndice } from '../dati/indice'
import { previsione, type PrevisioneMeteo } from '../dati/meteo'
import { tuttiGliSpot, type Spot } from '../dati/spot'
import { Icona } from '../ui'
import { SceltaPunto } from './SceltaPunto'
import { type Luogo, MappaLuogo, type Problema, nomeLuogo } from './MappaLuogo'
import { Pianificazione } from './PianificazioneMeteo'
import { Avviso } from './RiepilogoMeteo'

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
