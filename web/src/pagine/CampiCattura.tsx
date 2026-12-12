import { useRef } from 'preact/hooks'
import { SPECIE_SCONOSCIUTA, urlFoto, type Specie } from '../dati/catalogo'
import type { Bozza } from '../dati/catture'
import { Icona, formato } from '../ui'

// I campi del modulo della cattura: specie, numero, data e ora, luogo e foto (come CampiCattura.kt).

export type Cambia = (p: Partial<Bozza>) => void

const perData = (ms: number) => {
  const d = new Date(ms)
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}
const perOra = (ms: number) => {
  const d = new Date(ms)
  return `${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`
}

/** Sul computer il clic sul testo del campo non apre il calendario: lo si apre a mano (su iPhone si apre da solo). */
const apriSelettore = (e: Event) => { try { (e.currentTarget as HTMLInputElement).showPicker?.() } catch { /* già aperto o non permesso */ } }

export const Titolo = ({ testo }: { testo: string }) => <div style={{ color: 'var(--verde)', fontWeight: 600, fontSize: '15px' }}>{testo}</div>

/** Specie scelta, o ricerca nel catalogo con "Non so la specie" e la specie da schedare. */
export function SceltaSpecie({ b, cambia, specie, haSpecie, sconosciuta, anteprima, ricerca, setRicerca, suggerimenti, testoRicerca, esatta }: {
  b: Bozza; cambia: Cambia; specie: Specie | undefined; haSpecie: boolean; sconosciuta: boolean; anteprima: string | undefined
  ricerca: string; setRicerca: (t: string) => void; suggerimenti: Specie[]; testoRicerca: string; esatta: boolean
}) {
  return (
    <section class="colonna" style={{ gap: '8px' }}>
      <Titolo testo="Specie" />
      {haSpecie ? (
        <div class="vetro riga" style={{ padding: '10px', background: 'var(--verde-tenue)', color: 'var(--su-verde-tenue)' }}>
          {specie && urlFoto(specie) && <img src={urlFoto(specie)} alt="" style={{ width: '64px', height: '46px', objectFit: 'cover', borderRadius: '8px' }} />}
          <div class="cresce">
            <div style={{ fontWeight: 600, fontSize: '17px' }}>{specie?.nome ?? b.specieLibera}</div>
            <div class="piccolo" style={{ fontStyle: specie ? 'italic' : 'normal' }}>{specie?.scientifico ?? (sconosciuta
              ? 'Aggiungi una foto: la vedrà il gruppo e servirà a riconoscerla per il catalogo'
              : 'Specie da schedare: la scheda arriverà nel catalogo')}</div>
          </div>
          <button class="bottone testo" style={{ width: 'auto' }} onClick={() => cambia({ specieId: null, specieLibera: null })}>Cambia</button>
        </div>
      ) : (
        <>
          <input class="campo" placeholder="Cerca nel catalogo o scrivi il nome" value={ricerca} onInput={(e) => setRicerca(e.currentTarget.value)} />
          <div class="suggerimenti">
            {suggerimenti.map((s: Specie) => (
              <button key={s.id} class="riga" style={{ display: 'flex' }} onClick={() => { cambia({ specieId: s.id, specieLibera: null }); setRicerca('') }}>
                {urlFoto(s) && <img src={urlFoto(s)} alt="" style={{ width: '56px', height: '40px', objectFit: 'cover', borderRadius: '6px' }} />}
                <div>
                  <div style={{ fontWeight: 600 }}>{s.nome}</div>
                  <div class="piccolo tenue" style={{ fontStyle: 'italic' }}>{s.scientifico}</div>
                </div>
              </button>
            ))}
            <button class="riga" style={{ display: 'flex' }} onClick={() => { cambia({ specieId: null, specieLibera: SPECIE_SCONOSCIUTA, fotoCondivisa: !!anteprima }); setRicerca('') }}>
              <span style={{ color: 'var(--verde)' }}><Icona nome="domanda" /></span>
              <div>
                <div>Non so la specie</div>
                <div class="piccolo tenue">Con una foto: la riconosciamo e la aggiungiamo al catalogo</div>
              </div>
            </button>
            {testoRicerca && !esatta && (
              <button class="riga" style={{ display: 'flex' }} onClick={() => { cambia({ specieId: null, specieLibera: testoRicerca[0].toUpperCase() + testoRicerca.slice(1) }); setRicerca('') }}>
                <span style={{ color: 'var(--verde)' }}><Icona nome="piu" /></span> Usa "{testoRicerca}" come specie da schedare
              </button>
            )}
          </div>
        </>
      )}
    </section>
  )
}

export function Numero({ numero, cambia }: { numero: number; cambia: Cambia }) {
  return (
    <section class="riga">
      <div class="cresce">
        <Titolo testo="Numero" />
        <div class="piccolo tenue">Quanti pesci di questa specie</div>
      </div>
      <div class="contatore" style={{ gap: '4px' }}>
        <button aria-label="Uno in meno" disabled={numero <= 1} onClick={() => cambia({ numero: Math.max(1, numero - 1) })}>−</button>
        <span style={{ minWidth: '56px' }}>{numero}</span>
        <button aria-label="Uno in più" onClick={() => cambia({ numero: Math.min(999, numero + 1) })}>+</button>
      </div>
    </section>
  )
}

export function Quando({ b, cambia }: { b: Bozza; cambia: Cambia }) {
  const data = useRef<HTMLInputElement>(null)
  const ora = useRef<HTMLInputElement>(null)
  return (
    <section class="colonna" style={{ gap: '8px' }}>
      <Titolo testo="Quando" />
      <div class="riga" style={{ gap: '8px' }}>
        {/* Su iPhone il selettore si apre solo toccando il campo vero: è trasparente, sopra il bottone. */}
        <label class="chip campo-sopra"><Icona nome="calendario" /> {formato.giorno(b.dataOra)} {new Date(b.dataOra).getFullYear()}
          <input ref={data} type="date" aria-label="Data" value={perData(b.dataOra)} max={perData(Date.now())} onClick={apriSelettore}
            onInput={(e) => { const v = Date.parse(`${e.currentTarget.value}T${perOra(b.dataOra)}`); if (!isNaN(v)) cambia({ dataOra: v }) }} />
        </label>
        <label class="chip campo-sopra"><Icona nome="orologio" /> {formato.ora(b.dataOra)}
          <input ref={ora} type="time" aria-label="Ora" value={perOra(b.dataOra)} onClick={apriSelettore}
            onInput={(e) => { const v = Date.parse(`${perData(b.dataOra)}T${e.currentTarget.value}`); if (!isNaN(v)) cambia({ dataOra: v }) }} />
        </label>
      </div>
    </section>
  )
}

export function Luogo({ b, cambia, recenti }: { b: Bozza; cambia: Cambia; recenti: string[] }) {
  return (
    <section class="colonna" style={{ gap: '8px' }}>
      <label>
        <span class="etichetta">Luogo (facoltativo)</span>
        <input class="campo" placeholder="Es. Diga Barcola" autoCapitalize="words" value={b.luogo} onInput={(e) => cambia({ luogo: e.currentTarget.value })} />
      </label>
      {recenti.filter((l) => l !== b.luogo).length > 0 && (
        <div class="riga" style={{ gap: '8px', flexWrap: 'wrap' }}>
          {recenti.filter((l) => l !== b.luogo).map((l) => <button key={l} class="chip" onClick={() => cambia({ luogo: l })}>{l}</button>)}
        </div>
      )}
    </section>
  )
}

export function CampoFoto({ cambia, sconosciuta, anteprima, setAnteprima, scegliFoto, erroreFoto }: {
  cambia: Cambia; sconosciuta: boolean; anteprima: string | undefined; setAnteprima: (u: string | undefined) => void
  scegliFoto: (f?: File) => void; erroreFoto: boolean
}) {
  return (
    <section class="colonna" style={{ gap: '8px' }}>
      <Titolo testo={sconosciuta ? "Foto (obbligatoria)" : "Foto (facoltativa)"} />
      {anteprima ? (
        <div style={{ position: 'relative' }}>
          <img src={anteprima} alt="Foto della cattura" style={{ width: '100%', aspectRatio: '4 / 3', objectFit: 'cover', borderRadius: '12px', display: 'block' }} />
          <button class="tondo" aria-label="Togli la foto" style={{ position: 'absolute', top: '8px', right: '8px', background: 'var(--verde-tenue)', color: 'var(--su-verde-tenue)', border: '0' }}
            onClick={() => { setAnteprima(undefined); cambia({ foto: null, urlFotoAttuale: undefined, fotoCondivisa: false }) }}><Icona nome="cestino" /></button>
        </div>
      ) : (
        <div class="riga" style={{ gap: '12px' }}>
          <label class="chip cresce" style={{ justifyContent: 'center', height: '44px' }}><Icona nome="fotocamera" /> Scatta
            <input type="file" accept="image/*" capture="environment" hidden onChange={(e) => scegliFoto(e.currentTarget.files?.[0])} /></label>
          <label class="chip cresce" style={{ justifyContent: 'center', height: '44px' }}><Icona nome="galleria" /> Galleria
            <input type="file" accept="image/*" hidden onChange={(e) => scegliFoto(e.currentTarget.files?.[0])} /></label>
        </div>
      )}
      {erroreFoto && <span class="piccolo" style={{ color: 'var(--errore)' }}>Non riesco a leggere questa immagine.</span>}
    </section>
  )
}
