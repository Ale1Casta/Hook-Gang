import { useEffect, useMemo, useState } from 'preact/hooks'
import { SPECIE_SCONOSCIUTA, specieDa, tutteLeSpecie } from '../dati/catalogo'
import { comprimiFoto, luoghiRecenti, mieCatture, privatiDi, salvaCattura, type Bozza } from '../dati/catture'
import type { CatturaGruppo, StatoGruppo } from '../dati/gruppo'
import { chiaveSpecie, recordDi, salvaUscita, uscitaInCorso } from '../dati/diario'
import { avvisoLimite, pesoStimatoKg } from '../dati/peso'
import { tuttiGliSpot, type Spot } from '../dati/spot'
import { messaggio } from '../dati/supabase'
import { Avviso, Icona, Selettore, formato } from '../ui'
import { catturaInMemoria } from '../dati/copiaGruppo'
import { linkFotoCattura, linkInMemoria } from '../dati/gruppo'
import { SceltaPunto, type Scelta } from './SceltaPunto'
import { CampoFoto, Luogo, Numero, Quando, SceltaSpecie, Titolo } from './CampiCattura'
import { Condivisione, Dettagli } from './DettagliCattura'

type Origine = 'gps' | 'spot' | 'mappa' | null

function bozzaDa(id?: string): Bozza {
  const c = catturaInMemoria(id)
  if (!c) {
    // Durante un'uscita in corso la cattura parte con posto, tecnica ed esca dell'uscita.
    const u = id ? null : uscitaInCorso()
    return {
      specieId: null, specieLibera: null, numero: 1, rilasciati: false, lunghezzaCm: null, pesoKg: null, dataOra: Date.now(),
      tecnica: u?.tecnica ?? '', esca: u?.esca ?? '', luogo: u?.luogo ?? '', note: '', lat: u?.lat ?? null, lon: u?.lon ?? null,
      posizioneCondivisa: false, foto: null, fotoCondivisa: false,
    }
  }
  const p = privatiDi(c.id)
  return {
    id: c.id, specieId: c.specieId, specieLibera: c.specieLibera, numero: c.numero, rilasciati: c.rilasciati > 0,
    lunghezzaCm: c.lunghezzaCm, pesoKg: c.pesoKg, dataOra: c.dataOra, tecnica: c.tecnica ?? '', esca: c.esca ?? '',
    luogo: c.luogo ?? p.luogo ?? '', note: c.note ?? p.note ?? '', lat: c.lat, lon: c.lon, posizioneCondivisa: c.posizioneCondivisa,
    foto: null, urlFotoAttuale: c.fotoPath ? linkInMemoria(c) ?? FOTO_IN_ARRIVO : undefined, fotoPathAttuale: c.fotoPath, meteoAttuale: c.meteo, fotoCondivisa: c.fotoCondivisa,
  }
}

/** Segnaposto (trasparente) della foto che c'è già, mentre arriva il link dal server. */
const FOTO_IN_ARRIVO = 'data:image/gif;base64,R0lGODlhAQABAIAAAAAAAP///yH5BAEAAAAALAAAAAABAAEAAAIBRAA7'

/** Nuova cattura o modifica: stessi campi, stesso ordine e stessa privacy del modulo dell'app Android. */
export function FormCattura({ stato, id }: { stato: StatoGruppo; id?: string }) {
  const [b, setB] = useState<Bozza>(() => bozzaDa(id))
  const [ricerca, setRicerca] = useState('')
  const [anteprima, setAnteprima] = useState<string | undefined>(b.urlFotoAttuale)
  const [mappa, setMappa] = useState(false)
  const [menuSpot, setMenuSpot] = useState(false)
  const [gps, setGps] = useState<'fermo' | 'cerca' | 'errore'>('fermo')
  const [origine, setOrigine] = useState<Origine>(null)
  const [nomePosizione, setNomePosizione] = useState<string | undefined>()
  const [erroreFoto, setErroreFoto] = useState(false)
  const [errore, setErrore] = useState<string | null>(null)
  const [salvo, setSalvo] = useState(false)
  /** Le proprie catture: servono a sapere quanto pesce si è già tenuto nell'uscita. */
  const [diario, setDiario] = useState<CatturaGruppo[]>([])
  const [pesoTesto, setPesoTesto] = useState(b.pesoKg != null ? String(b.pesoKg).replace('.', ',') : '')
  const cambia = (p: Partial<Bozza>) => setB((x) => ({ ...x, ...p }))
  const spot = useMemo(tuttiGliSpot, [mappa])
  const recenti = useMemo(luoghiRecenti, [])

  const specie = specieDa(b.specieId)
  const suggerimenti = useMemo(() => {
    const t = ricerca.trim().toLowerCase()
    const tutte = tutteLeSpecie()
    if (!t) return tutte.slice(0, 6)
    return tutte.filter((s) => s.nome.toLowerCase().includes(t) || s.scientifico?.toLowerCase().includes(t)).slice(0, 6)
  }, [ricerca])

  useEffect(() => {
    if (stato.tipo === 'nelGruppo') mieCatture(stato.gruppo.id).then(setDiario).catch(() => {})
  }, [])

  // La foto che c'è già: il link arriva dal server.
  useEffect(() => {
    const c = catturaInMemoria(id)
    if (!c?.fotoPath || b.urlFotoAttuale !== FOTO_IN_ARRIVO) return
    linkFotoCattura(c).then((url) => {
      if (!url) return
      setAnteprima((a) => (a === FOTO_IN_ARRIVO ? url : a))
      setB((x) => (x.urlFotoAttuale === FOTO_IN_ARRIVO ? { ...x, urlFotoAttuale: url } : x))
    })
  }, [])

  // Nuova cattura: posizione subito dal GPS, come su Android.
  useEffect(() => { if (!id) rileva() }, [])

  function rileva() {
    if (!navigator.geolocation) { setGps('errore'); return }
    setGps('cerca')
    navigator.geolocation.getCurrentPosition(
      (p) => { cambia({ lat: p.coords.latitude, lon: p.coords.longitude }); setOrigine('gps'); setNomePosizione(undefined); setGps('fermo') },
      () => setGps('errore'),
      { enableHighAccuracy: true, timeout: 15000, maximumAge: 60000 },
    )
  }

  /** Spot o punto scelto sulla mappa: il campo Luogo prende il nome del posto se era vuoto (o aveva il nome di prima). */
  function usaPunto(lat: number, lon: number, nome: string | undefined, daSpot: boolean) {
    setGps('fermo')
    setB((x) => ({
      ...x, lat, lon,
      luogo: nome && (!x.luogo.trim() || x.luogo === nomePosizione) ? nome : x.luogo,
    }))
    setOrigine(daSpot ? 'spot' : 'mappa')
    setNomePosizione(nome)
  }

  async function scegliFoto(f?: File) {
    if (!f) return
    setErroreFoto(false)
    try {
      const blob = await comprimiFoto(f)
      cambia({ foto: blob })
      setAnteprima(URL.createObjectURL(blob))
    } catch {
      setErroreFoto(true)
    }
  }

  /** Batte il proprio record della specie? (Solo se c'era già una misura con cui confrontarla.) */
  function nuovoRecord(): string | null {
    if (b.numero === 0 || (!b.specieId && !b.specieLibera?.trim())) return null
    const finta = { specieId: b.specieId, specieLibera: b.specieLibera } as CatturaGruppo
    const prima = recordDi(diario, chiaveSpecie(finta), b.id)
    const nome = specie?.nome.toLowerCase() ?? b.specieLibera?.trim()
    const peso = b.numero === 1 && b.pesoKg != null && prima.pesoKg != null && b.pesoKg > prima.pesoKg
    const lung = b.lunghezzaCm != null && prima.lunghezzaCm != null && b.lunghezzaCm > prima.lunghezzaCm
    if (!peso && !lung) return null
    const misure = [lung ? `${formato.numero(b.lunghezzaCm!)} cm` : '', peso ? `${formato.numero(b.pesoKg!)} kg` : ''].filter(Boolean).join(' e ')
    return `Nuovo record personale di ${nome}: ${misure}!`
  }

  async function salva() {
    if (stato.tipo !== 'nelGruppo') return
    setSalvo(true)
    setErrore(null)
    try {
      const record = nuovoRecord()
      await salvaCattura(b, stato.gruppo.id)
      if (record) sessionStorage.setItem('diario-avviso', record)
      // L'uscita in corso si tiene tecnica ed esca dell'ultima cattura (si cambia esca a metà).
      const u = uscitaInCorso()
      if (u && !id) salvaUscita({ ...u, tecnica: b.tecnica.trim() || u.tecnica, esca: b.esca.trim() || u.esca })
      // Come su Android: la nuova cattura torna al diario, la modifica torna al dettaglio.
      if (history.length > 1) history.back()
      else location.hash = id ? `#/diario/cattura/${id}` : '#/diario'
    } catch (e) {
      setErrore(messaggio(e))
    } finally {
      setSalvo(false)
    }
  }

  const haSpecie = !!b.specieId || !!b.specieLibera?.trim()
  const senza = b.numero === 0
  const stima = !senza && b.pesoKg == null ? pesoStimatoKg(specie, b.lunghezzaCm) : null
  const limite = senza ? null : avvisoLimite([
    ...diario.filter((c) => c.id !== b.id).map((c) => ({
      dataOra: c.dataOra, numero: c.numero, rilasciati: c.rilasciati > 0, pesoKg: c.pesoKg, lunghezzaCm: c.lunghezzaCm, specie: specieDa(c.specieId),
    })),
    { dataOra: b.dataOra, numero: b.numero, rilasciati: b.rilasciati, pesoKg: b.pesoKg, lunghezzaCm: b.lunghezzaCm, specie, corrente: true },
  ])
  /** "Non so la specie": serve la foto, che il gruppo vedrà per riconoscerla. */
  const sconosciuta = !senza && !b.specieId && b.specieLibera === SPECIE_SCONOSCIUTA
  const mancaFoto = sconosciuta && !anteprima
  /** Passa da cattura a uscita senza catture (e ritorno): senza catture non servono specie, misura né foto. */
  const senzaCatture = (si: boolean) => {
    if (si === senza) return
    if (!si) return cambia({ numero: 1 })
    setAnteprima(undefined)
    setRicerca('')
    setPesoTesto('')
    cambia({ numero: 0, specieId: null, specieLibera: null, lunghezzaCm: null, pesoKg: null, rilasciati: false, foto: null, urlFotoAttuale: undefined, fotoCondivisa: false })
  }
  const forseAltrove = !id && origine === 'gps' && Date.now() - b.dataOra > 3 * 3600_000
  const testoRicerca = ricerca.trim()
  const esatta = suggerimenti.some((s) => s.nome.toLowerCase() === testoRicerca.toLowerCase())

  if (stato.tipo !== 'nelGruppo') {
    return <main class="pagina"><Avviso testo="Per registrare una cattura entra prima nel gruppo dalla scheda Classifica." /></main>
  }

  return (
    <main class="pagina" style={{ paddingBottom: 'calc(env(safe-area-inset-bottom) + 100px)' }}>
      <header class="testata">
        <button class="tondo" aria-label="Chiudi senza salvare" onClick={() => history.back()}><Icona nome="chiudi" /></button>
        <h1 style={{ fontSize: '22px' }}>{senza ? (id ? 'Modifica uscita' : 'Uscita senza catture') : id ? 'Modifica cattura' : 'Nuova cattura'}</h1>
      </header>

      <div class="colonna" style={{ gap: '22px' }}>
        {errore && <Avviso testo={errore} />}

        <section class="colonna" style={{ gap: '6px' }}>
          <Selettore voci={[['cattura', 'Cattura'], ['senza', 'Senza catture']]} scelta={senza ? 'senza' : 'cattura'} onScegli={(v) => senzaCatture(v === 'senza')} />
          {senza && <span class="piccolo tenue">Sei uscito ma non hai preso niente: registrarlo aiuta l'indice a capire anche quando non abboccano.</span>}
        </section>

        {/* Specie */}
        {!senza && <SceltaSpecie b={b} cambia={cambia} specie={specie} haSpecie={haSpecie} sconosciuta={sconosciuta} anteprima={anteprima}
          ricerca={ricerca} setRicerca={setRicerca} suggerimenti={suggerimenti} testoRicerca={testoRicerca} esatta={esatta} />}

        {!senza && <Numero numero={b.numero} cambia={cambia} />}

        <Quando b={b} cambia={cambia} />

        {/* Posizione */}
        <section class="colonna" style={{ gap: '8px' }}>
          <Titolo testo="Posizione" />
          <div class="vetro riga" style={{ padding: '10px 6px 10px 14px' }}>
            {gps === 'cerca' ? <div class="giro" style={{ margin: '0', width: '20px', height: '20px' }} />
              : <span style={{ color: b.lat == null ? 'var(--testo-2)' : origine === 'spot' ? 'var(--arancio)' : 'var(--verde)' }}>
                  <Icona nome={b.lat == null ? 'posto' : origine === 'spot' ? 'segnalibro' : origine === 'mappa' ? 'posto' : 'mirino'} />
                </span>}
            <div class="cresce">
              <div class="taglia">
                {gps === 'cerca' ? 'Rilevo la posizione…'
                  : b.lat != null ? (origine === 'gps' ? 'Qui (GPS)' : origine === 'spot' ? nomePosizione ?? 'Spot salvato' : origine === 'mappa' ? nomePosizione ?? 'Punto sulla mappa' : 'Posizione salvata')
                  : gps === 'errore' ? 'GPS: posizione non disponibile' : 'Nessuna posizione'}
              </div>
              {b.lat != null && gps !== 'cerca' && <div class="piccolo tenue">{b.lat.toFixed(5)}, {b.lon!.toFixed(5)}</div>}
            </div>
            {b.lat != null && gps !== 'cerca' && <button class="tondo" style={{ border: '0', background: 'transparent' }} aria-label="Togli posizione" onClick={() => { cambia({ lat: null, lon: null, posizioneCondivisa: false }); setOrigine(null) }}><Icona nome="chiudi" dimensione={20} /></button>}
            {gps === 'cerca' && <button class="bottone testo" style={{ width: 'auto' }} onClick={() => setGps('fermo')}>Salta</button>}
          </div>
          {forseAltrove && <span class="piccolo" style={{ color: 'var(--arancio)' }}>La cattura è di qualche ora fa: se non sei più dove hai pescato, scegli lo spot o il punto sulla mappa.</span>}
          <div class="riga" style={{ gap: '8px', position: 'relative' }}>
            <button class="chip" onClick={rileva}><Icona nome="mirino" /> Qui</button>
            <button class="chip" onClick={() => setMenuSpot((v) => !v)}><Icona nome="segnalibro" /> Spot <Icona nome="giu" /></button>
            <button class="chip" onClick={() => setMappa(true)}><Icona nome="mappa" /> Mappa</button>
            {menuSpot && (
              <div class="suggerimenti" style={{ position: 'absolute', top: '44px', left: '0', right: '0', zIndex: 5, boxShadow: 'var(--ombra)' }}>
                {spot.length === 0 && <button onClick={() => { setMenuSpot(false); setMappa(true) }}>Nessuno spot salvato: scegli il punto sulla mappa e salvalo</button>}
                {spot.map((s: Spot) => (
                  <button key={s.id} class="riga" style={{ display: 'flex' }} onClick={() => { setMenuSpot(false); usaPunto(s.lat, s.lon, s.nome, true) }}>
                    <span style={{ color: 'var(--arancio)' }}><Icona nome="segnalibro" /></span> {s.nome}
                  </button>
                ))}
              </div>
            )}
          </div>
        </section>

        <Luogo b={b} cambia={cambia} recenti={recenti} />

        {!senza && <CampoFoto cambia={cambia} sconosciuta={sconosciuta} anteprima={anteprima} setAnteprima={setAnteprima}
          scegliFoto={scegliFoto} erroreFoto={erroreFoto} />}

        <Dettagli b={b} cambia={cambia} senza={senza} specie={specie} pesoTesto={pesoTesto} setPesoTesto={setPesoTesto}
          stima={stima} limite={limite} />

        <Condivisione b={b} cambia={cambia} senza={senza} sconosciuta={sconosciuta} anteprima={anteprima} />
      </div>

      {/* Un solo tasto sospeso a pillola, alla stessa altezza della barra delle sezioni (come su Android). */}
      {!mappa && (
        <button class="bottone tasto-sospeso" disabled={!(haSpecie || senza) || mancaFoto || salvo} onClick={salva}>
          {salvo ? 'Salvo…' : senza ? 'Salva uscita' : mancaFoto ? 'Aggiungi una foto per salvare' : haSpecie ? 'Salva cattura' : 'Scegli la specie per salvare'}
        </button>
      )}

      {mappa && (
        <SceltaPunto
          iniziale={b.lat != null ? { lat: b.lat, lon: b.lon!, nome: nomePosizione, attuale: origine === 'gps' } : undefined}
          onChiudi={() => setMappa(false)}
          onScegli={(p: Scelta) => {
            setMappa(false)
            if (p.attuale) rileva()
            else usaPunto(p.lat, p.lon, p.nome, !!p.spot)
          }} />
      )}
    </main>
  )
}
