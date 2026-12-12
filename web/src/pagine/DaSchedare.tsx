import { useEffect, useState } from 'preact/hooks'
import { type StatoGruppo } from '../dati/gruppo'
import { FotoCattura, Giro, Icona } from '../ui'
import {
  conFoto, curoIlCatalogo, daSchedare, nomeZip, scarica, persone, raggruppa, ultima, type Voce,
} from '../dati/schedare'
import { messaggio } from '../dati/supabase'

// ------------------------------------------------------------------ da schedare (DaSchedareScreen.kt)

export function DaSchedare({ stato }: { stato: StatoGruppo }) {
  const [voci, setVoci] = useState<Voce[] | null>(null)
  const [errore, setErrore] = useState<string | null>(null)
  const [invio, setInvio] = useState<string | null>(null)
  const [occupato, setOccupato] = useState(false)
  const [curatore, setCuratore] = useState<boolean | null>(null)
  const gruppo = stato.tipo === 'nelGruppo' ? stato.gruppo : null
  useEffect(() => {
    if (!gruppo) return
    curoIlCatalogo().then((si) => {
      setCuratore(si)
      if (si && stato.tipo === 'nelGruppo') return daSchedare(stato.io, gruppo.id).then((l) => setVoci(raggruppa(l)))
    }).catch((e) => setErrore(messaggio(e)))
  }, [gruppo?.id])
  const giorno = (ms: number) => new Date(ms).toLocaleDateString('it-IT', { day: 'numeric', month: 'short' })
  const invia = async () => {
    if (!voci || !gruppo) return
    setOccupato(true)
    try {
      const n = await scarica(voci, gruppo.nome)
      setInvio(`Scaricato ${nomeZip()}: l'elenco e ${n === 1 ? '1 foto' : `${n} foto`}.`)
    } catch (e) {
      setInvio(`Non riesco a preparare il file: ${messaggio(e)}`)
    } finally {
      setOccupato(false)
    }
  }
  return (
    <main class="pagina" style={{ paddingBottom: 'calc(env(safe-area-inset-bottom) + 170px)' }}>
      <header class="testata">
        <button class="tondo" aria-label="Indietro" onClick={() => (history.length > 1 ? history.back() : (location.hash = '#/catalogo'))}><Icona nome="indietro" /></button>
        <h1 style={{ fontSize: '22px' }}>Da schedare</h1>
      </header>
      <p class="tenue" style={{ margin: '0 4px 12px' }}>Specie scritte a mano o sconosciute nelle catture del gruppo. Scaricale (elenco e foto in un file ZIP) per aggiornare il catalogo: quando arrivano le schede nuove, le catture si collegano da sole.</p>
      {!gruppo && <p class="tenue">Entra nel gruppo dalla Classifica per vedere le specie da schedare.</p>}
      {errore && <p style={{ color: 'var(--errore)' }}>{errore}</p>}
      {curatore === false && <p class="tenue">L'elenco delle specie da schedare lo vede solo chi cura il catalogo.</p>}
      {gruppo && curatore !== false && !voci && !errore && <Giro />}
      {voci?.length === 0 && <p class="tenue">Nessuna specie da schedare: tutte le catture hanno la loro scheda.</p>}
      {invio && <p class="piccolo tenue">{invio}</p>}
      <div class="colonna" style={{ gap: '10px' }}>
        {voci?.map((v) => {
          const pesci = v.catture.reduce((t, c) => t + c.numero, 0)
          const foto = conFoto(v)
          return (
            <div key={v.catture[0].id} class="vetro colonna" style={{ padding: '14px', gap: '8px' }}>
              <div>
                <div style={{ fontWeight: 600, fontSize: '17px' }}>{v.nome}</div>
                <div class="piccolo tenue">{[v.catture.length === 1 ? '1 cattura' : `${v.catture.length} catture`, pesci === 1 ? '1 pesce' : `${pesci} pesci`, persone(v).join(', '), `ultima ${giorno(ultima(v))}`].join(' · ')}</div>
              </div>
              {foto.length === 0 && v.sconosciuta && <span class="piccolo" style={{ color: 'var(--errore)' }}>Senza foto: non si può riconoscere.</span>}
              {foto.length > 0 && (
                <div class="riga" style={{ gap: '8px', overflowX: 'auto' }}>
                  {foto.map((c) => {
                    const lato = v.sconosciuta ? '160px' : '96px'
                    return <FotoCattura key={c.id} c={c} alt={v.nome} style={{ width: lato, height: lato, objectFit: 'cover', borderRadius: '12px', flex: 'none', background: 'var(--vetro-pieno)' }} />
                  })}
                </div>
              )}
            </div>
          )
        })}
      </div>
      {!!voci?.length && (
        <button class="bottone tasto-sospeso" style={{ bottom: 'calc(env(safe-area-inset-bottom) + 96px)' }} disabled={occupato} onClick={invia}>
          {occupato ? 'Preparo…' : 'Scarica per il catalogo'}
        </button>
      )}
    </main>
  )
}
