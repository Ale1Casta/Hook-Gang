import { useEffect, useMemo, useState } from 'preact/hooks'
import { nomeSpecie } from '../dati/catalogo'
import { luoghiRecenti } from '../dati/catture'
import { catturaUscita, durata, fineProbabile, inizioGiorno, ultimiDettagli, USCITA_DIMENTICATA_MS, type Uscita } from '../dati/diario'
import type { CatturaGruppo } from '../dati/gruppo'
import { tuttiGliSpot } from '../dati/spot'
import { Icona, formato } from '../ui'

const TECNICHE = ['Spinning', 'Bolognese', 'Surfcasting', 'Bolentino', 'Light rockfishing']
const ESCHE = ['Coreano', 'Gamberetto', 'Calamaro', 'Sarda', 'Artificiale']

/** In basso, al posto dei bottoni, mentre si è a pesca. */
export function BarraUscita({ uscita, catture, onFine }: { uscita: Uscita; catture: CatturaGruppo[]; onFine: () => void }) {
  const [adesso, setAdesso] = useState(Date.now())
  useEffect(() => { const t = setInterval(() => setAdesso(Date.now()), 30_000); return () => clearInterval(t) }, [])
  const dimenticata = adesso - uscita.inizio > USCITA_DIMENTICATA_MS
  const pesci = catturaUscita(uscita, catture, dimenticata ? fineProbabile(uscita, catture) : Infinity).reduce((s, c) => s + c.numero, 0)
  const giorni = Math.round((inizioGiorno(adesso) - inizioGiorno(uscita.inizio)) / 86_400_000)
  const quanto = !dimenticata ? durata(adesso - uscita.inizio) : giorni <= 1 ? 'aperta da ieri' : `aperta da ${giorni} giorni`
  return (
    <div class="vetro barra-uscita">
      <div class="riga" style={{ gap: '10px' }}>
        <span class="pallino-vivo" aria-hidden="true" />
        <div class="cresce">
          <div class="taglia" style={{ fontWeight: 600, fontSize: '16px' }}>Uscita in corso{uscita.luogo ? ` · ${uscita.luogo}` : ''}</div>
          <div class="piccolo tenue taglia">
            {[`dalle ${formato.ora(uscita.inizio)}`, quanto, uscita.tecnica, formato.pesci(pesci)].filter(Boolean).join(' · ')}
          </div>
        </div>
      </div>
      <div class="riga" style={{ gap: '10px', marginTop: '10px' }}>
        <a class="bottone" style={{ flex: '1 1 0', height: '46px', textDecoration: 'none' }} href="#/diario/nuova"><Icona nome="piu" /> Cattura</a>
        <button class="bottone tonale" style={{ flex: '1 1 0', height: '46px' }} onClick={onFine}>Fine uscita</button>
      </div>
    </div>
  )
}

/** "Sono a pesca": dove si è e come si pesca. Tecnica ed esca come l'ultima volta. */
export function InizioUscita({ catture, onInizia, onChiudi }: { catture: CatturaGruppo[]; onInizia: (u: Uscita) => void; onChiudi: () => void }) {
  const ultimi = useMemo(() => ultimiDettagli(catture), [catture])
  const [luogo, setLuogo] = useState('')
  const [tecnica, setTecnica] = useState(ultimi.tecnica)
  const [esca, setEsca] = useState(ultimi.esca)
  const [punto, setPunto] = useState<{ lat: number; lon: number; da: 'gps' | 'spot' } | null>(null)
  const [gps, setGps] = useState<'cerca' | 'fermo' | 'errore'>('cerca')
  const spot = useMemo(tuttiGliSpot, [])
  const recenti = useMemo(() => luoghiRecenti(4), [])

  useEffect(() => {
    if (!navigator.geolocation) { setGps('errore'); return }
    navigator.geolocation.getCurrentPosition(
      (p) => { setPunto((x) => x ?? { lat: p.coords.latitude, lon: p.coords.longitude, da: 'gps' }); setGps('fermo') },
      () => setGps('errore'),
      { enableHighAccuracy: true, timeout: 15000, maximumAge: 60000 },
    )
  }, [])

  const posti = [...new Set([...spot.map((s) => s.nome), ...recenti])].slice(0, 8)
  const scegliPosto = (nome: string) => {
    setLuogo(luogo === nome ? '' : nome)
    const s = spot.find((x) => x.nome === nome)
    if (s && luogo !== nome) setPunto({ lat: s.lat, lon: s.lon, da: 'spot' })
  }
  const Scelte = ({ voci, scelta, onScegli }: { voci: string[]; scelta: string; onScegli: (v: string) => void }) => (
    <div class="filtri">
      {[...new Set([scelta, ...voci].filter(Boolean))].map((v) => (
        <button key={v} class={`filtro ${scelta === v ? 'attivo' : ''}`} onClick={() => onScegli(scelta === v ? '' : v)}>{v}</button>
      ))}
    </div>
  )

  return (
    <div class="dialogo-fondo" onClick={onChiudi}>
      <div class="dialogo colonna" style={{ gap: '10px', maxHeight: '86dvh', overflowY: 'auto' }} onClick={(e) => e.stopPropagation()}>
        <div style={{ fontSize: '20px', fontWeight: 700 }}>Sono a pesca</div>
        <span class="piccolo tenue">Le catture di questa uscita si compilano da sole con posto, tecnica ed esca. Alla fine vedi il riassunto.</span>
        <div class="piccolo" style={{ color: punto ? 'var(--verde)' : 'var(--testo-2)' }}>
          <Icona nome={punto?.da === 'spot' ? 'segnalibro' : 'mirino'} dimensione={16} />{' '}
          {punto ? (punto.da === 'spot' ? 'Posizione dello spot' : 'Posizione trovata col GPS') : gps === 'cerca' ? 'Cerco la posizione…' : 'Posizione non disponibile: la chiederà ogni cattura'}
        </div>
        <div class="piccolo tenue">Posto</div>
        <input class="campo" placeholder="Es. Diga Barcola" value={luogo} onInput={(e) => setLuogo(e.currentTarget.value)} />
        {posti.length > 0 && <Scelte voci={posti} scelta={luogo} onScegli={scegliPosto} />}
        <div class="piccolo tenue">Tecnica</div>
        <Scelte voci={TECNICHE} scelta={tecnica} onScegli={setTecnica} />
        <div class="piccolo tenue">Esca</div>
        <Scelte voci={ESCHE} scelta={esca} onScegli={setEsca} />
        <div class="riga" style={{ gap: '10px', marginTop: '6px' }}>
          <button class="bottone testo" style={{ flex: '1 1 0' }} onClick={onChiudi}>Annulla</button>
          <button class="bottone" style={{ flex: '1 1 0' }}
            onClick={() => onInizia({
              id: crypto.randomUUID(), inizio: Date.now(), fine: null, modificata: Date.now(),
              luogo: luogo.trim(), lat: punto?.lat ?? null, lon: punto?.lon ?? null, tecnica, esca,
            })}>
            <Icona nome="amo" /> Inizia
          </button>
        </div>
      </div>
    </div>
  )
}

/** Riassunto a fine uscita. Senza pesci, "Chiudi" registra l'uscita senza catture. */
export function FineUscita({ uscita, catture, onRiprendi, onChiudi, salvo }: {
  uscita: Uscita; catture: CatturaGruppo[]; onRiprendi: () => void; onChiudi: (fine: number) => void; salvo: boolean
}) {
  const dimenticata = Date.now() - uscita.inizio > USCITA_DIMENTICATA_MS
  const fine = dimenticata ? fineProbabile(uscita, catture) : Date.now()
  const lista = catturaUscita(uscita, catture, fine).sort((a, b) => a.dataOra - b.dataOra)
  const pesci = lista.reduce((s, c) => s + c.numero, 0)
  const specie = new Set(lista.map((c) => c.specieId ?? c.specieLibera)).size
  const oggi = new Date(uscita.inizio).toDateString() === new Date().toDateString()
  return (
    <div class="dialogo-fondo">
      <div class="dialogo colonna" style={{ gap: '10px' }}>
        <div style={{ fontSize: '20px', fontWeight: 700 }}>{dimenticata ? "L'uscita era finita?" : 'Uscita finita'}</div>
        {dimenticata && (
          <span class="piccolo tenue">
            Avevi iniziato un'uscita e non l'hai chiusa: la chiudo {lista.length ? "all'ora dell'ultima cattura" : "tre ore dopo l'inizio"}.
          </span>
        )}
        <div class="tenue">
          {[uscita.luogo, `${oggi ? '' : formato.giorno(uscita.inizio) + ' '}${formato.ora(uscita.inizio)}–${formato.ora(fine)}`, durata(fine - uscita.inizio)].filter(Boolean).join(' · ')}
        </div>
        <div class="riga" style={{ gap: '10px' }}>
          <div class="cresce centro" style={{ background: 'var(--verde-tenue)', color: 'var(--su-verde-tenue)', borderRadius: '16px', padding: '10px' }}>
            <div class="numero-grande">{pesci}</div><div class="piccolo">{pesci === 1 ? 'pesce' : 'pesci'}</div>
          </div>
          <div class="cresce centro" style={{ background: 'var(--verde-tenue)', color: 'var(--su-verde-tenue)', borderRadius: '16px', padding: '10px' }}>
            <div class="numero-grande">{specie}</div><div class="piccolo">specie</div>
          </div>
        </div>
        {lista.length > 0 ? (
          <div class="piccolo">
            {lista.map((c) => `${nomeSpecie(c.specieId, c.specieLibera, c.numero)}${c.numero > 1 ? ` ×${c.numero}` : ''}${c.lunghezzaCm ? ` ${formato.numero(c.lunghezzaCm)} cm` : ''}`).join(' · ')}
          </div>
        ) : (
          <span class="piccolo tenue">Nessun pesce questa volta: registro l'uscita senza catture, così conta nelle statistiche e nelle condizioni.</span>
        )}
        <div class="riga" style={{ gap: '10px', marginTop: '6px' }}>
          <button class="bottone tonale" style={{ flex: '1 1 0' }} disabled={salvo} onClick={onRiprendi}>{dimenticata ? 'È ancora aperta' : 'Riprendi'}</button>
          <button class="bottone" style={{ flex: '1 1 0' }} disabled={salvo} onClick={() => onChiudi(fine)}>{salvo ? 'Salvo…' : 'Chiudi uscita'}</button>
        </div>
      </div>
    </div>
  )
}
