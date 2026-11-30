import { useEffect, useMemo, useState } from 'preact/hooks'
import { specieDa, tutteLeSpecie, type Specie } from '../dati/catalogo'
import { comprimiFoto, privatiDi, salvaCattura, type Bozza } from '../dati/catture'
import type { StatoGruppo } from '../dati/gruppo'
import { messaggio } from '../dati/supabase'
import { Avviso, Icona } from '../ui'
import { memoriaCatture } from './Classifica'
import { SceltaPunto } from './SceltaPunto'

/** "2026-11-30T20:15" per il campo data e ora, nel fuso del telefono. */
const perCampo = (ms: number) => {
  const d = new Date(ms)
  d.setMinutes(d.getMinutes() - d.getTimezoneOffset())
  return d.toISOString().slice(0, 16)
}

function bozzaDa(id?: string): Bozza {
  const c = id ? memoriaCatture.get(id) : undefined
  if (!c) {
    return {
      specieId: null, specieLibera: null, numero: 1, rilasciati: false, lunghezzaCm: null, dataOra: Date.now(),
      tecnica: '', esca: '', luogo: '', note: '', lat: null, lon: null, posizioneCondivisa: false, foto: null, fotoCondivisa: false,
    }
  }
  const p = privatiDi(c.id)
  return {
    id: c.id, specieId: c.specieId, specieLibera: c.specieLibera, numero: c.numero, rilasciati: c.rilasciati > 0,
    lunghezzaCm: c.lunghezzaCm, dataOra: c.dataOra, tecnica: c.tecnica ?? '', esca: c.esca ?? '',
    luogo: p.luogo ?? '', note: p.note ?? '', lat: c.lat, lon: c.lon, posizioneCondivisa: c.lat != null,
    foto: null, urlFotoAttuale: c.urlFoto, fotoCondivisa: !!c.urlFoto,
  }
}

/** Nuova cattura o modifica: stessi campi e stessa privacy dell'app Android. */
export function FormCattura({ stato, id }: { stato: StatoGruppo; id?: string }) {
  const [b, setB] = useState<Bozza>(() => bozzaDa(id))
  const [ricerca, setRicerca] = useState('')
  const [anteprima, setAnteprima] = useState<string | undefined>(b.urlFotoAttuale)
  const [mappa, setMappa] = useState(false)
  const [gps, setGps] = useState<'fermo' | 'cerca' | 'errore'>('fermo')
  const [errore, setErrore] = useState<string | null>(null)
  const [salvo, setSalvo] = useState(false)
  const cambia = (p: Partial<Bozza>) => setB((x) => ({ ...x, ...p }))

  const specie = specieDa(b.specieId)
  const suggerimenti = useMemo(() => {
    const t = ricerca.trim().toLowerCase()
    if (!t) return []
    return tutteLeSpecie().filter((s) => s.nome.toLowerCase().includes(t) || s.scientifico?.toLowerCase().includes(t)).slice(0, 6)
  }, [ricerca])

  // Nuova cattura: posizione subito dal GPS, come su Android.
  useEffect(() => { if (!id) rileva() }, [])

  function rileva() {
    if (!navigator.geolocation) { setGps('errore'); return }
    setGps('cerca')
    navigator.geolocation.getCurrentPosition(
      (p) => { cambia({ lat: p.coords.latitude, lon: p.coords.longitude }); setGps('fermo') },
      () => setGps('errore'),
      { enableHighAccuracy: true, timeout: 15000, maximumAge: 60000 },
    )
  }

  async function scegliFoto(f?: File) {
    if (!f) return
    try {
      const blob = await comprimiFoto(f)
      cambia({ foto: blob, fotoCondivisa: true })
      setAnteprima(URL.createObjectURL(blob))
    } catch {
      setErrore("Non riesco a leggere l'immagine")
    }
  }

  async function salva() {
    if (stato.tipo !== 'nelGruppo') return
    setSalvo(true)
    setErrore(null)
    try {
      await salvaCattura(b, stato.gruppo.id)
      location.hash = '#/diario'
    } catch (e) {
      setErrore(messaggio(e))
    } finally {
      setSalvo(false)
    }
  }

  const haSpecie = !!b.specieId || !!b.specieLibera?.trim()
  const vecchia = !id && Date.now() - b.dataOra > 3 * 3600_000 && b.lat != null

  if (stato.tipo !== 'nelGruppo') {
    return <main class="pagina"><Avviso testo="Per registrare una cattura entra prima nel gruppo dalla scheda Classifica." /></main>
  }

  return (
    <main class="pagina" style={{ paddingBottom: 'calc(env(safe-area-inset-bottom) + 40px)' }}>
      <header class="testata">
        <button class="tondo" aria-label="Chiudi senza salvare" onClick={() => history.back()}><Icona nome="chiudi" /></button>
        <h1 style={{ fontSize: '22px' }}>{id ? 'Modifica cattura' : 'Nuova cattura'}</h1>
      </header>

      <div class="colonna" style={{ gap: '18px' }}>
        {/* Specie */}
        <section class="colonna" style={{ gap: '8px' }}>
          <span class="etichetta">Specie</span>
          {haSpecie ? (
            <div class="vetro riga" style={{ padding: '12px 14px' }}>
              <div class="cresce">
                <div style={{ fontWeight: 600 }}>{specie?.nome ?? b.specieLibera}</div>
                <div class="piccolo tenue">{specie?.scientifico ?? 'Specie da schedare'}</div>
              </div>
              <button class="chip" onClick={() => cambia({ specieId: null, specieLibera: null })}>Cambia</button>
            </div>
          ) : (
            <>
              <input class="campo" placeholder="Cerca: menola, fragolino…" value={ricerca} onInput={(e) => setRicerca(e.currentTarget.value)} />
              {(suggerimenti.length > 0 || ricerca.trim()) && (
                <div class="suggerimenti">
                  {suggerimenti.map((s: Specie) => (
                    <button key={s.id} onClick={() => { cambia({ specieId: s.id, specieLibera: null }); setRicerca('') }}>
                      <div style={{ fontWeight: 600 }}>{s.nome}</div>
                      <div class="piccolo tenue" style={{ fontStyle: 'italic' }}>{s.scientifico}</div>
                    </button>
                  ))}
                  {ricerca.trim() && (
                    <button onClick={() => { cambia({ specieId: null, specieLibera: ricerca.trim()[0].toUpperCase() + ricerca.trim().slice(1) }); setRicerca('') }}>
                      Usa «{ricerca.trim()}» come specie da schedare
                    </button>
                  )}
                </div>
              )}
            </>
          )}
        </section>

        {/* Numero e rilascio */}
        <section class="riga" style={{ justifyContent: 'space-between' }}>
          <div>
            <span class="etichetta">Numero</span>
            <div class="contatore">
              <button aria-label="Uno in meno" onClick={() => cambia({ numero: Math.max(1, b.numero - 1) })}>−</button>
              <span>{b.numero}</span>
              <button aria-label="Uno in più" onClick={() => cambia({ numero: Math.min(999, b.numero + 1) })}>+</button>
            </div>
          </div>
          <label class="interruttore">
            <input type="checkbox" checked={b.rilasciati} onChange={(e) => cambia({ rilasciati: e.currentTarget.checked })} />
            Rilasciati
          </label>
        </section>

        <section class="riga" style={{ gap: '10px' }}>
          <label class="cresce">
            <span class="etichetta">Data e ora</span>
            <input class="campo" type="datetime-local" value={perCampo(b.dataOra)} max={perCampo(Date.now())}
              onInput={(e) => { const v = Date.parse(e.currentTarget.value); if (!isNaN(v)) cambia({ dataOra: v }) }} />
          </label>
          <label style={{ width: '120px' }}>
            <span class="etichetta">Misura (cm)</span>
            <input class="campo" type="number" inputMode="decimal" min="0" step="0.5" value={b.lunghezzaCm ?? ''}
              onInput={(e) => { const v = parseFloat(e.currentTarget.value.replace(',', '.')); cambia({ lunghezzaCm: isNaN(v) || v <= 0 ? null : v }) }} />
          </label>
        </section>
        {specie?.misuraMinimaCm && b.lunghezzaCm && b.lunghezzaCm < specie.misuraMinimaCm && (
          <Avviso testo={`Sotto misura: per ${specie.nome.toLowerCase()} la minima è ${specie.misuraMinimaCm} cm. Va liberato subito.`} />
        )}

        {/* Posizione */}
        <section class="colonna" style={{ gap: '8px' }}>
          <span class="etichetta">Posizione</span>
          <div class="vetro riga" style={{ padding: '12px 14px' }}>
            <span style={{ color: b.lat != null ? 'var(--verde)' : 'var(--testo-2)' }}><Icona nome="posto" /></span>
            <div class="cresce">
              {gps === 'cerca' ? 'Rilevo la posizione…'
                : b.lat != null ? `${b.lat.toFixed(5)}, ${b.lon!.toFixed(5)}`
                : gps === 'errore' ? 'Posizione non disponibile' : 'Nessuna posizione'}
            </div>
            {b.lat != null && <button class="tondo" style={{ border: '0', background: 'transparent' }} aria-label="Togli posizione" onClick={() => cambia({ lat: null, lon: null, posizioneCondivisa: false })}><Icona nome="chiudi" dimensione={20} /></button>}
          </div>
          {vecchia && <span class="piccolo" style={{ color: 'var(--arancio)' }}>La cattura è di qualche ora fa: se non sei più dove hai pescato, scegli il punto sulla mappa.</span>}
          <div class="riga" style={{ gap: '8px' }}>
            <button class="chip" onClick={rileva}><Icona nome="mirino" /> Qui</button>
            <button class="chip" onClick={() => setMappa(true)}><Icona nome="mappa" /> Mappa</button>
          </div>
        </section>

        <label>
          <span class="etichetta">Luogo (resta sul telefono)</span>
          <input class="campo" placeholder="Diga Barcola" value={b.luogo} onInput={(e) => cambia({ luogo: e.currentTarget.value })} />
        </label>
        <section class="riga" style={{ gap: '10px' }}>
          <label class="cresce"><span class="etichetta">Tecnica</span>
            <input class="campo" placeholder="Bolognese" value={b.tecnica} onInput={(e) => cambia({ tecnica: e.currentTarget.value })} /></label>
          <label class="cresce"><span class="etichetta">Esca</span>
            <input class="campo" placeholder="Coreano" value={b.esca} onInput={(e) => cambia({ esca: e.currentTarget.value })} /></label>
        </section>
        <label>
          <span class="etichetta">Note (restano sul telefono)</span>
          <textarea class="campo" value={b.note} onInput={(e) => cambia({ note: e.currentTarget.value })} />
        </label>

        {/* Foto */}
        <section class="colonna" style={{ gap: '8px' }}>
          <span class="etichetta">Foto</span>
          {anteprima && <img src={anteprima} alt="Foto della cattura" style={{ width: '100%', aspectRatio: '4 / 3', objectFit: 'cover', borderRadius: '20px' }} />}
          <div class="riga" style={{ gap: '8px' }}>
            <label class="chip"><Icona nome="fotocamera" /> {anteprima ? 'Cambia foto' : 'Aggiungi foto'}
              <input type="file" accept="image/*" hidden onChange={(e) => scegliFoto(e.currentTarget.files?.[0])} /></label>
            {anteprima && <button class="chip" onClick={() => { setAnteprima(undefined); cambia({ foto: null, urlFotoAttuale: undefined, fotoCondivisa: false }) }}><Icona nome="cestino" /> Togli</button>}
          </div>
        </section>

        {/* Privacy */}
        <section class="vetro scheda colonna" style={{ gap: '4px' }}>
          <b>Condivisione con il gruppo</b>
          <span class="piccolo tenue">Al gruppo arrivano solo specie, numero, misura e data. Con la posizione condivisa anche il punto, la tecnica e l'esca. Luogo e note restano sul telefono.</span>
          <label class="interruttore">
            <input type="checkbox" disabled={!anteprima} checked={b.fotoCondivisa && !!anteprima} onChange={(e) => cambia({ fotoCondivisa: e.currentTarget.checked })} />
            Condividi foto {!anteprima && <span class="piccolo tenue">(nessuna foto)</span>}
          </label>
          <label class="interruttore">
            <input type="checkbox" disabled={b.lat == null} checked={b.posizioneCondivisa && b.lat != null} onChange={(e) => cambia({ posizioneCondivisa: e.currentTarget.checked })} />
            Condividi posizione {b.lat == null && <span class="piccolo tenue">(nessuna posizione)</span>}
          </label>
        </section>

        {errore && <Avviso testo={errore} />}
        <button class="bottone" disabled={!haSpecie || salvo} onClick={salva}>{salvo ? 'Salvo…' : 'Salva'}</button>
      </div>

      {mappa && (
        <SceltaPunto iniziale={b.lat != null ? { lat: b.lat, lon: b.lon! } : undefined} onChiudi={() => setMappa(false)}
          onScegli={(p) => { cambia({ lat: p.lat, lon: p.lon, luogo: b.luogo || p.nome || '' }); setGps('fermo'); setMappa(false) }} />
      )}
    </main>
  )
}
